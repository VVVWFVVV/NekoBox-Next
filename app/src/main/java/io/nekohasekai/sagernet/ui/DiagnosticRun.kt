package io.nekohasekai.sagernet.ui

import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.ISagerNetService
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.database.*
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal fun underlying():Network? {
        val n=SagerNet.underlyingNetwork ?: return null
        val caps=SagerNet.connectivity.getNetworkCapabilities(n) ?: return null
        return n.takeIf { caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
    }

internal data class DiagnosticReport(
    val lines: List<String>, val notes: String, val running: Boolean = true,
    val remaining: Set<Pair<String,Check>> = emptySet()
)

/** 只持有这次手动开始的任务。旋转重订阅进度，离开页面清空。 */
internal class DiagnosticRun:ViewModel() {
    val report=MutableLiveData<DiagnosticReport?>()
    private var job:Job?=null
    fun stop() { job?.cancel() }
    fun clear() { stop();report.value=null }

    fun start(run:DiagnosticExecution,jobs:List<DiagnosticTask>,notes:String) {
        if (DataStore.runningTest || jobs.isEmpty() || job?.isCompleted==false) return
        val prefixes=jobs.map { "${it.label} · ${it.check.label} · " }
        report.value=DiagnosticReport(prefixes.map { it+"未执行" },notes)
        fun publish(i:Int,result:String) {
            val state=report.value ?: return
            report.value=state.copy(lines=state.lines.toMutableList().apply { this[i]=prefixes[i]+result })
        }
        var completed = 0
        DataStore.runningTest=true
        job=viewModelScope.launch {
            try {
                jobs.forEachIndexed { i,item ->
                    ensureActive()
                    withContext(Dispatchers.IO) { run.invalidReason() }?.let { publish(i,"未执行 · $it"); return@launch }
                    publish(i,"检测中")
                    val answer=try {
                        run.execute(item)
                    } catch (e:CancellationException) {
                        publish(i,"已中断");throw e
                    } catch (_:SocketTimeoutException) { "超时" }
                    catch (_:java.io.InterruptedIOException) { "超时" }
                    catch (_:Exception) { "请求或接口异常 · 未改用其他路径" }
                    ensureActive()
                    withContext(Dispatchers.IO) { run.invalidReason() }?.let { publish(i,"已中断 · $it"); return@launch }
                    if (answer.startsWith("未执行")) { publish(i,answer); return@launch }
                    publish(i,answer)
                    completed++
                }
            } finally {
                DataStore.runningTest=false
                val pending = jobs.drop(completed)
                val reason = when {
                    pending.isEmpty() -> ""
                    !isActive -> "已手动停止 · "
                    else -> "已中断 · "
                }
                report.value=report.value?.copy(running=false,
                    notes = "${reason}完成 $completed/${jobs.size} 项 · 未完成 ${pending.size} 项\n$notes",
                    remaining = pending.map { it.key to it.check }.toSet())
            }
        }
    }
}

internal class DiagnosticExecution(
    private val sites:List<TestSite>, private val profile:Long, private val network:String,
    private val stamp:String, private val service:ISagerNetService?, private val direct:Network?,
    private val port:Int, trace:Boolean, private val chosen:Set<Check>, private val version: String?
) {
    private var remaining=if(trace) 2 else 0

    fun invalidReason(): String? = when {
        networkStamp()!=network || (Check.DIRECT in chosen && underlying()!=direct) -> "网络已变化或断开"
        DataStore.selectedProxy!=profile -> "当前节点已变化"
        sites!=DataStore.testSites() -> "网站已变化"
        stamp.isEmpty() && (DataStore.serviceState.connected || chosen.any { it!=Check.DIRECT }) -> "连接已变化"
        stamp.isNotEmpty() && runCatching { service?.diagnosticSession(profile) }.getOrNull()!=stamp ->
            "服务已停止或连接已变化"
        chosen.any { it==Check.A || it==Check.AAAA } && !DataStore.enableClashAPI -> "本机接口已关闭"
        chosen.any { it!=Check.DIRECT } && (version == null || version != SiteStore.routeVersion(profile)) ->
            "节点或代理链已变化"
        else -> null
    }

    suspend fun execute(item:DiagnosticTask):String {
        if (item.check!=Check.DEFAULT) return request(item.check,sites[item.index],port,direct)
        val binder=service ?: return "未执行 · 服务不可用"
        val ms=withContext(Dispatchers.IO) { binder.testSite(item.index,profile,item.key) }
        return when(ms) {
            SiteBatch.ABORTED -> "未执行 · 服务变化"
            SiteBatch.FAILED -> "访问失败"
            SiteBatch.TIMED_OUT -> "超时"
            else -> "收到响应 · $ms ms"
        }
    }

    private suspend fun request(check:Check,site:TestSite,port:Int,direct:Network?):String {
        val client=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(3,TimeUnit.SECONDS).retryOnConnectionFailure(false)
            .proxy(Proxy.NO_PROXY).cookieJar(CookieJar.NO_COOKIES)
        val dns=check==Check.A || check==Check.AAAA
        val url=when {
            dns -> "http://127.0.0.1:9090/dns/query".toHttpUrl().newBuilder()
                .addQueryParameter("name",site.host).addQueryParameter("type",check.name).build()
            check==Check.RULE -> {
                require(port in 1..65535)
                client.proxy(Proxy(Proxy.Type.HTTP,InetSocketAddress("127.0.0.1",port)))
                site.url.toHttpUrl()
            }
            else -> {
                require(check==Check.DIRECT && direct!=null && underlying()==direct)
                client.socketFactory(direct.socketFactory).dns(object:Dns {
                    override fun lookup(hostname:String) = direct.getAllByName(hostname).toList()
                })
                site.url.toHttpUrl()
            }
        }
        val socket=java.util.concurrent.atomic.AtomicReference<java.net.Socket?>()
        val trace=check==Check.RULE && remaining>0
        if(trace) client.eventListener(object:EventListener() {
            override fun connectionAcquired(call:Call,connection:Connection) {
                socket.set(connection.socket())
            }
        })
        val call=client.build().newCall(Request.Builder().url(url).header("Connection","close").build())
        return coroutineScope {
            var route:String?=null
            val observe=if(!trace) null else launch {
                repeat(2) {
                    delay(if(it==0) 60 else 160)
                    val live=socket.get() ?: return@repeat
                    if(remaining==0 || live.isClosed || !live.inetAddress.isLoopbackAddress ||
                        live.port!=port || withContext(Dispatchers.IO) { invalidReason()!=null || !DataStore.enableClashAPI }) return@launch
                    remaining--
                    val result=try {
                        snapshot(live.localPort,url)
                    } catch(e:CancellationException) { throw e }
                    catch(_:Exception) { null }
                    if (result!=null && live===socket.get() && !live.isClosed && withContext(Dispatchers.IO) { invalidReason()==null }) {
                        route=result
                        return@launch
                    }
                }
            }
            val status=try { response(call,dns,check) } finally { observe?.cancel() }
            when(check) {
                Check.RULE -> status+" · "+(route ?: "路径未验证")
                Check.DIRECT -> "$status · 直连对照"
                else -> status
            }
        }
    }

    private suspend fun snapshot(localPort:Int,url:HttpUrl):String? {
        val client=OkHttpClient.Builder().proxy(Proxy.NO_PROXY).cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .callTimeout(450,TimeUnit.MILLISECONDS).build()
        val call=client.newCall(Request.Builder().url("http://127.0.0.1:9090/connections").build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object:Callback {
                override fun onFailure(call:Call,e:java.io.IOException) { continuation.resume(null) }
                override fun onResponse(call:Call,response:Response) {
                    val route=runCatching {
                        response.use {
                            if(!it.isSuccessful) null else DiagnosticPlan.route(it.peekBody(262144).string(),localPort,url.host,url.port)
                        }
                    }.getOrNull()
                    continuation.resume(route)
                }
            })
        }
    }

    private suspend fun response(call:Call,dns:Boolean,check:Check):String {
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object:Callback {
                override fun onFailure(call:Call,e:java.io.IOException) { continuation.resumeWith(Result.failure(e)) }
                override fun onResponse(call:Call,response:Response) {
                    continuation.resumeWith(runCatching {
                        response.use {
                            if(dns) {
                                if(!it.isSuccessful) "接口异常 · HTTP ${it.code}"
                                else DiagnosticPlan.dns(it.peekBody(65536).string(),check)
                            } else DiagnosticPlan.http(it.code)
                        }
                    })
                }
            })
        }
    }
}
