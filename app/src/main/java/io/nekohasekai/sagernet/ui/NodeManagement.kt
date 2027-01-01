package io.nekohasekai.sagernet.ui

import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.ktx.snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.matsuri.nb4a.Protocols

/** 撤销窗口结束后，还要核对当初确认的同一对象和引用。 */
class PendingRemoval internal constructor(internal val node: ProxyEntity, internal val stillValid: () -> Boolean)

internal class NodeManagement(private val host: ConfigurationFragment) {
    private val context get() = host.requireContext()
    private val tests get() = (host.activity as? MainActivity)?.siteTests
    private fun busy() = DataStore.runningTest || tests?.report?.value?.running == true
    private fun stale() = host.snackbar("对象、连接或引用已变，请重新核对").show()
    private fun fingerprint(p:ProxyEntity) = "${p.groupId}:${p.id}:${p.type}:${p.beanDigest()}"
    private fun active() = listOf(DataStore.selectedProxy,DataStore.currentProfile,DataStore.serviceState,DataStore.selectedGroup)
    private fun switchStamp(id:Long):List<Any?> {
        val node = SagerDatabase.proxyDao.getById(id)
        val group = node?.let { SagerDatabase.groupDao.getById(it.groupId) }
        return listOf(node?.let(::fingerprint),group?.bindingKey(),group?.let {
            SiteVersions(SagerDatabase.proxyDao::getById,siteEnvironment()).version(it,id)
        })
    }
    fun switch(target:ProxyEntity) {
        val previous=DataStore.selectedProxy
        if(previous==target.id) return
        val current=SagerDatabase.proxyDao.getById(previous)
        val state=active()
        val refs=references()
        val old=switchStamp(previous)
        val next=switchStamp(target.id)
        if(next.first()!=fingerprint(target) || next.last()==null) { stale();return }
        fun name(p:ProxyEntity?):String {
            if(p==null) return "尚未选择"
            val g=SagerDatabase.groupDao.getById(p.groupId)
            return "${g?.displayName()} · ${p.displayName()}（${p.displayType()} #${p.id}）"
        }
        val connected=DataStore.serviceState.canStop
        MaterialAlertDialogBuilder(context).setTitle("切换节点？")
            .setMessage("${name(current)}\n↓\n${name(target)}\n\n" +
                if(connected) "服务运行中，切换可能重载并短暂中断连接。" else "服务未运行，只更改选择，不启动连接。")
            .setNegativeButton("取消",null).setPositiveButton("确认切换") { _,_ ->
                var switched = false
                SagerDatabase.instance.runInTransaction {
                    if (active() == state && references() == refs && old == switchStamp(previous) &&
                        next == switchStamp(target.id)) {
                        DataStore.selectedProxy = target.id
                        switched = true
                    }
                }
                if (!switched) { stale();return@setPositiveButton }
                host.adapter.groupFragments.values.forEach { it.adapter?.notifyDataSetChanged() }
                if(connected && DataStore.serviceState.canStop) SagerNet.reloadService()
            }.show()
    }

    private data class References(
        val reasons: Map<Long, List<String>>,
        val rules: Map<Long, Pair<Long, String>>,
        val chains: Map<Long, List<Long>>,
        val groups: Map<Long, Pair<Long, Long>>,
        val custom: Set<Long>
    ) {
        operator fun get(id: Long) = reasons[id]
    }

    private fun references(): References {
        val reasons=mutableMapOf<Long,MutableList<String>>()
        fun protect(id:Long,why:String) { if(id>0) reasons.getOrPut(id) { mutableListOf() } += why }
        protect(DataStore.selectedProxy,"当前选中")
        if(DataStore.serviceState.canStop) protect(DataStore.currentProfile,"正在运行")
        val rules = SagerDatabase.rulesDao.allRules()
        val groups = SagerDatabase.groupDao.allGroups()
        val nodes = SagerDatabase.proxyDao.getAll()
        rules.forEach { protect(it.outbound,"路由规则 #${it.id}") }
        groups.forEach {
            protect(it.frontProxy,"${it.displayName()} 的前置代理")
            protect(it.landingProxy,"${it.displayName()} 的落地代理")
        }
        val chains = mutableMapOf<Long, List<Long>>()
        nodes.forEach { p ->
            p.chainBean?.proxies?.let { ids ->
                chains[p.id] = ids.toList()
                ids.forEach { protect(it,"代理链 ${p.displayName()} #${p.id}") }
            }
        }
        return References(reasons,
            rules.associate { it.id to (it.outbound to it.config.siteDigest()) }, chains,
            groups.associate { it.id to (it.frontProxy to it.landingProxy) },
            nodes.filter { it.configBean != null }.map { it.id }.toSet())
    }

    fun single(node:ProxyEntity, remove:(PendingRemoval)->Unit) {
        val refs=references()
        val state=active()
        val id=node.id
        val stamp=switchStamp(id)
        val protected=refs[id].orEmpty() + if (unknownReferences()) listOf("自定义配置引用无法核实") else emptyList()
        val group=SagerDatabase.groupDao.getById(node.groupId) ?: return
        val dialog=MaterialAlertDialogBuilder(context).setTitle("移除本机配置？")
            .setMessage("${group.displayName()} · ${node.displayName()}（${node.displayType()} #$id）\n" +
                if(protected.isEmpty()) "不改变订阅源。移除后可撤销。" else "请先解除以下引用或选择\n${protected.joinToString("、")}")
            .setNegativeButton("取消",null)
        if (protected.isEmpty()) dialog.setPositiveButton("确认移除") { _,_ ->
            val request = PendingRemoval(node) {
                !DataStore.runningTest && !unknownReferences() && state == active() &&
                    references() == refs && stamp == switchStamp(id) && stamp.first() == fingerprint(node)
            }
            if (busy() || !request.stillValid()) stale() else remove(request)
        }
        dialog.show()
    }

    fun commitRemoval(request: PendingRemoval): Boolean {
        var removed = false
        SagerDatabase.instance.runInTransaction {
            if (request.stillValid()) {
                SagerDatabase.proxyDao.deleteById(request.node.id)
                removed = true
            }
        }
        return removed
    }

    fun open(action:Int) {
        if(busy()) { host.snackbar("请先结束测试").show();return }
        val g=host.getCurrentGroupFragment()?.proxyGroup ?: return
        val rows=SagerDatabase.proxyDao.getByGroup(g.id)
        val ids=rows.map { it.id }
        val state=active()
        val refs=references()
        val keys=DataStore.testSites()
        val env=siteEnvironment()
        val versions=rows.map { switchStamp(it.id) }
        fun stamp(nodes:List<ProxyEntity>) = nodes.map { p ->
            listOf(fingerprint(p),p.status,p.ping,p.error,
                if (action == R.id.action_clear_traffic_statistics) p.rx to p.tx else null,
                ProfileSiteCache.read(p,ProfileSites(keys)),
                SiteSource.entries.map { ProfileSiteCache.history(p.id,it) })
        }
        val before=stamp(rows)
        fun matches() = active()==state && !busy() && DataStore.testSites()==keys &&
            env==siteEnvironment() && versions==ids.map { switchStamp(it) } &&
            SagerDatabase.groupDao.getById(g.id)?.bindingKey()==g.bindingKey() && refs==references() &&
            before==stamp(SagerDatabase.proxyDao.getByGroup(g.id))
        val sheet=ActionSheet(context,g.displayName())
        val lifecycle=host.viewLifecycleOwner.lifecycle
        val watcher=object:androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner:androidx.lifecycle.LifecycleOwner) { sheet.close() }
        }
        lifecycle.addObserver(watcher)
        sheet.dialog.setOnDismissListener { lifecycle.removeObserver(watcher) }
        sheet.action("取消",false,sheet::close)
        fun commit(fn:()->Unit) {
            var done=false
            SagerDatabase.instance.runInTransaction {
                if(matches()) { fn();done=true }
            }
            sheet.close()
            if(!done) stale() else host.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { GroupManager.postReload(g.id) }
        }
        when(action) {
            R.id.action_connection_test_clear_results -> {
                sheet.label("清空本组测试记录 · ${ids.size} 个节点",true)
                sheet.label("只清除所选类别，不删除节点，不改变连接。")
                val values=mutableListOf(rows.count { it.status!=0 || it.ping!=0 || it.error!=null })
                values+=SiteSource.entries.map { source -> ids.sumOf { ProfileSiteCache.history(it,source).cells.size } }
                values+=rows.sumOf { ProfileSiteCache.read(it,ProfileSites(keys))?.size ?: 0 }
                val boxes=listOf("原批测单值","分组逐站记录","连接面板记录","来源和时间未知的旧记录").mapIndexed { i,title ->
                    sheet.check("$title · ${values[i]} 项").apply { isEnabled=values[i]>0 }
                }
                val confirm=sheet.action("确认清空（0 项）") {
                    val sources=SiteSource.entries.filterIndexed { i,_->boxes[i+1].isChecked }.toSet()
                    commit {
                        if(boxes[0].isChecked) ids.forEach { SagerDatabase.proxyDao.updateTestResult(it,0,0,null) }
                        ProfileSiteCache.clear(ids,sources,boxes[3].isChecked,boxes[0].isChecked)
                        if(SiteSource.PANEL in sources) tests?.clearResults(ids)
                    }
                }
                confirm.isEnabled=false
                boxes.forEach { it.setOnCheckedChangeListener { _,_->
                    val count=values.indices.sumOf { i-> if(boxes[i].isChecked) values[i] else 0 }
                    confirm.isEnabled=count>0;confirm.text="确认清空（$count 项）"
                } }
            }
            R.id.action_clear_traffic_statistics -> {
                val changed=rows.filter { it.rx!=0L || it.tx!=0L }
                sheet.label("清空流量统计 · ${changed.size} 个节点",true)
                sheet.label("只将以下节点的累计流量归零，不清除测量或配置。")
                changed.forEach { sheet.label(it.displayName()) }
                sheet.action("确认清空") { commit { changed.forEach { SagerDatabase.proxyDao.clearTraffic(it.id) } } }
                    .isEnabled=changed.isNotEmpty()
            }
            R.id.action_remove_duplicate -> {
                sheet.label("移除重复配置",true)
                sheet.label("按原顺序保留首个配置。只删除勾选项，订阅源保持不变。")
                val seen=linkedSetOf<Protocols.Deduplication>()
                val duplicates=rows.filter { !seen.add(Protocols.Deduplication(it.requireBean(),it.displayType())) }
                if(duplicates.isEmpty()) sheet.label("未发现重复配置")
                val unknown=unknownReferences()
                val boxes=duplicates.associate { node ->
                    val why=refs[node.id]?.joinToString() ?: if(unknown) "自定义引用无法核实" else ""
                    node.id to sheet.check("${node.displayName()} #${node.id}　$why").apply { isEnabled=why.isEmpty() }
                }
                val confirm=sheet.action("确认删除（0 个）") {
                    if(unknownReferences()) { stale();return@action }
                    commit { boxes.filterValues { it.isChecked && it.isEnabled }.keys.forEach { SagerDatabase.proxyDao.deleteById(it) } }
                }
                confirm.isEnabled=false
                boxes.values.forEach { it.setOnCheckedChangeListener { _,_ ->
                    val count=boxes.values.count { box->box.isChecked }
                    confirm.isEnabled=count>0;confirm.text="确认删除（$count 个）"
                } }
            }
            else -> {
                sheet.label("不可用配置 · 待核查",true)
                sheet.label("此处只供核查。缺少连续两轮独立全站失败及有效对照证据时，禁止按首站失败、TCPing 或排序批量删除。")
                val table=SiteTable.load(g,SiteSource.GROUP,SitePolicy())
                table.rows.forEach { row ->
                    val p=row.entity
                    val why=refs[p.id]?.joinToString() ?: when {
                        row.delays.any { it!=null && it>=0 } -> "存在可达站"
                        row.delays.any { it==null } -> "有未测或失效项"
                        else -> "缺少双轮对照证据"
                    }
                    sheet.label("${p.displayName()} · $why")
                }
            }
        }
        sheet.show()
    }

    private fun unknownReferences() = DataStore.globalCustomConfig.isNotBlank() ||
        SagerDatabase.rulesDao.allRules().any { it.config.isNotBlank() } ||
        SagerDatabase.proxyDao.getAll().any { it.configBean!=null }
}
