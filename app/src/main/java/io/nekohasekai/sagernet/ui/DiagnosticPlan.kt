package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.database.TestSite
import io.nekohasekai.sagernet.database.displayLabels
import io.nekohasekai.sagernet.database.identity
import org.json.JSONObject

internal enum class Check(val label:String) {
    DEFAULT("默认出站"), A("内核 DNS A"), AAAA("内核 DNS AAAA"), RULE("按规则访问"), DIRECT("本次直连对照")
}
internal data class DiagnosticTask(val index:Int,val key:String,val label:String,val check:Check)
internal object DiagnosticPlan {
    fun build(sites:List<TestSite>,targets:Set<String>,checks:Set<Check>,
              remaining: Set<Pair<String,Check>>? = null):List<DiagnosticTask> {
        val labels=sites.displayLabels()
        val seen=mutableSetOf<Pair<String,Check>>()
        return buildList {
            sites.forEachIndexed { index,site ->
                if(site.identity !in targets) return@forEachIndexed
                checks.forEach { check ->
                    if (remaining != null && (site.identity to check) !in remaining) return@forEach
                    val dns=check==Check.A || check==Check.AAAA
                    if (dns && (':' in site.host || site.host.all { it.isDigit() || it=='.' })) return@forEach
                    if (dns && !seen.add(site.host to check)) return@forEach
                    add(DiagnosticTask(index,site.identity,if(dns) site.host else labels[index],check))
                }
            }
        }
    }
    fun template(name:String,targets:Set<String>,checks:Set<Check>) =
        DiagnosticTemplate(name,targets.toList(),checks.filter { it!=Check.DIRECT }.map { it.ordinal })

    fun dns(raw:String,check:Check):String = runCatching {
        val json=JSONObject(raw)
        if(json.optBoolean("TC",false) || !json.has("Status")) return "响应未确认"
        when(json.getInt("Status")) {
            3 -> "域名不存在"
            0 -> {
                val answers=json.optJSONArray("Answer")
                if(json.has("Answer") && answers==null) return "响应未确认"
                val n=answers?.length() ?: 0
                val code=if(check==Check.A) 1 else 28
                val records=(0 until n).count { i ->
                    val rr=answers!!.getJSONObject(i)
                    rr.getInt("type")==code && rr.getString("data").isNotBlank()
                }
                when {
                    records>0 -> "$records 条记录"
                    n>0 -> "仅别名或其他类型 · 未确认"
                    else -> "无此类型记录"
                }
            }
            else -> "解析异常"
        }
    }.getOrDefault("响应未确认")
    /** 只接受本次混合入口套接字对应的唯一活动连接。同主机和时间接近均不足以关联。 */
    fun route(raw: String, localPort: Int, host: String, port: Int): String? = runCatching {
        if (localPort !in 1..65535 || host.isBlank()) return null
        val list=JSONObject(raw).getJSONArray("connections")
        val candidates=(0 until list.length()).map { list.getJSONObject(it) }.filter {
            val m=it.getJSONObject("metadata")
            m.optString("network")=="tcp" && m.optString("type")=="mixed/mixed-in" &&
                m.optString("sourceIP")=="127.0.0.1" && m.optString("sourcePort").toIntOrNull()==localPort
        }
        val match=candidates.singleOrNull() ?: return null
        val metadata=match.getJSONObject("metadata")
        if (metadata.optString("destinationPort").toIntOrNull()!=port ||
            !metadata.optString("host").ifBlank { metadata.optString("destinationIP") }.equals(host,true) ||
            match.optString("id").isBlank()) return null
        val rule=match.getString("rule")
        val chain=match.getJSONArray("chains")
        val tags=(0 until chain.length()).map { chain.getString(it) }
        if (tags.isEmpty() || (tags+rule).any { value ->
                value.isBlank() || value.length>160 || "://" in value || '@' in value || value.any { it.isISOControl() }
            }) return null
        "规则 $rule · 出站链 "+tags.asReversed().joinToString(" → ")
    }.getOrNull()

    fun http(code:Int) = "HTTP $code" + if(code==403) " · 服务端拒绝访问" else ""
}
