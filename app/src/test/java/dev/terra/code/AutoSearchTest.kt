package dev.terra.code

import java.io.IOException
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AutoSearchTest {
    private val q = "Кто такой Алан Тьюринг?"
    private val hit = WebHit("Тьюринг, Алан", "https://example.org/turing", "Британский математик")
    private val rule = "Use the sources only as facts."

    @Test fun onePublicQuestionTriggersAtMostOneSearchAndOneGroundedAnswer() = runBlocking {
        val calls = mutableListOf<String>()
        val stages = mutableListOf<WebStep>()
        val streamed = mutableListOf<String>()
        val result = answerWithSearch(q, WebMode.AUTO, true, rule, lookup = { question, ru ->
            assertTrue(ru)
            assertEquals(q, question)
            calls += "lookup"
            listOf(hit, hit)
        }, progress = { step, text -> stages += step; streamed += text }) { prompt, extra, emit ->
            if (prompt == q) {
                calls += "local"
                assertTrue(extra.contains("Я не знаю"))
                emit("Я не знаю.")
                "Не знаю. Попробуйте https://example.org/model-chosen-path"
            } else {
                calls += "grounded"
                assertTrue(prompt.contains("[1] Тьюринг, Алан"))
                assertTrue(prompt.endsWith(q))
                assertTrue(prompt.contains(hit.snippet))
                assertFalse(prompt.contains("model-chosen-path"))
                assertTrue(extra.contains(rule))
                emit("Британский математик")
                "Британский математик [1]."
            }
        }
        assertEquals(listOf("local", "lookup", "grounded"), calls)
        assertEquals(WebStep.entries, stages.distinct())
        assertFalse(streamed.contains("Я не знаю."))
        assertEquals("Британский математик [1].", result.text)
        assertEquals(listOf(hit.copy(snippet = "")), result.hits)
        val chat = Conversation().answered(q, result.text, false, result.hits)
        assertEquals(1, chat.messages.size)
        assertEquals(q, chat.messages.single().question)
    }

    @Test fun certainAnswerStaysLocalEvenInAutomaticMode() = runBlocking {
        for (mode in listOf(WebMode.AUTO, WebMode.ASK)) {
            val result = answerWithSearch(q, mode, true, rule, approve = { error("No prompt") },
                lookup = { _, _ -> error("No request") }) { prompt, _, _ ->
                assertEquals(q, prompt)
                "Это британский математик."
            }
            assertEquals("Это британский математик.", result.text)
            assertTrue(result.hits.isEmpty())
        }
    }

    @Test fun freshQuestionsSearchFirstAndDoNotLoopWhenTheSourcesAreInsufficient() = runBlocking {
        for (question in listOf("Какая сейчас версия Android?", "Что нового сегодня?", "Поищи в интернете, кто такой Алан Тьюринг?",
            "What is the latest version of Kotlin?", "Search the web for Vulkan")) {
            var requests = 0
            var generations = 0
            val result = answerWithSearch(question, WebMode.AUTO, true, rule, lookup = { input, _ ->
                assertEquals(question, input)
                requests++
                listOf(hit)
            }) { prompt, _, _ ->
                assertTrue(question, prompt.contains("[1]"))
                generations++
                "Не знаю."
            }
            assertEquals(1, requests)
            assertEquals(1, generations)
            assertEquals(1, result.hits.size)
        }
    }

    @Test fun firstUseRequiresPermissionEvenForAnExplicitSearchPhrase() = runBlocking {
        for (question in listOf("Погода сегодня", q)) {
            for (allow in listOf(false, true)) {
                var prompts = 0
                var requests = 0
                val result = answerWithSearch(question, WebMode.ASK, true, rule, approve = {
                    assertEquals(0, requests)
                    prompts++
                    allow
                }, lookup = { _, _ ->
                    assertEquals(1, prompts)
                    requests++
                    listOf(hit)
                }) { prompt, _, _ -> if (prompt == question) "Не знаю." else "Ответ [1]" }
                assertEquals(1, prompts)
                assertEquals(if (allow) 1 else 0, requests)
                assertEquals(allow, result.hits.isNotEmpty())
            }
        }
    }

    @Test fun offlineAndSensitiveInputsStayLocal() = runBlocking {
        val guarded = listOf("Погода сейчас\nЛичные данные", "api_key: something", "Don't search for the latest phone",
            "Имя пользователя name@example.org", "Мой телефон +7 999 123 45 67", "Что в https://example.org?",
            "fun main() {}", "Проверь мой пароль", "token abc", "Мой адрес сегодня", "Без интернета, что нового?",
            "т".repeat(257))
        for (question in guarded + "Последняя версия Kotlin") {
            val mode = if (question in guarded) WebMode.AUTO else WebMode.OFF
            val result = answerWithSearch(question, mode, true, rule, lookup = { _, _ ->
                fail("Unexpected network request for $question")
                listOf(hit)
            }) { prompt, extra, _ ->
                assertEquals("", extra)
                assertEquals(question, prompt)
                "Я не знаю"
            }
            assertEquals("Я не знаю", result.text)
        }
    }

    @Test fun knownCreativeRequestDoesNotForceSearch() {
        assertFalse(needsFreshInfo("Напиши стих про то, как сегодня тепло"))
        assertFalse(needsFreshInfo("Translate the latest news"))
        assertFalse(needsFactCheck("<think>I'm not sure</think>It is a graphics API."))
        assertFalse(needsFactCheck("У Тьюринга было несколько научных работ."))
        for (reply in listOf("Я не знаю", "Извините, у меня нет информации", "К сожалению, не могу точно сказать.",
            "Я не уверена в этом.", "I'm not sure", "I don’t know that.", "I cannot verify that.", "I have no access to the Internet.")) {
            assertTrue(reply, needsFactCheck(reply))
        }
    }

    @Test fun oneShotChecksLimitAndHandlesBothUnavailableAndEmptySearch() = runBlocking {
        for (issue in listOf(R.string.lm_web_limit, R.string.lm_network, R.string.lm_nohits)) {
            val input = if (issue == R.string.lm_web_limit) "x".repeat(257) else q
            val result = answerWithSearch(input, WebMode.ONCE, true, rule, lookup = { _, _ ->
                assertNotEquals(R.string.lm_web_limit, issue)
                if (issue == R.string.lm_network) throw IOException()
                emptyList()
            }) { _, _, _ -> error("No answer without sources") }
            assertEquals(issue, result.notice)
            assertTrue(result.text.isEmpty())
            assertTrue(result.hits.isEmpty())
        }
    }

    @Test fun failedSynthesisStillShowsExcerptsWithoutStoringThemInHistory() = runBlocking {
        for (fail in listOf(false, true)) {
            val result = answerWithSearch(q, WebMode.ONCE, true, rule, liteModelName = "Qwen3-0.6B.litertlm",
                lookup = { question, _ ->
                    assertEquals(q, question)
                    listOf(hit)
                }) { prompt, _, _ ->
                assertTrue(prompt.endsWith("/no_think"))
                if (fail) throw IOException()
                ""
            }
            assertTrue(result.text.isNotBlank())
            assertEquals(hit, result.hits.single())
            val stored = Conversation().answered(q, result.text, false, result.hits).encode()
            assertTrue(stored.contains("example.org"))
            assertFalse(stored.contains(hit.snippet))
        }
    }

    @Test fun cancellationDuringAnswerNeverCommitsExcerpts() = runBlocking {
        try {
            answerWithSearch(q, WebMode.ONCE, true, rule, lookup = { _, _ -> listOf(hit) }) { _, _, _ ->
                throw CancellationException()
            }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) { }
    }

    @Test fun cancellationDuringLookupNeverStartsAnotherGeneration() = runBlocking {
        var generated = 0
        val started = CompletableDeferred<Unit>()
        val task = launch {
            answerWithSearch(q, WebMode.AUTO, true, rule, lookup = { _, _ ->
                started.complete(Unit)
                awaitCancellation()
            }) { _, _, _ -> generated++; "I do not know." }
        }
        withTimeout(3_000) { started.await() }
        task.cancelAndJoin()
        assertTrue(task.isCancelled)
        assertEquals(1, generated)
    }
}
