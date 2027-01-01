package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.database.preference.KeyValuePair
import io.nekohasekai.sagernet.fmt.internal.ChainBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import org.junit.Assert.*
import org.junit.Test

class NextRegressionTest {
    private val selection = listOf(Key.PROFILE_ID,Key.PROFILE_GROUP,Key.PROFILE_CURRENT)
    private fun entry(name: String, id: Long) = KeyValuePair(name).put(id)

    @Test fun settingsOnlyKeepLocalSelectionAndReplaceOtherPreferences() {
        val old = selection.map { entry(it, 1) } + entry("old", 2)
        val incoming = selection.map { entry(it, 3) } + entry("new", 4)
        val settings = settingsForRestore(incoming, old, false).associate { it.key to it.long }
        assertEquals(selection.associateWith { 1L } + ("new" to 4L),settings)
        assertEquals(incoming,settingsForRestore(incoming,old,true))
    }

    @Test fun absentSelectionStaysAbsentAndOldBackupsDoNotResetThisDevice() {
        val incoming = selection.map { entry(it, 3) }
        assertTrue(settingsForRestore(incoming,emptyList(),false).isEmpty())
        assertEquals(incoming,settingsForRestore(emptyList(),incoming,false))
    }

    private val group = ProxyGroup(id=1)
    private fun chain(id: Long, vararg ids: Long) = ProxyEntity(id=id,groupId=1).putBean(
        ChainBean().apply { initializeDefaultValues(); proxies=ids.toMutableList() })
    private fun proxy(id: Long, port: Int = 1080) = ProxyEntity(id=id, groupId=1).putBean(
        SOCKSBean().apply { serverAddress="127.0.0.1";serverPort=port;initializeDefaultValues() })

    @Test fun nestedMemberOrderAndConfigurationInvalidateOnlyAffectedPaths() {
        val nodes = listOf(chain(1,2),chain(2,3,4),proxy(3),proxy(4)).associateBy { it.id }.toMutableMap()
        fun version(id: Long=1) = SiteVersions(nodes::get,"").version(group,id)
        val old = version()
        assertNotNull(old)
        val other = version(4)
        nodes[2] = chain(2,4,3)
        assertNotEquals(old,version())
        nodes[2] = chain(2,3,4)
        nodes[3] = proxy(3,1081)
        assertNotEquals(old,version())
        assertEquals(other,version(4))
        nodes[3] = chain(3,1)
        assertNull(version())
        nodes.remove(3)
        assertNull(version())
        nodes[3] = chain(3)
        assertNull(version())
    }

    @Test fun memoizedChildCannotHideExcessiveDepth() {
        val nodes = (1L..64L).associateWith { chain(it,it+1) } + (65L to proxy(65))
        val versions = SiteVersions(nodes::get,"")
        assertNotNull(versions.version(group,2))
        assertNull(versions.version(group,1))
        assertNull(SiteVersions(nodes::get,"").version(group,1))
    }

    @Test fun retryRemainsAnIntersectionEvenWithDifferentGroupsAndSites() {
        val pairs=setOf(TestPair(2,"a"),TestPair(3,"b"))
        val retry=RetestRetry("group",pairs,2)
        assertEquals(pairs,retry.available(setOf(1,2,3),listOf("b","a","c")))
        assertEquals(setOf(TestPair(2,"a")),retry.available(setOf(2,3),listOf("a")))
        assertTrue(retry.available(setOf(1),listOf("a","b")).isEmpty())
        val text=RetestProgress(1,4,3,1,2,true,reason="网络变化",retry=retry).text
        assertTrue("未提交 2 项" in text && "网络变化" in text && "已提交 1 个节点" in text)
    }

    @Test fun diagnosticRetryDoesNotRecreateFinishedPairsOrCarryDirectConsent() {
        val sites = listOf("1","2").map { TestSite(it,"http://127.0.0.1/$it") }
        val keys = sites.map { it.identity }.toSet()
        val remaining = setOf(sites[0].identity to Check.RULE, sites[1].identity to Check.DEFAULT,
            sites[1].identity to Check.DIRECT)
        val plan = DiagnosticPlan.build(sites,keys,setOf(Check.DEFAULT,Check.RULE),remaining)
        assertEquals(listOf(0 to Check.RULE,1 to Check.DEFAULT),plan.map { it.index to it.check })
        assertTrue(DiagnosticPlan.build(sites,keys,setOf(Check.DEFAULT),emptySet()).isEmpty())
        assertEquals(3,DiagnosticPlan.build(sites,keys,Check.entries.toSet(),remaining).size)
    }
}
