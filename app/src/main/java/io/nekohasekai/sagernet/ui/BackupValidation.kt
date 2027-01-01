package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.database.preference.KeyValuePair
import org.json.JSONObject

// 只有同时恢复节点时，备份里的 ID 才有确定的含义。缺省值也必须保留缺省状态。
private val selectionKeys = setOf(Key.PROFILE_ID, Key.PROFILE_GROUP, Key.PROFILE_CURRENT)

internal fun settingsForRestore(
    incoming: List<KeyValuePair>, local: List<KeyValuePair>, restoringProfiles: Boolean
): List<KeyValuePair> = if (restoringProfiles) incoming else
    incoming.filterNot { it.key in selectionKeys } + local.filter { it.key in selectionKeys }


internal data class BackupPreview(
    val groups: Int?,
    val profiles: Int?,
    val rules: Int?,
    val settings: Int?
) {
    val selectProfiles get() = (groups ?: 0) > 0 && (profiles ?: 0) > 0
    val selectRules get() = (rules ?: 0) > 0
    val selectSettings get() = (settings ?: 0) > 0
}

internal fun JSONObject.validateBackup(): BackupPreview {
    require(opt("version") == 1)
    require(has("profiles") == has("groups"))
    val sections = listOf("profiles", "groups", "rules", "settings").filter(::has)
    require(sections.isNotEmpty())
    for (key in sections) {
        val entries = requireNotNull(optJSONArray(key))
        for (i in 0 until entries.length()) {
            require((entries[i] as? String)?.isNotBlank() == true)
        }
    }
    return BackupPreview(
        optJSONArray("groups")?.length(),
        optJSONArray("profiles")?.length(),
        optJSONArray("rules")?.length(),
        optJSONArray("settings")?.length()
    )
}

internal fun validateProfileIds(groups: List<Long>, profiles: List<Pair<Long, Long>>) {
    val groupIds = groups.toSet()
    require(groupIds.size == groups.size && groupIds.all { it > 0 })
    val profileIds = mutableSetOf<Long>()
    require(profiles.all { (id, groupId) -> id > 0 && profileIds.add(id) && groupId in groupIds })
}
