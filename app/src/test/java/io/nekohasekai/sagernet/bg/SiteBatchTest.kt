package io.nekohasekai.sagernet.bg

import io.nekohasekai.sagernet.bg.proto.SiteBatch
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SiteBatchTest {
    @Test fun capAndSavedConcurrencyBothApply() = runBlocking {
        for (limit in listOf(1, 2, 100)) {
            val active = AtomicInteger()
            val peak = AtomicInteger()
            val expected = minOf(limit, SiteBatch.MAX_PARALLEL)
            val ready = CountDownLatch(expected)
            val published = mutableSetOf<Int>()
            SiteBatch.run(12, limit, {
                val now = active.incrementAndGet()
                peak.updateAndGet { maxOf(it, now) }
                ready.countDown()
                check(ready.await(5, TimeUnit.SECONDS))
                active.decrementAndGet()
                it
            }) { index, result ->
                assertEquals(index, result)
                assertTrue(published.add(index))
            }
            assertEquals(expected, peak.get())
            assertEquals(12, published.size)
        }
    }

    @Test fun publishAsReadyAndKeepFailureLocal() = runBlocking {
        val release = CountDownLatch(1)
        val published = linkedMapOf<Int, Int>()
        SiteBatch.run(4, 2, {
            when (it) {
                0 -> { check(release.await(5, TimeUnit.SECONDS)); SiteBatch.TIMED_OUT }
                1 -> error("unavailable")
                2 -> 0
                else -> 73
            }
        }) { index, result ->
            published[index] = result
            if (index == 3) release.countDown()
        }
        assertEquals(listOf(1, 2, 3, 0), published.keys.toList())
        assertEquals(listOf(SiteBatch.TIMED_OUT, SiteBatch.FAILED, 0, 73), published.toSortedMap().values.toList())
    }

    @Test fun cancellationRejectsLateBinderReplyAndQueuedWork() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val posted = mutableListOf<Int>()
        val batch = launch {
            SiteBatch.run(8, 1, {
                calls.incrementAndGet()
                started.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
                44
            }) { _, result -> posted.add(result) }
        }
        withTimeout(5000) { started.await() }
        batch.cancel()
        release.countDown()
        batch.join()
        assertEquals(1, calls.get())
        assertTrue(posted.isEmpty())
    }
}
