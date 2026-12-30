package dev.terra.code

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

private const val MODEL_PREF = "terracode_local_model"
private const val OFFICIAL = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/9217f5db79a29953eb74d5343926648285ec7e67/qwen2.5-0.5b-instruct-q4_k_m.gguf"
private const val SHA256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db"
private const val LIMIT = 64L shl 30
private const val RESERVE = 64L shl 20

internal fun Context.terraModel(): File = File(filesDir, "terracode/active.gguf")

internal fun Context.terraModelName(): String {
    val model = terraModel()
    if (!model.isFile || model.length() == 0L) return ""
    val prefs = getSharedPreferences(MODEL_PREF, Context.MODE_PRIVATE)
    return if (prefs.getLong("size", 0) == model.length())
        prefs.getString("title", null) ?: "GGUF" else "GGUF"
}

internal data class ModelSource(
    val uri: Uri?, val title: String, val size: Long, val remote: HubFile? = null
)
internal val qwenModel = ModelSource(null, "Qwen2.5 0.5B Instruct · Q4_K_M", 491400032L)

internal fun Context.selectedModelFile(uri: Uri, fallback: String): ModelSource {
    require(uri.scheme == "content")
    val keys = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
    contentResolver.query(uri, keys, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val name = cursor.getColumnIndex(keys[0])
            val size = cursor.getColumnIndex(keys[1])
            val title = if (name >= 0) cursor.getString(name) else null
            return ModelSource(
                uri, title?.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
                    ?.trim()?.take(100)?.takeIf(String::isNotEmpty) ?: fallback,
                if (size >= 0 && !cursor.isNull(size)) cursor.getLong(size) else -1
            )
        }
    }
    return ModelSource(uri, fallback, -1)
}

internal data class ModelStatus(
    val busy: Boolean = false, val bytes: Long = 0, val total: Long = 0,
    val message: Int = 0, val revision: Long = 0
)

private class ModelError(val res: Int) : IOException()

// One writer per process. Fold changes can recreate the Activity during a download.
// The worker only retains the Application context. All commands originate on Main.
internal object ModelTransfer {
    val state = MutableStateFlow(ModelStatus())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    @Volatile private var interruptRead: (() -> Unit)? = null

    fun cancel() {
        val interrupt = interruptRead
        job?.cancel()
        // Close only this request's stream, off the UI thread, to unblock a pending read.
        if (interrupt != null) scope.launch(Dispatchers.IO) { runCatching { interrupt() } }
    }

    fun start(context: Context, source: ModelSource?) {
        val old = state.value
        if (old.busy || LiteTransfer.state.value.busy || OverlayLink.generating)
            return context.notifyUser(R.string.lt_wait)
        val app = context.applicationContext
        val target = app.terraModel()
        val tmp = File(target.parentFile, "active.gguf.part")
        state.value = ModelStatus(
            true, total = source?.size ?: 0,
            message = if (source == null) R.string.model_removing else R.string.model_copying,
            revision = old.revision
        )
        job = scope.launch {
            var revision = old.revision
            val result = try {
                withContext(Dispatchers.IO) {
                    if (source != null) stage(app, tmp, source)
                    ensureActive()
                    // No cancellation points between publishing the file and recording its name.
                    val prefs = app.getSharedPreferences(MODEL_PREF, Context.MODE_PRIVATE).edit()
                    if (source == null) {
                        Files.deleteIfExists(target.toPath())
                        prefs.clear().apply()
                    } else {
                        Files.move(tmp.toPath(), target.toPath(),
                            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                        prefs.putLong("size", target.length()).putString("title", source.title).apply()
                    }
                    revision++
                }
                if (source == null) R.string.model_removed else R.string.model_saved
            } catch (_: CancellationException) {
                if (revision == old.revision) R.string.model_stopped else R.string.model_saved
            } catch (e: ModelError) {
                e.res
            } catch (_: MissingChatTemplate) {
                R.string.model_needs_chat
            } catch (_: IllegalArgumentException) {
                R.string.model_invalid
            } catch (_: Exception) {
                if (!isActive) R.string.model_stopped
                else if (source != null && source.uri == null) R.string.model_download_error
                else R.string.model_file_error
            } finally {
                interruptRead = null
                withContext(NonCancellable) { withContext(Dispatchers.IO) { tmp.delete() } }
            }
            state.value = ModelStatus(message = result, revision = revision)
        }
    }

    private suspend fun stage(app: Context, tmp: File, source: ModelSource) {
        val worker = currentCoroutineContext()
        val dir = requireNotNull(tmp.parentFile)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException()
        Files.deleteIfExists(tmp.toPath())
        if (source.size > LIMIT || dir.usableSpace < source.size.coerceAtLeast(0) + RESERVE)
            throw ModelError(R.string.model_space)
        val digest = if (source.uri == null) MessageDigest.getInstance("SHA-256") else null
        var copied = 0L
        fun copy(input: InputStream) {
            interruptRead = { input.close() }
            val buffer = ByteArray(128 * 1024)
            var last = 0L
            FileOutputStream(tmp).use { output ->
                while (true) {
                    worker.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    copied += n
                    if (copied > LIMIT || source.size > 0 && copied > source.size)
                        throw ModelError(R.string.model_invalid)
                    output.write(buffer, 0, n)
                    digest?.update(buffer, 0, n)
                    val now = SystemClock.elapsedRealtime()
                    if (now - last >= 120) {
                        if (dir.usableSpace < RESERVE) throw ModelError(R.string.model_space)
                        state.value = state.value.copy(bytes = copied)
                        last = now
                    }
                }
                output.fd.sync()
            }
        }
        if (source.uri == null) download(source, ::copy)
        else (app.contentResolver.openInputStream(source.uri) ?: throw IOException()).use(::copy)
        interruptRead = null
        worker.ensureActive()
        state.value = state.value.copy(bytes = copied, message = R.string.model_verifying)
        if (source.size > 0 && copied != source.size) throw ModelError(R.string.model_invalid)
        if (digest != null && digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } != (source.remote?.sha256 ?: SHA256))
            throw ModelError(R.string.model_invalid)
        checkTerraGguf(tmp) { worker.ensureActive() }
    }

    private suspend fun download(source: ModelSource, copy: (InputStream) -> Unit) {
        var url = URL(source.remote?.url ?: OFFICIAL)
        repeat(6) {
            currentCoroutineContext().ensureActive()
            if (!hubDownloadAllowed(url)) throw IOException()
            val connection = url.openConnection() as HttpsURLConnection
            interruptRead = { connection.disconnect() }
            try {
                currentCoroutineContext().ensureActive()
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.setRequestProperty("Accept-Encoding", "identity")
                when (connection.responseCode) {
                    301, 302, 303, 307, 308 ->
                        url = URL(url, connection.getHeaderField("Location") ?: throw IOException())
                    200 -> {
                        if (connection.contentLengthLong >= 0 && connection.contentLengthLong != source.size)
                            throw ModelError(R.string.model_invalid)
                        connection.inputStream.use(copy)
                        return
                    }
                    else -> throw IOException()
                }
            } finally { connection.disconnect() }
        }
        throw IOException()
    }
}
