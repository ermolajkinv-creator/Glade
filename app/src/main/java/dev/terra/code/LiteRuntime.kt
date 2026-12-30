package dev.terra.code

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val LITE_GPU_PREF = "lite_gpu"

internal enum class LitePhase {
    IDLE, STARTING_GPU, STARTING_CPU, RETRY_CPU, GPU, CPU, FALLBACK, FAILED
}

internal data class LiteStatus(val revision: Long = -1, val phase: LitePhase = LitePhase.IDLE) {
    fun forModel(current: Long) = if (revision == current) phase else LitePhase.IDLE
}

// The worker reported a generation failure or died while running native code.
// Invalid local paths, input validation and binding errors must not be retried.
internal class InferenceFailure(message: String) : IOException(message)

/**
 * The chat and the floating character share a single generation slot in the
 * main process. Retry outside :inference, so even a vendor driver crash on
 * startup can be recovered with a new binding. Never replay a partial answer.
 */
internal class LiteRuntime {
    private val status = MutableStateFlow(LiteStatus())
    val state = status.asStateFlow()

    fun reset() { status.value = LiteStatus() }

    suspend fun generate(
        revision: Long, preferGpu: Boolean, update: (String) -> Unit,
        run: suspend (gpu: Boolean, emit: (String) -> Unit) -> String
    ): String {
        val before = status.value
        fun publish(phase: LitePhase) { status.value = LiteStatus(revision, phase) }
        var started = false
        suspend fun attempt(gpu: Boolean): String {
            val warming = when {
                gpu -> LitePhase.STARTING_GPU
                preferGpu -> LitePhase.RETRY_CPU
                else -> LitePhase.STARTING_CPU
            }
            val ready = when {
                gpu -> LitePhase.GPU
                preferGpu -> LitePhase.FALLBACK
                else -> LitePhase.CPU
            }
            currentCoroutineContext().ensureActive()
            publish(warming)
            val result = run(gpu) { text ->
                if (!started && text.isNotBlank()) {
                    started = true
                    publish(ready)
                }
                update(text)
            }
            currentCoroutineContext().ensureActive()
            publish(ready)
            return result
        }
        try {
            // A successful CPU fallback lasts for this installation in the
            // current session. Toggling the setting permits an immediate retry.
            if (preferGpu && before.forModel(revision) != LitePhase.FALLBACK) {
                try {
                    return attempt(true)
                } catch (e: InferenceFailure) {
                    if (started) throw e
                }
            }
            return attempt(false)
        } catch (e: CancellationException) {
            status.value = before
            throw e
        } catch (e: Exception) {
            publish(LitePhase.FAILED)
            throw e
        }
    }
}

internal val liteRuntime = LiteRuntime()
