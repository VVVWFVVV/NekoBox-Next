package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.bg.proto.SiteBatch

/** 仅比较调用方选定的同一来源数据。未知、过期或未经验证的项由调用方传 null。 */
internal class SiteRanking(
    siteIndices: List<Int>,
    private val mode: Mode = Mode.COMPLETE_FIRST,
    private val minimumMeasured: Int = 1,
    private val preferredSite: Int? = null
) {
    enum class Mode { COMPLETE_FIRST, FIXED_TOTAL, MEASURED_RATIO, SINGLE_SITE }

    private val sites = siteIndices.toList()

    init {
        require(sites.isNotEmpty() && sites.all { it in 0 until TestSites.MAX_SITES })
        require(sites.distinct().size == sites.size)
        require(minimumMeasured in 1..sites.size)
        require(preferredSite == null || preferredSite in sites)
        require(mode != Mode.SINGLE_SITE || sites.size == 1)
    }

    /** 每个节点只计算一次。待补测只表示排名数据不足，不能据此推断节点失效。 */
    data class Score(
        val profileId: Long,
        val originalOrder: Long,
        val total: Int,
        val measured: Int,
        val reachable: Int,
        val medianMs: Double?,
        val preferredMs: Int?,
        val pending: Boolean
    )

    fun score(profileId: Long, originalOrder: Long, delays: List<Int?>): Score {
        val successes = ArrayList<Int>(sites.size)
        var measured = 0
        for (site in sites) {
            val ms = delays.getOrNull(site) ?: continue
            when {
                ms >= 0 -> successes.add(ms)
                ms != SiteBatch.TIMED_OUT && ms != SiteBatch.FAILED -> continue
            }
            measured++
        }
        successes.sort()
        val middle = successes.size / 2
        val median = when {
            successes.isEmpty() -> null
            successes.size % 2 == 1 -> successes[middle].toDouble()
            else -> (successes[middle - 1].toLong() + successes[middle]) / 2.0
        }
        val pending = when (mode) {
            Mode.COMPLETE_FIRST -> measured < sites.size
            Mode.MEASURED_RATIO -> measured < minimumMeasured
            Mode.FIXED_TOTAL, Mode.SINGLE_SITE -> measured == 0
        }
        val preferred = preferredSite?.let { delays.getOrNull(it) }?.takeIf { it >= 0 }
        return Score(profileId, originalOrder, sites.size, measured, successes.size, median, preferred, pending)
    }

    private fun denominator(score: Score) =
        if (mode == Mode.MEASURED_RATIO) score.measured else score.total

    /** 仅用于同一套设置生成的分数。用交叉乘积比较比例，避免先取整造成误排。 */
    val comparator = Comparator<Score> { a, b ->
        if (a.pending != b.pending) return@Comparator a.pending.compareTo(b.pending)
        if (a.pending) {
            val coverage = b.measured.compareTo(a.measured)
            if (coverage != 0) return@Comparator coverage
        } else {
            val ratio = (b.reachable * denominator(a)).compareTo(a.reachable * denominator(b))
            if (ratio != 0) return@Comparator ratio
            // 以是否可达单独判断，不能把 0 ms 当作未测。
            if (a.preferredMs != b.preferredMs) {
                if (a.preferredMs == null) return@Comparator 1
                if (b.preferredMs == null) return@Comparator -1
                return@Comparator a.preferredMs.compareTo(b.preferredMs)
            }
            val delay = compareValues(a.medianMs, b.medianMs)
            if (delay != 0) return@Comparator delay
        }
        val order = a.originalOrder.compareTo(b.originalOrder)
        if (order != 0) order else a.profileId.compareTo(b.profileId)
    }
}
