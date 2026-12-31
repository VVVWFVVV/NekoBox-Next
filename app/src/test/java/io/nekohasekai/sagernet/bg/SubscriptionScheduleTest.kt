package io.nekohasekai.sagernet.bg

import org.junit.Assert.assertEquals
import org.junit.Test

class SubscriptionScheduleTest {
    @Test fun dueAndOverdueAreImmediate() {
        assertEquals(0L, secondsUntilUpdate(1000L, 100, 15))
        assertEquals(0L, secondsUntilUpdate(1001L, 100, 15))
    }

    @Test fun neverUpdatedAndClockRollbackAreImmediate() {
        assertEquals(0L, secondsUntilUpdate(100L, 0, 1440))
        assertEquals(0L, secondsUntilUpdate(100L, 101, 60))
    }

    @Test fun differentSubscriptionsUseTheirOwnIntervals() {
        assertEquals(3300L, secondsUntilUpdate(400L, 100, 60))
        assertEquals(600L, secondsUntilUpdate(400L, 100, 15))
    }

    @Test fun periodicWorkHasAMinimumAndUsesLongArithmetic() {
        assertEquals(15L, updateIntervalMinutes(-1))
        assertEquals(899L, secondsUntilUpdate(101L, 100, 1))
        assertEquals(Int.MAX_VALUE * 60L - 1, secondsUntilUpdate(101L, 100, Int.MAX_VALUE))
    }
}
