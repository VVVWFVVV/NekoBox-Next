package io.nekohasekai.sagernet.group

import com.esotericsoftware.kryo.io.ByteBufferInput
import io.nekohasekai.sagernet.GroupType
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.fmt.KryoConverters
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

// Include IDs, order, names, protocol and local overrides, but ignore live traffic and latency.
internal fun profileFingerprint(profiles: List<ProxyEntity>): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    val header = ByteBuffer.allocate(28)
    for (profile in profiles) {
        val bean = KryoConverters.serialize(profile.requireBean())
        val uuid = profile.uuid.toByteArray()
        header.clear()
        header.putLong(profile.id).putLong(profile.userOrder).putInt(profile.type)
            .putInt(uuid.size).putInt(bean.size)
        digest.update(header.array())
        digest.update(uuid)
        digest.update(bean)
    }
    return digest.digest()
}

internal object SubscriptionUndoStore {
    // Called in the same transaction as the node changes. Keep the last useful snapshot on no-op.
    fun capture(
        group: ProxyGroup, before: List<ProxyEntity>, after: List<ProxyEntity>, appliedName: String?
    ) {
        val dao = SagerDatabase.subscriptionState
        val sub = checkNotNull(group.subscription)
        dao.clearUndo(group.id)
        dao.save(SubscriptionUndo(
            group.id, UUID.randomUUID().toString(), System.currentTimeMillis(),
            before.size, after.size, sub.lastUpdated, sub.subscriptionUserinfo,
            group.name, appliedName, profileFingerprint(after)
        ))
        dao.saveProfiles(before.map { UndoProfile(group.id, it.id, KryoConverters.serialize(it)) })
    }

    fun restore(approved: SubscriptionUndo) {
        SagerDatabase.instance.runInTransaction {
            val id = approved.groupId
            val dao = SagerDatabase.subscriptionState
            val undo = dao.undo(id)
            val group = SagerDatabase.groupDao.getById(id)
            if (group?.type != GroupType.SUBSCRIPTION || undo?.revision != approved.revision) {
                throw UpdateFailure(UpdateOutcome.CHANGED)
            }
            val current = SagerDatabase.proxyDao.getByGroup(id)
            if (!profileFingerprint(current).contentEquals(undo.fingerprint)) {
                throw UpdateFailure(UpdateOutcome.CHANGED)
            }
            val live = current.associateBy { it.id }
            val previous = dao.profiles(id).map { row ->
                val profile = ProxyEntity()
                ByteBufferInput(row.data).use { input ->
                    profile.readSnapshot(input)
                    check(input.position() == row.data.size)
                }
                check(profile.groupId == id && profile.id == row.profileId)
                profile.requireBean()
                live[profile.id]?.let {
                    profile.tx = it.tx
                    profile.rx = it.rx
                }
                profile
            }
            check(previous.size == undo.beforeCount)
            SagerDatabase.proxyDao.deleteByGroup(id)
            SagerDatabase.proxyDao.insert(previous)
            if (group.name == undo.appliedName) group.name = undo.previousName
            checkNotNull(group.subscription).apply {
                lastUpdated = undo.previousUpdate
                subscriptionUserinfo = undo.previousInfo
            }
            SagerDatabase.groupDao.updateGroup(group)
            dao.clearUndo(id)
        }
    }
}
