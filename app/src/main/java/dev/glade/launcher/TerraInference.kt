package dev.glade.launcher

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.*
import com.localmind.chat.PromptLimits
import kotlinx.coroutines.*
import org.json.JSONArray
import java.util.UUID

// The launcher only remembers complete exchanges. No commands, clipboard, notes,
// installed applications or macro arguments are added to the model's context.
internal data class Exchange(val question: String, val answer: String)

internal fun List<Exchange>.saveChat(): String = JSONArray().also { array ->
    takeLast(12).forEach { array.put(JSONArray().put(it.question).put(it.answer)) }
}.toString()

internal fun restoreChat(value: String?): List<Exchange> {
    if (value == null || value.length > 512_000) return emptyList()
    return try {
        val array = JSONArray(value)
        (maxOf(0, array.length() - 12) until array.length()).mapNotNull { i ->
            val turn = array.optJSONArray(i) ?: return@mapNotNull null
            val q = turn.opt(0) as? String ?: return@mapNotNull null
            val a = turn.opt(1) as? String ?: return@mapNotNull null
            if (q.isBlank() || a.isBlank() || q.length > 2048 || a.length > 12000) null else Exchange(q, a)
        }
    } catch (_: org.json.JSONException) { emptyList() }
}

// Keep recent pairs together and leave room for the reply on small GGUF models.
internal fun List<Exchange>.contextWindow(prompt: String): List<Pair<Boolean, String>> {
    var remaining = (2300 - prompt.length).coerceAtLeast(0)
    return takeLast(3).asReversed().takeWhile {
        remaining -= it.question.length + it.answer.length
        remaining >= 0
    }.asReversed().flatMap { listOf(true to it.question, false to it.answer) }
}

internal enum class NanoStatus { CHECKING, MISSING, DOWNLOADABLE, DOWNLOADING, READY }

internal suspend fun checkNano(download: Boolean = false): NanoStatus = withContext(Dispatchers.IO) {
    try {
        val client = Generation.getClient()
        try {
            var status = client.checkStatus()
            if (download && status == FeatureStatus.DOWNLOADABLE) {
                client.download().collect { }
                status = client.checkStatus()
            }
            when (status) {
                FeatureStatus.AVAILABLE -> NanoStatus.READY
                FeatureStatus.DOWNLOADABLE -> NanoStatus.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> NanoStatus.DOWNLOADING
                else -> NanoStatus.MISSING
            }
        } finally { client.close() }
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { NanoStatus.MISSING }
    catch (_: LinkageError) { NanoStatus.MISSING }
}

// Ported from TerraOne ChatInference.askNano. AICore revisions differ in support
// for system instructions and token accounting. No cloud API or key is involved.
internal suspend fun askNano(instruction: String, previous: List<Pair<Boolean, String>>, prompt: String): String =
    withContext(Dispatchers.IO) {
        val client = Generation.getClient()
        try {
            val nativeRule = Feature.SYSTEM_PROMPT in client.getAvailableFeatures()
            val input = if (nativeRule) prompt else "$instruction\n\n$prompt"
            val contents = (previous + (true to input)).map { (user, text) ->
                Content.Builder().setRole(if (user) Content.Role.USER else Content.Role.MODEL)
                    .addPart(TextPart(text)).build()
            }
            val builder = GenerateContentRequest.Builder(contents).apply {
                if (nativeRule) systemInstruction = SystemInstruction(instruction)
                sessionId = UUID.randomUUID().toString()
            }
            val budget = try {
                val max = client.getTokenLimit()
                client.countTokens(builder.build()).totalTokens to max
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
            if (budget != null) {
                builder.maxOutputTokens = minOf(512, PromptLimits.remainingForReply(budget.first, budget.second))
            }
            client.generateContent(builder.build()).candidates.firstOrNull()?.text.orEmpty()
        } finally { client.close() }
    }
