package io.nekohasekai.sagernet.database

import com.esotericsoftware.kryo.KryoException
import com.esotericsoftware.kryo.io.ByteBufferInput
import io.nekohasekai.sagernet.fmt.KryoConverters
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import org.junit.Assert.*
import org.junit.Test

class ProxySnapshotTest {
    private val profile = ProxyEntity(id = 3, groupId = 2, userOrder = 1).putBean(SOCKSBean().apply {
        name = "Local"
        serverAddress = "127.0.0.1"
        serverPort = 1080
        initializeDefaultValues()
    })
    private val raw = KryoConverters.serialize(profile)

    private fun restore(bytes: ByteArray) = ProxyEntity().apply {
        ByteBufferInput(bytes).use {
            readSnapshot(it)
            assertEquals(bytes.size, it.position())
        }
    }

    // Keep the outer length and the dirty flag valid while corrupting only the nested bean.
    private fun resizeBean(delta: Int): ByteArray {
        val size = KryoConverters.serialize(profile.requireBean()).size
        val offset = raw.lastIndex - size - 1
        check(size in 2..126 && raw[offset].toInt() == size)
        return raw.copyOf(raw.size + delta).apply {
            this[offset] = (size + delta).toByte()
            this[lastIndex] = raw.last()
        }
    }

    @Test fun originalFormatRoundTrips() {
        assertArrayEquals(raw, KryoConverters.serialize(restore(raw)))
    }

    @Test fun truncatedBeanStopsRestore() {
        assertThrows(KryoException::class.java) { restore(resizeBean(-1)) }
    }

    @Test fun extraBytesInsideBeanStopRestore() {
        assertThrows(IllegalArgumentException::class.java) { restore(resizeBean(1)) }
    }
}
