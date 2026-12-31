package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import org.junit.Assert.*
import org.junit.Test

class SubscriptionChangesTest {
    private val old = listOf(7L to "A", 3L to "B", 9L to "C", 11L to "D")

    @Test fun initialImportSkipsConfirmationButPreviouslyClearedGroupDoesNot() {
        val changes = planChanges(emptyList(), linkedSetOf("A", "B")) { _, _ -> error("No matches") }
        assertEquals(UpdateDecision.APPLY, changes.decision(true, 0))
        assertEquals(UpdateDecision.PREVIEW, changes.decision(true, 1))
        assertEquals(listOf("A", "B"), changes.added)
    }

    @Test fun previewReflectsActualUpdatesEvenWhenTheTotalDoesNotChange() {
        val changes = planChanges(old, linkedSetOf("A", "C", "E", "F")) { id, _ -> id == 9L }
        assertEquals(listOf("E", "F"), changes.added)
        assertEquals(listOf("C"), changes.modified)
        assertEquals(listOf("B", "D"), changes.removed.toList())
        assertEquals(4, changes.newCount)
        assertEquals(UpdateDecision.PREVIEW, changes.decision(true, 0))
        assertTrue(changes.removal.needsConfirmation)
        assertFalse(changes.reordered)
    }

    @Test fun smallChangeStillNeedsManualConfirmationAndNoOpDoesNot() {
        val small = planChanges(old, linkedSetOf("B", "C", "D")) { _, _ -> false }
        assertEquals(UpdateDecision.PREVIEW, small.decision(true, 123))
        assertFalse(small.removal.needsConfirmation)
        val same = planChanges(old, linkedSetOf("A", "B", "C", "D")) { _, _ -> false }
        assertFalse(same.hasChanges)
        assertEquals(UpdateDecision.APPLY, same.decision(true, 123))
    }

    @Test fun detectsOrderOnlyAndModifiedOnly() {
        val sorted = planChanges(old, linkedSetOf("D", "B", "C", "A")) { _, _ -> false }
        assertTrue(sorted.reordered)
        assertEquals(UpdateDecision.PREVIEW, sorted.decision(true, 5))
        assertEquals(0, sorted.changeCount)
        val modified = planChanges(old, linkedSetOf("A", "B", "C", "D")) { _, name -> name == "B" }
        assertEquals(listOf("B"), modified.modified)
        assertEquals(UpdateDecision.PREVIEW, modified.decision(true, 5))
    }

    @Test fun onlyTheFirstOldDuplicateSurvives() {
        val changes = planChanges(old + (12L to "A"), linkedSetOf("A", "D")) { id, _ -> id == 7L }
        assertEquals(listOf("A"), changes.modified)
        assertEquals(setOf(3L, 9L, 12L), changes.removal.removed.keys)
    }

    private fun profile() = ProxyEntity(id = 2, userOrder = 1).putBean(SOCKSBean().apply {
        serverAddress = "127.0.0.1"
        serverPort = 1080
        name = "Example"
        initializeDefaultValues()
    })

    @Test fun undoGuardIgnoresCountersButRejectsEditsAndReplacedIds() {
        val original = profile()
        val expected = profileFingerprint(listOf(original))
        val counters = original.copy(tx = 123, rx = 10, ping = 999, status = 1)
        assertArrayEquals(expected, profileFingerprint(listOf(counters)))
        for (edited in listOf(
            original.copy(id = 3), original.copy(userOrder = 2), original.copy(uuid = "other"),
            profile().apply { requireBean().serverPort = 1081 },
            profile().apply { requireBean().name = "Renamed" },
            profile().apply { requireBean().customOutboundJson = "{}" }
        )) assertFalse(expected.contentEquals(profileFingerprint(listOf(edited))))
    }
}
