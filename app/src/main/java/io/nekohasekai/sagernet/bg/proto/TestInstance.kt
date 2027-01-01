package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.bg.GuardedProcessPool
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.fmt.buildConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import libcore.Libcore
import moe.matsuri.nb4a.net.LocalResolverImpl
import java.io.IOException

/** All probes for a node share its box. The caller joins them before close. */
internal class TestInstance(profile: ProxyEntity) : BoxInstance(profile) {
    @Volatile private var pluginFailure: IOException? = null

    suspend fun startTest() {
        processes = GuardedProcessPool { pluginFailure = it }
        init()
        currentCoroutineContext().ensureActive()
        launch()
        if (processes.processCount > 0) delay(500)
        pluginFailure?.let { throw it }
    }

    fun checkPlugin() { pluginFailure?.let { throw it } }

    fun probe(url: String): Int {
        pluginFailure?.let { throw it }
        return SiteBatch.measure { Libcore.urlTest(box, url, SiteBatch.TIMEOUT_MS) }
    }

    override fun buildConfig() {
        config = buildConfig(profile, true)
    }

    override suspend fun loadConfig() {
        box = Libcore.newSingBoxInstance(config.config, LocalResolverImpl)
    }
}
