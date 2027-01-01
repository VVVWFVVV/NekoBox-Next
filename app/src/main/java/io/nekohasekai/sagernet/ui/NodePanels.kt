package io.nekohasekai.sagernet.ui

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import android.view.DragEvent
import android.widget.Button
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.ktx.snackbar
import io.nekohasekai.sagernet.ui.appearance.px
import java.text.DateFormat
import java.util.Date

internal class NodePanels(private val host: ConfigurationFragment, private val bar: LinearLayout) {
    private val context get() = host.requireContext()
    private val session get() = host.views
    private val page get() = host.getCurrentGroupFragment()
    private val group get() = page?.proxyGroup ?: DataStore.currentGroup()
    private val library get() = session.library
    private val current get() = session.current(group)
    private val buttons = listOf("视图","筛选","排序","复测")
    private fun refresh() {
        host.adapter.groupFragments.values.toList().forEach { it.adapter?.reloadProfiles() }
        render()
    }
    private fun sheet(title: String) = ActionSheet(context,title).bind(host)
    private fun draft(kind: String) = EditorDraft(kind,group.bindingKey(),DataStore.testSites().map { it.identity })

    fun restore(g: ProxyGroup) {
        val memory = host.editors
        val d = memory.pending ?: return
        if (!host.isResumed || page?.proxyGroup?.id != g.id || g.id != DataStore.selectedGroup) return
        memory.pending = null
        if (d.binding != g.bindingKey() || d.sites != DataStore.testSites().map { it.identity }) {
            host.snackbar("分组或网站已改变，请重新选择").show()
            return
        }
        when (d.kind) {
            "filter" -> editFilter(d)
            "order" -> editOrder(d)
            "range" -> editRetest(d)
            "save" -> saveView(d.parts,d.old,d)
            "preview" -> preview(d.parts,d.label,d)
            "toolbar" -> toolbar(d)
            "retest" -> host.retest.open(d.node,d.target,d)
        }
    }

    private fun locate(g: ProxyGroup) {
        if (!session.locate.add(g.id)) session.locate.remove(g.id)
        page?.adapter?.reloadProfiles()
    }

    fun render() {
        if (host.view == null || host.select) return
        val adapter = page?.adapter ?: return
        val g = group
        val strip = host.requireView().findViewById<LinearLayout>(R.id.node_search_summary)
        val n = adapter.configurationIdList.size
        val total = adapter.configurationList.size
        val key = g.bindingKey()
        val hidden = DataStore.selectedProxy in adapter.configurationList && DataStore.selectedProxy !in adapter.configurationIdList
        val name = if (g.id in session.locate) "返回" else if (hidden) "定位" else
            session.names[key] ?: if (key in session.temporary) "已调整" else "视图"
        val summary = "$name · $n/$total · ${current.order!!.label}" +
            if (key in session.frozen) " · 排名待更新" else ""
        fun open(i:Int) {
            when (i) {
                0 -> if (hidden || g.id in session.locate) {
                    locate(g)
                } else libraryPanel()
                1 -> editFilter()
                2 -> editOrder()
                3 -> host.retest.open()
            }
        }
        if ((host.activity as? MainActivity)?.appearance?.glass==true) {
            bar.background = io.nekohasekai.sagernet.ui.appearance.NextSurface(bar,20)
        }
        bar.removeAllViews()
        bar.visibility = View.VISIBLE
        fun item(title:String,weight:Float=1f, container:LinearLayout=bar, hint:String?=null, click:()->Unit) {
            container.addView(TextView(context).apply {
                text=title
                textSize=14f
                gravity=Gravity.CENTER
                isSingleLine=true
                ellipsize=TextUtils.TruncateAt.END
                contentDescription = hint ?: if (title==name || title==summary) summary + if (hidden) "，当前节点已隐藏，点按定位" else "" else title
                isFocusable=true
                val out = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground,out,true)
                setBackgroundResource(out.resourceId)
                minimumHeight=px(48)
                setOnClickListener { click() }
            },LinearLayout.LayoutParams(0,-2,weight))
        }
        strip.removeAllViews()
        strip.visibility = View.GONE
        if (adapter.searchReady && (session.query.isNotBlank() || n == 0 && total > 0)) {
            strip.visibility = View.VISIBLE
            if ((host.activity as? MainActivity)?.appearance?.glass == true) {
                strip.background = io.nekohasekai.sagernet.ui.appearance.NextSurface(strip, 20)
            }
            if (session.query.isNotBlank()) {
                val count = if (g.id in session.locate) "定位中" else "$n/$total"
                item("▾ $count · ${g.displayName()}", 1.75f, strip,
                    "查看各组命中数，${g.displayName()}，$count") { searchGroups() }
                item("加入筛选", 1.25f, strip) { addSearch() }
                item("清除", .85f, strip, "清除临时搜索，保留筛选") { host.clearSearch() }
            } else {
                item("没有匹配的节点", 1.55f, strip, "没有匹配的节点，查看生效条件") { libraryPanel() }
                item("调整筛选", 1f, strip) { editFilter() }
                item("清空筛选", 1f, strip) { preview(ViewParts(filter = NodeFilter())) }
            }
        }
        if (session.collapsed) {
            item(summary) { session.collapsed=false; render() }
        } else {
            val width = if (bar.width > 0) bar.width / bar.resources.displayMetrics.density
                else bar.resources.configuration.screenWidthDp - 28f
            val slots = (width / (56 * bar.resources.configuration.fontScale.coerceAtLeast(1f))).toInt().coerceIn(3,6)
            val all = library.buttons
            val priority = if (hidden || g.id in session.locate || 0 in all && all.size+1 > slots)
                listOf(0) + (all - 0) else all
            val shown = if (priority.size+1 <= slots) priority else priority.take(slots-2)
            shown.forEach { i ->
                item(if (i==0) name else buttons[i],if (i==0) 1.35f else 1f) { open(i) }
            }
            if (!shown.containsAll(all) || all.isEmpty()) item("更多") { libraryPanel() }
            item("收起") { session.collapsed=true; render() }
        }
    }

    private fun addSearch() {
        val f = current.filter!!
        val next = f.withSearch(session.query)
        if (next == f) {
            host.snackbar(if (f.search(session.query).valid()) "此搜索已在筛选中" else "请输入有效的搜索词").show()
            return
        }
        preview(ViewParts(filter = next))
    }

    /** 只在用户点开时读取本地快照。跳转仅切页，节点和复测选择互不合并。 */
    private fun searchGroups() {
        val query = session.query
        val s = sheet("各组搜索结果")
        s.label("「$query」· 与各组的筛选取交集。点分组只跳转到该页。")
        val progress = s.label("正在计算本地命中数…", true)
        val groups = host.adapter.groupList.map { g -> Triple(g, g.bindingKey(), session.current(g)) }
        val rows = groups.map { (g, key, _) ->
            s.button(g.displayName()) {
                val index = host.adapter.groupList.indexOfFirst { it.bindingKey() == key }
                if (index < 0 || session.query != query) {
                    s.hint("分组或搜索词已变化，请重新查看")
                } else {
                    session.locate.remove(g.id)
                    host.groupPager.setCurrentItem(index, false)
                    host.adapter.groupFragments[g.id]?.adapter?.searchChanged()
                }
                s.close()
            }.apply { isEnabled = false }
        }
        s.action("关闭", false, s::close)
        s.show()
        val job = host.viewLifecycleOwner.lifecycleScope.launch {
            var total = 0
            var matched = 0
            for ((index, entry) in groups.withIndex()) {
                val (g, _, parts) = entry
                val order = parts.order!!
                val filter = parts.filter!!
                val (hits, size, valid) = withContext(Dispatchers.IO) {
                    val table = SiteTable.load(g, order.source, order.policy)
                    val matches = filter.matcher(query, System.currentTimeMillis())
                    Triple(table.rows.count(matches), table.rows.size, filter.validTargets(table.columns.targets))
                }
                if (!s.dialog.isShowing) return@launch
                total += hits
                if (hits > 0) matched++
                rows[index].text = "${g.displayName()} · $hits/$size\n" +
                    if (valid) filter.search(query).options() else "筛选网站已失效，请重新选择"
                rows[index].isEnabled = true
            }
            progress.text = "${groups.size} 个分组中，$matched 组共命中 $total 个节点"
        }
        s.onDismiss = { job.cancel() }
    }

    private fun description(parts: ViewParts): String = buildList {
        parts.filter?.let { root ->
            val sites = DataStore.testSites()
            val labels = sites.displayLabels()
            val groups = (listOf(root)+root.groups).mapNotNull { f ->
                val items = listOfNotNull(
                    f.names.takeIf(String::isNotBlank)?.let { "名称 $it" },
                    f.protocols.takeIf(String::isNotBlank)?.let { "协议 $it" },
                    f.address.takeIf(String::isNotBlank)?.let { "地址 $it" },
                    f.count?.let { "可达 ≥ $it" },f.percent?.let { "≥ $it%" },f.maxMs?.let { "≤ $it ms" },
                    f.ageMinutes?.let { "$it 分钟内" },f.status.takeIf { it.isNotEmpty() }?.joinToString { SiteState.valueOf(it).label }
                )
                if (items.isEmpty()) null else buildString {
                    append(if(f.any) "任一" else "全部")
                    append("（"+items.joinToString("、")+"）")
                    if (f.target.isNotEmpty()) append(" · "+(labels.getOrNull(sites.indexOfFirst { it.identity==f.target }) ?: "站点失效"))
                    else if (f.allSites) append(" · 所有站")
                    if(f.includeUnknown) append(" · 含未知")
                    if(f.mode!=0) append(if(f.mode==1) " · 前缀" else " · 精确")
                    if(f.caseSensitive) append(" · 区分大小写")
                }
            }
            add("筛选 · "+groups.joinToString(if(root.anyGroup) " 或 " else " 且 ").ifEmpty { "不限" })
            (listOf(root)+root.groups).filter { it.exclude.isNotBlank() }.forEach { add("总是排除 ${it.exclude}") }
            root.pinned.forEach { add("还须匹配「${it.text}」· ${it.options()}") }
            if (root.fields != listOf(0,1,2) || root.mode != 0 || root.caseSensitive || root.allWords) {
                add("临时搜索方式 · ${root.search("").options()}")
            }
        }
        parts.order?.let { add("排序 · ${it.label} · ${it.source.label} · " +
            if (it.targets.isEmpty()) "跟随全部" else "固定 ${it.targets.size} 站") }
        parts.retest?.let { add("复测 · ${listOf("当前筛选","当前组全部","仅当前节点")[it.scope]} · " +
            if (it.useOrder) "沿用排序网站" else if (it.targets.isEmpty()) "跟随全部" else "固定 ${it.targets.size} 站") }
    }.joinToString("\n")

    fun libraryPanel() {
        val g = group
        val key = g.bindingKey()
        val s = sheet("视图与预设")
        val parts = current
        val local = library.groups[key] ?: ViewParts()
        s.label("${g.displayName()} · ${page?.adapter?.configurationIdList?.size ?: 0} 个可见节点",true)
        s.label(description(parts))
        s.label(partLabels.mapIndexed { i,title -> title + " · " + when (i) {
            in session.temporary[key]?.indices.orEmpty() -> "本次"
            in local.indices -> "本组"
            else -> if (i == 1 && g.order in 1..2) "原分组设置" else if (i in library.global.indices) "全局" else "兼容默认"
        }}.joinToString("　"))
        fun option(text:String,fn:()->Unit) { s.button(text) { s.close(); fn() } }
        session.names[key]?.let { s.label("本次快照 · $it") }
        val list = page?.adapter
        if (g.id in session.locate) option("返回原筛选") { locate(g) }
        else if (list != null && DataStore.selectedProxy in list.configurationList &&
            DataStore.selectedProxy !in list.configurationIdList) option("当前节点已隐藏 · 定位") { locate(g) }
        if (list?.canMove == false) s.label("显示全组并恢复原始排序后可拖动")
        if (key in session.frozen) option("更新排名") { host.reloadGroup(g.id) }
        if (list?.configurationIdList?.isEmpty()==true) {
            val reduced = parts.filter!!.removeLast()
            if (reduced != parts.filter) option("移除最后一个条件") { preview(ViewParts(filter=reduced)) }
            option("清空筛选 · 保留临时搜索") { preview(ViewParts(filter=NodeFilter())) }
        }
        if (session.query.isNotBlank()) {
            s.label("临时搜索「${session.query}」· ${parts.filter!!.search(session.query).options()}")
            option("查看各组搜索结果") { searchGroups() }
            option("把临时搜索加入筛选") { addSearch() }
            option("清除临时搜索 · 保留筛选") { host.clearSearch() }
        }
        val bound=host.adapter.groupList.map { it.bindingKey() }.toSet()
        library.groups.filterKeys { it !in bound }.entries.forEachIndexed { i,entry ->
            if (entry.value.indices.isNotEmpty()) option("待重新绑定的组偏好 " + (i+1)) { preview(entry.value) }
        }
        option("新建视图 · 组合当前条件或已有预设") { saveView(parts) }
        option("编辑筛选") { editFilter() }
        option("编辑排序和卡片") { editOrder() }
        option("设置复测范围") { editRetest() }
        option("预览复测") { host.retest.open() }
        if (key in session.temporary) option("撤销本次调整") {
            session.undo(key)
            session.locate.remove(g.id); refresh()
        }
        if (local.indices.isNotEmpty() || g.order in 1..2) option("逐项恢复继承") { inherit(false) }
        option("恢复全局出厂默认") { inherit(true) }
        s.label("命名预设和组合视图",true)
        val find = if (library.views.isNotEmpty()) s.field("按名称查找视图或预设") else null
        val empty = s.label(if (find == null) "暂未保存视图" else "没有匹配的视图").apply {
            if (find != null) visibility = View.GONE
        }
        val viewRows = library.views.map { v ->
            v to s.button(v.name + if (v.groups.isNotEmpty() && key !in v.groups) " · 需绑定分组" else "") {
                s.close()
                val menu = sheet(v.name)
                menu.label(description(v.parts))
                if (v.groups.isEmpty() || key in v.groups) menu.button("预览套用") { menu.close(); preview(v.parts,v.name) }
                menu.button("改名、更新快照或重新绑定") { menu.close(); saveView(v.parts,v) }
                menu.button("复制") { menu.close(); saveView(v.parts) }
                menu.button("置顶") { session.save(library.copy(views=listOf(v)+(library.views-v))); menu.close(); libraryPanel() }
                menu.button("下移") {
                    val next=library.views.toMutableList()
                    val pos=next.indexOf(v)
                    if(pos in 0 until next.lastIndex) java.util.Collections.swap(next,pos,pos+1)
                    session.save(library.copy(views=next)); menu.close(); libraryPanel()
                }
                menu.button("删除预设") {
                    MaterialAlertDialogBuilder(context).setTitle("删除「${v.name}」？")
                        .setMessage("只删除此快照，当前条件、节点和测试结果保留。")
                        .setPositiveButton("确认删除") { _,_ -> session.save(library.copy(views=library.views-v)); menu.close() }
                        .setNegativeButton("取消",null).show()
                }
                menu.action("返回",false,menu::close);menu.show()
            }
        }
        find?.doAfterTextChanged { text ->
            val query = text.toString().trim()
            viewRows.forEach { (v, button) ->
                button.visibility = if (v.name.contains(query, ignoreCase = true)) View.VISIBLE else View.GONE
            }
            empty.visibility = if (viewRows.none { it.second.visibility == View.VISIBLE }) View.VISIBLE else View.GONE
        }
        option("编辑工具条") { toolbar() }
        s.action("关闭",false,s::close);s.show()
    }

    private fun inherit(global:Boolean) {
        val g=group
        val key=g.bindingKey()
        val local=library.groups[key] ?: ViewParts()
        val s=sheet(if (global) "恢复全局出厂默认" else "恢复本组继承")
        s.label(if(global) "仅重置勾选的全局偏好，保留本组覆盖、命名预设和记录。" else
            "撤销勾选项的本组与临时覆盖，改用以下默认值。")
        s.label(description(ViewParts().resolve(g.copy(order=0),if(global) ViewParts() else library.global,ViewParts())))
        val boxes=partLabels.map { s.check(it) }
        s.action("取消",false,s::close)
        s.action("确认恢复") {
            val keep=boxes.indices.filterNot { boxes[it].isChecked }
            if(keep.size==3) return@action
            if (global) session.save(library.copy(global=library.global.only(keep))) else {
                if (1 !in keep && g.order!=0) {
                    SagerDatabase.groupDao.setLegacyOrder(g.id,0)
                    g.order=0
                }
                session.save(library.copy(groups=library.groups+(key to local.only(keep))))
                session.temporary[key]?.only(keep)?.let { session.temporary[key]=it }
                if (session.temporary[key]?.indices.isNullOrEmpty()) session.temporary.remove(key)
                session.names.remove(key)
                session.previous.remove(key)
            }
            s.close();refresh()
        }
        s.show()
    }

    private fun saveView(parts:ViewParts,old:SavedView?=null,d:EditorDraft=draft("save")) {
        d.parts=parts
        d.old=old
        val s=sheet(if(old==null) "新建视图" else "更新快照")
        val name=s.field("预设名称",old?.name.orEmpty())
        s.label(description(parts))
        val keys=partLabels.indices.map { i ->
            val choices = listOf("当前生效" to current) + library.views.filter { i in it.parts.indices && (it.groups.isEmpty() || group.bindingKey() in it.groups) }.map { it.name to it.parts }
            val box=s.check(partLabels[i],i in parts.indices)
            val spinner=s.select("取值来源",listOf("本次草稿") + choices.map { it.first },if(i in parts.indices) 0 else 1)
            Triple(box,spinner,listOf(parts)+choices.map { it.second })
        }
        s.label("分组限制 · 不勾选时可在所有组复用",true)
        val groups=host.adapter.groupList.associate { it.bindingKey() to s.check(it.displayName(),it.bindingKey() in old?.groups.orEmpty()) }
        val missing = old?.groups.orEmpty() - groups.keys
        val release = if (missing.isNotEmpty()) s.check("原有 ${missing.size} 个分组已失效 · 解除失效限制并使用以上新范围") else null
        val apply=s.check("保存后预览套用")
        s.retain(host,host.editors,d)
        s.action("取消",false,s::close)
        s.action("核对快照") {
            if (release?.isChecked == false) { s.hint("请明确重新绑定，或取消编辑"); return@action }
            val n=name.value()
            if (n.isBlank() || library.views.any { it!=old && it.name==n }) { s.hint("请填写不重复的名称");return@action }
            var chosen=ViewParts()
            keys.forEachIndexed { i,(box,spinner,list) -> if(box.isChecked) chosen=chosen.overlay(list[spinner.selectedItemPosition].only(listOf(i))) }
            if(chosen.indices.isEmpty()) { s.hint("至少选择一项");return@action }
            val view=SavedView(n,chosen,groups.filterValues { it.isChecked }.keys.toList())
            val candidates=host.adapter.groupList.filter { view.groups.isEmpty() || it.bindingKey() in view.groups }
            if (candidates.isEmpty()) { s.hint("请重新选择分组");return@action }
            val settings=candidates.map { it to session.current(it).overlay(chosen) }
            val review=sheet("核对快照 · $n")
            old?.let { review.label("原快照",true); review.label(description(it.parts)) }
            review.label("新快照",true);review.label(description(chosen))
            review.label((if(view.groups.isEmpty()) "所有分组可复用" else "限定 ${view.groups.size} 个分组")+
                " · 按各组生效设置计算，不含临时搜索，不触发测试。")
            val results=review.label("正在逐组计算…")
            review.action("返回",false,review::close)
            val save=review.action("确认保存") {
                if(candidates.any { g -> SagerDatabase.groupDao.getById(g.id)?.bindingKey()!=g.bindingKey() } ||
                    DataStore.testSites().map { it.identity } != d.sites) {
                    review.hint("分组或网站已变化，请重新核对");review.close();return@action
                }
                session.save(library.copy(views=if(old==null) library.views+view else library.views.map { if(it==old) view else it }))
                review.close();s.close()
                if(apply.isChecked && (view.groups.isEmpty() || group.bindingKey() in view.groups)) preview(chosen,n)
            }
            save.isEnabled=false
            review.show()
            host.viewLifecycleOwner.lifecycleScope.launch {
                val lines = withContext(Dispatchers.IO) {
                    settings.map { (g,effective) ->
                        ensureActive()
                        val order=effective.order!!
                        val table=SiteTable.load(g,order.source,order.policy)
                        val now=System.currentTimeMillis()
                        val filter=effective.filter!!
                        val matches=table.rows.count(filter.matcher("",now))
                        val valid=filter.validTargets(table.columns.targets) &&
                            (order.mode < 3 || order.ranking(table.columns.targets)!=null) &&
                            effective.retest!!.sites(order,table.columns.targets)!=null
                        valid to ("${g.displayName()} · $matches/${table.rows.size}" + if(valid) "" else " · 请重新选择网站")
                    }
                }
                if (!review.dialog.isShowing) return@launch
                results.text=lines.joinToString("\n") { it.second }
                save.isEnabled=lines.all { it.first }
            }
        }
        s.show()
    }

    private fun preview(parts: ViewParts,title:String?=null,d:EditorDraft=draft("preview")) {
        d.parts=parts
        d.label=title
        val g=group
        val key=g.bindingKey()
        val s=sheet(title ?: "预览调整")
        val before=current
        val keys=DataStore.testSites().map { it.identity }
        val boxes=parts.indices.associateWith { i ->
            s.check(description(before.only(listOf(i))) + "\n→ " + description(parts.only(listOf(i))),true)
        }
        val count=s.label("",true)
        fun draft()=parts.only(boxes.filterValues { it.isChecked }.keys)
        var calculation: Job? = null
        fun update() {
            calculation?.cancel()
            val next=before.overlay(draft())
            val order=next.order!!
            val query=session.query
            count.text="正在计算本地命中数…"
            calculation=host.viewLifecycleOwner.lifecycleScope.launch {
                val result=withContext(Dispatchers.IO) {
                    val table=SiteTable.load(g,order.source,order.policy)
                    val now=System.currentTimeMillis()
                    val filter = next.filter!!
                    val matches = table.rows.count(filter.matcher(query, now))
                    val size = table.rows.size
                    if (query.isBlank()) "当前组命中 $matches/$size · 不发起测试"
                    else "含临时搜索 $matches/$size · 清除后 ${table.rows.count(filter.matcher("", now))}/$size\n" +
                        "只有明确加入筛选的搜索词会随条件保存。"
                }
                count.text=result
            }
        }
        boxes.values.forEach { it.setOnCheckedChangeListener { _,_->update() } }
        val where=s.select("保存范围", listOf("仅本次套用","设为本组默认","设为全局默认"))
        s.retain(host,host.editors,d,false,onRestore=::update)
        s.label("未勾选项保持原值。全局修改只影响继承所选项的组。")
        s.button("另存为预设或组合视图") {
            if(draft().indices.isNotEmpty()) { s.close();saveView(draft()) }
        }
        s.action("取消",false,s::close)
        s.action("套用") {
            val p=draft()
            if (p.indices.isEmpty()) { s.hint("至少勾选一项");return@action }
            if(group.bindingKey()!=key || keys!=DataStore.testSites().map { it.identity }) { s.hint("分组或站点已变，请重新选择");s.close();return@action }
            val merged=before.overlay(p)
            if ((p.order?.mode ?: 0)>=3 && p.order?.ranking(keys)==null ||
                p.filter?.validTargets(keys)==false ||
                p.retest?.sites(merged.order!!,keys)==null && p.retest!=null) {
                s.hint("网站引用已失效，请重新选择");return@action
            }
            fun done() { session.locate.remove(g.id);s.close();refresh() }
            when(where.selectedItemPosition) {
                0 -> { session.temporary(g,p,title?.let { if (parts==p) it else "$it · 已调整" });done() }
                1 -> {
                    val prior=library.groups[key] ?: ViewParts()
                    session.save(library.copy(groups=library.groups+(key to prior.overlay(p))))
                    session.temporary[key]?.let { session.temporary[key]=it.only(it.indices-p.indices.toSet()) }
                    if (session.temporary[key]?.indices.isNullOrEmpty()) session.temporary.remove(key)
                    session.names.remove(key)
                    session.previous.remove(key);done()
                }
                else -> {
                    val affected=host.adapter.groupList.count { candidate ->
                        val local=library.groups[candidate.bindingKey()] ?: ViewParts()
                        p.indices.any { it !in local.indices && !(it==1 && candidate.order in 1..2) }
                    }
                    MaterialAlertDialogBuilder(context).setTitle("修改全局默认？").setMessage("影响 $affected 个继承分组。保留本组覆盖和临时调整。")
                        .setNegativeButton("取消",null).setPositiveButton("保存") { _,_->session.save(library.copy(global=library.global.overlay(p)));done() }.show()
                }
            }
        }
        s.show()
    }

    fun editFilter(d: EditorDraft=draft("filter")) {
        val f=current.filter!!
        val s=sheet("筛选节点")
        val sites=DataStore.testSites()
        val pinned = if (f.pinned.isEmpty()) emptyList() else {
            s.label("已加入的搜索 · 每条都要满足，取消勾选可移除", true)
            f.pinned.map { s.check("「${it.text}」· ${it.options()}", true) }
        }
        val first=FilterFields(s,f,sites)
        s.label("临时搜索字段",true)
        s.label("搜索词跟随切组，按各组的字段和首组文本匹配方式检索。多个词用中文或英文逗号分隔。")
        val fields=searchFields.mapIndexed { i,n -> s.check(n,i in f.fields) }
        val allWords=s.check("全部搜索词都要命中 · 可分布在不同字段",f.allWords)
        val pin = session.query.takeIf { it.isNotBlank() && f.search(it).valid() }?.let {
            s.check("把「$it」按以上方式加入筛选")
        }
        val anyGroup=s.check("条件组之间满足任一即可 · 排除始终优先",f.anyGroup)
        s.label("第一组即上方条件。空组忽略，各组独立选择全部或任一。")
        val editors=mutableListOf(first)
        val offsets=mutableListOf<Int>()
        fun append(group: NodeFilter) {
            offsets+=s.body.childCount
            s.label("条件组 ${editors.size+1}",true)
            editors+=FilterFields(s,group,sites)
            d.groups=editors.size
        }
        s.button("添加条件组") { append(NodeFilter()); d.dirty=true }
        s.button("移除最后一组") {
            if(editors.size>1) {
                s.clearBodyAfter(offsets.removeAt(offsets.lastIndex))
                editors.removeAt(editors.lastIndex)
                d.groups=editors.size
                d.dirty=true
            } else s.hint("保留第一组，清空即可不限条件")
        }
        s.button("清空筛选 · 保持排序与复测范围") { s.close();preview(ViewParts(filter=NodeFilter())) }
        if(d.values.isEmpty()) d.groups=f.groups.size+1
        repeat(d.groups-1) { append(f.groups.getOrNull(it) ?: NodeFilter()) }
        s.retain(host,host.editors,d)
        s.action("取消",false,s::close)
        s.action("预览筛选") {
            if(fields.none { it.isChecked }) { s.hint("至少选一个搜索字段");return@action }
            val clauses=try { editors.map { it.read() } } catch (_:IllegalArgumentException) { return@action }
            val draft=clauses.first().copy(fields=fields.indices.filter { fields[it].isChecked },
                groups=clauses.drop(1).filterNot { it==NodeFilter() },anyGroup=anyGroup.isChecked,
                allWords=allWords.isChecked, pinned=f.pinned.filterIndexed { i,_->pinned[i].isChecked })
            val next=if (pin?.isChecked == true) draft.withSearch(session.query) else draft
            s.close();preview(ViewParts(filter=next))
        }
        s.show()
    }

    fun editOrder(d: EditorDraft=draft("order")) {
        val o=current.order!!
        val sites=DataStore.testSites()
        val labels=sites.displayLabels()
        val keys=sites.map { it.identity }
        val s=sheet("排序与逐站记录")
        val mode=s.select("排序方式",orderLabels,o.mode)
        val source=s.select("筛选、排序和卡片使用同一来源",SiteSource.entries.map { it.label },o.source.ordinal)
        val ttl=s.field("有效期（分钟，0 表示不限）",o.ttlMinutes.toString(),true)
        val network=s.check("仅本次网络 · 无法确认时视为未知",o.currentNetwork)
        val fixed=s.check("固定下列网站 · 指定站模式只选一个",o.targets.isNotEmpty())
        val boxes=labels.mapIndexed { i,n -> s.check(n,keys[i] in o.targets).apply {
            setOnCheckedChangeListener { _,_->fixed.isChecked=true }
        } }
        val prefer=s.select("比例同分时优先",listOf("成功延迟中位数")+labels,keys.indexOf(o.preferred)+1)
        val minimum=s.field("按已测比例 · 最低已测站数",o.minimum.toString(),true)
        val display=s.field("卡片站点序号及顺序 · 逗号分隔，空白跟随全部",
            o.display.mapNotNull { keys.indexOf(it).takeIf { n->n>=0 }?.plus(1) }.joinToString(","))
        val fold=s.field("卡片最多显示几站 · 0 表示全部",o.fold.toString(),true)
        s.action("取消",false,s::close)
        s.retain(host,host.editors,d)
        s.action("预览排序") {
            val selected=if(fixed.isChecked) keys.filterIndexed { i,_-> boxes[i].isChecked } else emptyList()
            if(fixed.isChecked && selected.isEmpty() || mode.selectedItemPosition==6 && selected.size!=1) {
                s.hint("请核对站点，指定站模式须固定一个网站");return@action
            }
            val show=if(display.value().isEmpty()) emptyList() else display.value().split(',', '，').map {
                keys.getOrNull((it.trim().toIntOrNull() ?: 0)-1) ?: run { s.hint("站点序号超出范围");return@action }
            }.distinct()
            val next=try {
                NodeOrder(mode.selectedItemPosition,selected,keys.getOrNull(prefer.selectedItemPosition-1).orEmpty(),
                    if(mode.selectedItemPosition==5) minimum.number(1,selected.ifEmpty { keys }.size) ?: 1 else 1,
                    source.selectedItemPosition==1,ttl.number() ?: 0,network.isChecked,show,fold.number(0,32) ?: 0)
            } catch (_:IllegalArgumentException) { return@action }
            if(next.mode>=3 && next.ranking(keys)==null) { s.hint("优先站需在选定范围内");return@action }
            s.close();preview(ViewParts(order=next))
        }
        s.show()
    }

    private fun editRetest(d: EditorDraft=draft("range")) {
        val r=current.retest!!
        val s=sheet("复测范围 · 只保存条件")
        val scope=s.select("节点",listOf("当前筛选","当前组全部","仅当前节点"),r.scope)
        val sites=DataStore.testSites()
        val target=s.select("网站",listOf("跟随全部","沿用排序网站","固定以下站点"),when {
            r.useOrder->1; r.targets.isNotEmpty()->2; else->0
        })
        val boxes=sites.displayLabels().mapIndexed { i,n -> s.check(n,sites[i].identity in r.targets).apply {
            setOnCheckedChangeListener { _,on -> if(on) target.setSelection(2) }
        } }
        s.label("分组 URL Test · 状态留空表示不限",true)
        val states=SiteState.entries.associateWith { s.check(it.label,it.name in r.states) }
        val over=s.field("延迟超过（毫秒）",r.over?.toString().orEmpty(),true)
        val concurrency=s.select("并发上限",listOf("跟随现有设置","1","2","3","4"),r.parallel)
        s.action("取消",false,s::close)
        s.retain(host,host.editors,d)
        s.action("预览范围") {
            val selected=if(target.selectedItemPosition==2) sites.filterIndexed { i,_->boxes[i].isChecked }.map { it.identity } else emptyList()
            if(target.selectedItemPosition==2 && selected.isEmpty()) { s.hint("至少选择一站");return@action }
            val n=try { over.number() } catch (_:IllegalArgumentException) { return@action }
            s.close();preview(ViewParts(retest=RetestDefaults(scope.selectedItemPosition,selected,target.selectedItemPosition==1,
                states.filterValues { it.isChecked }.keys.map { it.name },n,concurrency.selectedItemPosition)))
        }
        s.show()
    }

    fun toolbar(d: EditorDraft=draft("toolbar")) {
        val s=sheet("编辑工具条")
        s.label("长按手柄拖动，或用上下箭头调整顺序。取消勾选的操作仍可从更多进入。")
        val order=d.order.ifEmpty { library.buttons+(buttons.indices.toList()-library.buttons.toSet()) }.toMutableList()
        val rows=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
        s.body.addView(rows)
        val selected=buttons.indices.associateWith { i -> s.check(buttons[i],i in library.buttons).also { s.body.removeView(it) } }
        val collapsed=s.check("默认收起",library.collapsed)
        fun draw() {
            rows.removeAllViews()
            order.forEachIndexed { index,i ->
                val row=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL }
                fun move(from: Int,to: Int) {
                    if (to !in order.indices || from !in order.indices || to==from) return
                    val id=order.removeAt(from)
                    order.add(to,id); d.dirty=true
                    rows.post { draw(); rows.announceForAccessibility("${buttons[id]}已移至第 ${to+1} 位") }
                }
                val handle=TextView(context).apply {
                    text="☰"; textSize=18f; gravity=Gravity.CENTER; minHeight=px(48)
                    contentDescription="拖动${buttons[i]}，第 ${index+1} 位"
                    setOnLongClickListener {
                        androidx.core.view.ViewCompat.startDragAndDrop(it,android.content.ClipData.newPlainText("",""),
                            View.DragShadowBuilder(it),i,0)
                    }
                }
                row.setOnDragListener { v,e ->
                    if (e.localState !is Int) return@setOnDragListener false
                    v.alpha=if(e.action==DragEvent.ACTION_DRAG_ENTERED) .5f else 1f
                    if(e.action==DragEvent.ACTION_DROP) move(order.indexOf(e.localState as Int),index)
                    true
                }
                row.addView(handle,LinearLayout.LayoutParams(rows.px(48),-2))
                val box=selected.getValue(i)
                (box.parent as? LinearLayout)?.removeView(box)
                row.addView(box,LinearLayout.LayoutParams(0,-2,1f))
                for (step in listOf(-1,1)) row.addView(Button(context).apply {
                    text=if(step<0) "↑" else "↓"; minHeight=px(48)
                    setPadding(0,0,0,0)
                    contentDescription=(if(step<0) "上移" else "下移")+buttons[i]
                    isEnabled=index+step in order.indices
                    setOnClickListener { move(index,index+step) }
                },LinearLayout.LayoutParams(rows.px(48),-2))
                rows.addView(row)
            }
        }
        draw()
        s.button("恢复默认") {
            selected.values.forEach { it.isChecked=true }; order.sort(); collapsed.isChecked=false; d.dirty=true; draw()
        }
        s.retain(host,host.editors,d,onSave={ d.order=order.toList() })
        s.action("取消",false,s::close)
        s.action("保存") {
            session.save(library.copy(buttons=order.filter { selected.getValue(it).isChecked },collapsed=collapsed.isChecked))
            session.collapsed=collapsed.isChecked;s.close();render()
        }
        s.show()
    }

    fun detail(id: Long) {
        val g=group
        val o=current.order!!
        val sheet=sheet("逐站记录与排名")
        host.viewLifecycleOwner.lifecycleScope.launch {
        for(source in SiteSource.entries) {
            val data=withContext(Dispatchers.IO) { SiteTable.load(g,source,o.policy) }
            if (group.bindingKey()!=g.bindingKey()) return@launch
            val row=data.rows.firstOrNull { it.entity.id==id } ?: return@launch
            sheet.label("${row.entity.displayName()} · ${source.label}",true)
            if (source==o.source) {
                sheet.label("原批测 · ${ProfileSiteCache.scalar(id)}　排序 · ${o.label}")
                o.ranking(data.columns.targets)?.let { rank ->
                    val score=rank.score(id,row.entity.userOrder,row.delays)
                    sheet.label("已测 ${score.measured}/${score.total} · 可达 ${score.reachable} · " +
                        if(score.pending) "待补测" else "成功中位数 ${score.medianMs?.let { "$it ms" } ?: "—"}" +
                            (score.preferredMs?.let { " · 优先站 $it ms" } ?: " · 最后按原顺序"))
                }
            }
            data.columns.targets.forEachIndexed { i,key ->
                val r=row.readings.getValue(key)
                val value=r.sample?.ms ?: r.legacy
                val time=r.sample?.let { DateFormat.getDateTimeInstance().format(Date(it.time)) }
                val label=data.columns.labels[i]
                sheet.label("$label · ${r.state.label}" + when {
                    value==null -> ""
                    value>=0 -> " · $value ms"
                    value == -2 -> " · 超时"
                    else -> " · 不可达"
                } + (time?.let { "\n$it" } ?: if(r.legacy!=null) " · 来源和时间未知" else ""))
                if(source==SiteSource.GROUP) sheet.button("加入复测 · $label") { sheet.close(); host.retest.open(id,key) }
            }
        }
        sheet.action("关闭",false,sheet::close);sheet.show()
        }
    }
}
