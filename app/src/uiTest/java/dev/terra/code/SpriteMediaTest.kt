package dev.terra.code

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A PNG fixture with a green background, opaque foreground and transparent edge. */
internal fun spritePng(context: Context, width: Int = 24, height: Int = 16): Uri {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.GREEN)
    bitmap.setPixel(1, 0, Color.RED)
    bitmap.setPixel(2, 0, Color.TRANSPARENT)
    bitmap.setPixel(3, 0, Color.argb(128, 0, 0, 255))
    val bytes = ByteArrayOutputStream().use {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        it.toByteArray()
    }
    bitmap.recycle()
    val uri = Uri.parse("content://tests/sprite-$width-$height.png")
    shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
    return uri
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SpriteMediaTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun greenKeyIsReversibleAndRetainsTransparencyAcrossSaves() {
        val frame = importSprite(context, spritePng(context))
        assertEquals(24, frame.width)
        assertEquals(16, frame.height)
        val options = SpriteOptions(sizeDp = 176, intervalMs = 255, speak = false, green = true,
            pitch = 118, rate = 86)
        saveSpriteDraft(context, "star", SpriteDraft(listOf(frame), options))
        val sprites = loadSpritePack(context, "star")
        val keyed = sprites.frames.single()
        assertEquals(0, Color.alpha(keyed.getPixel(0, 0)))
        assertEquals(Color.RED, keyed.getPixel(1, 0))
        assertEquals(0, Color.alpha(keyed.getPixel(2, 0)))
        assertEquals(128, Color.alpha(keyed.getPixel(3, 0)))
        assertFalse(sprites.speak)
        assertEquals(118, sprites.pitch)
        assertEquals(86, sprites.rate)
        assertEquals(176, sprites.sizeDp)
        assertEquals(255, sprites.intervalMs)
        val draft = readSpriteDraft(context, "star")
        assertEquals(options, draft.options)
        assertEquals(Color.GREEN, draft.frames.single().getPixel(0, 0))
        saveSpriteDraft(context, "star", draft.copy(options = options.copy(green = false)))
        assertEquals(Color.GREEN, loadSpritePack(context, "star").frames.single().getPixel(0, 0))
    }

    @Test fun importsOnlyAResizedCopyAndCleansUpTemporaryFiles() {
        val frame = importSprite(context, spritePng(context, 1600, 800))
        assertEquals(384, frame.width)
        assertEquals(192, frame.height)
        assertEquals(Color.GREEN, frame.getPixel(176, 90))
        val bad = Uri.parse("content://tests/broken.png")
        shadowOf(context.contentResolver).registerInputStream(bad, ByteArrayInputStream(byteArrayOf(3, 7)))
        assertTrue(runCatching { importSprite(context, bad) }.isFailure)
        assertTrue(context.cacheDir.listFiles().orEmpty().none { it.name.startsWith("sprite-") })
    }

    @Test fun anInvalidFrameDoesNotEraseEitherProfilesLastGoodPack() {
        val frame = importSprite(context, spritePng(context))
        saveSpriteDraft(context, "first", SpriteDraft(listOf(frame)))
        saveSpriteDraft(context, "second", SpriteDraft(listOf(frame, frame)))
        val tooLarge = Bitmap.createBitmap(500, 60, Bitmap.Config.ARGB_8888)
        assertThrows(IllegalArgumentException::class.java) {
            saveSpriteDraft(context, "first", SpriteDraft(listOf(tooLarge)))
        }
        assertEquals(1, loadSpritePack(context, "first").frames.size)
        deleteSpritePack(context, "first")
        assertTrue(loadSpritePack(context, "first").frames.isEmpty())
        assertEquals(2, loadSpritePack(context, "second").frames.size)
    }
}
