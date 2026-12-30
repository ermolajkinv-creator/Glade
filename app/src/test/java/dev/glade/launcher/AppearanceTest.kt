package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun remembersEditsIncludingBlackAndAutomatic() {
        for (color in listOf(null, 0, 0xffffff, 0xf93612)) {
            val style = Appearance(true, color, IconShape.SOFT, 44, 5, labels = false, dock = false)
            assertEquals(style, Appearance.decode(style.encode()))
        }
        assertEquals(Appearance(), Appearance.decode(Appearance().encode()))
    }

    @Test fun badSettingsRecover() {
        assertEquals(Appearance(), Appearance.decode(null))
        assertEquals(Appearance(), Appearance.decode("1|oops|16777216|other|-1|72|oops|oops"))
        assertEquals(Appearance(), Appearance.decode("2|true|22|TILE|40|6|false|false"))
    }

    @Test fun colorSyntax() {
        assertEquals(0x1af02e, parseRGB(" #1af02E "))
        assertEquals(0, parseRGB("000000"))
        listOf("", "FFF", "abcdex", "1234567", "-12345", "+12345", "ff00ffff").forEach {
            assertNull(parseRGB(it))
        }
    }

    @Test fun gridIsBoundedByAvailableSpace() {
        assertEquals(4, Appearance().grid(336))
        assertEquals(10, Appearance().grid(1000))
        assertEquals(1, Appearance().grid(0))
        assertEquals(4, Appearance(size = 64, columns = 6).grid(300))
        assertEquals(6, Appearance(size = 64, columns = 6).grid(500))
    }
}
