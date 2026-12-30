package dev.terra.code

import org.junit.Assert.*
import org.junit.Test

class CompanionTest {
    private val rocky = LittleTerra("rook", "Рокки", "Спокойный", bio = "Раньше жил у моря", memory = "Мой рейтинг 400")

    @Test fun bioAndFactsSurviveStorageAndStayScoped() {
        val copy = readBots(listOf(rocky).encodeBots()).single()
        assertEquals(rocky, copy)
        for (ru in listOf(true, false)) {
            for (s in Space.entries) {
                val prompt = instructions(s, copy, "preset", ru)
                assertEquals(s == Space.BOTS, prompt.contains(rocky.bio))
                assertEquals(s == Space.BOTS, prompt.contains(rocky.memory))
            }
        }
        val old = readBots("""[{"id":"test","name":"Old","personality":"Friendly"}]""").single()
        assertEquals("", old.memory)
        assertEquals("", old.bio)
    }

    @Test fun clampsFields() {
        val raw = listOf(rocky.copy(memory = "a".repeat(900), bio = "b".repeat(900))).encodeBots()
        assertEquals(600, readBots(raw).single().bio.length)
        assertEquals(320, readBots(raw).single().memory.length)
    }

    @Test fun searchIncludesQuestionsAnswersAndCurrentCodeOnly() {
        val chat = Conversation(title = "Рокировка", pad = CodeDraft("move.kt", "fun move() {}", "undo marker"))
            .answered("Король под шахом", "Сначала защити короля.", false)
        for (term in listOf("РОКИ", "шахом", "ЗАЩИТИ", "move.KT", "fun move", "  защити  ")) {
            assertTrue(term, chat.includes(term))
        }
        assertFalse(chat.includes("undo marker"))
        assertFalse(Conversation().includes("main.py"))
    }

    @Test fun exportOmitsUndoAndPreservesCodeFences() {
        val chat = Conversation(pad = CodeDraft("note.txt", "a\n~~~\nb", "private old draft"))
            .answered("Question", "Answer", false)
        val export = chat.markdown("Рокки", true)
        assertTrue(export.contains("## Вы\n\nQuestion"))
        assertTrue(export.contains("## Рокки\n\nAnswer"))
        assertTrue(export.contains("~~~~\na\n~~~\nb\n~~~~"))
        assertFalse(export.contains("private old draft"))
    }

    @Test fun speechChunksAreLosslessEvenAroundEmoji() {
        val text = "Это текст 🙂 длинной реплики. " + "🎁".repeat(60)
        val parts = speechParts(text, 13)
        assertEquals(text, parts.joinToString(""))
        assertTrue(parts.all { it.length in 1..13 && !it.first().isLowSurrogate() && !it.last().isHighSurrogate() })
    }
}
