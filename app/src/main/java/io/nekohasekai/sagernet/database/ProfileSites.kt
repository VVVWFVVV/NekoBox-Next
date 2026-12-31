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
internal class ProfileSites(val sites: List<TestSite>) {
    val labels = sites.displayLabels()
    private val targets = sites.joinToString("\n") { it.url }.toByteArray().toByteString().sha256().hex()

    fun key(profile: ProxyEntity): String {
        val config = KryoConverters.serialize(profile.requireBean()).toByteString().sha256().hex()
        return "${profile.id}:${profile.type}:$config:$targets"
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
        val record = store.getString(profile.id.toString(), null) ?: return null
        return columns.decode(columns.key(profile), record)
    }

    fun save(rows: Map<Long, String>) {
        if (rows.isEmpty()) return
        val editor = store.edit()
        rows.forEach { (id, row) -> editor.putString(id.toString(), row) }
        editor.apply()
    }

    fun clear(ids: Collection<Long>) {
        val editor = store.edit()
        ids.forEach { editor.remove(it.toString()) }
        editor.apply()
    }
}
