package dev.terra.code

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.*
import com.localmind.chat.PromptLimits
import kotlinx.coroutines.*
import org.json.JSONArray
import java.util.UUID

// Each dialog only remembers complete exchanges. No commands, clipboard, notes,
// installed applications or macro arguments are added to the model's context.
internal data class Exchange(val question: String, val answer: String, val sources: List<WebHit> = emptyList())

internal fun List<Exchange>.saveChat(): String = JSONArray().also { array ->
    takeLast(12).forEach { turn ->
        val pair = JSONArray().put(turn.question).put(turn.answer)
        if (turn.sources.isNotEmpty()) pair.put(JSONArray().also { list ->
            turn.sources.take(3).forEach { item -> list.put(JSONArray().put(item.title.take(150)).put(item.url)) }
        })
        array.put(pair)
    }
}.toString()

internal fun restoreChat(value: String?): List<Exchange> {
    if (value == null || value.length > 512_000) return emptyList()
    return try {
        val array = JSONArray(value)
        (maxOf(0, array.length() - 12) until array.length()).mapNotNull { i ->
            val turn = array.optJSONArray(i) ?: return@mapNotNull null
            val q = turn.opt(0) as? String ?: return@mapNotNull null
            val a = turn.opt(1) as? String ?: return@mapNotNull null
            if (q.isBlank() || a.isBlank() || q.length > 2048 || a.length > 12000) null else {
                val hits = turn.optJSONArray(2)
                val links = if (hits == null) emptyList() else (0 until minOf(3, hits.length())).mapNotNull link@{ j ->
                    val hit = hits.optJSONArray(j) ?: return@link null
                    val url = safeResultUrl(hit.optString(1)) ?: return@link null
                    WebHit(hit.optString(0).take(150), url, "")
                }
                Exchange(q, a, links)
            }
        }
    } catch (_: org.json.JSONException) { emptyList() }
}

// Keep recent pairs together and leave room for the reply on small GGUF models.
internal fun List<Exchange>.contextWindow(prompt: String, reserve: Int = 0): List<Pair<Boolean, String>> {
    var remaining = (2300 - prompt.length - reserve.coerceIn(0, 2300)).coerceAtLeast(0)
    return takeLast(3).asReversed().takeWhile {
        remaining -= it.question.length + it.answer.length
        remaining >= 0
    }.asReversed().flatMap { listOf(true to it.question, false to it.answer) }
}

internal enum class NanoStatus { CHECKING, MISSING, DOWNLOADABLE, DOWNLOADING, READY }

private fun nanoClient(preview: Boolean): GenerativeModel {
    if (!preview) return Generation.getClient()
    return Generation.getClient(GenerationConfig.Builder().apply {
        modelConfig = ModelConfig.Builder().apply { releaseStage = ModelReleaseStage.PREVIEW }.build()
    }.build())
}

internal suspend fun checkNano(download: Boolean = false, preview: Boolean = false): NanoStatus = withContext(Dispatchers.IO) {
    try {
        val client = nanoClient(preview)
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
@OptIn(com.google.mlkit.genai.common.ExperimentalGenAiApi::class)
internal suspend fun askNano(instruction: String, previous: List<Pair<Boolean, String>>, prompt: String, preview: Boolean = false): String =
    withContext(Dispatchers.IO) {
        val client = nanoClient(preview)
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
