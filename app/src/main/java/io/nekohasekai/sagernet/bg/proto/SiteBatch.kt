package io.nekohasekai.sagernet.bg.proto

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** The service applies the native deadline across both GETs. Also bound the
 * number of blocking Binder calls across cancelled and newly started batches. */
internal object SiteBatch {
    const val MAX_PARALLEL = 4
    const val TIMEOUT_MS = 3000
    const val ABORTED = -3
    const val FAILED = -1
    const val TIMED_OUT = -2
    private val io = Dispatchers.IO.limitedParallelism(MAX_PARALLEL)

    suspend fun run(
        count: Int,
        concurrent: Int,
        probe: (Int) -> Int,
        publish: (Int, Int) -> Unit
    ) = run(count, Semaphore(concurrent.coerceIn(1, MAX_PARALLEL)), probe, publish)

    suspend fun ordered(count: Int, permits: Semaphore, probe: (Int) -> Int): List<Int> {
        val values = IntArray(count) { FAILED }
        run(count, permits, probe) { index, result -> values[index] = result }
        return values.toList()
    }

    // Go errors may include the URL. Never store or display them as test results.
    fun measure(request: () -> Int): Int {
        val start = System.nanoTime()
        return try {
            request().takeIf { it >= 0 } ?: FAILED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.message.orEmpty().substringAfterLast("\": ")
            if (TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) >= TIMEOUT_MS ||
                reason.contains("deadline exceeded", true) || reason.contains("timeout", true)
            ) TIMED_OUT else FAILED
        }
    }

    private suspend fun run(
        count: Int,
        permits: Semaphore,
        probe: (Int) -> Int,
        publish: (Int, Int) -> Unit
    ) = coroutineScope {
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
