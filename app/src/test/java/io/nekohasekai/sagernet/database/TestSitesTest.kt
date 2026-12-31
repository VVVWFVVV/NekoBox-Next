package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.ui.SiteReport
import org.junit.Assert.*
import org.junit.Test

class TestSitesTest {
    private val first = TestSite("", "https://Example.org:443/check?a=%2F&mode=test")
    private val second = TestSite("站点 🌏", "http://[::1]:8080/ping")

    @Test fun legacyKeepsOriginalUrlWithoutShowingQuery() {
        val single = TestSites.read(first.url, null).single()
        assertEquals(first, single)
        assertEquals("example.org", single.label)
        assertFalse(single.toString().contains("mode"))
    }

    @Test fun orderedRoundTripWithUnicodeEscapesAndIpv6() {
        val sites = listOf(first, second, TestSite("A \"B\"", "https://例子.测试/检查"))
        assertEquals(sites, TestSites.read(first.url, TestSites.encode(sites)))
        assertEquals(second.name, second.label)
    }

    @Test fun malformedOrUnrelatedListFallsBackToScalarOnly() {
        val wrong = TestSites.encode(listOf(second))
        for (encoded in listOf("", "{}", "[]", "[null]", "[{\"name\":1}]", "[{", wrong)) {
            assertEquals(listOf(first), TestSites.read(first.url, encoded))
        }
    }

    @Test fun rejectMalformedOrUnsafeAddresses() {
        for (url in listOf("", "example.org", "https:example.org", "http:///x", "file:///a",
            "ftp://example.org", "http://u@example.org/", "http://example.org:70000", "http:///",
            "https://x..org", "https://x:0", "https://host/a b", "http://x/%xx",
            "http://x\nhttp://y", "https://x/" + "q".repeat(TestSites.MAX_URL))) {
            assertEquals(TestSites.Error.ADDRESS, TestSites.error(TestSite("", url), emptyList()))
        }
    }

    @Test fun sameTargetDifferentSpellingDetectedButDifferentPathAllowed() {
        val saved = listOf(TestSite("Home", "https://Example.org:443"))
        val variant = TestSite("Second", "https://example.org/#top")
        assertEquals(TestSites.Error.DUPLICATE, TestSites.error(variant, saved))
        assertNull(TestSites.error(variant, saved, 0))
        assertNull(TestSites.error(first, saved))
    }

    @Test fun rejectControlCharactersAndOverlongName() {
        for (name in listOf("a\nb", "\u202eok", "测".repeat(49))) {
            assertEquals(TestSites.Error.NAME, TestSites.error(first.copy(name = name), emptyList()))
        }
        assertNull(TestSites.error(first.copy(name = "🌏".repeat(48)), emptyList()))
    }

    @Test fun enforceMinimumMaximumAndUniqueness() {
        val full = List(TestSites.MAX_SITES) { TestSite("", "https://example.org/" + it) }
        assertEquals(full, TestSites.read(full.first().url, TestSites.encode(full)))
        for (invalid in listOf(emptyList(), full + first, listOf(first, first))) {
            assertThrows(IllegalArgumentException::class.java) { TestSites.encode(invalid) }
        }
    }

    @Test fun collapsedAndExpandedKeepOrderAndPartialResults() {
        for (count in 1..8) {
            val report = SiteReport(List(count) { first }, List(count) { null })
            assertTrue(report.running)
            assertEquals(minOf(count, 3), report.visibleCount)
            val expanded = report.copy(expanded = true, results = List(count) { it })
            assertEquals(count, expanded.visibleCount)
            assertFalse(expanded.running)
            assertEquals(expanded.results, expanded.copy(expanded = false).results)
        }
    }
}
