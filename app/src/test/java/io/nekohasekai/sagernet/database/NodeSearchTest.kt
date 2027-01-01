package io.nekohasekai.sagernet.database

import com.google.gson.Gson
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import io.nekohasekai.sagernet.ui.SavedView
import io.nekohasekai.sagernet.ui.ViewLibrary
import org.junit.Assert.*
import org.junit.Test

class NodeSearchTest {
    private fun row(name: String, port: Int = 1081): SiteRow {
        val node = ProxyEntity(id = port.toLong()).putBean(SOCKSBean().apply {
            this.name = name
            serverAddress = "127.0.0.1"
            serverPort = port
            initializeDefaultValues()
        })
        return SiteRow(node, null, SiteHistory(node.id, SiteSource.GROUP), emptyMap())
    }

    private val tokyo = row("Tokyo 01")
    private val osaka = row("Osaka 02", 1082)
    private val rows = listOf(tokyo, osaka, row("Trial Tokyo", 1083))

    @Test fun sameQueryIntersectsDifferentGroupRules() {
        val groups = listOf(NodeFilter(names = "Tokyo", exclude = "trial"), NodeFilter(names = "Osaka"))
        val query = "Tokyo，1082"
        assertEquals(listOf(listOf(tokyo), listOf(osaka)), groups.map { rows.filter(it.matcher(query, 100)) })
        assertEquals(listOf(0, 0), groups.map { rows.count(it.matcher("Milan", 100)) })
    }

    @Test fun allWordsCanMatchAcrossFields() {
        val f = NodeFilter(allWords = true)
        assertEquals(listOf(tokyo), rows.filter(f.matcher("tokyo， SOCKS, 1081, tokyo", 100)))
        assertFalse(f.copy(fields = listOf(0, 1)).accepts(tokyo, "Tokyo,1081", 100))
        assertFalse(f.copy(caseSensitive = true).accepts(tokyo, "tokyo,1081", 100))
        assertTrue(f.copy(mode = 1).accepts(tokyo, "Tok,127.", 100))
        assertFalse(f.copy(mode = 1).accepts(tokyo, "oky,127.", 100))
    }

    @Test fun wordsUseLiteralMatchingAndLegacyAnyIsDefault() {
        val f = NodeFilter()
        assertTrue(f.accepts(tokyo, "Milan, Tokyo", 100))
        assertFalse(f.accepts(tokyo, ".*", 100))
        assertFalse(f.accepts(tokyo, " ， , ", 100))
        assertTrue(f.accepts(tokyo, "   ", 100))
        assertEquals(f, f.withSearch("，, "))
    }

    @Test fun promotionKeepsTheSameIntersectionInAnyGroupMode() {
        val f = NodeFilter(names = "Tokyo", anyGroup = true, groups = listOf(NodeFilter(names = "Osaka", exclude = "Trial")))
        for (q in listOf("SOCKS", "1082", "Tokyo，Osaka", "Trial", "Missing")) {
            val pinned = f.withSearch(q)
            assertEquals(rows.filter(f.matcher(q, 100)), rows.filter(pinned.matcher("", 100)))
            assertEquals(pinned, pinned.withSearch(q))
            assertEquals(f, pinned.removeLast())
        }
        assertEquals(listOf(osaka), rows.filter(f.withSearch("1082").matcher("", 100)))
        assertTrue(rows.none(f.withSearch("Trial").matcher("", 100)))
    }

    @Test fun eachSavedSearchRetainsItsOwnSettings() {
        val exact = NodeFilter(mode = 2, fields = listOf(2)).withSearch("127.0.0.1:1081")
        val next = exact.copy(fields = listOf(0), mode = 1, caseSensitive = true).withSearch("Tok")
        assertEquals(2, next.pinned.size)
        assertEquals(listOf(tokyo), rows.filter(next.matcher("", 100)))
        assertFalse(next.accepts(tokyo, "tok", 100))
        assertFalse(next.accepts(tokyo, "Osaka", 100))
        assertEquals(exact.pinned, next.removeLast().pinned)
    }

    @Test fun pinnedSearchCannotBypassRetiredSiteOrExclusion() {
        val pinned = NodeFilter(any = true, names = "Tokyo").withSearch("127")
        assertFalse(pinned.copy(target = "retired").accepts(tokyo, "", 100))
        assertFalse(pinned.copy(exclude = "Tokyo").accepts(tokyo, "", 100))
    }

    @Test fun oldSettingsAndNewSnapshotsRoundTrip() {
        val gson = Gson()
        val old = gson.fromJson("""{"names":"Tokyo","fields":[0,2]}""", NodeFilter::class.java)
        assertEquals(NodeFilter(names = "Tokyo", fields = listOf(0, 2)), old)
        val filter = old.copy(allWords = true).withSearch("tok,1081")
        val parts = ViewParts(filter = filter, order = NodeOrder(1), retest = RetestDefaults(scope = 2))
        val lib = ViewLibrary(views = listOf(SavedView("Daily", parts)))
        val restored = gson.fromJson(gson.toJson(lib), ViewLibrary::class.java)
        assertEquals(lib, restored)
        assertEquals(listOf(tokyo), rows.filter(restored.views.single().parts.filter!!.matcher("", 100)))
        assertEquals(parts.copy(filter = NodeFilter()), parts.overlay(ViewParts(filter = NodeFilter())))
    }

    @Test fun invalidSearchMetadataRejected() {
        val valid = NodeSearch("Tokyo")
        assertTrue(NodeFilter(pinned = listOf(valid)).validShape())
        listOf(NodeSearch(), valid.copy(mode = 3), valid.copy(fields = listOf(-1)),
            valid.copy(fields = emptyList()), valid.copy(text = "，")).forEach {
            assertFalse(NodeFilter(pinned = listOf(it)).validShape())
        }
        assertFalse(NodeFilter(groups = listOf(NodeFilter(pinned = listOf(valid)))).validShape())
    }

    @Test fun preparedSearchIsReusableAcrossLargeLists() {
        val match = NodeFilter(allWords = true).withSearch("tokyo,1081").matcher("sock", 100)
        assertEquals(5000, List(10000) { if (it % 2 == 0) tokyo else osaka }.count(match))
    }
}
