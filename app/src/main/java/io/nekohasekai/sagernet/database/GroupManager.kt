package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.GroupType
import io.nekohasekai.sagernet.bg.SubscriptionUpdater
import io.nekohasekai.sagernet.ktx.applyDefaultValues

object GroupManager {

    interface Listener {
        suspend fun groupAdd(group: ProxyGroup)
        suspend fun groupUpdated(group: ProxyGroup)

        suspend fun groupRemoved(groupId: Long)
        suspend fun groupUpdated(groupId: Long)
    }

    interface Interface {
        suspend fun confirm(message: String): Boolean
        suspend fun confirmChanges(message: String): Boolean
        suspend fun onUpdateSuccess(group: ProxyGroup, changed: Int, reordered: Boolean, duplicates: Int)
        suspend fun onUpdateFailure(group: ProxyGroup, message: String)
    }

    private val listeners = ArrayList<Listener>()
    var userInterface: Interface? = null

    suspend fun iterator(what: suspend Listener.() -> Unit) {
        synchronized(listeners) {
            listeners.toList()
        }.forEach { listener ->
            what(listener)
        }
    }

    fun addListener(listener: Listener) {
        synchronized(listeners) {
            listeners.add(listener)
        }
    }

    fun removeListener(listener: Listener) {
        synchronized(listeners) {
            listeners.remove(listener)
        }
    }

    suspend fun clearGroup(groupId: Long) {
        DataStore.selectedProxy = 0L
        SagerDatabase.instance.runInTransaction {
            SagerDatabase.proxyDao.deleteAll(groupId)
            SagerDatabase.subscriptionState.clearUndo(groupId)
        }
        iterator { groupUpdated(groupId) }
    }

    fun rearrange(groupId: Long) {
        val entities = SagerDatabase.proxyDao.getByGroup(groupId)
        for (index in entities.indices) {
            entities[index].userOrder = (index + 1).toLong()
        }
        SagerDatabase.proxyDao.updateProxy(entities)
    }

    suspend fun postUpdate(group: ProxyGroup) {
        iterator { groupUpdated(group) }
    }

    suspend fun postUpdate(groupId: Long) {
        postUpdate(SagerDatabase.groupDao.getById(groupId) ?: return)
    }

    suspend fun postReload(groupId: Long) {
        iterator { groupUpdated(groupId) }
    }

    suspend fun createGroup(group: ProxyGroup): ProxyGroup {
        group.userOrder = SagerDatabase.groupDao.nextOrder() ?: 1
        group.id = SagerDatabase.groupDao.createGroup(group.applyDefaultValues())
        iterator { groupAdd(group) }
        if (group.type == GroupType.SUBSCRIPTION) {
            SubscriptionUpdater.reconfigureUpdater()
        }
        return group
    }

    suspend fun updateGroup(group: ProxyGroup) {
        SagerDatabase.instance.runInTransaction {
            val old = SagerDatabase.groupDao.getById(group.id) ?: return@runInTransaction
            if (old.type != group.type || old.subscription?.link != group.subscription?.link) {
                SagerDatabase.subscriptionState.clearUndo(group.id)
                SagerDatabase.subscriptionState.clearHistory(group.id)
                group.subscription?.lastUpdated = 0
                group.subscription?.subscriptionUserinfo = ""
            }
            SagerDatabase.groupDao.updateGroup(group)
        }
        iterator { groupUpdated(group) }
        // A subscription can also be converted back to a regular group.
        SubscriptionUpdater.reconfigureUpdater()
    }

    suspend fun deleteGroup(groupId: Long) {
        SagerDatabase.instance.runInTransaction {
            if (SagerDatabase.groupDao.deleteById(groupId) != 0) ProfileSiteCache.retireGroup(groupId)
            SagerDatabase.proxyDao.deleteByGroup(groupId)
        }
        iterator { groupRemoved(groupId) }
        SubscriptionUpdater.reconfigureUpdater()
    }

    suspend fun deleteGroup(group: List<ProxyGroup>) {
        SagerDatabase.instance.runInTransaction {
            SagerDatabase.groupDao.deleteGroup(group)
            SagerDatabase.proxyDao.deleteByGroup(group.map { it.id }.toLongArray())
            group.forEach { ProfileSiteCache.retireGroup(it.id) }
        }
        for (proxyGroup in group) iterator { groupRemoved(proxyGroup.id) }
        SubscriptionUpdater.reconfigureUpdater()
    }

}
