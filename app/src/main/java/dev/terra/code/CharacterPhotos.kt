package dev.terra.code

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private const val PHOTO_GRANT = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

private class CameraContract : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri) = super.createIntent(context, input).apply {
        clipData = ClipData.newRawUri("LittleTerras", input)
        addFlags(PHOTO_GRANT)
    }
}

internal data class PhotoActions(val camera: () -> Unit, val gallery: () -> Unit)

/** Both entry points use the same EXIF-aware, bounded decoder. The camera gets
 * a grant for one temporary output, never the committed portrait or frames. */
@Composable
internal fun rememberPhotoActions(
    multiple: Boolean,
    room: Int,
    busy: Boolean,
    loading: (Boolean) -> Unit,
    error: (Int) -> Unit,
    accept: suspend (List<Bitmap>) -> Unit
): PhotoActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val captures = remember(context) { File(context.cacheDir, "photo-captures") }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val ready by rememberUpdatedState(!busy)
    val available by rememberUpdatedState(room)
    val deliver by rememberUpdatedState(accept)
    val invalid = if (multiple) R.string.sprite_invalid else R.string.lt_portrait_invalid
    LaunchedEffect(captures) {
        withContext(Dispatchers.IO) {
            // Recover from a previous process killed by the camera or system.
            val expiry = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            for (dir in listOf(captures, File(context.cacheDir, "portrait-drafts"))) {
                dir.listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.delete() }
            }
        }
    }

    fun ingest(files: List<Uri>, capture: File? = null) {
        if (files.isEmpty()) return
        scope.launch {
            // A restored activity may still be loading the bot's saved frames.
            snapshotFlow { ready }.first { it }
            loading(true)
            error(0)
            try {
                val uris = files.distinct().take(available.coerceAtLeast(0))
                val added = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        ensureActive()
                        try { importSprite(context, uri) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }
                        catch (_: OutOfMemoryError) { null }
                    }
                }
                if (added.size != files.size) error(invalid)
                if (added.isNotEmpty()) deliver(added)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error(R.string.lt_portrait_error) }
            finally {
                capture?.delete()
                loading(false)
            }
        }
    }

    fun uri(file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".photos", file)
    val camera = rememberLauncherForActivityResult(CameraContract()) { ok ->
        val file = pending?.let { File(captures, it) } ?: return@rememberLauncherForActivityResult
        pending = null
        try {
            val result = uri(file)
            context.revokeUriPermission(result, PHOTO_GRANT)
            if (ok) ingest(listOf(result), file) else file.delete()
        } catch (_: Exception) {
            file.delete()
            error(R.string.lt_camera_error)
        }
    }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) ingest(listOf(it))
    }
    val group = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        ingest(it)
    }
    return PhotoActions(camera = {
        if (pending == null && !busy && room > 0) {
            try {
                captures.mkdirs()
                val output = File.createTempFile("take-", ".jpg", captures)
                pending = output.name
                camera.launch(uri(output))
            } catch (_: Exception) {
                pending?.let { File(captures, it).delete() }
                pending = null
                error(R.string.lt_camera_error)
            }
        }
    }, gallery = {
        try {
            if (multiple) group.launch(arrayOf("image/*")) else single.launch(arrayOf("image/*"))
        } catch (_: Exception) { error(invalid) }
    })
}
