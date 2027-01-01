package io.nekohasekai.sagernet.ui

import java.io.Closeable
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** 只回复测试站点的 GET。不建立任何转发连接。每个入口对应一个虚构节点。 */
internal class ReviewLoopback : Closeable {
    val hits = ConcurrentLinkedQueue<Pair<Int,String>>()
    private val active = AtomicInteger()
    val peak = AtomicInteger()
    @Volatile var gate = CountDownLatch(0)
    @Volatile var hold = -1
    @Volatile var pause = 0L
    private val listeners = (1..3).map { id ->
        val socket = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon=true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon=true) { runCatching { client.use { handle(it,id) } } }
            }
        }
        socket
    }
    fun port(index: Int) = listeners[index-1].localPort

    fun reset(at: Int = -1, delay: Long = 0) {
        check(active.get()==0)
        hits.clear()
        peak.set(0)
        hold=at
        pause=delay
        gate=CountDownLatch(if (at>0) 1 else 0)
    }

    private fun handle(client: Socket, id: Int) {
        client.soTimeout = 6000
        val input = DataInputStream(client.getInputStream())
        if (id != 0) handshake(input,client)
        val out = client.getOutputStream()
        val reader = input.bufferedReader()
        serve(reader,out,id)
    }

    private fun handshake(input:DataInputStream,client:Socket) {
        val out = client.getOutputStream()
        fun byte() = input.readUnsignedByte()
        fun bytes(size:Int) = ByteArray(size).also { input.readFully(it) }
        if (byte()!=5 || 0.toByte() !in bytes(byte())) error("non-fixture")
        out.write(byteArrayOf(5,0))
        if (byte()!=5 || byte()!=1 || byte()!=0) error("non-fixture")
        val addr = when (byte()) {
            1 -> InetAddress.getByAddress(bytes(4)).hostAddress
            3 -> String(bytes(byte()))
            else -> error("non-fixture")
        }
        if (addr!="127.0.0.1" || input.readUnsignedShort()!=18080) error("non-fixture")
        out.write(byteArrayOf(5,0,0,1,127,0,0,1,0,0))
    }

    fun direct(): Closeable {
        val socket = ServerSocket(18080, 4, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon=true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon=true) { runCatching { client.use { handle(it,0) } } }
            }
        }
        return socket
    }

    private fun serve(reader:java.io.BufferedReader,out:java.io.OutputStream,id:Int) {
        while (true) {
            val line = reader.readLine() ?: return
            if (!line.startsWith("GET /")) return
            while (reader.readLine()?.isNotEmpty()==true) Unit
            val current=active.incrementAndGet()
            peak.updateAndGet { maxOf(current,it) }
            val number=synchronized(hits) {
                hits.add(id to line.split(' ')[1])
                hits.size
            }
            try {
                if (number==hold) gate.await(5,TimeUnit.SECONDS)
                if (pause>0) Thread.sleep(pause)
            } finally {
                active.decrementAndGet()
            }
            out.write("HTTP/1.1 204 No Content\r\nContent-Length: 0\r\n\r\n".toByteArray())
            out.flush()
        }
    }

    override fun close() {
        gate.countDown()
        listeners.forEach { it.close() }
    }
}
