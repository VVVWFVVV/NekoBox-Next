package io.nekohasekai.sagernet.ui

import android.os.Parcel
import android.os.Parcelable
import com.esotericsoftware.kryo.io.ByteBufferInput
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.database.preference.KeyValuePair
import io.nekohasekai.sagernet.database.preference.PublicDatabase
import io.nekohasekai.sagernet.fmt.Serializable
import io.nekohasekai.sagernet.ktx.app
import moe.matsuri.nb4a.utils.Util
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal object BackupStore {
    val local by lazy { LocalBackups(File(app.noBackupFilesDir, "auto-backups")) }

    class SaveFailed : Exception()
    class PartialRestore : Exception()

    private fun Parcelable.toBase64Str(): String {
        val parcel = Parcel.obtain()
        try {
            writeToParcel(parcel, 0)
            return Util.b64EncodeUrlSafe(parcel.marshall())
        } finally {
            parcel.recycle()
        }
    }

    fun snapshot(profile: Boolean, rule: Boolean, setting: Boolean, localCopy: Boolean = false): JSONObject {
        val out = JSONObject().apply {
            put("version", 1)
            if (profile || rule) {
                // Keep related groups, profiles and rules at the same database snapshot.
                SagerDatabase.instance.runInTransaction {
                    if (profile) {
                        put("profiles", JSONArray().apply {
                            SagerDatabase.proxyDao.getAll().forEach { put(it.toBase64Str()) }
                        })
                        val groups = SagerDatabase.groupDao.allGroups()
                        put("groups", JSONArray().apply {
                            groups.forEach { put(it.toBase64Str()) }
                        })
                        // These Room fields are missing from the original v1 group parcel.
                        if (localCopy) put("groupOptions", JSONObject().apply {
                            groups.forEach { group ->
                                put(group.id.toString(), JSONObject()
                                    .put("selector", group.isSelector)
                                    .put("front", group.frontProxy)
                                    .put("landing", group.landingProxy))
                            }
                        })
                    }
                    if (rule) {
                        put("rules", JSONArray().apply {
                            SagerDatabase.rulesDao.allRules().forEach { put(it.toBase64Str()) }
                        })
                    }
                }
            }
            if (setting) {
                put("settings", JSONArray().apply {
                    PublicDatabase.kvPairDao.all().forEach {
                        put(it.toBase64Str())
                    }
                })
            }
        }
        return out
    }

    private fun <T> JSONObject.decodeSection(key: String, create: (Parcel) -> T): List<T> {
        val items = getJSONArray(key)
        return List(items.length()) { index ->
            val bytes = Util.b64Decode(items[index] as String)
            require(bytes.isNotEmpty())
            val parcel = Parcel.obtain()
            try {
                parcel.unmarshall(bytes, 0, bytes.size)
                parcel.setDataPosition(0)
                create(parcel).also { require(parcel.dataAvail() == 0) }
            } finally {
                parcel.recycle()
            }
        }
    }

    // The normal Room converters tolerate truncated Kryo data. A restore must reject it.
    private fun <T : Serializable> Parcel.readBackupRecord(record: T): T {
        val bytes = requireNotNull(createByteArray())
        ByteBufferInput(bytes).use { input ->
            if (record is ProxyEntity) record.readSnapshot(input) else record.deserializeFromBuffer(input)
            require(input.position() == bytes.size)
        }
        record.initializeDefaultValues()
        return record
    }

    private class Decoded(
        val groups: List<ProxyGroup>?, val profiles: List<ProxyEntity>?,
        val rules: List<RuleEntity>?, val settings: List<KeyValuePair>?
    )

    private fun decode(
        content: JSONObject, profile: Boolean, rule: Boolean, setting: Boolean, localCopy: Boolean
    ): Decoded {
        // Decode every selected section before changing either database.
        val groups = if (profile) content.decodeSection("groups") { it.readBackupRecord(ProxyGroup()) } else null
        val profiles = if (profile) content.decodeSection("profiles") { it.readBackupRecord(ProxyEntity()) } else null
        val rules = if (rule) content.decodeSection("rules", ParcelizeBridge::createRule) else null
        val settings = if (setting) content.decodeSection("settings", KeyValuePair.CREATOR::createFromParcel) else null
        if (groups != null && profiles != null) {
            validateProfileIds(groups.map { it.id }, profiles.map { it.id to it.groupId })
            profiles.forEach { it.requireBean() }
            if (localCopy) {
                val options = content.getJSONObject("groupOptions")
                for (group in groups) {
                    val fields = options.getJSONObject(group.id.toString())
                    group.isSelector = fields.getBoolean("selector")
                    group.frontProxy = fields.getLong("front")
                    group.landingProxy = fields.getLong("landing")
                }
            }
        }
        if (rules != null) {
            require(rules.all { it.id > 0 } && rules.distinctBy { it.id }.size == rules.size)
        }
        if (settings != null) {
            require(settings.all { it.key.isNotBlank() } && settings.distinctBy { it.key }.size == settings.size)
        }

        return Decoded(groups, profiles, rules, settings)
    }

    fun restore(
        content: JSONObject, profile: Boolean, rule: Boolean, setting: Boolean,
        saveFirst: Boolean, localCopy: Boolean
    ) {
        require(profile || rule || setting)
        val decoded = decode(content, profile, rule, setting, localCopy)
        val groups = decoded.groups
        val profiles = decoded.profiles
        val rules = decoded.rules
        val settings = decoded.settings
        // Capture the outgoing data under the same lock that protects replacement.
        // Never overwrite after a failed or unreadable safety copy.
        SagerDatabase.instance.runInTransaction {
            if (saveFirst) {
                try {
                    val current = snapshot(true, true, true, localCopy = true)
                    decode(current, true, true, true, localCopy = true)
                    local.save(current)
                } catch (_: Exception) {
                    throw SaveFailed()
                }
            }
            SagerNet.stopService()
            if (groups != null && profiles != null) {
                SagerDatabase.proxyDao.reset()
                SagerDatabase.groupDao.reset()
                SagerDatabase.groupDao.insert(groups)
                SagerDatabase.proxyDao.insert(profiles)
            }
            if (rules != null) {
                SagerDatabase.rulesDao.reset()
                SagerDatabase.rulesDao.insert(rules)
            }
        }
        if (groups != null) {
            ProfileSiteCache.invalidateBindings()
            ProfileSiteCache.unbind()
        }
        if (settings != null) {
            try {
                PublicDatabase.instance.runInTransaction {
                    val dao = PublicDatabase.kvPairDao
                    val restored = settingsForRestore(settings, if (profile) emptyList() else dao.all(), profile)
                    dao.reset()
                    dao.insert(restored)
                }
                if (!profile) ProfileSiteCache.unbind()
            } catch (e: Exception) {
                if (profile || rule) throw PartialRestore()
                throw e
            }
        }
    }
}
