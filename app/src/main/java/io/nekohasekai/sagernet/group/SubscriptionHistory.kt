package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.GroupType
import io.nekohasekai.sagernet.database.*

internal class UpdateFailure(val outcome: UpdateOutcome) : Exception()

internal object SubscriptionHistory {
    // Call inside the update transaction so a rolled-back update never reports success.
    fun append(groupId: Long, outcome: UpdateOutcome, changes: SubscriptionChanges? = null) {
        val dao = SagerDatabase.subscriptionState
        val now = System.currentTimeMillis()
        dao.add(SubscriptionEvent(
            groupId = groupId, time = now, outcome = outcome,
            added = changes?.added?.size ?: 0,
            changed = changes?.modified?.size ?: 0,
            removed = changes?.removed?.size ?: 0,
            original = changes?.removal?.originalCount ?: 0,
            reordered = changes?.reordered ?: false,
            lastSuccess = if (outcome == UpdateOutcome.SUCCESS) now else dao.lastSuccess(groupId)
        ))
        dao.trim(groupId, HISTORY_LIMIT)
    }

    fun recordSkipOrFailure(group: ProxyGroup, outcome: UpdateOutcome) {
        // Avoid attaching a stale request to a different subscription after a restore or edit.
        SagerDatabase.instance.runInTransaction {
            val current = SagerDatabase.groupDao.getById(group.id)
            if (current?.type == GroupType.SUBSCRIPTION &&
                current.subscription?.link == group.subscription?.link
            ) append(group.id, outcome)
        }
    }
}
