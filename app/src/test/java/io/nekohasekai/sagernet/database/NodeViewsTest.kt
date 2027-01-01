package io.nekohasekai.sagernet.database

import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import org.junit.Assert.*
import org.junit.Test

class NodeViewsTest {
    private val key="test".siteDigest()
    private val group=ProxyGroup(id=4)
    private val keys=listOf(key,"target".siteDigest())
    private fun row(name:String="Tokyo",ms:Int?=0): SiteRow {
        val p=ProxyEntity(id=1).putBean(SOCKSBean().apply {
            this.name=name;serverAddress="127.0.0.1";serverPort=1081;initializeDefaultValues()
        })
        val h=SiteHistory(1,SiteSource.GROUP,
            if(ms==null) emptyMap() else mapOf(key to Measurement(ms,10,key,key,key,false)))
        return SiteRow(p,key,h,keys.associateWith { h.read(it,key,key,100,SitePolicy()) })
    }
    @Test fun globalGroupTemporaryAndPartialRestores() {
        val base=ViewParts(order=NodeOrder(3),retest=RetestDefaults(scope=1))
        val local=ViewParts(order=NodeOrder(6, listOf(key)))
        val temp=ViewParts(order=NodeOrder(1))
        assertEquals(1,local.resolve(group,base,temp).order?.mode)
        val effective=local.resolve(group,base,ViewParts())
        assertEquals(6,effective.order?.mode)
        assertEquals(3,ViewParts().resolve(group,base,ViewParts()).order?.mode)
        val applied=effective.overlay(temp.copy(filter=NodeFilter(names="test")).only(listOf(0)))
        assertEquals(6,applied.order?.mode)
        assertEquals(1,applied.retest?.scope)
        assertEquals(2,ViewParts().resolve(group.copy(order=2),base,ViewParts()).order?.mode)
    }
    @Test fun allAnyExclusionUnknownAndSearchIntersection() {
        val f=NodeFilter(names="tokyo,osaka",exclude="trial",count=1,maxMs=80)
        assertTrue(f.accepts(row(ms=80),"Tokyo",100))
        assertFalse(f.accepts(row(ms=81),"",100))
        assertFalse(f.accepts(row("Trial Tokyo"),"",100))
        assertFalse(f.accepts(row(),"Milan",100))
        assertFalse(f.accepts(row(ms=null),"",100))
        assertTrue(f.copy(includeUnknown=true).accepts(row(ms=null),"",100))
        assertTrue(f.copy(any=true).accepts(row("Seoul"),"",100))
        assertFalse(f.copy(target="missing",any=true).accepts(row(),"",100))
        assertFalse(f.copy(allSites=true).accepts(row(),"",100))
    }
    @Test fun missingBindingNeverSelectsFirstSiteOrWholeGroup() {
        assertNull(NodeOrder(6,listOf("missing")).ranking(keys))
        assertNull(RetestDefaults(useOrder=true).sites(NodeOrder(),keys))
        assertNull(RetestDefaults(targets=listOf("missing")).sites(NodeOrder(),keys))
        assertEquals(keys,RetestDefaults().sites(NodeOrder(),keys))
        assertEquals(listOf(key),RetestDefaults(useOrder=true).sites(NodeOrder(6,listOf(key)),keys))
    }

    @Test fun groupsIgnoreEmptyAndEnforceExclusionEvenInAnyMode() {
        val base=NodeFilter(groups=listOf(NodeFilter(names="Tokyo"),NodeFilter(names="Osaka",exclude="trial"),NodeFilter()))
        assertFalse(base.accepts(row(),"",100))
        val any=base.copy(anyGroup=true)
        assertTrue(any.accepts(row(),"",100))
        assertFalse(any.accepts(row("Tokyo Trial"),"",100))
        assertFalse(any.accepts(row("Kyoto"),"",100))
        assertFalse(any.accepts(row(),"Seoul",100))
        assertTrue(NodeFilter(groups=listOf(NodeFilter()),anyGroup=true).accepts(row(),"",100))
    }
    @Test fun nestedReferenceCannotExpandScopeAndLastTermIsIndependent() {
        val f=NodeFilter(names="Tokyo",anyGroup=true,groups=listOf(NodeFilter(target="stale",count=1)))
        assertFalse(f.accepts(row(),"",100))
        assertFalse(f.validTargets(keys))
        assertNull(f.removeLast().groups.single().count)
        assertEquals("Tokyo",f.removeLast().names)
        assertFalse(NodeFilter(groups=listOf(f)).validShape())
        assertNull(NodeOrder(6).ranking(listOf(key)))
        assertNull(RetestDefaults(useOrder=true).sites(NodeOrder(6),listOf(key)))
    }
    @Test fun legacyFilterAndGroupedFilterRoundTrip() {
        val json=com.google.gson.Gson()
        val old=json.fromJson("""{"names":"Tokyo"}""",NodeFilter::class.java)
        assertTrue(old.validShape())
        assertEquals(NodeFilter(names="Tokyo"),old)
        val f=old.copy(groups=listOf(NodeFilter(maxMs=80),NodeFilter(percent=50)))
        assertEquals(f,json.fromJson(json.toJson(f),NodeFilter::class.java))
    }
}
