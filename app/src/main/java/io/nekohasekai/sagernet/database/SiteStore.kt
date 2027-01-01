package io.nekohasekai.sagernet.database

import android.net.NetworkCapabilities
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import java.util.UUID

internal fun newBatch() = UUID.randomUUID().toString().siteDigest()

internal fun networkStamp(): String? {
    val snapshot = SagerNet.siteNetwork
    val network = snapshot.network ?: return null
    val caps = SagerNet.connectivity.getNetworkCapabilities(network) ?: return null
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return null
    return snapshot.epoch.takeIf { snapshot === SagerNet.siteNetwork }
}

internal fun siteEnvironment() = listOf(ProfileSiteCache.epoch, DataStore.directDns,
    DataStore.remoteDns, DataStore.enableDnsRouting, DataStore.globalCustomConfig,
    DataStore.ipv6Mode, DataStore.trafficSniffing, DataStore.resolveDestination,
    DataStore.serviceMode, DataStore.enableFakeDns, DataStore.bypassLanInCore
).joinToString("\u0000").siteDigest()

internal data class SiteRow(
    val entity: ProxyEntity, val version: String?, val history: SiteHistory,
    val readings: Map<String, Reading>
) {
    val delays get() = readings.values.map { it.delay }
}

internal data class SiteTable(
    val group: ProxyGroup, val columns: ProfileSites, val network: String?,
    val rows: List<SiteRow>, val source: SiteSource, val policy: SitePolicy
) {
    fun plans(scope: TestScope): List<NodePlan> {
        if (network == null || source != SiteSource.GROUP) return emptyList()
        return rows.mapNotNull { row ->
            val version = row.version ?: return@mapNotNull null
            val selected = scope.select(row.entity.id, row.readings)
            if (selected.isEmpty()) null else NodePlan(row.history, version, network, columns.targets, selected)
        }
    }

    fun stamp() = rows.map { listOf(it.entity.id, it.version, it.entity.userOrder, it.history,
        it.readings.values.map { r -> r.state }) }

    companion object {
        fun load(group: ProxyGroup, source: SiteSource, policy: SitePolicy): SiteTable {
            val columns = ProfileSites(DataStore.testSites())
            val network = networkStamp()
            val now = System.currentTimeMillis()
            val profiles = SagerDatabase.proxyDao.getByGroup(group.id)
            val lookup = profiles.associateBy { it.id }
            val versions = SiteVersions({ lookup[it] ?: SagerDatabase.proxyDao.getById(it) }, siteEnvironment())
            val rows = profiles.map { node ->
                val version = versions.version(group, node.id)
                val old = ProfileSiteCache.read(node, columns)
                val history = ProfileSiteCache.history(node.id, source)
                val readings = columns.targets.mapIndexed { i, key ->
                    key to history.read(key, version, network, now, policy, old?.getOrNull(i))
                }.toMap()
                SiteRow(node, version, history, readings)
            }
            return SiteTable(group, columns, network, rows, source, policy)
        }
    }
}

internal object SiteStore {
    fun routeVersion(id: Long): String? = runCatching {
        val node = SagerDatabase.proxyDao.getById(id) ?: return null
        val group = SagerDatabase.groupDao.getById(node.groupId) ?: return null
        SiteVersions(SagerDatabase.proxyDao::getById, siteEnvironment()).version(group,id)
    }.getOrNull()

    /** 开始前与提交前都取当前依赖，绝不把旧的实体整行写回 Room。 */
    fun live(id: Long, source: SiteSource, selected: Set<String>): Pair<ProxyEntity, NodePlan>? {
        val dao = SagerDatabase.proxyDao
        val current = dao.getById(id) ?: return null
        val group = SagerDatabase.groupDao.getById(current.groupId) ?: return null
        val version = SiteVersions(dao::getById, siteEnvironment()).version(group, id) ?: return null
        val targets = DataStore.testSites().map { it.identity }
        if (selected.isEmpty() || !targets.containsAll(selected)) return null
        val stamp = networkStamp() ?: return null
        return current to NodePlan(ProfileSiteCache.history(id, source), version, stamp, targets, selected)
    }

    fun commit(plan: NodePlan, answers: Map<String, Pair<Int, Long>>, batch: String,
               scalar: Boolean = false, active: () -> Boolean): Boolean {
        var saved = false
        SagerDatabase.instance.runInTransaction {
            val live = live(plan.id, plan.before.source, plan.selected)?.second
            val next = plan.before.merge(plan, live, answers, batch, active()) ?: return@runInTransaction
            if (!active() || networkStamp() != plan.network) return@runInTransaction
            ProfileSiteCache.save(next)
            if (scalar && plan.before.source == SiteSource.GROUP && plan.selected.size == plan.targets.size) {
                val first = answers.getValue(plan.targets.first()).first
                SagerDatabase.proxyDao.updateTestResult(plan.id, if (first >= 0) 1 else 2,
                    first.coerceAtLeast(0), when (first) {
                        SiteBatch.TIMED_OUT -> "超时"
                        SiteBatch.FAILED -> "不可达"
                        else -> null
                    })
                ProfileSiteCache.scalar(plan.id, "首站 URL Test")
            }
            saved = true
        }
        return saved
    }
}
