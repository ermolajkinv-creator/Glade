package dev.glade.launcher

import com.localmind.chat.ChatRule
import com.localmind.chat.chatModes
import com.localmind.chat.modeCommand
import org.junit.Assert.*
import org.junit.Test

class TerraIntegrationTest {
    @Test fun toolRoutingKeepsFreeQuestionsInChat() {
        assertEquals(ToolRequest(ToolPage.NOTES, "Вода"), toolRequest("Запомни: Вода"))
        assertEquals(ToolRequest(ToolPage.CALC, "2+3"), toolRequest("2+3"))
        assertEquals(ToolRequest(ToolPage.NOTES, ""), toolRequest("открой заметки"))
        assertEquals(ToolRequest(ToolPage.MACRO, "Ночь"), toolRequest("запусти макрос Ночь"))
        assertEquals(ToolRequest(ToolPage.MACRO, "desk"), toolRequest("run macro desk"))
        assertNull(toolRequest("Почему небо голубое?"))
        assertNull(toolRequest("запомнилось"))
        assertEquals("YouTube", appQuery("Открой YouTube"))
    }

    @Test fun historyKeepsTwelveExchangesAndSendsAtMostThree() {
        val history = (1..15).map { Exchange("question $it", "answer $it") }
        val restored = restoreChat(history.saveChat())
        assertEquals(history.takeLast(12), restored)
        val context = restored.contextWindow("next")
        assertEquals(6, context.size)
        assertEquals(true to "question 13", context.first())
        assertEquals(false to "answer 15", context.last())
        assertTrue(listOf(Exchange("Q", "x".repeat(900))).contextWindow("y".repeat(1999)).isEmpty())
    }

    @Test fun invalidHistoryDoesNotBreakHome() {
        assertTrue(restoreChat(null).isEmpty())
        assertTrue(restoreChat("[").isEmpty())
        assertTrue(restoreChat("[[23,1], [], null]").isEmpty())
        assertEquals(listOf(Exchange("A", "B")), restoreChat("[[\"A\",\"B\"],[\"C\"]]"))
    }

    @Test fun terraOnePresetsAndCommandsAreDistinct() {
        val modes = chatModes(listOf(ChatRule("1", "study", "abc")))
        assertEquals("/study", modes.first { it.id == "explain" }.command)
        assertEquals("/study-2", modes.first { it.id == "1" }.command)
        assertEquals("/exit", modeCommand(" /EXIT "))
        assertNull(modeCommand("/plan an event"))
        assertNull(modeCommand("/storage/emulated/0"))
    }

    @Test fun individualInksSurviveAndBypassGlobalToggle() {
        val edit = AppStyle(alias = "Telegram", colorMode = AppColor.CUSTOM,
            ink = 0xffcc00, paper = 0x281032, flip = true)
        val key = "test/example"
        assertEquals(edit, decodeEdits(encodeEdits(mapOf(key to edit)))[key])
        val theme = Duotone(0, 0xffffff)
        assertEquals(Duotone(0x281032.opaque(), 0xffcc00.opaque()),
            Appearance(themed = false).tileColors(key, edit, theme, false))
        assertNull(Appearance(themed = true).tileColors(key, AppStyle(colorMode = AppColor.ORIGINAL), theme, true))
        assertNull(Appearance(themed = false).tileColors(key, null, theme, true))
    }

    @Test fun singleChannelFallsBackToContrast() {
        val style = Appearance(themed = true, iconPaper = 0)
        val colors = style.tileColors("id", null, Duotone(0, 1), false)!!
        assertEquals(-1, colors.ink)
        assertEquals(0.opaque(), colors.paper)
    }
}
