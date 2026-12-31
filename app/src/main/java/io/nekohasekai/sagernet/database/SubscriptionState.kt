package io.nekohasekai.sagernet.database

import androidx.room.*

/** Machine-readable outcomes only. Never persist URLs, exception messages or node names here. */
enum class UpdateOutcome {
    SUCCESS, PROTECTED, EMPTY, NETWORK, FILE, INVALID, CHANGED, STORAGE, OFFLINE, BUSY
}

internal const val HISTORY_LIMIT = 50

@Entity(
    tableName = "subscription_events",
    foreignKeys = [ForeignKey(
        entity = ProxyGroup::class, parentColumns = ["id"], childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("groupId")]
)
data class SubscriptionEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val time: Long,
    val outcome: UpdateOutcome,
    val added: Int,
    val changed: Int,
    val removed: Int,
    val original: Int,
    val reordered: Boolean,
    val lastSuccess: Long?
)

@Entity(
    tableName = "subscription_undo",
    foreignKeys = [ForeignKey(
        entity = ProxyGroup::class, parentColumns = ["id"], childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class SubscriptionUndo(
    @PrimaryKey val groupId: Long,
    val revision: String,
    val time: Long,
    val beforeCount: Int,
    val afterCount: Int,
    val previousUpdate: Int,
    val previousInfo: String?,
    val previousName: String?,
    val appliedName: String?,
    val fingerprint: ByteArray
)

// One row per profile avoids Android's cursor window limit for large subscriptions.
@Entity(
    tableName = "subscription_undo_profiles",
    primaryKeys = ["groupId", "profileId"],
    foreignKeys = [ForeignKey(
        entity = SubscriptionUndo::class, parentColumns = ["groupId"], childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class UndoProfile(val groupId: Long, val profileId: Long, val data: ByteArray)

@Dao
interface SubscriptionStateDao {
    @Query("SELECT * FROM subscription_events WHERE groupId = :groupId ORDER BY id DESC")
    fun history(groupId: Long): List<SubscriptionEvent>

    @Query("SELECT lastSuccess FROM subscription_events WHERE groupId = :groupId ORDER BY id DESC LIMIT 1")
    fun lastSuccess(groupId: Long): Long?

    @Insert
    fun add(event: SubscriptionEvent)

    @Query("""
        DELETE FROM subscription_events WHERE groupId = :groupId AND id NOT IN (
            SELECT id FROM subscription_events WHERE groupId = :groupId ORDER BY id DESC LIMIT :limit
        )
    """)
    fun trim(groupId: Long, limit: Int)

    @Query("DELETE FROM subscription_events WHERE groupId = :groupId")
    fun clearHistory(groupId: Long)

    @Query("SELECT * FROM subscription_undo WHERE groupId = :groupId")
    fun undo(groupId: Long): SubscriptionUndo?

    @Query("SELECT * FROM subscription_undo_profiles WHERE groupId = :groupId")
    fun profiles(groupId: Long): List<UndoProfile>

    @Query("DELETE FROM subscription_undo WHERE groupId = :groupId")
    fun clearUndo(groupId: Long)

    @Insert
    fun save(undo: SubscriptionUndo)

    @Insert
    fun saveProfiles(profiles: List<UndoProfile>)
}
