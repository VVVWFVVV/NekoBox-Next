package io.nekohasekai.sagernet.ui.appearance

import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.database.DataStore

enum class InterfaceStyle(val id: String) {
    CLASSIC("classic"), MIUIX("miuix"), GLASS("glass");

    companion object {
        fun from(id: String?) = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

data class Appearance(
    val style: InterfaceStyle,
    val transparency: Int,
    val navigation: NavigationSize = NavigationSize()
) {
    val modern get() = style != InterfaceStyle.CLASSIC
    val glass get() = style == InterfaceStyle.GLASS

    companion object {
        const val DEFAULT_TRANSPARENCY = 62
        fun read(): Appearance {
            val store = DataStore.configurationStore
            return Appearance(
                InterfaceStyle.from(store.getString(Key.INTERFACE_STYLE)),
                store.getInt(Key.GLASS_TRANSPARENCY, DEFAULT_TRANSPARENCY).coerceIn(0, 100),
                NavigationSize.from(
                    store.getInt(Key.NAV_WIDTH, NavigationSize.DEFAULT_WIDTH),
                    store.getInt(Key.NAV_HEIGHT, NavigationSize.DEFAULT_HEIGHT)
                )
            )
        }
    }
}

internal object ImageLimits {
    const val MAX_BYTES = 24 * 1024 * 1024
    const val MAX_SIDE = 1920

    // Limit decoded pixels, including very wide panoramas. Reject invalid bounds before decoding.
    fun sampleSize(width: Int, height: Int): Int {
        require(width in 1..65535 && height in 1..65535)
        var sample = 1
        while (maxOf(width, height) / sample > MAX_SIDE * 3 / 2) sample *= 2
        return sample
    }
}
