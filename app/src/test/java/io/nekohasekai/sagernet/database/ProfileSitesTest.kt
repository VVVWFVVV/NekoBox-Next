package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ProfileSitesTest {
    private val sites = listOf(TestSite("Z", "https://example.org/first?mode=test"),
        TestSite("A", "https://example.org/second"), TestSite("", "https://other.example.org"))
    private val columns = ProfileSites(sites)
    private val values = listOf(91, SiteBatch.TIMED_OUT, SiteBatch.FAILED)
    private fun profile(id: Long, port: Int = 1080) = ProxyEntity(id = id).putBean(SOCKSBean().apply {
        name = "Local"
        serverAddress = "127.0.0.1"
        serverPort = port
        initializeDefaultValues()
    })
    private val key = columns.key(profile(7))
    private val record = columns.encode(key, values)

    @Test fun labelsUseInsertionOrderAndDisambiguateSharedHosts() {
        assertEquals(listOf("Z", "A", "other.example.org"), columns.labels)
        assertEquals(listOf("1. example.org", "2. example.org", "other.example.org"),
            sites.map { it.copy(name = "") }.displayLabels())
        assertFalse(record.contains("example.org"))
        assertFalse(record.contains("127.0.0.1"))
        assertFalse(record.contains("mode"))
    }

    @Test fun switchingAndReusingRowsNeverCopiesAnotherNodesMeasurements() {
        assertEquals(values, columns.decode(key, record))
        assertNull(columns.decode(columns.key(profile(8)), record))
        assertNull(columns.decode(columns.key(profile(7, 1081)), record))
        assertNull(columns.decode(key, null))
        assertEquals(values, columns.decode(columns.key(profile(7).copy(tx = 10, ping = 88, userOrder = 9)), record))
    }

    @Test fun renameKeepsValuesButReorderEditOrRemovalInvalidatesThem() {
        assertEquals(values, columns.decode(ProfileSites(sites.map { it.copy(name = "New") }).key(profile(7)), record))
        for (change in listOf(sites.reversed(), sites.dropLast(1), sites.map { it.copy(url = it.url + "b") })) {
            val edited = ProfileSites(change)
            assertNull(edited.decode(edited.key(profile(7)), record))
        }
    }

    @Test fun incompleteAndCorruptRowsAreRejected() {
        for (row in listOf("", "$key|90,10", "$key|5,4,1,2", "$key|bad,4,3", "$key|1,-3,2")) {
            assertNull(columns.decode(key, row))
        }
        assertThrows(IllegalArgumentException::class.java) { columns.encode(key, listOf(23)) }
    }

    @Test fun largestListAndZeroLatencyArePreserved() {
        val full = ProfileSites(List(TestSites.MAX_SITES) { TestSite("S$it", "https://example.org/$it") })
        val all = full.sites.indices.toList()
        val id = full.key(profile(12))
        assertEquals(all, full.decode(id, full.encode(id, all)))
    }

    @Test fun slowFirstFailureAndTimeoutStayInTheirSlots() = runBlocking {
        val release = CountDownLatch(1)
        val result = SiteBatch.ordered(4, Semaphore(2)) {
            when (it) {
                0 -> { check(release.await(5, TimeUnit.SECONDS)); 180 }
                1 -> error("offline")
                2 -> SiteBatch.TIMED_OUT
                else -> { release.countDown(); 0 }
            }
        }
        assertEquals(listOf(180, SiteBatch.FAILED, SiteBatch.TIMED_OUT, 0), result)
    }

    @Test fun simultaneousProfilesShareLimitAndDoNotMix() = runBlocking {
        val permits = Semaphore(2)
        val active = AtomicInteger()
        val peak = AtomicInteger()
        val both = CountDownLatch(2)
        val results = (1..3).map { node ->
            async {
                SiteBatch.ordered(7, permits) {
                    val n = active.incrementAndGet()
                    peak.updateAndGet { old -> maxOf(old, n) }
                    both.countDown()
                    check(both.await(5, TimeUnit.SECONDS))
                    active.decrementAndGet()
                    node * 100 + it
                }
            }
        }.awaitAll()
        assertEquals(2, peak.get())
        assertEquals((1..3).map { node -> List(7) { node * 100 + it } }, results)
    }

    @Test fun classifyNativeErrorsWithoutUsingTheAddressAsReason() {
        assertEquals(SiteBatch.FAILED, SiteBatch.measure { error("Get \"http://example.org/timeout\": refused") })
        assertEquals(SiteBatch.TIMED_OUT, SiteBatch.measure { error("context deadline exceeded") })
        assertEquals(SiteBatch.TIMED_OUT, SiteBatch.measure { error("i/o timeout") })
        assertEquals(0, SiteBatch.measure { 0 })
        assertEquals(SiteBatch.FAILED, SiteBatch.measure { -1 })
        assertThrows(CancellationException::class.java) { SiteBatch.measure { throw CancellationException() } }
    }
}
