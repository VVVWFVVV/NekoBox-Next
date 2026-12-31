package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.ProfileSites
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.plugin.PluginManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore

/** Share one limit across the entire group, not one limit per node. */
internal class UrlTest(val columns: ProfileSites, concurrent: Int) {
    val parallelism = concurrent.coerceIn(1, SiteBatch.MAX_PARALLEL)
    private val permits = Semaphore(parallelism)

    suspend fun doTest(profile: ProxyEntity): String {
        val key = columns.key(profile)
        var pluginError: String? = null
        val results = try {
            TestInstance(profile).use { instance ->
                instance.startTest()
                SiteBatch.ordered(columns.sites.size, permits) { index ->
                    instance.probe(columns.sites[index].url)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is PluginManager.PluginNotFoundException) pluginError = e.readableMessage
            List(columns.sites.size) { SiteBatch.FAILED }
        }

        // The original single status drives sorting and "delete unavailable".
        val first = results.first()
        profile.ping = first.coerceAtLeast(0)
        profile.status = if (first >= 0) 1 else 2
        profile.error = when (first) {
            SiteBatch.TIMED_OUT -> app.getString(R.string.connection_test_timeout)
            SiteBatch.FAILED -> pluginError ?: app.getString(R.string.site_unavailable)
            else -> null
        }
        return columns.encode(key, results)
    }
}
