package dev.terra.code

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import java.io.File
import java.util.concurrent.Executors

internal enum class BackendChoice { NANO, PREVIEW, GGUF, LITE }

internal fun backendChoice(saved: String?, legacyFile: Boolean, hasGguf: Boolean, hasLite: Boolean): BackendChoice {
    val selected = BackendChoice.entries.firstOrNull { it.name == saved }
    return when {
        selected == BackendChoice.LITE && hasLite -> selected
        selected == BackendChoice.GGUF && hasGguf -> selected
        selected == BackendChoice.PREVIEW || selected == BackendChoice.NANO -> selected
        hasGguf && (legacyFile || selected != null) -> BackendChoice.GGUF
        hasLite -> BackendChoice.LITE
        else -> BackendChoice.NANO
    }
}

// A driver may require all calls on the thread that created its GPU context.
private val liteThread by lazy {
    Executors.newSingleThreadExecutor { Thread(it, "TerraCode-LiteRT") }.asCoroutineDispatcher()
}

internal fun liteEngineConfig(file: File, gpu: Boolean, cache: File): EngineConfig {
    // All imported files have the same local filename. Never reuse compiled
    // artifacts between CPU/GPU or across a model replacement.
    val bucket = File(cache, "litert/${file.lastModified()}-${file.length()}/" + if (gpu) "gpu" else "cpu")
    check(bucket.isDirectory || bucket.mkdirs())
    return EngineConfig(modelPath = file.absolutePath, backend = if (gpu) Backend.GPU() else Backend.CPU(),
        maxNumTokens = 4000, cacheDir = bucket.absolutePath)
}

// Executed only in the private :inference process under the native engine lock.
// No file path or model URL comes from the incoming Binder payload.
internal suspend fun Context.liteReply(file: File, gpu: Boolean, roles: List<String>, messages: List<String>,
                                        update: (String) -> Unit): String = withContext(liteThread) {
    val job = currentCoroutineContext().job
    require(roles.last() == "user" && roles.size == messages.size)
    val settings = liteEngineConfig(file, gpu, cacheDir)
    val history = (0 until roles.lastIndex).mapNotNull { i ->
        when (roles[i]) {
            "user" -> Message.user(messages[i])
            "assistant" -> Message.model(messages[i])
            else -> null
        }
    }
    val system = if (roles.first() == "system") Contents.of(messages.first()) else null
    val config = ConversationConfig(systemInstruction = system, initialMessages = history,
        automaticToolCalling = false)
    Engine(settings).use { engine ->
        engine.initialize()
        job.ensureActive()
        engine.createConversation(config).use { conversation ->
            val answer = StringBuilder()
            var last = 0L
            try {
                conversation.sendMessageStream(messages.last()).collect { chunk ->
                    job.ensureActive()
                    answer.append(chunk.toString())
                    check(answer.length <= 30_000)
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - last >= 50) {
                        update(answer.toString())
                        last = now
                    }
                }
            } catch (e: CancellationException) {
                runCatching { conversation.cancelProcess() }
                throw e
            }
            answer.toString().also { check(it.isNotBlank()) }
        }
    }
}
