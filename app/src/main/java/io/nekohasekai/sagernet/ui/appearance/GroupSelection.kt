package io.nekohasekai.sagernet.ui.appearance

/** Keep the selected identity across reordering. A removed group falls back to its neighbour. */
internal fun groupIndex(ids: List<Long>, selected: Long, previous: Int): Int {
    if (ids.isEmpty()) return -1
    val index = ids.indexOf(selected)
    return if (index >= 0) index else previous.coerceIn(ids.indices)
}

/** Reserve equal space on both sides of the centre, even with two actions vs. three. */
internal class GlassBarWidths(available: Int, px: (Int) -> Int) {
    private val preferred = minOf(px(100), available / 3)
    val icon = ((available - preferred) / 6).coerceIn(minOf(px(36), available / 8), px(48))
    val group = minOf(px(340), available - icon * 6)
    val title = minOf(px(104), (available - group) / 2 - icon)
}
