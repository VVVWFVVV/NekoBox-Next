package io.nekohasekai.sagernet.ui.appearance

import kotlin.math.abs
import kotlin.math.roundToInt

data class NavigationSize(
    val widthPercent: Int = DEFAULT_WIDTH,
    val heightDp: Int = DEFAULT_HEIGHT
) {
    init {
        require(widthPercent in WIDTH && heightDp in HEIGHT)
    }

    // Scale against a bounded span so the slider still works on tablets.
    fun widthPx(available: Int, minimum: Int, defaultCap: Int): Int {
        if (available <= minimum) return available.coerceAtLeast(0)
        val span = minOf(available.toFloat(), defaultCap * 100f / DEFAULT_WIDTH)
        return (span * widthPercent / 100).roundToInt().coerceIn(minimum, available)
    }

    fun heightDp(compact: Boolean) =
        if (compact) (heightDp - (DEFAULT_HEIGHT - HEIGHT.first)).coerceAtLeast(HEIGHT.first) else heightDp

    companion object {
        val WIDTH = 55..100
        val HEIGHT = 48..72
        const val DEFAULT_WIDTH = 72
        const val DEFAULT_HEIGHT = 50

        fun from(width: Int, height: Int) = NavigationSize(width.coerceIn(WIDTH), height.coerceIn(HEIGHT))
    }
}

/** Distances from the bottom edge, in pixels. Round each gap once at the current density. */
internal class NavigationOffsets(
    compact: Boolean,
    systemBottom: Int,
    barHeight: Int,
    px: (Int) -> Int
) {
    private val gap = px(if (compact) 4 else 10)
    val buttonSize = px(if (compact) 48 else 56)
    val barBottom = systemBottom + gap
    val buttonBottom = barBottom + barHeight + gap

    fun contentBottom(showButton: Boolean) =
        if (showButton) buttonBottom + buttonSize + gap else buttonBottom
}

internal object NavigationMotion {
    fun direction(from: Int, to: Int, rtl: Boolean): Int {
        if (from < 0 || to < 0) return 0
        return if (rtl) from.compareTo(to) else to.compareTo(from)
    }

    fun swipeTarget(from: Int, count: Int, dx: Float, dy: Float, threshold: Int, rtl: Boolean): Int {
        if (from !in 0 until count || abs(dx) < threshold || abs(dx) <= abs(dy) * 1.5f) return from
        val step = if ((dx < 0) != rtl) 1 else -1
        return (from + step).coerceIn(0, count - 1)
    }
}
