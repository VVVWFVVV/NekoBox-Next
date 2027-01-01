package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.bg.proto.SiteBatch
import okio.ByteString.Companion.encodeUtf8

internal fun String.siteDigest() = encodeUtf8().sha256().hex()
internal val TestSite.identity get() = url.siteDigest()
internal enum class SiteSource(val label: String) { GROUP("分组 URL Test"), PANEL("连接面板") }
internal enum class SiteState(val label: String) {
    OK("可达"), TIMEOUT("超时"), FAILED("其他失败"), MISSING("未测"),
    EXPIRED("过期"), LEGACY("旧记录"), CHANGED("配置变化"), NETWORK("网络不同或未知")
}

internal data class Measurement(
    val ms: Int, val time: Long, val version: String, val network: String,
    val batch: String, val full: Boolean
) {
    init {
        require(ms >= SiteBatch.TIMED_OUT && time > 0)
        require(listOf(version, network, batch).all { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } })
    }
}

internal data class SitePolicy(val ttlMs: Long = 0, val currentNetwork: Boolean = false)
internal data class Reading(val state: SiteState, val sample: Measurement? = null, val legacy: Int? = null) {
    val delay get() = when (state) {
        SiteState.OK, SiteState.TIMEOUT, SiteState.FAILED -> sample?.ms
        else -> null
    }
    fun matches(states: Set<SiteState>, over: Int?): Boolean =
        (states.isEmpty() && over == null) || state in states ||
            (over != null && delay?.let { it > over } == true)
}

/** 每行按来源隔离。仅持久化摘要、时间和数值。批次范围与跨时间汇总独立。 */
internal data class SiteHistory(
    val id: Long, val source: SiteSource, val cells: Map<String, Measurement> = emptyMap()
) {
    fun read(target: String, version: String?, network: String?, now: Long, policy: SitePolicy,
             legacy: Int? = null): Reading {
        val m = cells[target] ?: return if (legacy != null) Reading(SiteState.LEGACY, legacy = legacy)
            else Reading(SiteState.MISSING)
        val state = when {
            version != m.version -> SiteState.CHANGED
            now < m.time || (policy.ttlMs > 0 && now - m.time > policy.ttlMs) -> SiteState.EXPIRED
            policy.currentNetwork && network != m.network -> SiteState.NETWORK
            m.ms == SiteBatch.TIMED_OUT -> SiteState.TIMEOUT
            m.ms == SiteBatch.FAILED -> SiteState.FAILED
            else -> SiteState.OK
        }
        return Reading(state, m)
    }

    fun merge(plan: NodePlan, current: NodePlan?, answers: Map<String, Pair<Int, Long>>,
              batch: String, active: Boolean): SiteHistory? {
        if (!active || plan != current || plan.before != this || plan.selected.isEmpty() ||
            plan.selected != answers.keys || !plan.targets.containsAll(plan.selected) ||
            answers.values.any { it.first < SiteBatch.TIMED_OUT || it.second <= 0 }) return null
        val next = cells.toMutableMap()
        answers.forEach { (key, answer) ->
            next[key] = Measurement(answer.first, answer.second, plan.version, plan.network,
                batch, answers.size == plan.targets.size)
        }
        return copy(cells = next)
    }

    fun encode() = buildString {
        append("2|$id|$source")
        cells.forEach { (key, m) ->
            append("|$key,${m.ms},${m.time},${m.version},${m.network},${m.batch},${if (m.full) 1 else 0}")
        }
    }

    companion object {
        fun decode(id: Long, source: SiteSource, raw: String?): SiteHistory {
            val empty = SiteHistory(id, source)
            if (raw == null) return empty
            return try {
                val parts = raw.split('|')
                if (parts.take(3) != listOf("2", id.toString(), source.name)) return empty
                val cells = mutableMapOf<String, Measurement>()
                for (cell in parts.drop(3)) {
                    val p = cell.split(',')
                    if (p.size != 7 || p[0].length != 64 || p[0].any { it !in "0123456789abcdef" } ||
                        p[0] in cells || p[6] !in listOf("0","1")) return empty
                    cells[p[0]] = Measurement(p[1].toInt(), p[2].toLong(), p[3], p[4], p[5], p[6] == "1")
                }
                SiteHistory(id, source, cells)
            } catch (_: IllegalArgumentException) { empty }
        }
    }
}

internal data class NodePlan(
    val before: SiteHistory, val version: String, val network: String,
    val targets: List<String>, val selected: Set<String>
) {
    val id get() = before.id
    init {
        require(targets.size in 1..TestSites.MAX_SITES && targets.toSet().size == targets.size)
        require(selected.isNotEmpty() && targets.containsAll(selected))
    }
}

internal data class TestPair(val id: Long, val target: String)
internal data class TestScope(
    val ids: Set<Long>, val targets: Set<String>, val states: Set<SiteState> = emptySet(),
    val over: Int? = null, val excluded: Set<TestPair> = emptySet()
) {
    fun select(id: Long, readings: Map<String, Reading>): Set<String> {
        if (id !in ids) return emptySet()
        return readings.filter { (key, value) ->
            key in targets && TestPair(id, key) !in excluded && value.matches(states, over)
        }.keys.toSet()
    }
}

/** 链的成员顺序、前置和落地分别参与版本。缺失、循环和异常深度一律不测。 */
internal class SiteVersions(
    private val lookup: (Long) -> ProxyEntity?, private val environment: String
) {
    private data class Member(val digest: String, val depth: Int)
    private val memo = mutableMapOf<Long, Member>()
    private fun member(id: Long, path: Set<Long>): Member? {
        if (id in path || path.size >= 64) return null
        // 先计算过子链也不能绕过深度限制，结果与分组中的遍历顺序无关。
        memo[id]?.let { return it.takeIf { cached -> cached.depth + path.size <= 64 } }
        val node = lookup(id) ?: return null
        val children = node.chainBean?.proxies.orEmpty()
        if (node.type == ProxyEntity.TYPE_CHAIN && children.isEmpty()) return null
        val nested = children.map { member(it, path + id) ?: return null }
        val keys = nested.map { it.digest }
        val key = "$id:${node.type}:${node.beanDigest()}:$keys".siteDigest()
        return Member(key, 1 + (nested.maxOfOrNull { it.depth } ?: 0)).also { memo[id] = it }
    }

    fun version(group: ProxyGroup, id: Long): String? {
        val route = listOf(group.frontProxy, id, group.landingProxy).map {
            if (it <= 0) "-" else member(it, emptySet())?.digest ?: return null
        }
        return "$environment:${group.id}:${group.isSelector}:$route".siteDigest()
    }
}
