package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.database.*

/** 多值按任一匹配，排除词交给最外层处理。 */
internal class FilterFields(private val s: ActionSheet, f: NodeFilter,
                            private val sites: List<TestSite>) {
    private val names=s.field("名称关键词 · 逗号分隔",f.names)
    private val protocols=s.field("协议 · 逗号分隔",f.protocols)
    private val address=s.field("地址 · 逗号分隔",f.address)
    private val exclude=s.field("总是排除这些名称",f.exclude)
    private val mode=s.select("文本匹配",textModes,f.mode)
    private val case=s.check("区分大小写",f.caseSensitive)
    private val any=s.check("组内字段满足任一即可",f.any)
    private val missing=f.target.isNotEmpty() && sites.none { it.identity==f.target }
    private val target=s.select("站点范围",listOf("任一站","所有站")+sites.displayLabels()+
            if(missing) listOf("网站已失效，请重新选择") else emptyList(),
            if(missing) sites.size+2 else if(f.target.isEmpty()) if(f.allSites) 1 else 0 else sites.indexOfFirst { it.identity==f.target }+2)
    private val status=SiteState.entries.associateWith { s.check(it.label,it.name in f.status) }
    private val count=s.field("最低可达站数",f.count?.toString().orEmpty(),true)
    private val ratio=s.field("最低可达率（%）",f.percent?.toString().orEmpty(),true)
    private val limit=s.field("成功延迟上限（毫秒）",f.maxMs?.toString().orEmpty(),true)
    private val age=s.field("结果不超过（分钟）",f.ageMinutes?.toString().orEmpty(),true)
    private val unknown=s.check("数值条件含未知",f.includeUnknown)

    fun read(): NodeFilter {
        val scope=target.selectedItemPosition
        if (scope>=sites.size+2) {
            s.hint("请重新选择筛选网站")
            throw IllegalArgumentException()
        }
        return NodeFilter(names.value(),protocols.value(),address.value(),exclude.value(),mode.selectedItemPosition,
            case.isChecked,any.isChecked,status.filterValues { it.isChecked }.keys.map { it.name },
            sites.getOrNull(scope-2)?.identity.orEmpty(),scope==1,unknown.isChecked,
            count.number(0,if(scope>1) 1 else sites.size),ratio.number(0,100),limit.number(),age.number(1))
    }
}
