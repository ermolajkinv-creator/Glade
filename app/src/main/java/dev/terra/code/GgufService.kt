package dev.terra.code

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import com.localmind.chat.Gguf
import com.localmind.chat.ReplyObserver
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

private const val GENERATE = 1
private const val CANCEL = 2
private const val PARTIAL = 3
private const val FINISHED = 4
private const val FAILED = 5
// A snapshot is a single Binder transaction. Leave room for the Bundle header.
private const val MAX_REPLY_CHARS = 30_000

internal fun supportsLocalGguf(): Boolean = Gguf.abi != null

// File paths are never accepted over IPC. Recheck the fixed model after binding
// because the user may have removed it while Android started the worker.
private fun Context.activeModel(lite: Boolean): File {
    return validatedModel(filesDir, lite)
}

internal fun validatedModel(filesDir: File, lite: Boolean): File {
    val file = File(filesDir.canonicalFile, if (lite) "terracode/active.litertlm" else "terracode/active.gguf")
    require(file.isFile && file.canonicalFile == file && file.length() >= 64) { "Missing local model" }
    if (lite) {
        checkLiteFile(file)
    } else {
        file.inputStream().use {
            require(it.read() == 'G'.code && it.read() == 'G'.code && it.read() == 'U'.code && it.read() == 'F'.code) {
                "Invalid GGUF model"
            }
        }
    }
    return file
}

private fun request(
    gpu: Boolean, instruction: String, previous: List<Pair<Boolean, String>>, prompt: String
): Bundle {
    // Binder messages must stay small even when a long note is pasted as input.
    require(prompt.isNotBlank() && prompt.length <= 16_384 && instruction.length <= 8_192) { "Invalid prompt length" }
    val turns = buildList {
        if (instruction.isNotBlank()) add("system" to instruction)
        for ((user, text) in previous.takeLast(6).dropWhile { !it.first }) {
            if (text.isNotBlank()) add((if (user) "user" else "assistant") to text.take(384))
        }
        add("user" to prompt)
    }
    return Bundle().apply {
        putBoolean("gpu", gpu)
        putStringArray("roles", turns.map { it.first }.toTypedArray())
        putStringArray("texts", turns.map { it.second }.toTypedArray())
    }
}

private data class Snapshot(val text: String, val complete: Boolean)

/** One short-lived binding per generation. No Activity or Compose callback is
 * captured by the Handler. Progress is delivered on the caller's dispatcher. */
private class InferenceConnection : ServiceConnection {
    val connected = CompletableDeferred<Messenger>()
    val results = Channel<Snapshot>(Channel.CONFLATED)
    private val receiver = Messenger(Handler(Looper.getMainLooper()) { message ->
        if (message.sendingUid == Process.myUid()) {
            when (message.what) {
                PARTIAL, FINISHED -> results.trySend(
                    Snapshot(message.data.getString("text").orEmpty(), message.what == FINISHED)
                )
                FAILED -> results.close(InferenceFailure("Local generation failed"))
            }
        }
        true
    })

    fun message(code: Int): Message = Message.obtain(null, code).apply { replyTo = receiver }

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        connected.complete(Messenger(binder))
    }

    private fun disconnected() {
        val error = InferenceFailure("Inference worker disconnected")
        connected.completeExceptionally(error)
        results.close(error)
    }

    override fun onServiceDisconnected(name: ComponentName) = disconnected()
    override fun onBindingDied(name: ComponentName) = disconnected()
    override fun onNullBinding(name: ComponentName) = disconnected()
}

internal suspend fun generateGguf(
    context: Context, model: File, gpu: Boolean, instruction: String,
    previous: List<Pair<Boolean, String>>, prompt: String, update: (String) -> Unit
): String {
    val app = context.applicationContext
    check(supportsLocalGguf()) { "Unsupported ABI" }
    val lite = model == app.liteModel()
    withContext(Dispatchers.IO) { require(model.canonicalFile == app.activeModel(lite)) }
    val data = request(gpu, instruction, previous, prompt).apply { putBoolean("lite", lite) }
    if (!lite) return runWorker(app, data, update)
    return liteRuntime.generate(LiteTransfer.state.value.revision, gpu, update) { useGpu, emit ->
        runWorker(app, Bundle(data).apply { putBoolean("gpu", useGpu) }, emit)
    }
}

private suspend fun runWorker(app: Context, data: Bundle, update: (String) -> Unit): String {
    val client = InferenceConnection()
    val intent = Intent(app, GgufService::class.java)
    var worker: Messenger? = null
    var completed = false
    try {
        if (!app.bindService(intent, client, Context.BIND_AUTO_CREATE)) throw IOException("Cannot bind GGUF worker")
        val remote = withTimeoutOrNull(15_000L) { client.connected.await() }
            ?: throw IOException("GGUF worker did not bind")
        worker = remote
        remote.send(client.message(GENERATE).apply { this.data = data })
        var last: String? = null
        while (true) {
            val result = client.results.receive()
            currentCoroutineContext().ensureActive()
            if (result.text != last) update(result.text)
            if (result.complete) {
                completed = true
                return result.text
            }
            last = result.text
        }
    } catch (error: RemoteException) {
        throw InferenceFailure("Inference worker unavailable").apply { initCause(error) }
    } finally {
        if (!completed) {
            try { worker?.send(client.message(CANCEL)) } catch (_: RemoteException) { /* already stopped */ }
        }
        client.results.cancel()
        client.connected.cancel()
        try { app.unbindService(client) } catch (_: IllegalArgumentException) { /* binding failed */ }
    }
}

private fun Messenger.result(code: Int, text: String = "") {
    send(Message.obtain(null, code).apply { data = Bundle().apply { putString("text", text) } })
}

// Protect the single native engine even if a new service is created while the
// previous, cancelled native call is still unwinding and releasing its handle.
private val engineLock = Mutex()

/** Manifest scope is the app only, in :inference. Native crashes disconnect
 * the caller immediately without tearing down the user's home screen. */
class GgufService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<IBinder, Job>()
    private val handler = Handler(Looper.getMainLooper()) { msg ->
        val reply = msg.replyTo
        if (msg.sendingUid == Process.myUid() && reply != null) {
            when (msg.what) {
                GENERATE -> submit(reply, msg.data)
                CANCEL -> jobs.remove(reply.binder)?.cancel()
            }
        }
        true
    }
    private val messenger = Messenger(handler)

    override fun onBind(intent: Intent): IBinder = messenger.binder

    private fun submit(reply: Messenger, request: Bundle) {
        val key = reply.binder
        val job = scope.launch {
            try {
                val text = engineLock.withLock { infer(request, reply) }
                ensureActive()
                reply.result(FINISHED, text)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                reportFailure(reply)
            } catch (_: Exception) {
                reportFailure(reply)
            }
        }
        jobs.put(key, job)?.cancel()
        job.invokeOnCompletion {
            handler.post { if (jobs[key] === job) jobs.remove(key) }
        }
    }

    private fun reportFailure(reply: Messenger) {
        try { reply.result(FAILED) } catch (_: RemoteException) { /* client gone */ }
    }

    private suspend fun infer(request: Bundle, reply: Messenger): String {
        val job = currentCoroutineContext().job
        job.ensureActive()
        val lite = request.getBoolean("lite")
        val file = activeModel(lite)
        if (lite) {
            val speakers = requireNotNull(request.getStringArray("roles")).toList()
            val turns = requireNotNull(request.getStringArray("texts")).toList()
            require(turns.size in 1..8)
            return liteReply(file, request.getBoolean("gpu"), speakers, turns) { reply.result(PARTIAL, it) }
        }
        val path = file.path.toByteArray()
        val roles = requireNotNull(request.getStringArray("roles")).map { it.toByteArray() }.toTypedArray()
        val texts = requireNotNull(request.getStringArray("texts")).map { it.toByteArray() }.toTypedArray()
        require(roles.size in 1..8 && roles.size == texts.size)
        Gguf.load()
        job.ensureActive()
        val preferGpu = request.getBoolean("gpu") && Gguf.abi == "arm64-v8a"
        val handle = openModel(path, preferGpu, job)
        check(handle != 0L)
        return try {
            job.ensureActive()
            var lastUpdate = 0L
            val observer = ReplyObserver({ job.isActive }) { partial ->
                val now = SystemClock.uptimeMillis()
                if (job.isActive && partial.length <= MAX_REPLY_CHARS && now - lastUpdate >= 40L) {
                    lastUpdate = now
                    try { reply.result(PARTIAL, partial) } catch (_: RemoteException) {
                        if (!reply.binder.isBinderAlive) job.cancel()
                    }
                }
            }
            val bytes = Gguf.replyObserved(handle, roles, texts, observer)
            job.ensureActive()
            bytes.decodeToString().also { check(it.length <= MAX_REPLY_CHARS && it.isNotBlank()) }
        } finally {
            // Release only after the native observer has returned.
            Gguf.close(handle)
        }
    }

    private fun openModel(path: ByteArray, gpu: Boolean, job: Job): Long {
        if (gpu) {
            val handle = try { Gguf.openForGpu(path) }
                catch (_: UnsatisfiedLinkError) { 0L }
                catch (_: Exception) { 0L }
            if (handle != 0L) return handle
        }
        job.ensureActive()
        return Gguf.open(path)
    }

    override fun onUnbind(intent: Intent): Boolean {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
