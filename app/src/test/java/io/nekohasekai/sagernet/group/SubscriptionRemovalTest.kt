package io.nekohasekai.sagernet.group

import org.junit.Assert.*
import org.junit.Test

class SubscriptionRemovalTest {
    private val old = listOf(1L to "A", 2L to "B", 3L to "C", 4L to "D")

    @Test fun countsActualRemovalsEvenIfNewNodesHideTheDrop() {
        val change = planRemoval(old, setOf("A", "B", "E", "F", "G"))
        assertTrue(change.needsConfirmation)
        assertEquals(mapOf(3L to "C", 4L to "D"), change.removed)
        assertTrue(planRemoval(old, setOf("E")).needsConfirmation)
        assertFalse(planRemoval(old, setOf("C", "B", "A")).needsConfirmation)
    }

    @Test fun oddCountsRoundUpAndAnEmptyGroupCanBePopulated() {
        assertFalse(planRemoval(old.take(3), setOf("B", "A")).needsConfirmation)
        assertTrue(planRemoval(old.take(3), setOf("B")).needsConfirmation)
        assertTrue(planRemoval(old.take(1), setOf("B")).needsConfirmation)
        assertFalse(planRemoval(emptyList(), setOf("B")).needsConfirmation)
    }

    @Test fun keepsOnlyTheFirstMatchAndRejectsStaleApproval() {
        val duplicates = listOf(1L to "A", 2L to "A")
        val approved = planRemoval(duplicates, setOf("A"))
        assertTrue(approved.needsConfirmation)
        assertEquals(mapOf(2L to "A"), approved.removed)
        assertNotEquals(approved, planRemoval(duplicates.reversed(), setOf("A")))
        assertNotEquals(approved, planRemoval(old.take(2), setOf("A")))
    }

    @Test fun emptyResponsesNeverProduceAPlan() {
        assertThrows(IllegalArgumentException::class.java) { planRemoval(old, emptySet()) }
    }

    @Test fun identicalPlanIsBlockedInBackgroundButCanBeReviewedManually() {
        val half = planChanges(old, setOf("A", "B")) { _, _ -> false }
        val small = planChanges(old, setOf("A", "B", "C")) { _, _ -> false }
        assertEquals(UpdateDecision.BLOCK, half.decision(false, 10))
        assertEquals(UpdateDecision.PREVIEW, half.decision(true, 10))
        assertEquals(UpdateDecision.APPLY, small.decision(false, 10))
        assertEquals(UpdateDecision.PREVIEW, small.decision(true, 10))
    }
}
