package io.nekohasekai.sagernet.ui.appearance

import org.junit.Assert.*
import org.junit.Test

class NavigationTest {
    @Test fun configurationButtonAndLastCardClearTheBar() {
        val offsets = NavigationOffsets(false, 48, 100) { it * 2 }
        assertEquals(68, offsets.barBottom)
        assertEquals(188, offsets.buttonBottom)
        assertEquals(112, offsets.buttonSize)
        assertEquals(320, offsets.contentBottom(true))
        assertEquals(188, offsets.contentBottom(false))
    }

    @Test fun landscapeKeepsTheFullTouchTargetAtMaximumHeight() {
        val offsets = NavigationOffsets(true, 0, NavigationSize(100, 72).heightDp(true)) { it }
        assertEquals(48, offsets.buttonSize)
        assertEquals(4, offsets.barBottom)
        assertEquals(78, offsets.buttonBottom)
        assertEquals(130, offsets.contentBottom(true))
        assertEquals(78, offsets.contentBottom(false))
    }

    @Test fun safeAreaAndSliderChangesMoveButtonAndContentTogether() {
        for (compact in listOf(false, true)) {
            for (density in listOf(1f, 1.375f, 2.625f, 3.5f)) {
                fun px(dp: Int) = Math.round(dp * density)
                val gap = px(if (compact) 4 else 10)
                for (bottom in listOf(0, 13, 96)) {
                    for (height in NavigationSize.HEIGHT) {
                        val bar = px(NavigationSize(heightDp = height).heightDp(compact))
                        val offsets = NavigationOffsets(compact, bottom, bar, ::px)
                        assertEquals(gap, offsets.barBottom - bottom)
                        assertEquals(gap, offsets.buttonBottom - offsets.barBottom - bar)
                        assertEquals(gap, offsets.contentBottom(true) - offsets.buttonBottom - offsets.buttonSize)
                        assertEquals(gap, offsets.contentBottom(false) - offsets.barBottom - bar)
                        assertTrue(offsets.buttonSize >= px(48))
                    }
                }
            }
        }
    }

    @Test fun defaultsAndShortScreens() {
        val size = NavigationSize()
        assertEquals(72, size.widthPercent)
        assertEquals(259, size.widthPx(360, 200, 420))
        assertEquals(50, size.heightDp(false))
        assertEquals(48, size.heightDp(true))
        assertEquals(48, NavigationSize(55, 48).heightDp(true))
        assertEquals(70, NavigationSize(100, 72).heightDp(true))
    }

    @Test fun restoredSizesAreBounded() {
        assertEquals(NavigationSize(55, 72), NavigationSize.from(Int.MIN_VALUE, Int.MAX_VALUE))
        assertEquals(NavigationSize(100, 48), NavigationSize.from(101, -1))
        assertEquals(NavigationSize(83, 59), NavigationSize.from(83, 59))
    }

    @Test fun narrowWindowsPreserveTouchTargetsWherePossible() {
        for (available in 0..800) {
            var previous = 0
            for (width in NavigationSize.WIDTH) {
                val px = NavigationSize(width).widthPx(available, 200, 420)
                assertTrue(px in minOf(available, 200)..available)
                assertTrue(px >= previous)
                previous = px
            }
        }
        assertEquals(200, NavigationSize(55).widthPx(360, 200, 420))
        assertEquals(0, NavigationSize().widthPx(-5, 200, 420))
    }

    @Test fun wideScreenStillRespondsToTheSlider() {
        assertEquals(420, NavigationSize().widthPx(1024, 200, 420))
        assertTrue(NavigationSize(55).widthPx(1024, 200, 420) < 420)
        assertTrue(NavigationSize(100).widthPx(1024, 200, 420) > 420)
    }

    @Test fun transitionsFollowVisualOrder() {
        assertEquals(1, NavigationMotion.direction(0, 3, false))
        assertEquals(-1, NavigationMotion.direction(3, 1, false))
        assertEquals(-1, NavigationMotion.direction(0, 3, true))
        assertEquals(1, NavigationMotion.direction(3, 0, true))
        assertEquals(0, NavigationMotion.direction(2, 2, true))
        assertEquals(0, NavigationMotion.direction(-1, 2, false))
        assertEquals(0, NavigationMotion.direction(1, -1, false))
    }

    @Test fun swipesMoveByOneWithoutWrapping() {
        fun step(i: Int, x: Float, y: Float = 0f, rtl: Boolean = false) =
            NavigationMotion.swipeTarget(i, 4, x, y, 36, rtl)
        assertEquals(2, step(1, -220f))
        assertEquals(0, step(1, 60f))
        assertEquals(2, step(1, 60f, rtl = true))
        assertEquals(3, step(3, -95f))
        assertEquals(0, step(0, 90f))
        assertEquals(2, step(2, 35f))
        assertEquals(2, step(2, 40f, 38f))
        assertEquals(-1, step(-1, -80f))
    }
}
