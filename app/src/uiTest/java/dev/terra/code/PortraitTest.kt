package dev.terra.code

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PortraitTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun solid(color: Int) = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
    }

    @Test fun cancelCommitCopyAndDeleteDoNotMutateOtherCharacters() = runBlocking {
        writePortrait(context, "A", solid(Color.RED))
        val edit = PortraitEdit("A")
        edit.stage(context, solid(Color.BLUE))
        assertEquals(Color.BLUE, readPortrait(context, edit.id, true)!!.getPixel(0, 0))
        assertEquals(Color.RED, readPortrait(context, "A")!!.getPixel(0, 0))
        val temporary = edit.id
        edit.reset(context, "A")
        assertNull(readPortrait(context, temporary, true))
        assertEquals(Color.RED, readPortrait(context, "A")!!.getPixel(0, 0))
        edit.commit(context, "B")
        edit.stage(context, solid(Color.GREEN))
        edit.commit(context, "A")
        assertEquals(Color.GREEN, readPortrait(context, "A")!!.getPixel(0, 0))
        assertEquals(Color.RED, readPortrait(context, "B")!!.getPixel(0, 0))
        deleteSpritePack(context, "A")
        assertNull(readPortrait(context, "A"))
        assertEquals(Color.RED, readPortrait(context, "B")!!.getPixel(0, 0))
        edit.commit(context, "B")
        assertNull(readPortrait(context, "B"))
    }

    @Test fun studioUsesPortraitOnlyWhenThereAreNoCustomFrames() {
        writePortrait(context, "bot", solid(Color.GREEN))
        assertEquals(Color.GREEN, loadSpritePack(context, "bot").frames.single().getPixel(0, 0))
        val options = SpriteOptions(green = true)
        saveSpriteDraft(context, "bot", SpriteDraft(options = options))
        assertEquals(0, Color.alpha(loadSpritePack(context, "bot").frames.single().getPixel(0, 0)))
        saveSpriteDraft(context, "bot", SpriteDraft(listOf(solid(Color.BLUE)), options))
        assertEquals(Color.BLUE, loadSpritePack(context, "bot").frames.single().getPixel(0, 0))
        assertEquals(Color.GREEN, readPortrait(context, "bot")!!.getPixel(0, 0))
        deleteSpritePack(context, "bot")
        assertTrue(loadSpritePack(context, "bot").frames.isEmpty())
    }

    @Test fun cameraProviderExposesOnlyTemporaryOutputs() {
        val authority = context.packageName + ".photos"
        // FileProvider caches paths by authority, while Robolectric changes the cache root per test.
        val info = context.packageManager.resolveContentProvider(authority, android.content.pm.PackageManager.GET_META_DATA)
        FileProvider().attachInfo(context, requireNotNull(info))
        val output = File(context.cacheDir, "photo-captures/example.jpg")
        val uri = FileProvider.getUriForFile(context, authority, output)
        assertEquals("content", uri.scheme)
        assertEquals(authority, uri.authority)
        for (dir in listOf(context.filesDir, File(context.cacheDir, "portrait-drafts"), context.cacheDir)) {
            assertThrows(IllegalArgumentException::class.java) {
                FileProvider.getUriForFile(context, authority, File(dir, "private.png"))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { writePortrait(context, "../escape", null) }
    }
}
