package io.nekohasekai.sagernet.ui.appearance

import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun missingOrUnknownStyleKeepsClassic() {
        for (value in listOf(null, "", "old", "GLASS")) {
            assertEquals(InterfaceStyle.CLASSIC, InterfaceStyle.from(value))
        }
    }

    @Test fun storedStylesRoundTrip() {
        InterfaceStyle.entries.forEach { assertEquals(it, InterfaceStyle.from(it.id)) }
        assertFalse(Appearance(InterfaceStyle.CLASSIC, 100).modern)
        assertFalse(Appearance(InterfaceStyle.MIUIX, 100).glass)
        assertTrue(Appearance(InterfaceStyle.GLASS, 0).modern)
    }

    @Test fun photosAreSampledBeforeDecoding() {
        assertEquals(1, ImageLimits.sampleSize(720, 1600))
        assertEquals(2, ImageLimits.sampleSize(4032, 3024))
        assertEquals(32, ImageLimits.sampleSize(1, 65535))
        assertEquals(32, ImageLimits.sampleSize(65535, 65535))
    }

    @Test fun unsupportedBoundsAreRejected() {
        for (width in listOf(-1, 0, 65536, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { ImageLimits.sampleSize(width, 1) }
            assertThrows(IllegalArgumentException::class.java) { ImageLimits.sampleSize(1, width) }
        }
    }
}
