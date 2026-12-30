package dev.terra.code

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** End-to-end UI flows that use the real activity, preferences and document results.
 *  No network, model download, device or application signing key is needed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w390dp-h844dp-night-xhdpi")
class TerraUiTest {
    private val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val lifecycle: RuleChain = RuleChain.outerRule(Arm64Device()).around(ui)
    private val context get() = ui.activity
    private fun title(id: Int, vararg args: Any) = context.getString(id, *args)
    private fun label(name: String) = hasText(name) or hasContentDescription(name)
    private fun button(name: String) = ui.onAllNodes(label(name) and hasClickAction()).onLast()
    private fun button(id: Int) = button(title(id))
    private fun settle() {
        ui.mainClock.advanceTimeBy(500)
        ui.waitForIdle()
    }

    private fun SemanticsNodeInteraction.reveal(): SemanticsNodeInteraction {
        // Only scroll controls nested in a scrollable viewport, leaving pinned headers fixed.
        if (hasAnyAncestor(hasScrollAction()).matches(fetchSemanticsNode())) performScrollTo()
        settle()
        return assertIsDisplayed()
    }
    private fun tap(target: SemanticsNodeInteraction) {
        target.reveal().performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }
    private fun tap(id: Int) = tap(button(id))
    private fun tap(name: String) = tap(button(name))
    private fun type(id: Int, value: String) {
        ui.onAllNodes(label(title(id)) and hasSetTextAction()).onLast().reveal()
            .performTextReplacement(value)
        settle()
    }
    private fun navigate(value: String) {
        if (ui.onAllNodesWithContentDescription(title(R.string.lm_menu)).fetchSemanticsNodes().isNotEmpty())
            tap(R.string.lm_menu)
        tap(value)
    }
    private fun write(value: String) {
        ui.onNode(hasSetTextAction()).performTextReplacement(value)
        settle()
    }
    private fun present(value: String) = ui.onAllNodesWithText(value).onLast().reveal()
    private fun absent(value: String) = ui.onAllNodesWithText(value).assertCountEquals(0)
    private fun restart() {
        ui.activityRule.scenario.recreate()
        settle()
    }

    @Test fun quickPresetAppendsToExistingDraftWithoutSending() {
        write("Раньше у меня было 100 Эло")
        tap("Объяснить тему")
        ui.onNode(hasText("Тема") and hasSetTextAction()).performTextReplacement("Вилка")
        settle()
        tap(R.string.lm_insert)
        ui.onNode(hasSetTextAction()).assertTextContains("Вилка", substring = true)
            .assertTextContains("100 Эло", substring = true)
        assertTrue(Dialogs(context, "talk").index().isEmpty())
    }

    @Test fun searchOnlyArmsForTheCurrentConversation() {
        tap(R.string.lm_search)
        tap(R.string.lm_web_enable)
        button(R.string.lm_search).assertIsSelected()
        tap(ui.onNodeWithContentDescription(title(R.string.ai_new)))
        button(R.string.lm_search).assertIsNotSelected()
        tap(R.string.lm_search)
        tap(R.string.chat_cancel)
        button(R.string.lm_search).assertIsNotSelected()
    }

    @Test fun automaticSearchSurvivesRestartAndNewChatsUntilTurnedOff() {
        tap(R.string.lm_search)
        tap(R.string.web_auto_enable)
        button(R.string.web_auto).assertIsSelected()
        restart()
        button(R.string.web_auto).assertIsSelected()
        tap(ui.onNodeWithContentDescription(title(R.string.ai_new)))
        button(R.string.web_auto).assertIsSelected()
        tap(R.string.web_auto)
        tap(R.string.chat_cancel)
        button(R.string.web_auto).assertIsSelected()
        tap(R.string.web_auto)
        tap(R.string.web_off)
        button(R.string.lm_search).assertIsNotSelected()
        restart()
        button(R.string.lm_search).assertIsNotSelected()
    }

    @Test fun automaticSearchPreferencesAreIndependentForChatAndCode() {
        tap(R.string.lm_search)
        tap(R.string.web_auto_enable)
        navigate(title(R.string.lm_code))
        button(R.string.lm_search).assertIsNotSelected()
        tap(R.string.lm_search)
        tap(R.string.web_auto_enable)
        button(R.string.web_auto).assertIsSelected()
        navigate(title(R.string.lm_dialog))
        tap(R.string.web_auto)
        tap(R.string.web_off)
        button(R.string.lm_search).assertIsNotSelected()
        navigate(title(R.string.lm_code))
        button(R.string.web_auto).assertIsSelected()
    }

    @Test fun slashAndRuleStayOnOneThread() {
        write("/study")
        tap(R.string.chat_send)
        present("/study")
        tap(R.string.rule_library)
        tap(R.string.rule_short)
        present(title(R.string.rule_short))
        restart()
        present("/study")
        present(title(R.string.rule_short))
        tap(ui.onNodeWithContentDescription(title(R.string.ai_new)))
        absent("/study")
        absent(title(R.string.rule_short))
    }

    @Test @Config(qualifiers = "ru-rRU-w768dp-h854dp-night-hdpi")
    fun foldShowsRecentChatsAndSidebarTogether() {
        val store = Dialogs(context, "talk")
        val chat = store.open().answered("Где король?", "На e1", false)
        store.save(chat)
        restart()
        ui.onNodeWithText("На e1").assertIsDisplayed()
        tap(R.string.ai_new)
        present(title(R.string.lm_start))
        ui.onNodeWithText("Где король?").assertIsDisplayed().performClick()
        settle()
        present("На e1")
        navigate(title(R.string.lm_gallery))
        present(title(R.string.lm_gallery))
    }

    @Test fun draftsAreSeparateEvenBeforeFirstMessage() {
        write("Куда поставить ладью?")
        navigate(title(R.string.lm_code))
        absent("Куда поставить ладью?")
        write("Напиши цикл")
        navigate(title(R.string.lm_dialog))
        present("Куда поставить ладью?")
        navigate(title(R.string.lm_code))
        present("Напиши цикл")
        tap(R.string.chat_model)
        tap(R.string.chat_ready)
        present("Напиши цикл")
    }

    @Test fun switchingToCodeDoesNotExposeAConversationFromChat() {
        val store = Dialogs(context, "talk")
        store.save(store.open().answered("Объясни вилку", "Одна фигура атакует сразу две.", false))
        restart()
        present("Одна фигура атакует сразу две.")
        navigate(title(R.string.lm_code))
        absent("Одна фигура атакует сразу две.")
        navigate(title(R.string.lm_dialog))
        present("Одна фигура атакует сразу две.")
    }

    @Test @Config(qualifiers = "ru-rRU-w844dp-h320dp-land-notnight-xhdpi")
    fun codeEditorIsReachableOnShortScreens() {
        navigate(title(R.string.lm_code))
        tap(R.string.ai_pad)
        type(R.string.pad_file, "Board.kt")
        type(R.string.pad_code, "val squares = 64")
        tap(R.string.pad_save)
        restart()
        navigate(title(R.string.lm_code))
        tap(R.string.ai_pad)
        present("Board.kt")
        present("val squares = 64")
    }

    private val bio = "Я картограф, мой дом на Луне."
    private val memory = "Моё любимое созвездие — Лебедь."

    private fun openStudio() {
        tap(R.string.lt_studio)
        // The studio reads its image directory on Dispatchers.IO. Wait for
        // that result, not for an arbitrary number of rendered frames.
        val start = title(R.string.sprite_start)
        ui.waitUntil(10_000) { ui.onAllNodesWithText(start).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun saveProfile() {
        tap(R.string.lt_save)
        // The portrait and profile commit asynchronously. The greeting is
        // visible in the editor even before the saved bot exists.
        ui.waitUntil(10_000) {
            ui.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() &&
                ui.onAllNodesWithContentDescription(title(R.string.ai_manage)).fetchSemanticsNodes().isNotEmpty()
        }
        settle()
    }

    private fun createBot() {
        navigate("LittleTerras")
        tap(R.string.lt_new)
        type(R.string.lt_name, "Астра")
        type(R.string.lt_personality, "Подсказывает, как читать звёздные карты.")
        type(R.string.lt_bio, bio)
        type(R.string.lt_greeting, "Посмотрим на звёзды?")
        type(R.string.lt_memory, memory)
        saveProfile()
        present("Посмотрим на звёзды?")
    }

    private fun bots(): List<LittleTerra> {
        val prefs = context.getSharedPreferences("terra_chat", Context.MODE_PRIVATE)
        return readBots(prefs.getString("bots", null))
    }

    @Test fun biographySurvivesRenameAndPrivateMemoryStaysWithTheOriginal() {
        createBot()
        val first = bots().single()
        assertEquals(bio, first.bio)
        assertEquals(memory, first.memory)
        restart()
        tap(R.string.ai_manage)
        tap(title(R.string.lt_edit, "Астра"))
        present(bio)
        present(memory)
        type(R.string.lt_name, "Вега")
        saveProfile()
        assertEquals(first.copy(name = "Вега"), bots().single())
        tap(R.string.ai_manage)
        tap(title(R.string.lt_edit, "Вега"))
        tap(R.string.lt_duplicate)
        type(R.string.lt_name, "Луна")
        saveProfile()
        val duplicate = bots().single { it.id != first.id }
        assertEquals(bio, duplicate.bio)
        assertTrue(duplicate.memory.isBlank())
        val original = bots().single { it.id == first.id }
        for (ru in listOf(true, false)) {
            val prompt = instructions(Space.BOTS, original, null, ru)
            assertTrue(prompt.contains(bio))
            assertTrue(prompt.contains(memory))
            assertFalse(instructions(Space.BOTS, duplicate, null, ru).contains(memory))
            assertFalse(instructions(Space.CHAT, original, null, ru).contains(memory))
            assertFalse(instructions(Space.CODE, original, null, ru).contains(memory))
        }
        tap(R.string.ai_manage)
        tap(title(R.string.lt_edit, "Вега"))
        type(R.string.lt_memory, "")
        saveProfile()
        restart()
        assertTrue(bots().all { it.memory.isBlank() })
    }

    @Test fun studioCommitsPngAndGreenScreenOnlyToTheSelectedBot() {
        createBot()
        val bot = bots().single()
        openStudio()
        tap(R.string.sprite_import)
        val picker = shadowOf(context).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.intent.action)
        val png = spritePng(context)
        ui.runOnIdle {
            shadowOf(context).receiveResult(picker.intent, Activity.RESULT_OK, Intent().setData(png))
        }
        val count = title(R.string.sprite_count, 1)
        ui.waitUntil(5_000) { ui.onAllNodesWithText(count).fetchSemanticsNodes().isNotEmpty() }
        tap(R.string.sprite_green)
        val values = listOf(R.string.lt_pitch to 115, R.string.lt_rate to 90)
        values.forEach { (id, value) ->
            ui.onNodeWithContentDescription(title(id, 100)).reveal()
                .performSemanticsAction(SemanticsActions.SetProgress) { it(value.toFloat()) }
            settle()
        }
        tap(R.string.sprite_speak)
        tap(R.string.sprite_save)
        ui.waitUntil(5_000) { readSpriteDraft(context, bot.id).frames.isNotEmpty() }
        val draft = readSpriteDraft(context, bot.id)
        assertTrue(draft.options.green)
        assertFalse(draft.options.speak)
        assertEquals(115, draft.options.pitch)
        assertEquals(90, draft.options.rate)
        assertEquals(Color.GREEN, draft.frames.single().getPixel(0, 0))
        assertEquals(0, Color.alpha(loadSpritePack(context, bot.id).frames.single().getPixel(0, 0)))
        assertNull(OverlayLink.active.value)
        restart()
        openStudio()
        present(count)
        tap(R.string.sprite_green)
        tap(R.string.sprite_save)
        ui.waitUntil(5_000) { !readSpriteDraft(context, bot.id).options.green }
        assertEquals(Color.GREEN, loadSpritePack(context, bot.id).frames.single().getPixel(0, 0))
    }

    @Test fun replacingTheQueryOnlyChangesMatchingText() {
        navigate(title(R.string.lm_code))
        tap(R.string.ai_pad)
        type(R.string.pad_code, "val x = 5\nprintln(x)")
        tap(R.string.pad_search)
        type(R.string.pad_find, "x")
        type(R.string.pad_replacement, "score")
        tap(R.string.pad_replace_all)
        tap(R.string.pad_replace_one)
        present("val score = 5\nprintln(score)")
        tap(R.string.pad_save)
        restart()
        tap(R.string.ai_pad)
        present("val score = 5\nprintln(score)")
    }

    @Test fun simplyOpeningTheStudioDoesNotRequestPermission() {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        createBot()
        openStudio()
        val activity = shadowOf(context)
        assertNull(activity.peekNextStartedActivityForResult())
        assertNull(OverlayLink.active.value)
        tap(R.string.sprite_start)
        ui.waitUntil(5_000) { activity.peekNextStartedActivityForResult() != null }
        val intent = activity.nextStartedActivityForResult.intent
        assertEquals(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, intent.action)
        assertEquals(context.packageName, intent.data?.schemeSpecificPart)
        ui.runOnIdle { activity.receiveResult(intent, Activity.RESULT_CANCELED, null) }
        settle()
        assertNull(OverlayLink.active.value)
        assertNull(activity.nextStartedService)
    }

    @Test fun historyKeepsActiveThreadWhenRenamingAndExportingAnotherOne() {
        val store = Dialogs(context, "talk")
        val first = store.open().answered("Защита короля", "Сделай рокировку.", false)
        val second = store.open(null).answered("Другая партия", "Вилка слоном.", false)
        store.save(first)
        store.save(second)
        store.pin(first.id, true)
        assertTrue(store.pinned(first.id))
        assertFalse(store.pinned(second.id))
        val renamed = checkNotNull(store.rename(first.id, "Тренировка"))
        assertEquals("Тренировка", renamed.title)
        assertTrue(renamed.includes("РОКИРОВ"))
        val text = renamed.markdown("Тренер", true)
        assertTrue(text.contains("Сделай рокировку."))
        assertFalse(text.contains("Вилка слоном."))
        assertEquals(second.id, store.currentId())
        store.remove(first.id)
        assertFalse(store.pinned(first.id))
    }
}
