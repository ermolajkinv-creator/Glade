package dev.glade.launcher

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.*
import org.junit.Test

class LaunchMotionTest {
    private val icon = Rect(36f, 600f, 100f, 664f)
    private val pane = Rect(0f, 0f, 390f, 820f)
    private val style = Appearance(motion = Motion.STANDARD)

    @Test fun morphStartsAtIconAndAllEffectsReachTheWholePane() {
        assertEquals(icon, launchBounds(LaunchEffect.MORPH, icon, pane, 0f))
        val settling = launchBounds(LaunchEffect.MORPH, icon, pane, .25f, returning = true)
        val opening = launchBounds(LaunchEffect.MORPH, icon, pane, .25f)
        assertTrue(settling.width < opening.width)
        for (effect in LaunchEffect.entries) {
            assertEquals(pane, launchBounds(effect, icon, pane, 1f))
            val half = launchBounds(effect, icon, pane, .5f)
            assertFalse(half.isEmpty)
            when (effect) {
                LaunchEffect.MORPH -> assertTrue(half.width > icon.width && half.height < pane.height)
                LaunchEffect.LIFT -> assertTrue(half.top > pane.top && half.bottom > pane.bottom)
                LaunchEffect.DISSOLVE -> assertEquals(pane, half)
            }
        }
    }

    @Test fun returningFromAnyFramePreservesBoundsAndOnlyFadesOut() {
        for (effect in LaunchEffect.entries) {
            for (start in listOf(0f, .1f, .28f, .51f, .93f, 1f)) {
                assertEquals(launchBounds(effect, icon, pane, start),
                    launchBounds(effect, icon, pane, start, returning = true, from = start))
                var cover = launchCover(effect, start, returning = false)
                assertEquals(cover, launchCover(effect, start, returning = true, from = start), 0f)
                for (i in 99 downTo 0) {
                    val next = launchCover(effect, start * (i / 100f), returning = true, from = start)
                    assertTrue(next in 0f..cover)
                    cover = next
                }
                assertEquals(0f, cover, 0f)
            }
        }
    }

    @Test fun correctSideOfTheHingeAtAnyDensity() {
        val window = Size(1600f, 1480f)
        for (swap in listOf(false, true)) {
            val dual = splitFor(800, 740, FoldMode.AUTO, swap, Hinge(true, 320, 340, true))
            assertEquals(Rect(0f, 0f, 632f, 1480f), dual.launchPane(window, 2f, icon))
            assertEquals(Rect(688f, 0f, 1600f, 1480f),
                dual.launchPane(window, 2f, Rect(800f, 590f, 900f, 690f)))
            assertNull(dual.launchPane(window, 2f, Rect(640f, 600f, 680f, 650f)))
            assertNull(dual.launchPane(window, 2f, Rect(100f, 1590f, 200f, 1690f)))
            val tabletop = splitFor(800, 740, FoldMode.AUTO, swap, Hinge(false, 335, 341, true))
            assertEquals(Rect(0f, 0f, 1600f, 662f), tabletop.launchPane(window, 2f, icon))
        }
    }

    @Test fun parallelTimelinesDoNotDoubleTheZoomOrResetBetweenTaps() {
        val motion = LaunchMotion()
        motion.returning = Flight("old", LaunchAnchor(icon, null), style, .5f)
        val outgoing = Departure("new", LaunchAnchor(icon, null), style) { true }
        val startingDepth = motion.depth
        motion.outgoing = outgoing
        assertEquals(startingDepth, motion.depth)
        for (frame in 0..100) {
            val t = frame / 100f
            outgoing.flight.progress = t
            motion.returning!!.progress = .5f * (1f - t)
            assertTrue(motion.depth in .1f..1f)
        }
        assertEquals(1f, motion.depth)
        motion.clear()
        assertEquals(0f, motion.depth)
    }

    @Test fun leavingHomeBeforeDispatchDropsTheUnsentIntent() {
        val motion = LaunchMotion()
        motion.outgoing = Departure("app", LaunchAnchor(icon, null), style) { error("Cancelled") }
        motion.pause()
        assertNull(motion.outgoing)
        assertNull(motion.returning)
    }

    @Test fun fastHalvesTheDurationAndOffSkipsIt() {
        assertEquals(220, style.launchMillis)
        assertEquals(160, style.copy(motion = Motion.FAST, launchDuration = 320).launchMillis)
        assertEquals(0, style.copy(motion = Motion.OFF).launchMillis)
        assertEquals(140, style.copy(launchDuration = -1).launchMillis)
    }
}
