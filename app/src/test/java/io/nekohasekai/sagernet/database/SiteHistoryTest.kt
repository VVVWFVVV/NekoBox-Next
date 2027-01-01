package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import org.junit.Assert.*
import org.junit.Test

class SiteHistoryTest {
    private val targets = List(3) { TestSite("同名","https://example.org/$it").identity }
    private val network = "wifi".siteDigest()
    private val v = "v1".siteDigest()
    private val batch = "before".siteDigest()
    private fun history(id: Long, vararg ms: Int) = SiteHistory(id, SiteSource.GROUP,
        ms.mapIndexed { i, delay -> targets[i] to Measurement(delay, 100, v, network, batch, ms.size == 3) }.toMap())
    private fun SiteHistory.readings() = targets.associateWith { read(it,v,network,400,SitePolicy()) }

    @Test fun threeOfNineKeepSixOriginalTimesAndRank() {
        val rows = listOf(history(1,120,100,110),history(2,50,65,-2),history(3,40))
        val scope = TestScope(setOf(1,2,3), targets.toSet(), setOf(SiteState.MISSING, SiteState.TIMEOUT))
        val chosen = rows.map { scope.select(it.id, it.readings()) }
        assertEquals(listOf(emptySet(),setOf(targets[2]),targets.drop(1).toSet()), chosen)
        val updated = rows.mapIndexed { i, row ->
            if (i == 0) row else {
                val plan = NodePlan(row, v, network, targets, chosen[i])
                val values = chosen[i].associateWith { (if (i == 1) 75 else if (it == targets[1]) 80 else -2) to 300L }
                row.merge(plan,plan,values,"now".siteDigest(),true)!!
            }
        }
        val all = updated.flatMap { it.cells.values }
        assertEquals(6, all.count { it.time == 100L && it.batch == batch })
        assertEquals(3, all.count { it.time == 300L && !it.full })
        val ranking = SiteRanking(targets.indices.toList())
        val scores = updated.map { ranking.score(it.id,it.id,it.readings().values.map { r -> r.delay }) }
        assertEquals(listOf(2L,1L,3L),scores.sortedWith(ranking.comparator).map { it.profileId })
    }

    @Test fun incompleteInterruptedInvalidOrLateAnswersCannotReplaceCommittedNodes() {
        val row = history(1,1,2,3)
        val plan = NodePlan(row,v,network,targets,targets.toSet())
        val answers = targets.associateWith { 0 to 500L }
        for (stale in listOf(null,plan.copy(version=batch),plan.copy(network=batch),
                plan.copy(targets=targets.reversed()),plan.copy(before=history(1,4,5,6)))) {
            assertNull(row.merge(plan,stale,answers,batch,true))
        }
        assertNull(row.merge(plan,plan,answers,batch,false))
        assertNull(row.merge(plan,plan,answers-targets[0],batch,true))
        assertNull(row.merge(plan,plan,answers+(targets[1] to (-3 to 500L)),batch,true))
        assertEquals(3,row.merge(plan,plan,answers,batch,true)!!.cells.values.count { it.full && it.ms==0 })
    }

    @Test fun identitySourceFreshnessAndLegacyAreIndependent() {
        val row = history(7,0,-2,-1)
        val raw = row.encode()
        assertFalse(raw.contains("example.org"))
        assertEquals(row,SiteHistory.decode(7, SiteSource.GROUP,raw))
        assertTrue(SiteHistory.decode(7,SiteSource.PANEL,raw).cells.isEmpty())
        assertTrue(SiteHistory.decode(8,SiteSource.GROUP,raw).cells.isEmpty())
        assertTrue(SiteHistory.decode(7,SiteSource.GROUP,raw+"|bad").cells.isEmpty())
        assertEquals(listOf(-1,-2,0),targets.reversed().map { row.readings().getValue(it).delay })
        fun state(key:String=targets[0],version:String=v,net:String?=network,now:Long=150L,old:Int?=null) =
            row.read(key,version,net,now,SitePolicy(50,true),old).state
        assertEquals(SiteState.OK,state())
        assertEquals(SiteState.EXPIRED,state(now=151))
        assertEquals(SiteState.EXPIRED,state(now=99))
        assertEquals(SiteState.NETWORK,state(net=null))
        assertEquals(SiteState.CHANGED,state(version=batch))
        assertEquals(SiteState.MISSING,state(key=batch))
        assertEquals(SiteState.LEGACY,state(key=batch,old=10))
    }

    @Test fun scopeIntersectsAndNeverBroadens() {
        val row = history(1,90,-1,-2).readings()
        val s = TestScope(setOf(1),targets.toSet(),setOf(SiteState.FAILED,SiteState.TIMEOUT),80,
            setOf(TestPair(1,targets[1])))
        assertEquals(setOf(targets[0],targets[2]),s.select(1,row))
        assertTrue(s.select(2,row).isEmpty())
        assertTrue(s.copy(targets=emptySet()).select(1,row).isEmpty())
        assertEquals(setOf(targets[2]),s.copy(over=90).select(1,row))
    }

    @Test fun routeChangesInvalidateWithoutUsingTrafficOrOrder() {
        fun node(id:Long, port:Int=1080) = ProxyEntity(id=id).putBean(SOCKSBean().apply {
            serverAddress="127.0.0.1"; serverPort=port; initializeDefaultValues()
        })
        val group = ProxyGroup(id=8,frontProxy=2,landingProxy=3)
        val nodes = (1L..3L).associateWith { node(it) }.toMutableMap()
        fun version() = SiteVersions(nodes::get,"").version(group,1)
        val old = version()
        assertNotNull(old)
        nodes[1] = nodes.getValue(1).copy(tx=12,userOrder=5)
        assertEquals(old,version())
        nodes[2] = node(2,443)
        assertNotEquals(old,version())
        nodes.remove(3)
        assertNull(version())
    }
}
