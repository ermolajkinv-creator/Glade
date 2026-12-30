package dev.terra.code

import org.junit.Assert.*
import org.junit.Test

class MindChatTest {
    @Test fun readOldConversationsAndKeepSourcesOutOfTheNextPrompt() {
        val before = restoreChat("""[["старый вопрос","старый ответ"]]""")
        assertEquals(Exchange("старый вопрос", "старый ответ"), before.single())
        val result = WebHit("История", "https://example.org/source", "text meant for one answer")
        val saved = Conversation(messages = before).answered("Когда?", "Вчера.", false, listOf(result)).encode()
        val after = checkNotNull(Conversation.decode(saved))
        assertEquals(listOf(result.copy(snippet = "")), after.messages.last().sources)
        assertFalse(saved.contains(result.snippet))
        assertFalse(after.messages.contextWindow("Что?").toString().contains(result.url))
        assertTrue(after.markdown("TerraCode", true).contains(result.url))
    }
    @Test fun unsafeLinksFromStorageAreNeverRendered() {
        val hits = listOf("file:///data/doc", "https://test@localhost/a", "javascript:void(0)").map { WebHit("bad", it, "") }
        assertTrue(restoreChat(listOf(Exchange("A","B",hits)).saveChat()).single().sources.isEmpty())
    }
    @Test fun webContextFitsOnDeviceAndKeepsTheQuestion() {
        val q = "x".repeat(WEB_QUERY_LIMIT)
        val hits = List(5) { WebHit("y".repeat(300), "https://example.org", "z".repeat(800)) }
        val s = sourceQuestion(q, hits, "a".repeat(300))
        assertTrue(s.length <= 2048)
        assertTrue(s.endsWith(q))
        assertFalse(s.contains("[4]"))
    }
    @Test fun metadataStaysCompatibleAcrossModelChanges() {
        assertEquals(BackendChoice.GGUF, backendChoice(null, true, true, false))
        assertEquals(BackendChoice.NANO, backendChoice(null, false, true, false))
        assertEquals(BackendChoice.GGUF, backendChoice("LITE", false, true, false))
        assertEquals(BackendChoice.LITE, backendChoice("LITE", true, true, true))
        assertEquals(BackendChoice.PREVIEW, backendChoice("PREVIEW", false, true, true))
        assertEquals(BackendChoice.NANO, backendChoice("GGUF", true, false, false))
    }
    @Test fun ruleBudgetAndPresetTitles() {
        assertEquals(12, promptItems(false).size)
        assertEquals(12, promptItems(true).size)
        val h = listOf(Exchange("x".repeat(1000), "x".repeat(1000)))
        assertTrue(h.contextWindow("x", 320).isEmpty())
        assertFalse(h.contextWindow("x", 0).isEmpty())
        assertTrue(instructions(Space.CODE, null, null, true, "Кратко").contains("Кратко"))
    }
}
