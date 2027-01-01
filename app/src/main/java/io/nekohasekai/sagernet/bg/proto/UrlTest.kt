package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.database.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/** 同一次预览中的所有节点共用许可。实例或插件异常不产生站点结论。 */
internal class UrlTest(val columns: ProfileSites, concurrent: Int) {
    val parallelism = concurrent.coerceIn(1, SiteBatch.MAX_PARALLEL)
    private val permits = Semaphore(parallelism)
    private val batch = newBatch()

    suspend fun doTest(plan: NodePlan, scalar: Boolean, progress: () -> Unit): Boolean {
        val job = currentCoroutineContext().job
        val (node, live) = SiteStore.live(plan.id, SiteSource.GROUP, plan.selected) ?: return false
        if (live != plan || plan.targets != columns.targets) return false
        job.ensureActive()
        val results = ConcurrentHashMap<String, Pair<Int, Long>>()
        TestInstance(node).use { instance ->
            job.ensureActive()
            instance.startTest()
            coroutineScope {
                for (index in columns.targets.indices) {
                    val key = columns.targets[index]
                    if (key !in plan.selected) continue
                    launch(Dispatchers.IO) {
                        permits.withPermit {
                            ensureActive()
                            check(SiteStore.live(plan.id, SiteSource.GROUP, plan.selected)?.second == plan)
                            ensureActive()
                            val ms = instance.probe(columns.sites[index].url)
                            ensureActive()
                            check(SiteStore.live(plan.id, SiteSource.GROUP, plan.selected)?.second == plan)
                            results[key] = ms to System.currentTimeMillis()
                            progress()
                        }
                    }
                }
            }
            instance.checkPlugin()
        }
        job.ensureActive()
        return SiteStore.commit(plan, results, batch, scalar) { job.isActive }
    }
}
