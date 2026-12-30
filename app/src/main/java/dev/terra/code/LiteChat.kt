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

// Executed only in the private :inference process under the native engine lock.
// No file path or model URL comes from the incoming Binder payload.
internal suspend fun Context.liteReply(file: File, roles: List<String>, messages: List<String>,
                                        update: (String) -> Unit): String {
    val job = currentCoroutineContext().job
    require(roles.last() == "user" && roles.size == messages.size)
    val settings = EngineConfig(modelPath = file.absolutePath, backend = Backend.CPU(),
        maxNumTokens = 4000, cacheDir = cacheDir.absolutePath)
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
                conversation.sendMessageAsync(messages.last()).collect { chunk ->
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
            return answer.toString().also { check(it.isNotBlank()) }
        }
    }
}
