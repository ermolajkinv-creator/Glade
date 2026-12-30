package dev.terra.code

import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** No online requests. Exercise the dialog on a narrow phone and cancel before any write. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w360dp-h720dp-night-xhdpi")
class ModelHubUiTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun invalidLinkAndCancelledInstallLeaveTheModelAlone() {
        val context = ui.activity
        val before = ModelTransfer.state.value
        ui.setContent { MaterialTheme { ModelManager(Modifier.verticalScroll(rememberScrollState())) {} } }
        fun tap(node: SemanticsNodeInteraction) {
            node.performSemanticsAction(SemanticsActions.OnClick)
            ui.mainClock.advanceTimeBy(400)
            ui.waitForIdle()
        }

        tap(ui.onNodeWithText(context.getString(R.string.hub_open)).performScrollTo())
        ui.onNode(hasSetTextAction()).performTextReplacement("https://example.org/model.gguf")
        tap(ui.onNodeWithContentDescription(context.getString(R.string.hub_search)))
        ui.onNodeWithText(context.getString(R.string.hub_bad_link)).assertExists()
        tap(ui.onNodeWithContentDescription(context.getString(R.string.hub_close)))
        tap(ui.onNodeWithText("Qwen", substring = true).performScrollTo())
        ui.onNodeWithText(qwenModel.title).assertExists()
        tap(ui.onNodeWithText(context.getString(android.R.string.cancel)))
        ui.onNodeWithText(qwenModel.title).assertDoesNotExist()
        assertEquals(before, ModelTransfer.state.value)
    }
}
