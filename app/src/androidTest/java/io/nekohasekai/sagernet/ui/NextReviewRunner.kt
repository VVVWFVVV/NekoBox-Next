package io.nekohasekai.sagernet.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.fmt.internal.ChainBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import kotlinx.coroutines.runBlocking
import java.util.concurrent.FutureTask

/** 限定 NextReview 调试实例。用真实 Room、原生 URL Test 和实际界面按钮验证。 */
class NextReviewRunner : Instrumentation() {
    @Volatile private var main: MainActivity? = null
    private val activity get() = checkNotNull(main)
    private val config get() = activity.supportFragmentManager.findFragmentById(R.id.fragment_holder) as ConfigurationFragment
    private val dao get() = SagerDatabase.proxyDao
    private val groups get() = SagerDatabase.groupDao
    private val sites = listOf("One","Two","Three").mapIndexed { i,name -> TestSite(name,"http://127.0.0.1:18080/$i") }
    private lateinit var server: ReviewLoopback
    private var stage = "guard"
    private var only = ""
    private var detail = ""
    private fun shell(cmd:String) = ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(cmd))
        .bufferedReader().use { it.readText().trim() }
    private fun pass(line:String) = sendStatus(0,Bundle().apply { putString("pass",line) })

    override fun callActivityOnResume(activity:Activity) {
        super.callActivityOnResume(activity)
        if (activity is MainActivity) main=activity
    }

    override fun onCreate(arguments:Bundle?) {
        super.onCreate(arguments)
        only=arguments?.getString("case").orEmpty()
        start()
    }

    override fun onStart() {
        val result=Bundle()
        val ok=runCatching {
            check(targetContext.packageName=="moe.nb4a.maint.debug" && shell("getprop ro.boot.qemu.avd_name")=="NextReview")
            check(groups.allGroups().map { it.id }==listOf(1L))
            val nodes=dao.getAll()
            check(nodes.size==3 && nodes.all { it.id in 1L..3L && it.socksBean?.serverAddress=="127.0.0.1" &&
                it.displayName()=="Demo "+it.id })
            check(DataStore.testSites().all { it.host=="127.0.0.1" })
            val original=BackupStore.snapshot(true,false,true,true)
            val pref=targetContext.getSharedPreferences("profile_site_results",Context.MODE_PRIVATE)
            val saved=pref.all.mapValues { it.value as String }
            ReviewLoopback().use { endpoint ->
                server=endpoint
                try {
                    shell("wm user-rotation lock 0")
                    DataStore.serviceMode=Key.MODE_PROXY
                    DataStore.selectedGroup=1
                    DataStore.selectedProxy=1
                    DataStore.saveTestSites(sites,1)
                    ViewLibrary().save()
                    for (i in 1..3) dao.updateProxy(proxy(i))
                    if (chosen("backup")) backup()
                    stage="launch"
                    startActivitySync(Intent(targetContext,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    await("configuration") { ready() && networkStamp()!=null }
                    if (chosen("search")) searchAcrossGroups()
                    if (chosen("guards")) guards()
                    if (chosen("rotate")) rotation()
                    if (chosen("network")) changeNetwork()
                    if (chosen("chain")) chain()
                    if (chosen("matrix")) matrix()
                    if (chosen("service")) service()
                    if (chosen("direct")) direct()
                    check(server.hits.isEmpty() || !DataStore.runningTest)
                } finally {
                    server.gate.countDown()
                    shell("wm user-rotation lock 0")
                    if (changedWifi) shell("svc wifi enable")
                    main?.let { a -> ui { if (!a.isDestroyed) a.finish() } }
                    waitForIdleSync()
                    BackupStore.restore(original,true,false,true,false,true)
                    val editor=pref.edit().clear()
                    saved.forEach { (k,v) -> editor.putString(k,v) }
                    check(editor.commit())
                }
            }
            result.putString("review","PASS")
        }.onFailure { e ->
            val err=generateSequence(e) { it.cause }.last()
            if (::server.isInitialized) detail+=" hits="+server.hits.size+" peak="+server.peak.get()
            val where=err.stackTrace.filter { it.fileName?.startsWith("NextReview")==true }.take(5).map { it.lineNumber }
            result.putString("review","FAIL $stage $detail "+err.javaClass.simpleName+" $where")
        }.isSuccess
        finish(if(ok) -1 else 0,result)
    }
    private fun chosen(name:String)=only.isEmpty() || name in only.split(',')
    private fun <T> ui(block:()->T):T {
        val task=FutureTask<T> { block() }
        runOnMainSync(task)
        return task.get()
    }
    private fun await(label:String, timeout:Long=9000, test:()->Boolean) {
        detail=label
        val until=System.nanoTime()+timeout*1000000
        while (!test()) {
            check(System.nanoTime()<until)
            Thread.sleep(30)
        }
    }
    private fun ready()=ui { runCatching {
        config.isResumed && config.getCurrentGroupFragment()?.adapter?.configurationIdList?.size==3
    }.getOrDefault(false) }

    private fun find(label:String, view:View):TextView? {
        if (!view.isShown) return null
        if (view is TextView && view.text.toString().startsWith(label)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) find(label,view.getChildAt(i))?.let { return it }
        return null
    }
    private fun find(label:String)=WindowInspector.getGlobalWindowViews().asReversed().firstNotNullOfOrNull { find(label,it) }
    private fun see(label:String)=await(label) { ui { find(label)!=null } }
    private fun tap(label:String) {
        await(label) {
            ui {
                val button = find(label)
                if (button == null || !button.isEnabled || !button.isClickable) false
                else {
                    // CompoundButton 在只有勾选监听器时会先切换状态再返回 false，不能重复点按。
                    button.performClick()
                    true
                }
            }
        }
        waitForIdleSync()
    }
    private fun proxy(i:Int) = ProxyEntity(id=i.toLong(),groupId=1,userOrder=i.toLong()).putBean(
        SOCKSBean().apply {
            serverAddress="127.0.0.1";serverPort=server.port(i);name="Demo $i";initializeDefaultValues()
        })
    private fun nested(id:Long, child:Long, group:Long=1)=ProxyEntity(id=id,groupId=group,userOrder=id).putBean(
        ChainBean().apply { initializeDefaultValues();name="Chain $id";proxies=mutableListOf(child) })
    private fun history(id:Long, source:SiteSource=SiteSource.GROUP)=ProfileSiteCache.history(id,source)
    private fun rows()=(1L..3L).map { history(it) }
    private fun old(id:Long,source:SiteSource=SiteSource.GROUP) {
        val version=checkNotNull(SiteStore.routeVersion(id))
        val m=Measurement(42,1234,version,checkNotNull(networkStamp()),newBatch(),true)
        ProfileSiteCache.save(SiteHistory(id,source,DataStore.testSites().associate { it.identity to m }))
    }

    private fun backup() {
        stage="backup"
        val g=ProxyGroup(id=2,userOrder=2,name="Same")
        groups.insert(listOf(g))
        val first=checkNotNull(groups.getById(2)).bindingKey()
        val keep=checkNotNull(groups.getById(1)).bindingKey()
        val parts=ViewParts(filter=NodeFilter(names="Demo 2"))
        val target=sites[0].identity
        val template=DiagnosticTemplate("Local",listOf(target),listOf(0))
        val library=ViewLibrary(global=ViewParts(order=NodeOrder(1)),groups=mapOf(first to parts),
            views=listOf(SavedView("Only",parts,listOf(first))),diagnostics=listOf(template),buttons=listOf(3,1))
        library.save()
        DataStore.selectedProxy=2
        DataStore.selectedGroup=2
        DataStore.currentProfile=2
        val backup=BackupStore.snapshot(false,false,true)
        check(!backup.has("profiles"))
        runBlocking { GroupManager.deleteGroup(2L) }
        groups.insert(listOf(g))
        val second=checkNotNull(groups.getById(2)).bindingKey()
        check(second!=first && keep==checkNotNull(groups.getById(1)).bindingKey())
        check(ViewSession().current(g).filter?.names=="")
        pass("same name + same ID recreation, unaffected group intact")
        DataStore.selectedProxy=1
        DataStore.selectedGroup=1
        DataStore.currentProfile=1
        ViewLibrary().save()
        val prior=rows()
        BackupStore.restore(backup,false,false,true,false,false)
        check(DataStore.selectedProxy==1L && DataStore.selectedGroup==1L && DataStore.currentProfile==1L)
        check(ViewLibrary.load()==library && first!=g.bindingKey() && second!=g.bindingKey())
        check(ViewSession().current(g).order?.mode==1 && ViewSession().current(g).filter?.names=="")
        check(rows()==prior && dao.getAll().size==3 && server.hits.isEmpty() && !DataStore.runningTest)
        pass("settings only, templates, manual rebind, local IDs, cache, zero GET")
        groups.deleteById(2)
        ViewLibrary().save()
    }

    private fun searchAcrossGroups() {
        stage = "search"
        val before = rows()
        val original = ViewLibrary.load()
        val second = ProxyGroup(id = 2, name = "Review Two", userOrder = 2)
        groups.insert(listOf(second))
        dao.insert(listOf(proxy(2).copy(id = 4, groupId = 2), proxy(1).copy(id = 5, groupId = 2)))
        fun search() = config.toolbar.menu.findItem(R.id.action_search).actionView as androidx.appcompat.widget.SearchView
        fun visible(group: Long, vararg ids: Long) {
            await("search $group ${ids.toList()}") { ui {
                val a = config.getCurrentGroupFragment()?.adapter
                DataStore.selectedGroup == group && a?.searchReady == true &&
                    a.configurationIdList.toSet() == ids.toSet()
            } }
        }
        try {
            ui { config.adapter.reload() }
            await("two groups") { ui { config.adapter.groupList.size == 2 } }
            ui {
                search().isIconified = false
                listOf("No result", "1", "Demo 2").forEach { search().setQuery(it, false) }
            }
            visible(1, 2)
            tap("▾ 1/3")
            see("2 个分组中，2 组共命中 2 个节点")
            tap("Review Two · 1/2")
            visible(2, 4)
            check(ui { search().query.toString() == "Demo 2" })
            tap("复测")
            tap("核对组合")
            see("开始复测（3）")
            tap("返回"); tap("取消")
            ui { config.groupPager.setCurrentItem(0, false) }
            visible(1, 2)
            check(ViewLibrary.load() == original && server.hits.isEmpty())
            pass("跨组搜索，连续输入，跳组与复测范围独立，未写设置")
            rotate(1)
            visible(1, 2)
            check(ui { search().query.toString() == "Demo 2" })
            rotate(0)
            visible(1, 2)
            tap("加入筛选")
            see("含临时搜索 1/3 · 清除后 1/3")
            tap("套用")
            await("pinned") { ui { config.views.current(config.getCurrentGroupFragment()!!.proxyGroup).filter!!.pinned.size == 1 } }
            ui { config.clearSearch() }
            visible(1, 2)
            ui { config.groupPager.setCurrentItem(1, false) }
            visible(2, 4, 5)
            ui { config.groupPager.setCurrentItem(0, false) }
            visible(1, 2)
            ui { config.panels.libraryPanel() }
            tap("撤销本次调整")
            visible(1, 1, 2, 3)
            ui {
                search().isIconified = false
                search().setQuery("Missing", false)
            }
            visible(1)
            tap("复测"); tap("核对组合")
            see("开始复测（0）")
            check(ui { find("开始复测（0）")?.isEnabled == false })
            tap("返回"); tap("取消")
            ui { config.clearSearch() }
            visible(1, 1, 2, 3)
            check(ViewLibrary.load() == original && DataStore.selectedProxy == 1L)
            check(rows() == before && server.hits.isEmpty() && !DataStore.runningTest)
            pass("旋转保留，加入筛选，清除与撤销，零命中禁测，零 GET，节点与缓存不变")
        } finally {
            dao.deleteById(4); dao.deleteById(5); groups.deleteById(2)
            ui { config.adapter.reload() }
        }
        await("single group") { ready() && ui { config.adapter.groupList.size == 1 } }
    }

    private fun guards() {
        stage="guards"
        old(1);old(2);old(3)
        val before=rows()
        val target=checkNotNull(dao.getById(2))
        fun front(id:Long) { groups.updateGroup(checkNotNull(groups.getById(1)).copy(frontProxy=id)) }
        ui { config.manage.switch(target) }
        see("确认切换")
        front(2)
        tap("确认切换")
        check(DataStore.selectedProxy==1L && rows()==before)
        front(-1)
        ui { config.manage.switch(target) }
        see("确认切换")
        DataStore.selectedProxy=3
        tap("确认切换")
        check(DataStore.selectedProxy==3L)
        DataStore.selectedProxy=1
        ui { config.manage.open(R.id.action_connection_test_clear_results) }
        tap("分组逐站记录")
        val rule=SagerDatabase.rulesDao.createRule(RuleEntity(outbound=2))
        try {
            tap("确认清空（9 项）")
            check(rows()==before && dao.getAll().size==3)
        } finally { SagerDatabase.rulesDao.deleteById(rule) }
        var pending:PendingRemoval?=null
        ui { config.manage.single(target) { pending=it } }
        see("确认移除")
        dao.updateProxy(nested(3,2))
        tap("确认移除")
        check(pending==null && dao.getById(2)!=null)
        dao.updateProxy(proxy(3))
        ui { config.manage.single(target) { pending=it } }
        tap("确认移除")
        val controller=ui { config.manage }
        front(3)
        check(!controller.commitRemoval(checkNotNull(pending)) && dao.getById(2)!=null)
        front(-1)
        ui {
            val page=checkNotNull(config.getCurrentGroupFragment())
            val adapter=checkNotNull(page.adapter)
            config.manage.single(target) { request ->
                val index=adapter.configurationIdList.indexOf(target.id)
                check(index>=0)
                adapter.remove(index)
                page.undoManager.remove(index to request)
            }
        }
        tap("确认移除")
        tap(activity.getString(R.string.undo))
        await("undo") { ready() }
        check(dao.getById(2)!=null && rows()==before)
        pass("undo restored the pending node, original records intact")
        ui { config.manage.switch(target) }
        tap("确认切换")
        check(DataStore.selectedProxy==2L && rows()==before && !DataStore.serviceState.connected)
        ui { config.manage.open(R.id.action_connection_test_clear_results) }
        tap("分组逐站记录");tap("确认清空（9 项）")
        check(DataStore.selectedProxy==2L && rows().all { it.cells.isEmpty() } && dao.getAll().size==3)
        DataStore.selectedProxy=1
        check(server.hits.isEmpty())
        pass("switch / clear / remove stale guards + delayed removal + isolated positive actions")
    }

    private fun preview(count:Int, parallel:Int=1) {
        await("page") { ready() && !DataStore.runningTest }
        ui { config.retest.open() }
        tap("核对组合")
        see("开始复测（$count）")
        see("并发 $parallel")
        check(server.hits.isEmpty())
    }
    private fun begin(count:Int) = tap("开始复测（$count）")
    private fun completed() {
        await("finished",60000) { !DataStore.runningTest && ui { find("复测结果")!=null } }
    }
    private fun rotate(index:Int) {
        val prev=activity
        shell("wm user-rotation lock $index")
        await("rotated") { activity!==prev && activity.resources.configuration.orientation==
            (if(index==1) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT) }
    }
    private fun rotation() {
        stage="rotation"
        server.reset(1)
        preview(9)
        begin(9)
        await("first request") { server.hits.isNotEmpty() }
        rotate(1)
        server.gate.countDown()
        completed()
        check(server.hits.size==18 && server.hits.groupingBy { it }.eachCount().values.all { it==2 })
        check(rows().all { it.cells.size==3 })
        rotate(0)
        see("复测结果")
        tap("保持当前顺序")
        check(server.hits.size==18)
        pass("rotate while testing + result rotation, 9 pairs / 18 GET")
    }

    private var changedWifi=false
    private fun changeNetwork() {
        stage="network"
        server.reset(1)
        val before=rows()
        val net=checkNotNull(networkStamp())
        preview(9);begin(9)
        await("in flight") { server.hits.isNotEmpty() }
        changedWifi=true
        shell("svc wifi disable")
        await("mobile") { networkStamp()?.let { it!=net }==true }
        server.gate.countDown()
        completed()
        check(rows()==before && server.hits.size in 1..2)
        val count=server.hits.size
        val message=ui { find("已测 ")!!.text.toString() }
        check("网络已变化" in message && "未提交 9 项" in message)
        val mobile=networkStamp()
        shell("svc wifi enable")
        changedWifi=false
        await("wifi",25000) { networkStamp()?.let { it!=net && it!=mobile }==true }
        tap("返回预览")
        see("开始复测（9）")
        check(rows()==before && count==server.hits.size)
        tap("返回");tap("取消")
        pass("Wi-Fi to mobile to Wi-Fi, no late writes or restart, GET=$count")
    }

    private fun chain() {
        stage="chain"
        server.reset(13)
        groups.insert(listOf(ProxyGroup(id=2,name="Members",userOrder=2)))
        dao.addProxy(nested(41,1,2))
        dao.updateProxy(nested(3,41))
        old(3)
        val before=rows()
        preview(9)
        dao.updateProxy(nested(41,2,2))
        begin(9)
        await("stale preview") { ui { find("开始复测（")==null } }
        check(server.hits.isEmpty() && rows()==before)
        dao.updateProxy(nested(41,1,2))
        preview(9);begin(9)
        await("nested in flight",16000) { server.hits.size>=13 }
        dao.updateProxy(nested(41,2,2))
        server.gate.countDown()
        completed()
        val after=rows()
        check(before[2]==after[2] && before.take(2).zip(after).all { it.first!=it.second })
        val message=ui { find("已测 ")!!.text.toString() }
        check("代理链" in message && "未提交 3 项" in message && server.hits.size in 13..14)
        val count=server.hits.size
        tap("返回预览")
        see("开始复测（3）")
        check(server.hits.size==count)
        tap("返回");tap("取消")
        dao.updateProxy(proxy(3))
        dao.deleteById(41);groups.deleteById(2)
        pass("nested chain edited after preview and during run, kept 2 nodes, 3 pending, GET=$count")
    }

    private fun matrix() {
        val many=List(32) { TestSite("Site$it","http://127.0.0.1:18080/$it") }
        for (parallel in listOf(1,2,4,8)) {
            stage="matrix $parallel"
            server.reset(delay=30)
            DataStore.saveTestSites(many,parallel)
            old(1);old(2);old(3)
            val before=rows()
            val cap=parallel.coerceAtMost(4)
            preview(96,cap)
            tap("Site0 · ");tap("下一页")
            tap("Site1 · ");tap("下一页")
            tap("Site2 · ");tap("上一页")
            see("第 2/3 页")
            begin(93)
            completed()
            val expected=(1..3).flatMap { i -> (0..31).filter { it!=i-1 }.map { i to "/$it" } }.toSet()
            val actual=server.hits.groupingBy { it }.eachCount()
            detail="counts "+server.hits.size+" peak "+server.peak.get()
            check(actual.keys==expected && actual.values.all { it==2 } && server.peak.get() in 1..cap)
            val after=rows()
            for(i in 0..2) for(j in many.indices) {
                val key=many[j].identity
                check((before[i].cells[key]==after[i].cells[key])==(i==j))
            }
            tap("保持当前顺序")
            pass("32 sites x 3, pages 1/2/3/2, 93 pairs / 186 GET, limit=$parallel peak="+server.peak.get())
        }
        DataStore.saveTestSites(sites,1)
    }

    private fun service() {
        stage="service"
        server.reset(1)
        DataStore.saveTestSites(sites,1)
        await("stopped") { DataStore.serviceState==io.nekohasekai.sagernet.bg.BaseService.State.Stopped }
        ui { activity.toggleConnection() }
        await("connected") { DataStore.serviceState.connected && ui { activity.siteTests.report.value!=null } }
        ui { activity.testConnection() }
        await("panel in flight") { server.hits.isNotEmpty() }
        rotate(1)
        server.gate.countDown()
        await("panel finished") { !DataStore.runningTest }
        check(server.hits.size==6 && sites.all {
            val h=history(1,SiteSource.PANEL).cells[it.identity]
            h!=null && h.version==SiteStore.routeVersion(1) && h.time>1234 && h.ms>=0
        })
        rotate(0)
        pass("panel rotation, 3 sites / 6 GET")
        val before=history(1,SiteSource.PANEL)
        val group=rows()
        server.reset(1)
        ui { activity.displayFragmentWithId(R.id.nav_tools) }
        tap("网络诊断")
        tap("One");tap("Two");tap("预览")
        check(server.hits.isEmpty())
        tap("开始诊断")
        await("diagnostics in flight") { server.hits.isNotEmpty() }
        rotate(1)
        server.gate.countDown()
        see("完成 2/2")
        check(server.hits.size==4 && group==rows() && before==history(1,SiteSource.PANEL))
        tap("关闭")
        rotate(0)
        pass("diagnostics rotation, 2 sites / 4 GET, both caches intact")
        server.reset(3)
        tap("网络诊断");tap("One");tap("Two");tap("Three");tap("预览");tap("开始诊断")
        await("second site in flight") { server.hits.size>=3 }
        SagerNet.stopService()
        await("service stopped") { !DataStore.serviceState.connected }
        server.gate.countDown()
        see("已中断 · 完成 1/3")
        see("Two · 默认出站 · 已中断")
        see("Three · 默认出站 · 未执行")
        val count=server.hits.size
        check(count in 3..4 && group==rows() && before==history(1,SiteSource.PANEL))
        tap("返回预览")
        see("已带回未完成")
        check(server.hits.size==count)
        tap("取消")
        pass("service stopped, 1 complete + 2 pending, no fallback or cache change")
    }

    private fun direct() {
        stage="direct"
        if (ui { find("网络诊断")==null }) ui { activity.displayFragmentWithId(R.id.nav_tools) }
        val before=rows()
        val panel=history(1,SiteSource.PANEL)
        val net=checkNotNull(networkStamp())
        server.reset(1)
        server.direct().use {
            tap("网络诊断");tap("One");tap("Two");tap("本次直连对照");tap("预览")
            see("共 2 项")
            check(server.hits.isEmpty())
            tap("开始诊断")
            await("direct in flight") { server.hits.isNotEmpty() }
            changedWifi=true
            shell("svc wifi disable")
            await("mobile") { networkStamp()?.let { it!=net }==true }
            server.gate.countDown()
            see("已中断 · 完成 0/2")
            see("Two · 本次直连对照 · 未执行")
            val mobile=networkStamp()
            shell("svc wifi enable")
            changedWifi=false
            await("wifi",25000) { networkStamp()?.let { it!=mobile && it!=net }==true }
            tap("返回预览")
            see("已带回未完成")
            check(ui { !(find("本次直连对照") as android.widget.CompoundButton).isChecked })
            check(server.hits.toList()==listOf(0 to "/0") && before==rows() && history(1,SiteSource.PANEL)==panel)
            tap("取消")
            pass("direct interrupted by mobile network, 1 GET, no fallback, no renewed consent")
        }
    }
}
