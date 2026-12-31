package io.nekohasekai.sagernet.ui.appearance

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.roundToInt

class GroupSelectionTest {
    @Test fun selectionFollowsIdAcrossInsertsAndReordering() {
        assertEquals(1, groupIndex(listOf(93, 12, 41), 12, 0))
        assertEquals(2, groupIndex(listOf(41, 93, 12), 12, 1))
        assertEquals(0, groupIndex(listOf(12), 12, 2))
    }

    @Test fun removedSelectionUsesNextOrLastAndHandlesEmptyList() {
        assertEquals(1, groupIndex(listOf(1, 3), 2, 1))
        assertEquals(1, groupIndex(listOf(1, 2), 3, 2))
        assertEquals(0, groupIndex(listOf(2), 1, -1))
        assertEquals(-1, groupIndex(emptyList(), 11, 0))
    }

    @Test fun centreFitsBetweenBothSidesAtFractionalDensities() {
        for (density in listOf(1f, 1.375f, 2f, 2.625f, 3.5f)) {
            fun px(dp: Int) = (dp * density).roundToInt()
            for (width in 0..px(1600)) {
                val slots = GlassBarWidths(width, ::px)
                assertTrue(slots.icon >= 0 && slots.title >= 0 && slots.group >= 0)
                assertTrue(slots.icon * 3 <= (width - slots.group) / 2)
                assertTrue(slots.icon + slots.title <= (width - slots.group) / 2)
                if (width >= px(304)) {
                    assertTrue(slots.group >= px(84))
                    assertTrue(slots.icon >= px(36))
                }
                if (width >= px(390)) assertEquals(px(48), slots.icon)
            }
        }
    }
}
