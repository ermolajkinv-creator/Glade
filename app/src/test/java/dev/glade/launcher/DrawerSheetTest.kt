package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class DrawerSheetTest {
    @Test fun coverDisplayPutsFirstRowWithinReach() {
        assertEquals(.62f, drawerFraction(360f, 800f, true), .001f)
        assertEquals(496f, drawerFraction(320f, 700f, true) * 700f, .01f)
    }

    @Test fun keepTheGridUsableOnShortOrWidePanes() {
        assertEquals(1f, drawerFraction(360f, 440f, true))
        assertEquals(1f, drawerFraction(820f, 900f, true))
        assertEquals(1f, drawerFraction(520f, 610f, true))
        assertEquals(1f, drawerFraction(360f, 800f, false))
    }
}
