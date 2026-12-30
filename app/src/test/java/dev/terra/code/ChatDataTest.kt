package dev.terra.code

import com.localmind.chat.ChatRule
import com.localmind.chat.chatModes
import com.localmind.chat.modeCommand
import org.junit.Assert.*
import org.junit.Test

class ChatDataTest {
    private val owl = LittleTerra("owl_1", "Луна", "Сова-библиотекарь",
        "Говори коротко", "Привет!\nХочешь книгу?", "🦉")

    @Test fun renameKeepsPersonalityAndConversationKeyButNamesakesStaySeparate() {
        val history = Conversation().answered("Помнишь меня?", "Конечно!", false)
        val saved = mapOf(Space.BOTS.owner(owl) to history.encode())
        val renamed = readBots(listOf(owl.copy(name = "Селена")).encodeBots()).single()
        assertEquals(owl.copy(name = "Селена"), renamed)
        assertEquals(history, Conversation.decode(saved[Space.BOTS.owner(renamed)]))
        val namesake = renamed.copy(id = "owl_2")
        assertFalse(saved.containsKey(Space.BOTS.owner(namesake)))
        val prompt = instructions(Space.BOTS, renamed, null, ru = true)
        assertTrue(prompt.contains("Селена"))
        assertFalse(prompt.contains("Луна"))
        assertTrue(prompt.contains(owl.personality))
    }

    @Test fun malformedProfilesAndRepeatedIdentitiesDoNotReplaceValidEntries() {
        assertTrue(readBots(null).isEmpty())
        assertTrue(readBots("broken").isEmpty())
        val profiles = listOf(owl, owl.copy(name = "Дубликат"), owl.copy(id = "bad/id"),
            owl.copy(id = "x", name = " "), owl.copy(id = "y", personality = ""))
        assertEquals(listOf(owl), readBots(profiles.encodeBots()))
        val legacy = """[null,42,{"id":"fox","name":" Рыжик ","personality":"Лиса"}]"""
        assertEquals(listOf(LittleTerra("fox", "Рыжик", "Лиса")), readBots(legacy))
    }

    @Test fun profilesAndUserProvidedFieldsHaveBounds() {
        val profiles = List(18) { owl.copy(id = "bot-$it") }
        assertEquals(profiles.take(16), readBots(profiles.encodeBots()))
        val long = "x".repeat(501)
        val clipped = readBots(listOf(LittleTerra("ok", long, long, long, long, long)).encodeBots()).single()
        assertEquals(listOf(32, 500, 160, 200, 16), listOf(clipped.name.length,
            clipped.personality.length, clipped.style.length, clipped.greeting.length, clipped.avatar.length))
    }

    @Test fun rulesOnlyAffectChatAndCharacterFieldsOnlyAffectTheirBot() {
        val rule = "unique-chat-preset"
        val keys = Space.entries.map { it.owner(owl) }
        assertEquals(3, keys.distinct().size)
        for (ru in listOf(true, false)) {
            val chat = instructions(Space.CHAT, owl, rule, ru)
            val coder = instructions(Space.CODE, owl, rule, ru)
            val character = instructions(Space.BOTS, owl, rule, ru)
            assertTrue(rule in chat)
            assertFalse(rule in coder || rule in character)
            assertTrue("TerraCode" in coder)
            for (field in listOf(owl.name, owl.personality, owl.style, owl.greeting)) {
                assertTrue(field in character)
                assertFalse(field in chat || field in coder)
            }
        }
    }

    @Test fun conversationRoundTripIncludesMultilineFileAndUndoAfterRename() {
        val body = "def count():\n    return 7\n"
        val changed = CodeDraft("a.py", "pass").edit("a.py", body).edit(" b.py ", body)
        assertEquals(CodeDraft("b.py", body, "pass"), changed)
        val chat = Conversation(pad = changed).answered("  Измени файл\nСохрани имя", " Код готов. ", false)
        assertEquals("Измени файл", chat.title)
        assertEquals("Код готов.", chat.messages.single().answer)
        assertEquals(chat, Conversation.decode(chat.encode()))
        assertEquals(chat.pad.copy(source = "pass", undo = body), chat.pad.edit(" ", "pass"))
    }

    @Test fun olderConversationWithoutEditorAndMalformedPayloads() {
        val id = "72e42430-ab08-42d2-8e27-be37a97d548c"
        val legacy = """{"id":"$id","title":"Old","messages":[["q","a"]]}"""
        assertEquals(Conversation(id, "Old", listOf(Exchange("q", "a"))), Conversation.decode(legacy))
        assertNull(Conversation.decode(null))
        assertNull(Conversation.decode("{"))
        assertNull(Conversation.decode(legacy.replace(id, "unknown")))
    }

    @Test fun retriesReplaceOnlyTheMostRecentMatchingTurn() {
        val base = Conversation().answered("A", "first", false).answered("B", "second", false)
        val revised = base.answered("B", "revised", true)
        assertEquals(base.copy(messages = listOf(Exchange("A", "first"), Exchange("B", "revised"))), revised)
        val different = base.answered("A", "third", true)
        assertEquals(base.messages + Exchange("A", "third"), different.messages)
        assertEquals(base.messages + Exchange("B", "again"), base.answered("B", "again", false).messages)
        assertEquals(listOf(Exchange("Q", "answer")), Conversation().answered("Q", "answer", true).messages)
    }

    @Test fun retentionLimitsPreserveTitleAndCompletePairs() {
        val first = Conversation().answered("q".repeat(70), "a".repeat(12001), false)
        assertEquals(48, first.title.length)
        assertEquals(12000, first.messages.single().answer.length)
        val turns = (1..15).map { Exchange("q$it", "a$it") }
        val chat = turns.fold(first) { acc, turn -> acc.answered(turn.question, turn.answer, false) }
        assertEquals(first.title, chat.title)
        assertEquals(turns.takeLast(12), chat.messages)
        assertEquals(chat.messages, restoreChat(turns.saveChat()))
        assertEquals(turns.takeLast(3).flatMap { listOf(true to it.question, false to it.answer) },
            chat.messages.contextWindow("next"))
    }

    @Test fun invalidTurnsAreSkippedWithoutDroppingOtherHistory() {
        val maximum = Exchange("q".repeat(2048), "a".repeat(12000))
        val history = listOf(maximum, Exchange(" ", "X"), Exchange("Y", ""),
            maximum.copy(question = maximum.question + "!"), maximum.copy(answer = maximum.answer + "!"))
        assertEquals(listOf(maximum), restoreChat(history.saveChat()))
        assertEquals(listOf(Exchange("A", "B")), restoreChat("""[null,1,[3,"ok"],["A","B"],[]]"""))
        assertTrue(restoreChat("[").isEmpty())
        assertTrue(restoreChat(null).isEmpty())
    }

    @Test fun promptBudgetDoesNotSplitPairsOrSkipARecentPairToIncludeAnOlderOne() {
        val latest = Exchange("Q", "a".repeat(251))
        val history = listOf(Exchange("1", "2"), latest)
        val prompt = "p".repeat(2048)
        assertEquals(listOf(true to latest.question, false to latest.answer), history.contextWindow(prompt))
        assertTrue((history + latest.copy(answer = latest.answer + "x")).contextWindow(prompt).isEmpty())
    }

    @Test fun responseKeepsCodeWhitespaceAndSeparatesMultipleEdits() {
        val fence = "```"
        val response = "Plan\r\n" + fence + "py\r\n    x = 1\r\n" + fence +
            "\r\nCheck\r\n" + fence + "\r\nx == 1\r\n" + fence + "\r\nDone"
        assertEquals(listOf(AnswerPiece("Plan"), AnswerPiece("    x = 1", "py"),
            AnswerPiece("Check"), AnswerPiece("x == 1", ""), AnswerPiece("Done")), answerPieces(response))
    }

    @Test fun incompleteCodeCannotBeAppliedEvenAfterAnEarlierCompleteBlock() {
        val fence = "```"
        val response = fence + "js\nok()\n" + fence + "\n" + fence + "python\n    partial"
        assertEquals(listOf(AnswerPiece("ok()", "js"), AnswerPiece("    partial", "python", false)),
            answerPieces(response))
        val inline = "Use " + fence + "inline" + fence + " here."
        assertEquals(listOf(AnswerPiece(inline)), answerPieces(inline))
    }

    @Test fun slashCommandsReserveBuiltInsAndStayStableAcrossReordering() {
        val custom = listOf(ChatRule("c", "Study", "custom"), ChatRule("a", "STUDY", "A"),
            ChatRule("b", "exit", "B"), ChatRule("d", "Мои идеи", "D"))
        fun names(rules: List<ChatRule>) = chatModes(rules).associate { it.id to it.command }
        val mapping = names(custom)
        assertEquals(mapping, names(custom.reversed()))
        assertEquals("/study", mapping["explain"])
        assertEquals("/study-2", mapping["a"])
        assertEquals("/study-3", mapping["c"])
        assertEquals("/exit-2", mapping["b"])
        assertEquals("/мои-идеи", mapping["d"])
        assertEquals("/мои-идеи", modeCommand(" /МОИ-ИДЕИ "))
        assertEquals("/exit", modeCommand("/EXIT"))
        for (text in listOf("/plan a task", "/plan\nmore", "/src/file.kt", "x /study")) {
            assertNull(modeCommand(text))
        }
    }
}
