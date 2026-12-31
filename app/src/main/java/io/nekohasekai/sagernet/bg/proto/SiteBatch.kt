package io.nekohasekai.sagernet.bg.proto

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** The service applies the native deadline across both GETs. Also bound the
 * number of blocking Binder calls across cancelled and newly started batches. */
internal object SiteBatch {
    const val MAX_PARALLEL = 4
    const val TIMEOUT_MS = 3000
    const val FAILED = -1
    const val TIMED_OUT = -2
    private val io = Dispatchers.IO.limitedParallelism(MAX_PARALLEL)

    suspend fun run(
        count: Int,
        concurrent: Int,
        probe: (Int) -> Int,
        publish: (Int, Int) -> Unit
    ) = coroutineScope {
        val permits = Semaphore(concurrent.coerceIn(1, MAX_PARALLEL))
        repeat(count) { index ->
            launch {
                permits.withPermit {
                    val result = try {
                        withContext(io) {
                            ensureActive()
                            probe(index)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        FAILED
                    }
                    ensureActive()
                    publish(index, result)
                }
            }
        }
    }
}
