package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class FoldTest {
    @Test fun coverUnfoldAndLandscapePhone() {
        for ((w,h) in listOf(390 to 780, 820 to 390, 320 to 800)) {
            assertEquals(Split(), splitFor(w,h,FoldMode.AUTO,false,null))
        }
        assertEquals(Split(Pane(right = 404), Pane(left = 404)),
            splitFor(800, 700, FoldMode.AUTO, false, null))
        assertEquals(Split(), splitFor(850, 710, FoldMode.SINGLE, false, null))
        assertNotNull(splitFor(512, 650, FoldMode.DUAL, false, null).info)
        assertNull(splitFor(392, 760, FoldMode.DUAL, false, null).info)
    }

    @Test fun respectsOffCenterHingeAndPanesSwap() {
        val hinge = Hinge(true, 320, 340, true)
        val a = splitFor(800, 740, FoldMode.AUTO, false, hinge)
        val b = splitFor(800, 740, FoldMode.AUTO, true, hinge)
        assertEquals(Pane(right = 484), a.info)
        assertEquals(Pane(left = 344), a.apps)
        assertEquals(a.info, b.apps)
        assertEquals(b.info, a.apps)
        assertEquals(Split(apps = a.apps), splitFor(800, 740, FoldMode.SINGLE, false, hinge))
    }

    @Test fun tabletopAndNarrowPaneFallback() {
        assertEquals(Split(Pane(bottom = 414), Pane(top = 394)),
            splitFor(420, 800, FoldMode.AUTO, false, Hinge(false,390,390,false)))
        assertEquals(Split(apps = Pane(left = 208)),
            splitFor(680, 800, FoldMode.AUTO, false, Hinge(true,200,204,true)))
        assertEquals(Split(), splitFor(360, 800, FoldMode.AUTO, false, Hinge(true,380,380,false)))
    }
}
