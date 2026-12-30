package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class FoldTest {
    @Test fun coverUnfoldAndLandscapePhone() {
        for ((w,h) in listOf(390 to 780, 820 to 390, 320 to 800)) {
            assertEquals(Split(), splitFor(w,h,FoldMode.AUTO,false,null))
        }
        assertEquals(Split(), splitFor(800, 700, FoldMode.AUTO, false, null))
        assertEquals(Split(Pane(right = 404), Pane(left = 404)),
            splitFor(800, 700, FoldMode.DUAL, false, null))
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

    @Test fun physicalGapAndPartiallyFoldedStatesAreDistinctFromFlat() {
        val flat = Hinge(true, 380, 380, false, halfOpen = false)
        val split = splitFor(800, 700, FoldMode.AUTO, false, flat)
        assertNull(split.info)
        assertTrue(innerDisplay(800, 700, flat, split))
        assertEquals(Pane(left = 384), splitFor(800, 700, FoldMode.AUTO, false, flat.copy(halfOpen = true)).apps)
        assertNotNull(splitFor(800, 700, FoldMode.AUTO, false, flat.copy(occludes = true)).info)
        assertNotNull(splitFor(800, 700, FoldMode.DUAL, false, flat).info)
        assertFalse(innerDisplay(840, 390, null, Split()))
        assertFalse(innerDisplay(320, 740, flat, Split()))
        assertTrue(innerDisplay(600, 440, null, Split()))
        assertTrue(innerDisplay(420, 800, Hinge(false,390,390,false), Split()))
    }

    @Test fun explicitInnerGridKeepsTapTargetsOnNarrowPanesAndRestoresOnUnfold() {
        val original = Appearance(size = 72, columns = 5, innerColumns = 9, innerDrawerColumns = 8, innerSize = 84)
        val wide = original.forDisplay(true)
        assertEquals(9, wide.fitted(804).columns)
        assertEquals(8, wide.fitted(804, true).columns)
        assertEquals(5, wide.fitted(302).columns)
        assertEquals(52, wide.fitted(302).size)
        assertEquals(84, wide.fitted(902).size)
        assertEquals(original, original.forDisplay(false))
        assertEquals(4, Appearance().fitted(286).columns)
        assertTrue(Appearance(columns = 3).fitted(802, true).columns >= 8)
    }
}
