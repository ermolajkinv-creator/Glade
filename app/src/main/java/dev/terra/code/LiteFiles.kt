package dev.terra.code

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.DigestInputStream
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

private const val LITE_PREFS = "terracode_litert"
private const val MAX_LITE = 64L shl 30
internal const val LITE_SPARE = 64L shl 20

internal fun Context.liteModel() = File(filesDir, "terracode/active.litertlm")

internal fun Context.liteName(): String {
    val file = liteModel()
    val prefs = getSharedPreferences(LITE_PREFS, Context.MODE_PRIVATE)
    if (!file.isFile || file.length() < 64L) return ""
    return if (file.length() == prefs.getLong("size", -1))
        prefs.getString("name", null) ?: "LiteRT" else "LiteRT"
}

private fun liteHeaderEnd(head: ByteArray, size: Long): Long {
    val header = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
    require(String(head, 0, 8, Charsets.US_ASCII) == "LITERTLM" && header.getInt(8) == 1)
    val end = header.getLong(24)
    require(end in 48L..minOf(size - 8L, 4L shl 20))
    return end
}

/**
 * LiteRT-LM v1 uses a 32-byte prefix followed by a FlatBuffer directory.
 * Each section has its own 64-bit bounds. Read only the directory and
 * the embedded model identifiers, even for files larger than 4 GiB.
 */
internal fun checkLiteFile(file: File) {
    RandomAccessFile(file, "r").use { input ->
        val size = input.length()
        require(size in 64L..MAX_LITE)
        val head = ByteArray(32).also { input.readFully(it) }
        val end = liteHeaderEnd(head, size)
        val meta = ByteBuffer.wrap(ByteArray(end.toInt() - 32).also { input.readFully(it) })
            .order(ByteOrder.LITTLE_ENDIAN)
        fun check(index: Long, length: Int): Int {
            require(index >= 0L && index + length <= meta.limit())
            return index.toInt()
        }
        fun int(pos: Int) = meta.getInt(check(pos.toLong(), 4))
        fun short(pos: Int) = meta.getShort(check(pos.toLong(), 2)).toInt() and 65535
        fun child(pos: Int): Int {
            val jump = int(pos)
            require(jump > 0)
            return check(pos.toLong() + jump, 4)
        }
        fun field(table: Int, index: Int, width: Int = 4): Int {
            val vt = check(table.toLong() - int(table), 4)
            val item = 4 + 2 * index
            require(item + 2 <= short(vt))
            val off = short(vt + item)
            require(off >= 4 && off + width <= short(vt + 2))
            return check(table.toLong() + off, width)
        }
        val sections = child(field(child(0), 1))
        val vector = child(field(sections, 0))
        val count = int(vector)
        require(count in 1..4096)
        var model = false
        repeat(count) { i ->
            val entry = child(vector + 4 + i * 4)
            val start = meta.getLong(field(entry, 1, 8))
            val stop = meta.getLong(field(entry, 2, 8))
            require(start >= end && start < stop && stop <= size)
            if (meta.get(field(entry, 3, 1)).toInt() == 3) {
                require(stop - start >= 8)
                input.seek(start + 4)
                require(input.readInt() == 0x54464c33) // TFL3
                model = true
            }
        }
        require(model)
    }
}

internal object LiteTransfer {
    val state = MutableStateFlow(ModelStatus())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    @Volatile private var interrupt: (() -> Unit)? = null
    var pendingName: String? = null
        private set

    fun cancel() {
        val abort = interrupt
        job?.cancel()
        if (abort != null) scope.launch(Dispatchers.IO) { runCatching { abort() } }
    }

    // Main dispatcher serializes entry with GGUF operations and both chat surfaces.
    fun start(context: Context, source: ModelSource?) {
        val old = state.value
        if (old.busy || ModelTransfer.state.value.busy || OverlayLink.generating)
            return context.notifyUser(R.string.lt_wait)
        val app = context.applicationContext
        val target = app.liteModel()
        val tmp = File(target.parentFile, "active.litertlm.part")
        pendingName = source?.title
        state.value = ModelStatus(
            busy = true, total = source?.size ?: 0, revision = old.revision,
            message = when {
                source == null -> R.string.model_removing
                source.remote != null -> R.string.gal_loading
                else -> R.string.lm_lite_loading
            }
        )
        job = scope.launch {
            var revision = old.revision
            val result = try {
                withContext(Dispatchers.IO) {
                    Files.deleteIfExists(tmp.toPath())
                    if (source != null) stage(app, source, tmp)
                    ensureActive()
                    val prefs = app.getSharedPreferences(LITE_PREFS, Context.MODE_PRIVATE).edit()
                    if (source == null) {
                        Files.deleteIfExists(target.toPath())
                        prefs.clear().apply()
                    } else {
                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING)
                        prefs.putString("name", source.title).putLong("size", target.length()).apply()
                    }
                    revision++
                    runCatching { File(app.cacheDir, "litert").deleteRecursively() }
                }
                if (source == null) R.string.model_removed else R.string.model_saved
            } catch (e: Exception) {
                when {
                    revision != old.revision -> if (source == null) R.string.model_removed else R.string.model_saved
                    !isActive -> R.string.model_stopped
                    e is LiteAccessRequired -> R.string.gal_restricted
                    e is LiteNoSpace -> R.string.model_space
                    e is LiteSizeError || e is java.io.EOFException -> R.string.gal_bad_size
                    e is LiteDigestError -> R.string.gal_bad_hash
                    source?.remote != null && e is IllegalArgumentException -> R.string.model_invalid
                    source?.remote != null -> R.string.gal_error
                    else -> R.string.lm_lite_invalid
                }
            } finally {
                interrupt = null
                withContext(NonCancellable + Dispatchers.IO) { tmp.delete() }
            }
            pendingName = null
            state.value = ModelStatus(message = result, revision = revision)
        }
    }

    private suspend fun stage(app: Context, source: ModelSource, tmp: File) {
        val dir = requireNotNull(tmp.parentFile)
        require(dir.isDirectory || dir.mkdirs())
        require(source.size <= MAX_LITE)
        if (dir.usableSpace <= LITE_SPARE + source.size.coerceAtLeast(0)) throw LiteNoSpace()
        suspend fun copy(input: InputStream) {
            copyLitePayload(input, source, tmp) { bytes ->
                state.value = state.value.copy(bytes = bytes)
            }
        }
        val remote = source.remote
        if (remote != null) {
            require(remote.size == source.size && source.uri == null)
            fetchLite(remote, { interrupt = it }, ::copy)
        } else {
            val uri = requireNotNull(source.uri)
            require(uri.scheme == "content")
            requireNotNull(app.contentResolver.openInputStream(uri)).use { input ->
                interrupt = { input.close() }
                copy(input)
            }
            interrupt = null
        }
        currentCoroutineContext().ensureActive()
        state.value = state.value.copy(message = R.string.model_verifying)
        checkLiteFile(tmp)
    }
}

// Both the picker and the Hub write to the same staging file. The active model
// is published by a single atomic move only after all of these checks succeed.
internal suspend fun copyLitePayload(
    input: InputStream, source: ModelSource, tmp: File, progress: (Long) -> Unit
) {
    val worker = currentCoroutineContext()
    val expected = source.remote?.sha256
    val digest = expected?.let { MessageDigest.getInstance("SHA-256") }
    val stream = if (digest != null) DigestInputStream(input, digest) else input
    worker.ensureActive()
    val head = ByteArray(32).also { DataInputStream(stream).readFully(it) }
    liteHeaderEnd(head, if (source.size > 0) source.size else MAX_LITE)
    var bytes = head.size.toLong()
    var last = System.nanoTime()
    FileOutputStream(tmp).use { output ->
        output.write(head)
        val buffer = ByteArray(128 * 1024)
        while (true) {
            worker.ensureActive()
            val n = stream.read(buffer)
            if (n < 0) break
            bytes += n
            if (bytes > MAX_LITE || source.size > 0 && bytes > source.size) throw LiteSizeError()
            output.write(buffer, 0, n)
            val now = System.nanoTime()
            if (now - last >= 120_000_000L) {
                if (tmp.usableSpace < LITE_SPARE) throw LiteNoSpace()
                progress(bytes)
                last = now
            }
        }
        worker.ensureActive()
        if (source.size > 0 && source.size != bytes) throw LiteSizeError()
        if (digest != null && digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } != expected)
            throw LiteDigestError()
        output.fd.sync()
    }
    progress(bytes)
}

@Composable
internal fun LiteManager(backendControls: @Composable () -> Unit = {}, onSelect: () -> Unit) {
    val context = LocalContext.current
    val transfer by LiteTransfer.state.collectAsStateWithLifecycle()
    val other by ModelTransfer.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf<ModelSource?>(null) }
    val installed = remember(transfer.revision) { context.liteName() }
    val idle = !transfer.busy && !other.busy && !checking
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            checking = true
            try {
                choice = withContext(Dispatchers.IO) { context.selectedModelFile(uri, "LiteRT") }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { context.notifyUser(R.string.lm_lite_invalid) }
            finally { checking = false }
        }
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("LiteRT", style = MaterialTheme.typography.titleMedium)
        backendControls()
        Text(stringResource(R.string.lm_lite_info), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (installed.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(installed, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.model_storage, size(context.liteModel().length())),
                        style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { removing = true }, enabled = idle) {
                    Icon(Icons.Default.Delete, stringResource(R.string.model_delete), tint = MaterialTheme.colorScheme.error)
                }
            }
            Button(onClick = onSelect, enabled = idle, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lm_lite_use))
            }
        }
        if (transfer.message != 0) Text(stringResource(transfer.message), style = MaterialTheme.typography.bodyMedium)
        if (transfer.busy) {
            if (transfer.total > 0) {
                LinearProgressIndicator(
                    progress = { (transfer.bytes.toFloat() / transfer.total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("${size(transfer.bytes)} / ${size(transfer.total)}", style = MaterialTheme.typography.labelLarge)
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
            if (transfer.message != R.string.model_removing)
                TextButton(onClick = { LiteTransfer.cancel() }) { Text(stringResource(android.R.string.cancel)) }
        } else {
            OutlinedButton(
                onClick = {
                    try { picker.launch(arrayOf("*/*")) }
                    catch (_: Exception) { context.notifyUser(R.string.lm_lite_invalid) }
                }, modifier = Modifier.fillMaxWidth(), enabled = idle
            ) { Text(stringResource(R.string.lm_lite)) }
        }
    }

    val pending = choice
    if (pending != null || removing) {
        fun dismiss() { choice = null; removing = false }
        AlertDialog(
            onDismissRequest = ::dismiss,
            title = { Text(stringResource(if (pending == null) R.string.lm_lite_remove else R.string.model_install)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(when {
                        pending == null -> installed
                        installed.isNotEmpty() -> stringResource(R.string.lm_lite_replace, pending.title)
                        else -> pending.title
                    })
                    if (pending != null) {
                        Text(if (pending.size > 0) size(pending.size) else stringResource(R.string.model_unknown_size))
                        Text(stringResource(R.string.model_trust))
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = idle, onClick = {
                    dismiss()
                    LiteTransfer.start(context, pending)
                }) { Text(stringResource(if (pending == null) R.string.model_delete else R.string.model_install)) }
            },
            dismissButton = { TextButton(onClick = ::dismiss) { Text(stringResource(android.R.string.cancel)) } }
        )
    }
}
