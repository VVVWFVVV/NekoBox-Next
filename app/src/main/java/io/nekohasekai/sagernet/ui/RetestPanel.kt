package io.nekohasekai.sagernet.ui

import androidx.lifecycle.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.bg.proto.SiteBatch
import io.nekohasekai.sagernet.bg.proto.UrlTest
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.ktx.snackbar
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

internal data class RetestRetry(val binding: String, val pairs: Set<TestPair>, val parallel: Int) {
    fun available(ids: Set<Long>, targets: List<String>) = pairs.filterTo(mutableSetOf()) {
        it.id in ids && it.target in targets
    }
}

internal data class RetestProgress(
    val group: Long, val total: Int, val done: Int = 0, val saved: Int = 0,
    val skipped: Int = 0, val finished: Boolean = false, val stopped: Boolean = false,
    val reason: String = "", val retry: RetestRetry? = null
) {
    val text get() = buildString {
        append("已测 $done/$total · 已提交 $saved 个节点")
        if (!finished) append("\n待完成 ${(total - done).coerceAtLeast(0)} 项 · 异常或失效 $skipped 个节点")
        if (stopped) append("\n已手动停止")
        if (reason.isNotBlank()) append("\n$reason")
        if (retry != null) append("\n未提交 ${retry.pairs.size} 项（$skipped 个节点），保留原记录。")
    }
}

internal class RetestModel : ViewModel() {
    val status = MutableLiveData<RetestProgress?>()
    private var job: Job? = null
    var minimized = false
    fun stop() = job?.cancel()

    fun start(table: SiteTable, plans: List<NodePlan>, parallel: Int) {
        if (DataStore.runningTest || plans.isEmpty()) return
        val queue = ConcurrentLinkedQueue(plans)
        val batch = UrlTest(table.columns,parallel)
        val binding = table.group.bindingKey()
        val full = plans.size == table.rows.size && plans.all { it.selected.size == it.targets.size }
        val initial = RetestProgress(table.group.id,plans.sumOf { it.selected.size })
        val done = AtomicInteger()
        val saved = ConcurrentHashMap.newKeySet<Long>()
        val failures = ConcurrentHashMap<Long,String>()
        fun snapshot() = initial.copy(done=done.get(),skipped=failures.size,saved=saved.size)
        fun reason(plan: NodePlan): String = when {
            networkStamp() != plan.network -> "网络已变化或断开"
            DataStore.testSites().map { it.identity } != plan.targets -> "网站已变化"
            SiteStore.live(plan.id, SiteSource.GROUP, plan.selected)?.second != plan -> "节点、代理链或原记录已变化"
            else -> "测试实例或插件异常"
        }
        minimized = false
        DataStore.runningTest = true
        job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                coroutineScope {
                    repeat(minOf(batch.parallelism,plans.size)) {
                        launch(Dispatchers.IO) {
                            while (isActive) {
                                val plan = queue.poll() ?: break
                                val success = try {
                                    batch.doTest(plan,full) { done.incrementAndGet(); status.postValue(snapshot()) }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    false
                                }
                                if (success) saved.add(plan.id) else {
                                    failures[plan.id] = runCatching { reason(plan) }.getOrDefault("依赖无法核实")
                                    if (networkStamp() != plan.network) break
                                }
                                status.postValue(snapshot())
                            }
                        }
                    }
                }
            } finally {
                val pending = plans.filterNot { it.id in saved }
                val retry = if (pending.isEmpty()) null else RetestRetry(binding,
                    pending.flatMap { plan -> plan.selected.map { TestPair(plan.id,it) } }.toSet(), batch.parallelism)
                DataStore.runningTest = false
                status.postValue(snapshot().copy(finished=true,stopped=!isActive,skipped=pending.size,
                    reason=failures.values.toSortedSet().joinToString("、"),retry=retry))
            }
        }
        status.value = initial
        job?.start()
    }
}

internal class RetestPanel(private val host: ConfigurationFragment, private val model: RetestModel) {
    private val activity get() = host.requireActivity() as MainActivity
    private var progress: androidx.appcompat.app.AlertDialog? = null
    private fun sheet(title:String) = ActionSheet(activity,title).bind(host)
    private var completed: androidx.appcompat.app.AlertDialog? = null
    private var loading: Job? = null
    private val busy get() = DataStore.runningTest || activity.siteTests.report.value?.running == true
    fun attach() {
        host.viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) { progress?.dismiss(); progress = null; completed?.dismiss(); completed = null }
        })
        model.status.observe(host.viewLifecycleOwner) { p ->
            if (p == null) return@observe
            if (p.finished) {
                progress?.dismiss()
                progress = null
                host.refreshCards(p.group)
                if (!model.minimized) result(p) else host.snackbar("复测结束 · 点复测查看结果").show()
            } else if (!model.minimized) {
                if (progress == null) progress = MaterialAlertDialogBuilder(activity)
                    .setTitle("选择性复测").setMessage(p.text).setCancelable(false)
                    .setNegativeButton("停止") { _,_ -> model.stop() }
                    .setPositiveButton("最小化") { _,_ -> model.minimized = true; progress = null }.show()
                progress?.setMessage(p.text)
            }
        }
    }
    private fun result(p: RetestProgress) {
        if (completed?.isShowing == true || !host.isAdded) return
        fun close() { if (model.status.value === p) model.status.value = null }
        completed = MaterialAlertDialogBuilder(activity).setTitle("复测结果")
            .setMessage(p.text + "\n仅更新本机测量，不切换或清理。")
            .setOnCancelListener { close() }
            .setNegativeButton("保持当前顺序") { _,_ -> close() }
            .setPositiveButton("更新排名") { _,_ -> close(); host.reloadGroup(p.group) }
            .apply {
                p.retry?.let { retry ->
                    setNeutralButton("返回预览") { _,_ ->
                        if (host.getCurrentGroupFragment()?.proxyGroup?.bindingKey() != retry.binding || busy) {
                            model.minimized = true
                            host.snackbar("请先回到原组并结束其他测试，再点复测查看未完成项").show()
                        } else if (host.getCurrentGroupFragment()?.adapter?.searchReady != true) {
                            model.minimized = true
                            host.snackbar("筛选结果正在更新，请稍后点复测查看未完成项").show()
                        } else {
                            close()
                            open(retry=retry)
                        }
                    }
                }
            }.show()
    }

    fun open(one: Long? = null, target: String? = null, restored: EditorDraft? = null,
             retry: RetestRetry? = null) {
        if (loading?.isActive == true) return
        model.status.value?.let { p ->
            model.minimized = false
            if (p.finished) result(p) else model.status.value = p
            return
        }
        if (busy) { host.snackbar("已有测试进行中").show(); return }
        val page = host.getCurrentGroupFragment() ?: return
        val group = page.proxyGroup
        if (page.adapter?.searchReady != true) {
            host.snackbar("正在更新筛选结果，请稍后再核对").show()
            return
        }
        val visible = page.adapter?.configurationIdList?.toSet() ?: return
        val query = host.views.query
        val current = DataStore.selectedProxy
        val view = host.views.current(group)
        val order = view.order!!
        val pref = view.retest!!
        val binding = group.bindingKey()
        loading = host.viewLifecycleOwner.lifecycleScope.launch {
        val (table, revision) = withContext(Dispatchers.IO) {
            val table = SiteTable.load(group,SiteSource.GROUP,order.policy)
            table to listOf(table.stamp(),table.network,visible,current,view,query).toString().siteDigest()
        }
        if (busy || host.getCurrentGroupFragment()?.proxyGroup?.bindingKey() != binding ||
            host.views.query != query || page.adapter?.searchReady != true ||
            page.adapter?.configurationIdList?.toSet() != visible) return@launch
        val d = restored ?: EditorDraft("retest",binding,table.columns.targets)
        if (retry != null) {
            if (binding != retry.binding) {
                host.snackbar("原组已变化，请回到原组重新选择").show()
                return@launch
            }
            val valid = retry.available(table.rows.map { it.entity.id }.toSet(),table.columns.targets)
            if (valid.isEmpty()) {
                host.snackbar("未完成项已失效，请重新选择节点和网站").show()
                return@launch
            }
            d.retry = retry
            d.manual = valid.map { it.id }.toSet()
            d.review = true
        }
        val resume = d.retry
        d.node=one
        d.target=target
        if (d.stamp!=null && d.stamp!=revision) {
            host.snackbar("复测范围或结果已变，请重新核对").show()
            return@launch
        }
        d.stamp=revision
        val labels = table.columns.labels
        val keys = table.columns.targets
        val sheet = sheet("选择性复测")
        val scope = sheet.select("节点范围",listOf("当前筛选（${visible.size} 个）","当前组全部（${table.rows.size} 个）",
            "仅当前节点","手选可见节点"),if (one != null || resume != null) 3 else pref.scope)
        val manual = mutableSetOf<Long>()
        val selectable = if (resume == null) visible else visible + d.manual
        if (restored != null || resume != null) manual.addAll(d.manual.intersect(selectable))
        else if (one != null && one in visible) manual += one
        val available = table.rows.filter { it.entity.id in selectable }
        val names = available.map { it.entity.displayName() }.toTypedArray()
        val choose = sheet.button("手选节点（${manual.size}）") {}
        choose.setOnClickListener {
            val checked = BooleanArray(names.size) { available[it].entity.id in manual }
            MaterialAlertDialogBuilder(activity).setTitle(if (resume == null) "仅限当前可见节点" else "可见节点及原未完成节点")
                .setMultiChoiceItems(names,checked) { _,i,on -> checked[i] = on }
                .setNeutralButton("全选可见") { _,_ ->
                    manual.clear(); manual.addAll(visible); scope.setSelection(3)
                    choose.text = "手选节点（${manual.size}）"
                }
                .setPositiveButton("使用") { _,_ ->
                    manual.clear()
                    available.forEachIndexed { i,r -> if (checked[i]) manual += r.entity.id }
                    scope.setSelection(3); choose.text = "手选节点（${manual.size}）"
                }.setNegativeButton("取消",null).show()
        }
        val defaults = resume?.pairs?.map { it.target } ?: if (target != null) listOf(target) else pref.sites(order,keys)
        sheet.label("网站 · 分组 URL Test",true)
        if (defaults == null) sheet.label("原引用失效，请重新勾选。")
        val sites = keys.mapIndexed { i,k -> sheet.check(labels[i],defaults?.contains(k) == true) }
        sheet.button("沿用排序网站") {
            if (order.ranking(keys) == null) sheet.hint("请先选择有效的多站或指定站排序")
            else sites.forEachIndexed { i,box -> box.isChecked = order.targets.isEmpty() || keys[i] in order.targets }
        }
        sheet.label("状态取并集 · 全部留空表示不限",true)
        val states = SiteState.entries.associateWith { sheet.check(it.label,one == null && resume == null && it.name in pref.states) }
        val over = sheet.field("延迟超过（毫秒，可留空）",if (one != null || resume != null) "" else pref.over?.toString().orEmpty(),true)
        fun preset(set: Set<SiteState>) {
            states.forEach { (state,box) -> box.isChecked = state in set }
            over.setText("")
        }
        sheet.button("只测失败和超时") { preset(setOf(SiteState.TIMEOUT,SiteState.FAILED)) }
        sheet.button("只补缺项 · 未测、过期、旧记录、配置或网络变化") {
            preset(SiteState.entries.drop(3).toSet())
        }
        val cap = DataStore.connectionTestConcurrent.coerceIn(1,SiteBatch.MAX_PARALLEL)
        val parallel = sheet.select("并发上限",(1..cap).map(Int::toString),
            if (resume != null) minOf(cap,resume.parallel)-1 else if (pref.parallel == 0) cap-1 else minOf(cap,pref.parallel)-1)
        sheet.action("取消",false,sheet::close)
        sheet.retain(host,host.editors,d,false,onSave={ d.manual=manual.toSet() })
        val reviewButton = sheet.action("核对组合") {
            val threshold = try { over.number() } catch (_: IllegalArgumentException) { return@action }
            val ids = when (scope.selectedItemPosition) {
                0 -> visible
                1 -> table.rows.map { it.entity.id }.toSet()
                2 -> setOf(current)
                else -> manual.intersect(selectable)
            }
            val requested = TestScope(ids, keys.filterIndexed { i,_ -> sites[i].isChecked }.toSet(),
                states.filterValues { it.isChecked }.keys,threshold)
            if (requested.targets.isEmpty()) { sheet.hint("至少选择一个网站"); return@action }
            val plans = table.plans(requested)
            val limit = parallel.selectedItemPosition + 1
            val preview = this@RetestPanel.sheet("核对复测范围")
            val summary = preview.label("",true)
            preview.label("并发 $limit · 每项共用 3 秒，最多两次 GET。批测可能使用直连 DNS。\n仅提交测完的节点。复测状态来自分组 URL Test。")
            if (table.network == null) preview.label("当前网络不可确认，无法开始。")
            val invalid = table.rows.count { it.entity.id in ids && it.version == null }
            if (invalid > 0) preview.label("排除 $invalid 个依赖缺失或异常的节点。")
            val notChosen=table.rows.count { it.entity.id !in ids }
            val filtered=table.rows.count { it.entity.id in ids && it.version!=null && requested.select(it.entity.id,it.readings).isEmpty() }
            if(notChosen+filtered>0) preview.label("范围外 $notChosen 个节点 · 状态或网站不匹配 $filtered 个节点")
            if (plans.isEmpty()) preview.label("没有可测组合，请返回调整节点、站点或状态。")
            val all = plans.flatMap { plan -> plan.selected.map { TestPair(plan.id,it) } }
            if (resume != null && d.review) {
                preview.label("仅预选原未提交项 · 原 ${resume.pairs.size} 项，当前可核对 ${all.count { it in resume.pairs }} 项。")
                if (restored == null) d.excluded = all.toSet() - resume.pairs
            }
            val selected = all.toMutableSet().apply { removeAll(d.excluded) }
            val excluded = d.excluded.toMutableSet()
            val perNode = selected.groupingBy { it.id }.eachCount().toMutableMap()
            val perSite = selected.groupingBy { it.target }.eachCount().toMutableMap()
            fun <K> adjust(counts: MutableMap<K,Int>, key: K, delta: Int) {
                val next=(counts[key] ?: 0)+delta
                if (next<=0) counts.remove(key) else counts[key]=next
            }
            d.review=true
            preview.action("返回",false) { preview.dialog.cancel() }
            var checking=false
            val start = preview.action("开始复测") {
                if (busy || checking || selected.isEmpty()) return@action
                checking=true
                val scopeNow=requested.copy(excluded=excluded.toSet())
                host.viewLifecycleOwner.lifecycleScope.launch {
                    val verified = withContext(Dispatchers.IO) {
                        val g=SagerDatabase.groupDao.getById(group.id) ?: return@withContext null
                        val fresh=SiteTable.load(g,SiteSource.GROUP,order.policy)
                        if (g.bindingKey()!=binding || fresh.stamp()!=table.stamp() ||
                            fresh.plans(requested)!=plans || fresh.columns.sites!=table.columns.sites) null
                        else fresh to fresh.plans(scopeNow)
                    }
                    checking=false
                    if (!preview.dialog.isShowing || !sheet.dialog.isShowing) return@launch
                    if (verified==null || busy || DataStore.selectedProxy!=current || host.views.query != query ||
                        host.getCurrentGroupFragment()?.adapter?.searchReady != true ||
                        DataStore.selectedGroup!=group.id || host.getCurrentGroupFragment()?.adapter?.configurationIdList?.toSet()!=visible ||
                        DataStore.connectionTestConcurrent.coerceIn(1,4)<limit || host.views.current(verified.first.group)!=view ||
                        verified.first.network!=networkStamp() || scopeNow.excluded != excluded) {
                        preview.close(); sheet.close()
                        host.snackbar("节点、结果、网络或选择已变，请重新核对").show()
                        return@launch
                    }
                    preview.close(); sheet.close()
                    model.start(verified.first,verified.second,limit)
                }
            }
            fun update() {
                summary.text = "${perNode.size} 个节点 · ${perSite.size} 个站点 · ${selected.size} 项"
                start.text = "开始复测（${selected.size}）"
                start.isEnabled = selected.isNotEmpty()
            }
            val byId = table.rows.associateBy { it.entity.id }
            val offset=preview.body.childCount
            val pages=((all.size+31)/32).coerceAtLeast(1)
            fun display(index:Int) {
                d.page=index.coerceIn(0,pages-1)
                preview.clearBodyAfter(offset)
                if (pages>1) {
                    preview.label("第 ${d.page+1}/$pages 页 · 跨页保留选择")
                    if(d.page>0) preview.button("上一页") { display(d.page-1) }
                    if(d.page+1<pages) preview.button("下一页") { display(d.page+1) }
                }
                var last:Long?=null
                all.subList(d.page*32,minOf(all.size,d.page*32+32)).forEach { pair ->
                    val row=byId.getValue(pair.id)
                    if(last!=pair.id) preview.label(row.entity.displayName(),true)
                    last=pair.id
                    val key=pair.target
                    preview.check("${labels[keys.indexOf(key)]} · ${row.readings.getValue(key).state.label}",pair in selected)
                        .setOnCheckedChangeListener { _,on ->
                            if (on) { selected.add(pair);excluded.remove(pair) }
                            else { selected.remove(pair);excluded.add(pair) }
                            d.excluded=excluded
                            adjust(perNode,pair.id,if(on) 1 else -1)
                            adjust(perSite,pair.target,if(on) 1 else -1)
                            update()
                        }
                }
                preview.top()
            }
            display(d.page)
            preview.dialog.setOnCancelListener { d.review=false; d.retry=null; d.excluded=emptySet(); d.page=0 }
            update()
            preview.show()
        }
        sheet.show()
        if (d.review) reviewButton.performClick() // 只重建本地核对页，开始按钮不复用
        }
    }
}
