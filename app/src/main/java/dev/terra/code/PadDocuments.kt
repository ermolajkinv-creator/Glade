package dev.terra.code

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.*
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException

internal const val PAD_SOURCE_LIMIT = 12_000

// A UTF-16 code unit needs at most three UTF-8 bytes. A provider may omit
// SIZE or supply a stale value, so bound the stream itself, including a BOM.
internal fun readPadDocument(input: InputStream): String {
    val bytes = ByteArray(PAD_SOURCE_LIMIT * 3 + 3 + 1)
    var count = 0
    while (count < bytes.size) {
        val n = input.read(bytes, count, bytes.size - count)
        if (n < 0) break
        check(n > 0)
        count += n
    }
    require(count < bytes.size)
    val source = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes, 0, count))
        .toString().removePrefix("\uFEFF")
    require(source.length <= PAD_SOURCE_LIMIT)
    if ('\u0000' in source) throw CharacterCodingException()
    return source
}

internal fun encodePadDocument(text: String): ByteArray {
    require(text.length <= PAD_SOURCE_LIMIT)
    if ('\u0000' in text) throw CharacterCodingException()
    val buffer = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(text))
    return ByteArray(buffer.remaining()).also { buffer.get(it) }
}

internal fun padDisplayName(input: String?): String =
    input.orEmpty().filterNot { it.isISOControl() || it.category == CharCategory.FORMAT || it == '/' || it == '\\' }
        .trim().take(64).dropLastWhile { it.isHighSurrogate() }.trim()
        .takeUnless { it.isBlank() || it == "." || it == ".." } ?: "snippet.txt"

private fun ContentResolver.padName(uri: Uri): String {
    val field = OpenableColumns.DISPLAY_NAME
    return padDisplayName(query(uri, arrayOf(field), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(field)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    })
}

@Composable
internal fun PadFiles(name: String, source: String, exportEnabled: Boolean, onImport: (String, String) -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var candidate by rememberSaveable { mutableStateOf<String?>(null) }
    var incoming by rememberSaveable { mutableStateOf("") }
    var exportCopy by rememberSaveable { mutableStateOf<String?>(null) }

    fun notify(id: Int) = context.notifyUser(id)
    fun transfer(uri: Uri, writing: String?) {
        busy = true
        scope.launch {
            try {
                check(uri.scheme == ContentResolver.SCHEME_CONTENT)
                if (writing == null) {
                    val (title, text) = withContext(Dispatchers.IO) {
                        val text = checkNotNull(resolver.openInputStream(uri)).use(::readPadDocument)
                        resolver.padName(uri) to text
                    }
                    incoming = text
                    candidate = title
                } else {
                    withContext(Dispatchers.IO) {
                        val bytes = encodePadDocument(writing)
                        checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                    }
                    notify(R.string.pad_exported)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: CharacterCodingException) {
                notify(R.string.pad_utf8)
            } catch (_: IllegalArgumentException) {
                notify(R.string.pad_document_limits)
            } catch (_: Exception) {
                notify(R.string.pad_file_error)
            } finally { busy = false }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) transfer(uri, null)
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val snapshot = exportCopy
        exportCopy = null
        if (uri != null && snapshot != null) transfer(uri, snapshot)
    }

    Box {
        IconButton(onClick = { menu = true }, enabled = !busy) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.pad_files))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.pad_import)) }, onClick = {
                menu = false
                try { open.launch(arrayOf("*/*")) }
                catch (_: Exception) { notify(R.string.pad_file_error) }
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.pad_export)) },
                enabled = exportEnabled && source.isNotEmpty(), onClick = {
                    menu = false
                    try {
                        encodePadDocument(source) // Validate before creating a document.
                        exportCopy = source
                        create.launch(padDisplayName(name))
                    } catch (_: CharacterCodingException) {
                        notify(R.string.pad_utf8)
                    } catch (_: Exception) {
                        exportCopy = null
                        notify(R.string.pad_file_error)
                    }
                })
        }
    }
    val title = candidate
    if (title != null) {
        fun dismiss() { candidate = null; incoming = "" }
        AlertDialog(onDismissRequest = ::dismiss, title = { Text(stringResource(R.string.pad_import)) },
            text = { Text(stringResource(R.string.pad_import_confirm, title, incoming.length)) },
            confirmButton = {
                TextButton(onClick = { onImport(title, incoming); dismiss() }) {
                    Text(stringResource(R.string.pad_load))
                }
            },
            dismissButton = { TextButton(onClick = ::dismiss) { Text(stringResource(R.string.pad_cancel)) } })
    }
}
