package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.database.SiteRanking.Mode
import org.junit.Assert.*
import org.junit.Test

class SiteRankingTest {
    private val sites = listOf(0, 1, 2)
    private val timeout = SiteBatch.TIMED_OUT
    private val failed = SiteBatch.FAILED
    private val before = listOf(
        listOf(120, 100, 110), listOf(50, 65, timeout), listOf(40, null, null)
    )

    private fun order(ranking: SiteRanking, rows: List<List<Int?>> = before) =
        rows.mapIndexed { i, row -> ranking.score(i.toLong(), i.toLong(), row) }
            .sortedWith(ranking.comparator).map { it.profileId.toInt() }

    @Test fun designExampleBeforeAndAfterSelectiveRetest() {
        val ranking = SiteRanking(sites)
        assertEquals(listOf(0, 1, 2), order(ranking))
        assertEquals(57.5, ranking.score(1, 1, before[1]).medianMs!!, 0.0)
        assertTrue(ranking.score(2, 2, before[2]).pending)
        val after = listOf(before[0], listOf(50, 65, 75), listOf(40, 80, timeout))
        assertEquals(listOf(1, 0, 2), order(ranking, after))
        assertEquals(listOf(0, 1, 2), order(ranking))
    }

    @Test fun completeFailuresRemainDistinctFromMissingData() {
        val ranking = SiteRanking(sites)
        val rows = listOf(listOf(null, null, null), listOf(0, null, null),
            listOf(failed, timeout, failed), listOf(timeout, 85, 90))
        assertEquals(listOf(3, 2, 1, 0), order(ranking, rows))
        val result = ranking.score(1, 1, rows[2])
        assertFalse(result.pending)
        assertEquals(3, result.measured)
        assertNull(result.medianMs)
    }

    @Test fun singleSiteIgnoresEveryOtherColumn() {
        val ranking = SiteRanking(listOf(0), Mode.SINGLE_SITE)
        assertEquals(listOf(2, 1, 0), order(ranking))
        val rows = listOf(listOf(null, 0), listOf(timeout, 0), listOf(0, failed),
            listOf(12, null), listOf(failed, 0))
        assertEquals(listOf(2, 3, 1, 4, 0), order(ranking, rows))
    }

    @Test fun fixedAndMeasuredRatiosHandleIncompleteRowsAndThresholds() {
        val fixed = SiteRanking(sites, Mode.FIXED_TOTAL)
        assertEquals(listOf(0, 1, 2), order(fixed))
        assertFalse(fixed.score(1, 1, before[2]).pending)
        assertEquals(listOf(2, 0, 1), order(SiteRanking(sites, Mode.MEASURED_RATIO)))
        assertEquals(listOf(0, 1, 2), order(SiteRanking(sites, Mode.MEASURED_RATIO, 2)))
        assertEquals(listOf(1, 0), order(fixed, listOf(listOf(failed, failed, failed), before[2])))
    }

    @Test fun prioritySiteBreaksOnlyRatioTiesAndOriginalOrderIsStable() {
        val ranking = SiteRanking(sites, preferredSite = 0)
        val rows = listOf(listOf(timeout, 1, 2), listOf(50, failed, 100), listOf(70, 80, 90))
        assertEquals(listOf(2, 1, 0), order(ranking, rows))
        val tied = listOf(ranking.score(3, 2, rows[1]), ranking.score(4, 1, rows[1]),
            ranking.score(2, 2, rows[1]))
        assertEquals(listOf(4L, 2L, 3L), tied.sortedWith(ranking.comparator).map { it.profileId })
    }

    @Test fun selectedSitesUseOriginalIndicesAndMissingValuesDoNotBecomeFailures() {
        val indices = mutableListOf(2, 0)
        val ranking = SiteRanking(indices)
        indices.clear()
        val result = ranking.score(7, 1, listOf(0, 99, 1))
        assertEquals(2, result.reachable)
        assertEquals(0.5, result.medianMs!!, 0.0)
        assertTrue(ranking.score(7, 1, listOf(0)).pending)
        assertEquals(0, ranking.score(7, 1, listOf(-3, 0, null)).measured)
    }

    @Test fun allStatesAndThirtyTwoSitesKeepZeroAndLargeLatencies() {
        val values = listOf(null, timeout, failed, 0, 70, -3, -4)
        val ranking = SiteRanking(sites)
        for (x in values) for (y in values) for (z in values) {
            val row = listOf(x, y, z)
            val score = ranking.score(1, 1, row)
            assertEquals(row.count { it != null && it >= 0 }, score.reachable)
            assertEquals(row.count { it in listOf(timeout, failed, 0, 70) }, score.measured)
            assertEquals(score.measured < 3, score.pending)
            assertEquals(score, ranking.score(1, 1, row.reversed()))
        }
        val full = SiteRanking((0 until 32).toList())
        assertEquals(Int.MAX_VALUE.toDouble(), full.score(1, 1, List(32) { Int.MAX_VALUE }).medianMs!!, 0.0)
    }

    @Test fun invalidSelectionNeverFallsBackToAllOrFirstSite() {
        for (bad in listOf(emptyList(), listOf(1, 1), listOf(32), listOf(-1))) {
            assertThrows(IllegalArgumentException::class.java) { SiteRanking(bad) }
        }
        assertThrows(IllegalArgumentException::class.java) { SiteRanking(sites, Mode.SINGLE_SITE) }
        assertThrows(IllegalArgumentException::class.java) { SiteRanking(sites, minimumMeasured = 4) }
        assertThrows(IllegalArgumentException::class.java) { SiteRanking(sites, preferredSite = 3) }
    }
}
