package io.nekohasekai.sagernet.ui

import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Observer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.database.*

/** 所有请求均由开始按钮进入。只使用当前运行服务声明的本机入口，无跨路径回退。 */
internal class NetworkDiagnostics(private val fragment:Fragment) {
    private val activity get()=fragment.requireActivity() as MainActivity
    private val service get()=activity.connection.service
    private val model=ViewModelProvider(fragment)[DiagnosticRun::class.java]
    private val memory=ViewModelProvider(fragment)[EditorMemory::class.java]
    private var showing=false
    init {
        fragment.viewLifecycleOwner.lifecycle.addObserver(object:DefaultLifecycleObserver {
            override fun onResume(owner:LifecycleOwner) {
                if (model.report.value!=null) showReport()
                else if (memory.pending!=null) open()
            }
            override fun onStop(owner:LifecycleOwner) {
                if (fragment.activity?.isChangingConfigurations!=true) model.clear()
            }
        })
    }
    private fun sheet(title:String) = ActionSheet(activity,title).bind(fragment)
    private fun showReport() {
        val initial=model.report.value ?: return
        if (showing) return
        showing=true
        val report=sheet("本次诊断")
        val lines=initial.lines.map { report.label(it) }
        val notes=report.label(initial.notes)
        val stop=report.action("停止",false) {
            val pending = model.report.value?.remaining.orEmpty()
            if (pending.isEmpty()) model.stop() else {
                model.clear()
                report.close()
                open(remaining=pending)
            }
        }
        report.action("关闭") { model.clear();report.close() }
        val observer=Observer<DiagnosticReport?> { state ->
            if (state==null) { report.close();return@Observer }
            lines.forEachIndexed { i,label -> label.text=state.lines[i] }
            notes.text=state.notes
            stop.text=if (state.remaining.isEmpty()) "停止" else "返回预览"
            stop.isEnabled=state.running || state.remaining.isNotEmpty()
        }
        val owner=fragment.viewLifecycleOwner
        model.report.observe(owner,observer)
        report.dialog.setOnCancelListener { model.clear() }
        report.dialog.setOnDismissListener {
            showing=false
            model.report.removeObserver(observer)
        }
        report.show()
    }
    private fun session(id:Long):String = if(!DataStore.serviceState.connected) "" else
        runCatching { service?.diagnosticSession(id) }.getOrNull().orEmpty()

    fun open(template:DiagnosticTemplate?=null, remaining:Set<Pair<String,Check>> = emptySet()) {
        if (model.report.value!=null) { showReport(); return }
        val sites=DataStore.testSites()
        val labels=sites.displayLabels()
        val profile=DataStore.selectedProxy
        val stamp=session(profile)
        val network=networkStamp()
        val direct=underlying()
        val port=stamp.substringAfterLast(':').toIntOrNull() ?: 0
        val api=DataStore.enableClashAPI && stamp.split(':').getOrNull(1)=="true"
        val d=memory.pending?.takeIf { it.sites==sites.map { site -> site.identity } } ?:
            EditorDraft("diagnostics","",sites.map { it.identity })
        if (remaining.isNotEmpty()) d.remainingChecks=remaining
        memory.pending=null
        val s=sheet("网络诊断")
        s.label("从已保存网站中选择目标。预览仅核对本地状态。")
        val library=ViewLibrary.load()
        library.diagnostics.forEach { v ->
            s.button("模板 · ${v.name}") {
                MaterialAlertDialogBuilder(activity).setTitle(v.name).setItems(arrayOf("载入条件","删除模板")) { _,i->
                    if(i==0) { s.close();open(v) } else MaterialAlertDialogBuilder(activity)
                        .setTitle("删除诊断模板「${v.name}」？").setNegativeButton("取消",null)
                        .setPositiveButton("确认删除") { _,_ ->
                            library.copy(diagnostics=library.diagnostics-v).save();s.close();open()
                        }.show()
                }.show()
            }
        }
        if(template!=null && !sites.map { it.identity }.containsAll(template.targets)) s.label("模板中的网站已失效，请重新勾选。")
        val pending=d.remainingChecks
        val restrict=if (pending.isEmpty()) null else {
            s.label("已带回未完成的目标和项目。直连和快照需再次勾选。")
            s.check("只核对原未完成组合 · 取消勾选可重新组合", true)
        }
        val targets=sites.mapIndexed { i,site->s.check(labels[i],site.identity in template?.targets.orEmpty() ||
            pending.any { it.first == site.identity }) }
        fun selection()=sites.filterIndexed { i,_->targets[i].isChecked }.map { it.identity }.toSet()
        s.label("检测项目",true)
        val checks=Check.entries.associateWith { check->
            val reason=when {
                check==Check.DIRECT -> if(direct==null) "无法确认非 VPN 底层网络" else ""
                stamp.isEmpty() -> "服务未连接或当前出站无法确认"
                check==Check.RULE && port==0 -> "混合入口未确认"
                check in listOf(Check.A,Check.AAAA) && !api -> "本机 Clash API 未启用或无法确认"
                else -> ""
            }
            val on=if (pending.isNotEmpty()) pending.any { it.second == check }
                else template?.let { check.ordinal in it.checks } ?: (check==Check.DEFAULT)
            s.check(check.label + if(reason.isBlank()) "" else " · $reason",reason.isEmpty() && on && check!=Check.DIRECT)
                .apply { isEnabled=reason.isEmpty() }
        }
        val directBox=checks.getValue(Check.DIRECT)
        val rule=checks.getValue(Check.RULE)
        val snapshot=s.check("核对本机连接快照 · 本轮最多读取两次"+if(api) "" else " · 本机接口不可用")
        snapshot.isEnabled=api && rule.isChecked
        s.transient(directBox)
        s.transient(snapshot)
        rule.setOnCheckedChangeListener { _,on ->
            snapshot.isEnabled=on && api
            if (!on) snapshot.isChecked=false
        }
        targets.forEach { it.setOnCheckedChangeListener { _,_->directBox.isChecked=false; snapshot.isChecked=false } }
        s.label("直连会绕过代理，仅对本次目标有效。按规则访问可能命中直连、阻断或其他代理。内核解析遵循当前配置。")
        val name=s.field("诊断模板名称 · 不保存直连选择")
        s.button("保存模板") {
            val saved=DiagnosticPlan.template(name.value(),selection(),checks.filterValues { it.isChecked }.keys)
            if(saved.name.isBlank() || saved.targets.isEmpty() || saved.checks.isEmpty() || library.diagnostics.any { it.name==saved.name }) {
                s.hint("请填写唯一名称，选择网站和至少一个非直连项目");return@button
            }
            library.copy(diagnostics=library.diagnostics+saved).save()
            s.close();open(saved)
        }
        s.retain(fragment,memory,d,false,onRestore={
            checks.values.filterNot { it.isEnabled }.forEach { it.isChecked=false }
        })
        s.action("取消",false,s::close)
        s.action("预览") {
            val requested=checks.filterValues { it.isChecked }.keys
            val jobs=DiagnosticPlan.build(sites,selection(),requested,pending.takeIf { restrict?.isChecked==true })
            val chosen=jobs.map { it.check }.toSet()
            val trace=api && snapshot.isChecked && Check.RULE in chosen
            snapshot.isChecked=false
            directBox.isChecked=false
            if(jobs.isEmpty()) {
                s.hint(if (restrict?.isChecked==true) "未选中可用的未完成组合，请检查目标和检测项目" else "请选择有效项目，IP 地址不做 DNS 查询")
                return@action
            }
            if(network==null) { s.hint("网络无法确认，本次未执行");return@action }
            val version = if (chosen.any { it != Check.DIRECT }) SiteStore.routeVersion(profile) else null
            val review=sheet("核对诊断项目")
            review.label("共 ${jobs.size} 项 · 同主机 DNS 去重，IP 字面量跳过。",true)
            jobs.forEach { review.label("${it.label} · ${it.check.label}") }
            if(Check.DIRECT in chosen) review.label("本次将绕过代理，域名解析与连接均绑定同一非 VPN 底层网络。",true)
            if(Check.RULE in chosen) review.label("按当前规则访问，可能直连或被阻断。" +
                if(trace) "整轮最多读取两次本机活动连接快照。只显示唯一匹配本次请求的路径，不代表其他应用。" else "只读 HTTP 状态，路径未验证。")
            if(api && chosen.any { it in listOf(Check.A,Check.AAAA) }) review.label("仅查询已启用的本机内核接口。解析可能直连。")
            review.label("默认出站仅返回 RTT。报告不保存，不更改排名或清理依据。")
            review.action("返回",false,review::close)
            review.action("开始诊断") {
                if(DataStore.runningTest || activity.siteTests.report.value?.running==true) {
                    review.hint("请先结束其他测试");return@action
                }
                val run=DiagnosticExecution(sites,profile,network,stamp,service,direct,port,trace,chosen,version)
                run.invalidReason()?.let { review.hint("$it，请重新选择");review.close();s.close();return@action }
                review.close();s.close()
                val unavailable=checks.filterValues { !it.isEnabled }.keys
                val notes="未选 · "+(Check.entries-chosen-unavailable).joinToString { it.label }.ifEmpty { "无" } +
                    if(unavailable.isEmpty()) "" else "\n不可用 · "+unavailable.joinToString { it.label }
                model.start(run,jobs,notes)
                showReport()
            }
            review.show()
        }
        s.show()
    }
}
