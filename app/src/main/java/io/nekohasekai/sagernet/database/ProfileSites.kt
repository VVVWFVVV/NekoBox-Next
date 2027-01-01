package io.nekohasekai.sagernet.database

import android.content.Context
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.fmt.KryoConverters
import io.nekohasekai.sagernet.ktx.app
import okio.ByteString.Companion.toByteString

internal fun List<TestSite>.displayLabels(): List<String> {
    val labels = map { it.label }
    val counts = labels.groupingBy { it }.eachCount()
    return labels.mapIndexed { index, label ->
        when {
            label.isBlank() -> "#${index + 1}"
            counts.getValue(label) > 1 -> "${index + 1}. $label"
            else -> label
        }
    }
}

/** Match measurements to both the node configuration and the ordered URLs.
 * Editing a display name alone does not invalidate its measurement. */
internal fun ProxyEntity.beanDigest() = KryoConverters.serialize(requireBean()).toByteString().sha256().hex()

internal class ProfileSites(val sites: List<TestSite>) {
    val targets = sites.map { it.identity }
    val labels = sites.displayLabels()
    private val legacyTargets = sites.joinToString("\n") { it.url }.toByteArray().toByteString().sha256().hex()

    fun key(profile: ProxyEntity): String {
        val config = profile.beanDigest()
        return "${profile.id}:${profile.type}:$config:$legacyTargets"
    }

    fun encode(key: String, values: List<Int>): String {
        require(values.size == sites.size && values.all { it >= SiteBatch.TIMED_OUT })
        return "$key|${values.joinToString(",")}"
    }

    fun decode(key: String, record: String?): List<Int>? {
        if (record == null || !record.startsWith("$key|")) return null
        val cells = record.substringAfter('|').split(',')
        if (cells.size != sites.size) return null
        return cells.map { it.toIntOrNull()?.takeIf { ms -> ms >= SiteBatch.TIMED_OUT } ?: return null }
    }
}

/** Only complete measurements are persisted. The legacy ping may be TCPing.
 * Never persist the test URLs, proxy details or native error messages here. */
internal object ProfileSiteCache {
    private val store by lazy { app.getSharedPreferences("profile_site_results", Context.MODE_PRIVATE) }

    fun read(profile: ProxyEntity, columns: ProfileSites): List<Int>? {
        if (epoch.isNotEmpty()) return null
        val record = store.getString(profile.id.toString(), null) ?: return null
        return columns.decode(columns.key(profile), record)
    }

    val binding get() = store.getString("binding", "").orEmpty()
    fun unbind() {
        val editor = store.edit().putString("binding", newBatch())
        store.all.keys.filter { it.startsWith("groupBinding:") }.forEach { editor.remove(it) }
        editor.apply()
    }

    // 旧组使用原有键。只让被删除组的旧引用失效，即使后来复用了相同编号。
    fun groupBinding(id: Long) = store.getString("groupBinding:$id", null) ?: binding
    fun retireGroup(id: Long) { store.edit().putString("groupBinding:$id", newBatch()).apply() }

    val epoch get() = store.getString("epoch", "").orEmpty()

    fun invalidateBindings() {
        store.edit().putString("epoch", newBatch()).apply()
    }

    private fun key(id: Long, source: SiteSource) = "$epoch:$source:$id"
    fun history(id: Long, source: SiteSource) =
        SiteHistory.decode(id, source, store.getString(key(id, source), null))

    fun save(row: SiteHistory) {
        store.edit().putString(key(row.id, row.source), row.encode()).apply()
    }

    fun scalar(id: Long, label: String) = store.edit().putString("$epoch:ping:$id", label).apply()
    fun scalar(id: Long) = store.getString("$epoch:ping:$id", null) ?: "来源未知"

    fun clear(ids: Collection<Long>, sources: Set<SiteSource>, old: Boolean, scalar: Boolean) {
        val editor = store.edit()
        ids.forEach { id ->
            sources.forEach { editor.remove(key(id, it)) }
            if (old) editor.remove(id.toString())
            if (scalar) editor.remove("$epoch:ping:$id")
        }
        editor.apply()
    }
}
