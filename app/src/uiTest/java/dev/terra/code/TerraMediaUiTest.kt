package dev.terra.code

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild
import org.robolectric.shadows.ShadowVMRuntime

// The JNI bridge caches its ABI on first use. All test activities and
// services in the same simulated process must agree before they launch.
internal class Arm64Device : ExternalResource() {
    override fun before() {
        ShadowVMRuntime.setIs64Bit(true)
        ShadowBuild.setSupported64BitAbis(arrayOf("arm64-v8a"))
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a"))
    }
}

/** Exercise the real settings, catalog and photo flows without network or physical devices. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w360dp-h720dp-night-xhdpi")
class TerraMediaUiTest {
    private val ui = createAndroidComposeRule<MainActivity>()

    @get:Rule val lifecycle: RuleChain = RuleChain.outerRule(Arm64Device()).around(ui)

    private val context get() = ui.activity
    private val prefs get() = context.getSharedPreferences("terra_chat", Context.MODE_PRIVATE)
    private fun title(id: Int) = context.getString(id)
    private fun settle() {
        ui.mainClock.advanceTimeBy(500)
        ui.waitForIdle()
    }

    private fun SemanticsNodeInteraction.reveal(): SemanticsNodeInteraction {
        if (hasAnyAncestor(hasScrollAction()).matches(fetchSemanticsNode())) performScrollTo()
        settle()
        return assertIsDisplayed()
    }

    private fun control(text: String) =
        ui.onAllNodes((hasText(text) or hasContentDescription(text)) and hasClickAction()).onLast()

    private fun tap(text: String) {
        control(text).reveal().assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }
    private fun tap(id: Int) = tap(title(id))

    @Test fun liteGpuPreferenceSurvivesRecreationAndLeavesGgufAlone() {
        val oldGguf = prefs.all["gpu"]
        tap(R.string.chat_model)
        val label = title(R.string.lite_gpu)
        control(label).reveal().assertIsOn().assertTextContains(title(R.string.lite_gpu_info))
        tap(label)
        control(label).assertIsOff()
        assertFalse(prefs.getBoolean(LITE_GPU_PREF, true))
        tap(R.string.chat_ready)
        ui.activityRule.scenario.recreate()
        settle()
        tap(R.string.chat_model)
        control(label).reveal().assertIsOff().assertTextContains(title(R.string.lite_cpu_info))
        tap(label)
        control(label).assertIsOn()
        assertTrue(prefs.getBoolean(LITE_GPU_PREF, false))
        assertEquals(oldGguf, prefs.all["gpu"])
    }

    @Test fun cancellingLiteDownloadsNeverStartsATransfer() {
        val before = LiteTransfer.state.value
        tap(R.string.chat_model)
        tap(R.string.lite_catalog)
        val variants = listOf(
            "Gemma 4 E4B IT" to "gemma-4-E4B-it.litertlm",
            "Gemma 4 E2B IT" to "gemma-4-E2B-it.litertlm",
            "Gemma 4 E4B IT · GPU" to "gemma-4-E4B-it-gpu.litertlm",
            "Gemma 4 E2B IT · GPU" to "gemma-4-E2B-it-gpu.litertlm"
        )
        for ((name, file) in variants) {
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name))
            tap(name)
            ui.onNodeWithText(file).reveal()
            control(title(R.string.gal_download)).reveal()
            tap(R.string.close)
            ui.onNodeWithText(file).assertDoesNotExist()
            assertEquals(before, LiteTransfer.state.value)
            assertFalse(context.liteModel().exists())
        }
    }

    @Test fun invalidLiteLinkStaysInDialogWithoutStartingATransfer() {
        val before = LiteTransfer.state.value
        tap(R.string.lm_menu)
        tap(R.string.lm_gallery)
        tap(R.string.gal_link)
        ui.onNode(hasSetTextAction() and hasText(title(R.string.gal_url)))
            .performTextReplacement("http://example.org/bad")
        tap(R.string.gal_check)
        ui.onNodeWithText(title(R.string.gal_link_invalid)).reveal()
        tap(R.string.close)
        ui.onNodeWithText(title(R.string.gal_link_invalid)).assertDoesNotExist()
        assertEquals(before, LiteTransfer.state.value)
        assertFalse(context.liteModel().exists())
    }

    private fun newBot() {
        tap(R.string.lm_menu)
        tap("LittleTerras")
        tap(R.string.lt_lyra)
    }

    private fun waitForPortrait() {
        val preview = title(R.string.lt_portrait)
        ui.waitUntil(5_000) {
            ui.onAllNodes(hasContentDescription(preview) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun saveBot(): LittleTerra {
        tap(R.string.lt_save)
        ui.waitUntil(5_000) {
            readBots(prefs.getString("bots", null)).isNotEmpty() &&
                ui.onAllNodesWithContentDescription(title(R.string.ai_manage)).fetchSemanticsNodes().isNotEmpty() &&
                ui.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()
        }
        settle()
        return readBots(prefs.getString("bots", null)).single()
    }

    @Test fun importedPhotoCanBeRemovedAfterRestart() {
        newBot()
        tap(R.string.lt_gallery)
        val picker = shadowOf(context).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.intent.action)
        val photo = spritePng(context, 96, 96)
        ui.runOnIdle {
            shadowOf(context).receiveResult(picker.intent, Activity.RESULT_OK, Intent().setData(photo))
        }
        waitForPortrait()
        val bot = saveBot()
        assertNotNull(readPortrait(context, bot.id))
        assertEquals(1, loadSpritePack(context, bot.id).frames.size)
        ui.activityRule.scenario.recreate()
        settle()
        tap(R.string.ai_manage)
        val edit = context.getString(R.string.lt_edit, bot.name)
        ui.waitUntil(5_000) { ui.onAllNodesWithContentDescription(edit).fetchSemanticsNodes().isNotEmpty() }
        tap(edit)
        waitForPortrait()
        tap(R.string.lt_portrait_remove)
        tap(R.string.lt_save)
        ui.waitUntil(5_000) { readPortrait(context, bot.id) == null }
        assertTrue(loadSpritePack(context, bot.id).frames.isEmpty())
        assertEquals(bot.id, readBots(prefs.getString("bots", null)).single().id)
    }

    @Test fun cameraWritesToPrivateProviderAndCancelledRetakePreservesThePicture() {
        // Each Robolectric sandbox gets a new cache directory. Attach the
        // real provider for this sandbox before requesting a capture URI.
        val authority = context.packageName + ".photos"
        val info = context.packageManager.resolveContentProvider(authority, android.content.pm.PackageManager.GET_META_DATA)
        androidx.core.content.FileProvider().attachInfo(context, requireNotNull(info))
        newBot()
        tap(R.string.lt_camera)
        val capture = checkNotNull(shadowOf(context).nextStartedActivityForResult) { "Camera did not open" }
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, capture.intent.action)
        val destination = requireNotNull(
            capture.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java)
        )
        assertEquals("content", destination.scheme)
        assertEquals(context.packageName + ".photos", destination.authority)
        assertEquals(destination, capture.intent.clipData?.getItemAt(0)?.uri)
        assertTrue(capture.intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
        val resolver = context.contentResolver
        requireNotNull(resolver.openInputStream(spritePng(context, 96, 96))).use { source ->
            requireNotNull(resolver.openOutputStream(destination)).use { output -> source.copyTo(output) }
        }
        ui.runOnIdle { shadowOf(context).receiveResult(capture.intent, Activity.RESULT_OK, null) }
        waitForPortrait()
        tap(R.string.lt_camera)
        val retry = checkNotNull(shadowOf(context).nextStartedActivityForResult) {
            "Camera launcher disappeared after the first result"
        }
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, retry.intent.action)
        assertNotEquals(destination, retry.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java))
        ui.runOnIdle { shadowOf(context).receiveResult(retry.intent, Activity.RESULT_CANCELED, null) }
        settle()
        waitForPortrait()
        val bot = saveBot()
        val image = requireNotNull(readPortrait(context, bot.id))
        assertEquals(android.graphics.Color.GREEN, image.getPixel(image.width / 2, image.height / 2))
        assertTrue(context.cacheDir.resolve("photo-captures").listFiles().isNullOrEmpty())
    }
}
