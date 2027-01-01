package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.database.*
import org.junit.Assert.*
import org.junit.Test

class DiagnosticPlanTest {
    private val sites=listOf(TestSite("A","https://example.org/1"),TestSite("B","https://example.org/2"),
        TestSite("C","http://127.0.0.1/"))
    private val targets=sites.map { it.identity }.toSet()
    @Test fun dnsDeduplicatesOnlyByHostAndType() {
        val tasks=DiagnosticPlan.build(sites,targets,Check.entries.toSet())
        assertEquals(11,tasks.size)
        assertEquals(1,tasks.count { it.check==Check.AAAA })
        assertEquals(3,tasks.count { it.check==Check.RULE })
        assertTrue(DiagnosticPlan.build(sites,emptySet(),setOf(Check.DEFAULT)).isEmpty())
    }
    @Test fun directConsentNeverEntersATemplate() {
        val template=DiagnosticPlan.template("日常",targets,Check.entries.toSet())
        assertFalse(Check.DIRECT.ordinal in template.checks)
        assertEquals(4,template.checks.size)
    }
    @Test fun partialFailuresNeverClaimRuleMatches() {
        fun dns(raw:String)=DiagnosticPlan.dns(raw,Check.AAAA)
        assertEquals("域名不存在",dns("""{"Status":3}"""))
        assertEquals("响应未确认",dns("""{"Status":0,"TC":true}"""))
        assertEquals("无此类型记录",dns("""{"Status":0}"""))
        assertEquals("仅别名或其他类型 · 未确认",dns("""{"Status":0,"Answer":[{"type":5}]}"""))
        assertEquals("1 条记录",dns("""{"Status":0,"Answer":[{"type":28,"data":"::1"}]}"""))
        assertEquals("响应未确认",dns("bad"))
        assertEquals("HTTP 403 · 服务端拒绝访问",DiagnosticPlan.http(403))
    }

    @Test fun onlyUniqueLiveMixedSocketCanAttributeRoute() {
        val entry="""{"id":"item","metadata":{"type":"mixed/mixed-in","network":"tcp","sourceIP":"127.0.0.1","sourcePort":"40123","destinationPort":"80","host":"review.test"},"rule":"final","chains":["x","proxy"]}"""
        fun route(items:String)=DiagnosticPlan.route("""{"connections":[$items]}""",40123,"review.test",80)
        assertEquals("规则 final · 出站链 proxy → x",route(entry+","+entry.replace("40123","40124")))
        assertNull(route(""))
        assertNull(route("$entry,$entry"))
        assertNull(route(entry.replace("40123","40122")))
        assertNull(route(entry.replace("80","81")))
        assertNull(route(entry.replace("review.test","other.test")))
        assertNull(route(entry.replace("mixed-in","other")))
        assertNull(route(entry.replace("final","http://review.test/")))
        assertNull(route(entry.dropLast(1)))
    }
}
