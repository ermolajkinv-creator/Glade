package dev.terra.code

import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale

// Only AUTO and OFF are saved. A one-shot grant lives in the current draft.
internal enum class WebMode { ASK, OFF, AUTO, ONCE }
internal fun webPreference(owner: String) = "auto_search/$owner"

internal fun SharedPreferences.webMode(owner: String): WebMode = when {
    getBoolean(webPreference(owner), false) -> WebMode.AUTO
    owner == "talk" && !contains(webPreference(owner)) -> WebMode.ASK
    else -> WebMode.OFF
}

// Java 19+ uses ASCII word boundaries by default. Android and JVM tests
// must agree about Cyrillic words.
private fun words(pattern: String) = Regex("""(?<![\p{L}\p{N}_])(?:$pattern)(?![\p{L}\p{N}_])""")

private val sensitiveText = Regex(
    """[\r\n\x00-\x1f@{}`\\=]|://|www\.|(?:\d[ ()+-]*){7,}|[A-Za-z0-9_-]{28,}|->|\(\);"""
)
private val privateWords = words(
    """password|passwd|secret|token|bearer|api[ _-]?key|authorization|парол\p{L}*|токен\p{L}*|""" +
        """телефонный номер|мой адрес|меня зовут|мо[ийяёе] (?:номер|имя|почта|пароль|данные)|""" +
        """my (?:name|email|address|phone|account)|без интернета|без поиска|не ищи|""" +
        """offline|do not search|don't search|without (?:search|internet)"""
)
private val codeLine = Regex("""^(?:import|val|var|fun|def|class|const|package|let)\s""")

internal fun canAutoSearch(question: String): Boolean {
    if (question.length !in 2..WEB_QUERY_LIMIT || question.none { it.isLetter() }) return false
    val text = question.lowercase(Locale.ROOT).replace('’', '\'')
    return !text.startsWith("/") && !sensitiveText.containsMatchIn(text) &&
        !privateWords.containsMatchIn(text) && !codeLine.containsMatchIn(text)
}

private val currentInfo = words(
    """сейчас|сегодня|вчера|завтра|ныне|последн\p{L}* (?:верси\p{L}*|новост\p{L}*|релиз\p{L}*|обновлени\p{L}*)|""" +
        """свеж(?:ие|ая|ий) (?:новости|версия|релиз)|актуальн\p{L}*|текущ\p{L}*|новости|погода|курс (?:доллара|евро|рубля|биткоина)|сколько стоит|""" +
        """today|tomorrow|yesterday|right now|currently|current|latest|recent|up[ -]to[ -]date|news|weather|price|exchange rate|""" +
        """погугли|загугли|(?:поищи|найди|проверь|посмотри) (?:в (?:интернете|сети)|онлайн)|""" +
        """search (?:online|the web)|look up|google it"""
)
private val nonFactual = Regex(
    """^(?:сочини|напиши|придумай|переведи|перефразируй|исправь|сократи|я |мне |мы |""" +
        """write |compose |translate |rewrite |summarize |i |we )"""
)

internal fun needsFreshInfo(question: String): Boolean {
    val text = question.trim().lowercase(Locale.ROOT)
    return !nonFactual.containsMatchIn(text) && currentInfo.containsMatchIn(text)
}

private val uncertain = words(
    """не (?:знаю|уверен[ао]?|располагаю|имею (?:данных|доступа|информации)|""" +
        """могу (?:точно |достоверно |с уверенностью )?(?:ответить|сказать|подтвердить|уточнить|найти|предоставить|проверить))|""" +
        """мне (?:неизвестно|не известно|не хватает данных)|затрудняюсь ответить|не удалось найти|не наш[её]л|(?:у меня |мне )?нет (?:сведений|данных|доступа|актуальн\p{L}*|информации|точн\p{L}*)|""" +
        """недостаточно (?:данных|информации)|мои (?:знания|данные) (?:ограничены|устарели)|""" +
        """i (?:don't|do not|can't|cannot|couldn't) (?:currently |really )?(?:know|have|find|access|answer|confirm|verify|provide|tell)|""" +
        """i(?:'m| am) (?:not (?:sure|certain|aware)|unsure|unable to)|i have no (?:information|data|access)|""" +
        """my (?:knowledge|training data) (?:is|only|cutoff)|as of my (?:last|knowledge)|""" +
        """i lack (?:data|information|access)|no reliable information"""
)

internal fun needsFactCheck(answer: String): Boolean {
    val opening = answer.substringAfterLast("</think>").trimStart().take(360)
        .lowercase(Locale.ROOT).replace('’', '\'')
    return opening.isBlank() || uncertain.containsMatchIn(opening)
}

internal enum class WebStep(val label: Int) {
    LOCAL(R.string.chat_generating), SEARCHING(R.string.lm_searching), READING(R.string.web_reading)
}

internal data class SearchAnswer(
    val text: String,
    val hits: List<WebHit> = emptyList(),
    val notice: Int = 0
)

/**
 * The model can signal uncertainty but cannot choose a URL, a search term or
 * further actions. Only this turn's user text crosses the network boundary.
 * Only one search and one grounded generation are allowed per turn.
 */
internal suspend fun answerWithSearch(
    question: String,
    mode: WebMode,
    ru: Boolean,
    sourceRule: String,
    liteModelName: String = "",
    approve: suspend () -> Boolean = { false },
    lookup: suspend (String, Boolean) -> List<WebHit> = ::webLookup,
    progress: (WebStep, String) -> Unit = { _, _ -> },
    generate: suspend (prompt: String, extraInstruction: String, emit: (String) -> Unit) -> String
): SearchAnswer {
    val automatic = (mode == WebMode.AUTO || mode == WebMode.ASK) && canAutoSearch(question)
    val direct = mode == WebMode.ONCE || (automatic && needsFreshInfo(question))
    suspend fun local(checkFacts: Boolean): String {
        val hint = when {
            !checkFacts -> ""
            ru -> "\nЕсли для ответа не хватает публичных фактов, ответь только «Я не знаю». Не выдумывай факты."
            else -> "\nIf you lack public facts needed to answer, say only “I don't know”. Never invent facts."
        }
        progress(WebStep.LOCAL, "")
        return generate(question, hint) { partial ->
            if (!checkFacts || !needsFactCheck(partial)) progress(WebStep.LOCAL, partial)
        }
    }

    val draft = if (direct) null else local(automatic)
    currentCoroutineContext().ensureActive()
    if (draft != null && (!automatic || !needsFactCheck(draft))) return SearchAnswer(draft)
    if (mode == WebMode.ASK && !approve()) return SearchAnswer(draft ?: local(false))
    currentCoroutineContext().ensureActive()
    if (question.length > WEB_QUERY_LIMIT) return SearchAnswer("", notice = R.string.lm_web_limit)
    progress(WebStep.SEARCHING, "")
    val hits = try {
        lookup(question, ru).distinctBy { it.url }.take(3)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return SearchAnswer("", notice = R.string.lm_network)
    }
    currentCoroutineContext().ensureActive()
    if (hits.isEmpty()) return SearchAnswer("", notice = R.string.lm_nohits)
    progress(WebStep.READING, "")
    val prompt = sourceQuestion(question, hits, sourceRule)
    // Keep the small Qwen3 models from spending their entire output budget
    // on thinking. This is a local chat-template hint, never a search term.
    val input = if (liteModelName.contains("qwen3", ignoreCase = true)) "$prompt /no_think" else prompt
    val answer = try {
        generate(input, "\n$sourceRule") { progress(WebStep.READING, it) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ""
    } catch (_: LinkageError) {
        ""
    }
    currentCoroutineContext().ensureActive()
    // Raw snippets can be displayed as quotations but never re-enter the
    // conversation context. Only source titles and URLs survive a restart.
    if (answer.isBlank() || needsFactCheck(answer)) {
        val fallback = if (ru) "Не удалось подтвердить ответ. Проверь найденные источники."
            else "I couldn’t verify the answer. Check the sources below."
        return SearchAnswer(answer.ifBlank { fallback }, hits)
    }
    return SearchAnswer(answer, hits.map { it.copy(snippet = "") })
}

internal fun sourceQuestion(question: String, hits: List<WebHit>, instruction: String): String = buildString {
    appendLine(instruction.take(190))
    hits.take(3).forEachIndexed { i, h ->
        appendLine("[${i + 1}] ${h.title.take(100)} — ${h.snippet.take(300)}")
    }
    appendLine("-----")
    append(question.take(WEB_QUERY_LIMIT))
}
