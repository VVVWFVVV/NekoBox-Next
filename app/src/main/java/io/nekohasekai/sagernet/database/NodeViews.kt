package io.nekohasekai.sagernet.database

import androidx.annotation.Keep
import io.nekohasekai.sagernet.GroupOrder

internal val orderLabels = listOf("原始顺序","名称","原延时","完整结果优先","固定分母","按已测比例","指定站")
internal val partLabels = listOf("筛选","排序","复测范围")
internal val searchFields = listOf("名称", "协议", "地址")
internal val textModes = listOf("包含", "前缀", "精确")

private fun String.terms() = split(',', '，', '\n').map(String::trim).filter(String::isNotEmpty).distinct()

private fun String.matchesTerm(term: String, mode: Int, caseSensitive: Boolean) = when (mode) {
    1 -> startsWith(term, !caseSensitive)
    2 -> equals(term, !caseSensitive)
    else -> contains(term, !caseSensitive)
}

/** 仅用户明确加入筛选的搜索才进入视图。每条独立保留当时的字段和匹配方式。 */
@Keep
internal data class NodeSearch(
    val text: String = "", val fields: List<Int> = listOf(0, 1, 2),
    val mode: Int = 0, val caseSensitive: Boolean = false, val allWords: Boolean = false
) {
    fun valid() = fields.isNotEmpty() && fields.all { it in searchFields.indices } &&
        mode in textModes.indices && text.terms().isNotEmpty()

    fun matcher(): (List<String>) -> Boolean {
        val words = text.terms()
        return { values ->
            fun found(word: String) = fields.any { i ->
                i in values.indices && values[i].matchesTerm(word, mode, caseSensitive)
            }
            words.isNotEmpty() && if (allWords) words.all(::found) else words.any(::found)
        }
    }

    fun options() = fields.joinToString("、") { searchFields[it] } + " · " + textModes[mode] +
        (if (caseSensitive) " · 区分大小写" else "") + (if (allWords) " · 全部词" else " · 任一词")
}

@Keep
internal data class NodeFilter(
    val names: String = "", val protocols: String = "", val address: String = "",
    val exclude: String = "", val mode: Int = 0, val caseSensitive: Boolean = false,
    val any: Boolean = false, val status: List<String> = emptyList(),
    val target: String = "", val allSites: Boolean = false, val includeUnknown: Boolean = false,
    val count: Int? = null, val percent: Int? = null, val maxMs: Int? = null,
    val ageMinutes: Int? = null, val fields: List<Int> = listOf(0,1,2),
    // 根也是第一组。子组不再包含子组，搜索和排除始终在分组逻辑之外。
    val groups: List<NodeFilter> = emptyList(), val anyGroup: Boolean = false,
    val allWords: Boolean = false, val pinned: List<NodeSearch> = emptyList()
) {
    private fun matches(words: String, text: String) =
        words.isNotBlank() && words.terms().any { text.matchesTerm(it, mode, caseSensitive) }

    fun search(query: String) = NodeSearch(query.trim(), fields, mode, caseSensitive, allWords)

    fun withSearch(query: String): NodeFilter {
        val next = search(query)
        return if (!next.valid() || next in pinned) this else copy(pinned = pinned + next)
    }

    fun validTargets(keys: Collection<String>) = (listOf(this) + groups).all {
        it.target.isEmpty() || it.target in keys
    }

    fun validShape(): Boolean = fields.isNotEmpty() && fields.all { it in 0..2 } &&
        pinned.all { it.valid() } && groups.all { it.groups.isEmpty() && it.pinned.isEmpty() } &&
        (listOf(this) + groups).all { f ->
            f.mode in 0..2 && f.target.length <= 64 &&
                f.status.all { state -> SiteState.entries.any { it.name == state } } &&
                (f.count ?: 0) in 0..TestSites.MAX_SITES && (f.percent ?: 0) in 0..100 &&
                (f.maxMs ?: 0) >= 0 && (f.ageMinutes ?: 1) > 0
        }

    fun accepts(row: SiteRow, query: String, now: Long) = matcher(query, now)(row)

    /** 每次扫描只拆分一次搜索词。搜索与已保存的每条检索都在「任一组」之外取交集。 */
    fun matcher(query: String, now: Long): (SiteRow) -> Boolean {
        val clauses = listOf(this) + groups
        val searches = (pinned + listOfNotNull(query.takeIf { it.isNotBlank() }?.let(::search)))
            .distinct().map { it.matcher() }
        return accept@{ row ->
            val p = row.entity
            val text = listOf(p.displayName(), p.displayType(), p.displayAddress())
            if (searches.any { !it(text) }) return@accept false
            if (clauses.any { it.target.isNotEmpty() && it.target !in row.readings }) return@accept false
            if (clauses.any { it.matches(it.exclude, text[0]) }) return@accept false
            val results = clauses.mapNotNull { it.evaluate(row, text, now) }
            results.isEmpty() || if (anyGroup) results.any { it } else results.all { it }
        }
    }

    /** 只撤销一项。空条件组既不是全匹配，也不是零匹配。 */
    fun removeLast(): NodeFilter {
        if (pinned.isNotEmpty()) return copy(pinned = pinned.dropLast(1))
        for (i in groups.indices.reversed()) {
            val child = groups[i]
            val next = child.removeLast()
            if (child != next) return copy(groups=groups.toMutableList().apply { set(i,next) })
        }
        return when {
            ageMinutes != null -> copy(ageMinutes=null)
            maxMs != null -> copy(maxMs=null)
            percent != null -> copy(percent=null)
            count != null -> copy(count=null)
            status.isNotEmpty() -> copy(status=status.dropLast(1))
            exclude.isNotBlank() -> copy(exclude="")
            address.isNotBlank() -> copy(address="")
            protocols.isNotBlank() -> copy(protocols="")
            names.isNotBlank() -> copy(names="")
            else -> this
        }
    }

    private fun evaluate(row: SiteRow, text: List<String>, now: Long): Boolean? {
        val terms = mutableListOf<Boolean>()
        listOf(names,protocols,address).forEachIndexed { i, value ->
            if (value.isNotBlank()) terms += matches(value,text[i])
        }
        if (count == null && percent == null && status.isEmpty() && maxMs == null && ageMinutes == null) {
            return if (terms.isEmpty()) null else if (any) terms.any { it } else terms.all { it }
        }
        val values = if (target.isEmpty()) row.readings.values else listOfNotNull(row.readings[target])
        val success = values.count { it.state == SiteState.OK }
        val unknown = values.none { it.delay != null }
        count?.let { terms += if (unknown) includeUnknown else success >= it }
        percent?.let { terms += if (unknown) includeUnknown else success * 100 >= values.size * it }
        if (status.isNotEmpty() || maxMs != null || ageMinutes != null) {
            val ok = values.map { r ->
                (status.isEmpty() || r.state.name in status) &&
                    (maxMs == null || if (r.delay == null) includeUnknown else r.delay!! in 0..maxMs) &&
                    (ageMinutes == null || if (r.delay == null) includeUnknown
                        else now - r.sample!!.time in 0..ageMinutes * 60_000L)
            }
            terms += if (allSites) ok.all { it } else ok.any { it }
        }
        if (terms.isEmpty()) return null
        return if (any) terms.any { it } else terms.all { it }
    }
}

@Keep
internal data class NodeOrder(
    val mode: Int = 0, val targets: List<String> = emptyList(), val preferred: String = "",
    val minimum: Int = 1, val panel: Boolean = false, val ttlMinutes: Int = 0,
    val currentNetwork: Boolean = false, val display: List<String> = emptyList(),
    val fold: Int = 0
) {
    val source get() = if (panel) SiteSource.PANEL else SiteSource.GROUP
    val policy get() = SitePolicy(ttlMinutes * 60_000L,currentNetwork)
    val label get() = orderLabels.getOrNull(mode) ?: "请重选排序"
    fun ranking(keys: List<String>): SiteRanking? {
        if (mode < 3) return null
        if (mode == 6 && targets.size != 1) return null
        val chosen = targets.ifEmpty { keys }
        return runCatching {
            SiteRanking(chosen.map(keys::indexOf), SiteRanking.Mode.entries[mode-3],
                if (mode == 5) minimum else 1,
                preferred.takeIf { it.isNotEmpty() && mode != 6 }?.let(keys::indexOf))
        }.getOrNull()
    }
    fun sorted(rows: List<SiteRow>, keys: List<String>): List<SiteRow> {
        val original = rows.sortedWith(compareBy({ it.entity.userOrder }, { it.entity.id }))
        when (mode) {
            GroupOrder.BY_NAME -> return original.sortedBy { it.entity.displayName() }
            GroupOrder.BY_DELAY -> return original.sortedBy { if (it.entity.status == 1) it.entity.ping else Int.MAX_VALUE }
        }
        val rank = ranking(keys) ?: return original
        val scores = original.associate { it.entity.id to rank.score(it.entity.id,it.entity.userOrder,it.delays) }
        return original.sortedWith { a,b -> rank.comparator.compare(scores.getValue(a.entity.id),scores.getValue(b.entity.id)) }
    }
}

@Keep
internal data class RetestDefaults(
    val scope: Int = 0, val targets: List<String> = emptyList(), val useOrder: Boolean = false,
    val states: List<String> = emptyList(), val over: Int? = null, val parallel: Int = 0
) {
    fun sites(order: NodeOrder, keys: List<String>): List<String>? {
        if (useOrder && order.ranking(keys) == null) return null
        val chosen = if (useOrder) order.targets else targets
        return chosen.ifEmpty { keys }.takeIf { it.isNotEmpty() && keys.containsAll(it) }
    }
}

@Keep
internal data class ViewParts(
    val filter: NodeFilter? = null, val order: NodeOrder? = null, val retest: RetestDefaults? = null
) {
    fun overlay(other: ViewParts) = ViewParts(other.filter ?: filter,other.order ?: order,other.retest ?: retest)
    fun only(parts: Collection<Int>) = ViewParts(filter.takeIf { 0 in parts },
        order.takeIf { 1 in parts },retest.takeIf { 2 in parts })
    val indices get() = listOfNotNull(filter?.let { 0 },order?.let { 1 },retest?.let { 2 })
    fun resolve(group: ProxyGroup, global: ViewParts, temporary: ViewParts): ViewParts {
        val base = ViewParts(NodeFilter(),NodeOrder(),RetestDefaults()).overlay(global)
        // 旧版显式排序保持组级优先级，恢复继承时仅清除这项排序。
        val old = if (group.order in 1..2 && order == null) ViewParts(order=NodeOrder(group.order)) else ViewParts()
        return base.overlay(old).overlay(this).overlay(temporary)
    }
}
