package dev.terra.code

import org.junit.Assert.*
import org.junit.Test

class SpritePackTest {
    @Test fun restingAndTalkingWithZeroOneTwoOrSixImages() {
        for (tick in 0..15) {
            assertEquals(0, spriteFrameIndex(0, true, tick))
            assertEquals(0, spriteFrameIndex(1, true, tick))
            assertEquals(0, spriteFrameIndex(6, false, tick))
            assertEquals(tick % 2, spriteFrameIndex(2, true, tick))
            assertEquals(tick % 6, spriteFrameIndex(6, true, tick))
        }
        assertEquals(5, spriteFrameIndex(6, true, -1))
    }

    @Test fun keyCutsGreenAndPreservesNeutralAndNonGreenPixels() {
        assertEquals(0, spritePixel(0xff00ff00.toInt(), 50))
        assertEquals(0, spritePixel(0x8000de00.toInt(), 50))
        for (color in listOf(0x80404040.toInt(), 0x7f45aaff, 0xffffb1d1.toInt(), 0xffffff, 0)) {
            assertEquals(color, spritePixel(color, 16))
        }
    }

    @Test fun keyThresholdFeathersWithoutRaisingPngAlpha() {
        val translucent = 0x80326432.toInt()
        assertEquals(0, spritePixel(translucent, 30))
        assertEquals(0x40326432, spritePixel(translucent, 50))
        assertEquals(translucent, spritePixel(translucent, 80))
        val alpha = (16..200).map { spritePixel(translucent, it) ushr 24 }
        assertTrue(alpha.all { it in 0..128 })
        assertEquals(alpha.sorted(), alpha)
    }

    @Test fun settingsStayWithinPreviewAndServiceLimits() {
        val defaults = SpriteOptions()
        val voice = SpriteOptions(pitch = 60, rate = 260).bounded()
        assertEquals(70, voice.pitch)
        assertEquals(165, voice.rate)
        assertEquals(defaults, defaults.bounded())
        assertTrue(defaults.speak)
        assertFalse(defaults.green)
        val invalid = SpriteOptions(-20, 0, false, true, -80)
        assertEquals(SpriteOptions(64, 80, false, true, 16), invalid.bounded())
        assertEquals(SpriteOptions(256, 600, true, false, 200),
            SpriteOptions(2000, 100000, threshold = 1000).bounded())
    }

    @Test fun downsampleBeforeDecodingAndRejectImpossibleDimensions() {
        assertEquals(1, spriteSample(120, 120))
        assertEquals(2, spriteSample(768, 384))
        assertEquals(8, spriteSample(4096, 3072))
        assertEquals(16, spriteSample(4800, 8000))
        assertThrows(IllegalArgumentException::class.java) { spriteSample(0, 22) }
        assertThrows(IllegalArgumentException::class.java) { spriteSample(1, Int.MAX_VALUE) }
        assertThrows(IllegalArgumentException::class.java) { spriteSample(32768, 32768) }
    }
}
