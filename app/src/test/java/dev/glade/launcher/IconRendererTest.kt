package dev.glade.launcher

import org.junit.Assert.*
import org.junit.Test

class IconRendererTest {
    private val ink = 0xff143050.toInt()
    private val paper = 0xffdef2ff.toInt()

    @Test fun legacyIconsKeepContrastEvenWhenPaleAndTransparent() {
        assertEquals(0xff303236.toInt(), legacyBackdrop(intArrayOf(0, -1, 0, 0, 0)))
        assertEquals(-1, legacyBackdrop(intArrayOf(0x00ffffff, 0xff122133.toInt())))
    }

    @Test fun everyOpacityMapsToTheCorrectTint() {
        val art = IntArray(256) { it shl 24 }
        tintIconPixels(art, 16, 0xff000000.toInt(), -1, useMask = true)
        for (i in 0..255) assertEquals(0xff000000.toInt() or ((255 - i) * 0x010101), art[i])
    }

    @Test fun monochromeUsesOnlyAlphaAndPreservesSoftEdges() {
        val art = intArrayOf(0x00123456, 0x80000000.toInt(), -1, 0xff000000.toInt())
        tintIconPixels(art, 2, ink, paper, useMask = true)
        assertArrayEquals(intArrayOf(paper, 0xff7991a7.toInt(), ink, ink), art)
    }

    @Test fun opaqueIconsWithLightDarkAndEqualBrightnessArtworkKeepTheirMarks() {
        for ((background, mark) in listOf(
            -1 to 0xff000000.toInt(),
            0xff000000.toInt() to -1,
            0xffff0000.toInt() to 0xff004c00.toInt()
        )) {
            val art = IntArray(9) { if (it == 4) mark else background }
            tintIconPixels(art, 3, ink, paper, useMask = false)
            assertArrayEquals(IntArray(9) { if (it == 4) ink else paper }, art)
        }
    }

    @Test fun legacySilhouettesSurviveTransparentMargins() {
        val art = IntArray(9) { if (it == 4) 0xff0089ab.toInt() else 0 }
        tintIconPixels(art, 3, ink, paper, useMask = false)
        assertArrayEquals(IntArray(9) { if (it == 4) ink else paper }, art)
    }

    @Test fun transparentLegacyIconKeepsBackgroundGlyphAndBorderDistinct() {
        val art = IntArray(25) { if (it / 5 in 1..3 && it % 5 in 1..3) -1 else 0 }
        art[12] = 0xff512b89.toInt()
        tintIconPixels(art, 5, ink, paper, useMask = false)
        assertEquals(paper, art.first())
        assertEquals(ink, art[12])
        assertNotEquals(paper, art[11])
        assertNotEquals(ink, art[11])
    }
}
