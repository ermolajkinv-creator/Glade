package dev.terra.code

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

private val portraitLock = Any()
private val portraitRevision = MutableStateFlow(0L)
// A conversation repeats the same portrait above each answer. Keep at most
// one decoded image across rows and drop it on profile changes.
private var recentPortrait: Pair<File, Bitmap>? = null

private fun portraitFile(context: Context, id: String, draft: Boolean): AtomicFile {
    require(id.matches(Regex("[a-zA-Z0-9_-]{1,36}")))
    val dir = if (draft) File(context.cacheDir, "portrait-drafts") else File(context.filesDir, "portraits")
    return AtomicFile(File(dir, "$id.png"))
}

internal fun readPortrait(context: Context, id: String, draft: Boolean = false): Bitmap? =
    synchronized(portraitLock) {
        if (id.isEmpty()) return@synchronized null
        try {
            val file = portraitFile(context, id, draft)
            if (!draft) recentPortrait?.let { (path, image) ->
                if (path == file.baseFile) return@synchronized image
            }
            file.openRead().use { BitmapFactory.decodeStream(it) }?.also { image ->
                if (!draft) recentPortrait = file.baseFile to image
            }
        } catch (_: java.io.IOException) { null }
    }

internal fun writePortrait(context: Context, id: String, photo: Bitmap?, draft: Boolean = false) =
    synchronized(portraitLock) {
        val store = portraitFile(context, id, draft)
        if (photo == null) store.delete()
        else {
            require(maxOf(photo.width, photo.height) <= SPRITE_EDGE)
            val file = store.startWrite()
            try {
                check(photo.compress(Bitmap.CompressFormat.PNG, 100, file))
                store.finishWrite(file)
            } catch (e: Throwable) {
                store.failWrite(file)
                throw e
            }
        }
        if (!draft) {
            recentPortrait = null
            portraitRevision.value++
        }
    }

/** Store only a private file reference in saved state, never a camera URI or bitmap. */
internal class PortraitEdit(id: String = "", draft: Boolean = false) {
    var id by mutableStateOf(id)
        private set
    var draft by mutableStateOf(draft)
        private set
    var busy by mutableStateOf(false)
    var error by mutableIntStateOf(0)

    fun reset(context: Context, source: String = "") {
        if (draft) portraitFile(context, id, true).delete()
        id = source
        draft = false
        error = 0
    }

    suspend fun stage(context: Context, photo: Bitmap) {
        val key = UUID.randomUUID().toString()
        withContext(Dispatchers.IO) { writePortrait(context, key, photo, draft = true) }
        reset(context)
        id = key
        draft = true
    }

    // Duplicating a bot keeps its portrait but creates an independent file.
    suspend fun commit(context: Context, target: String) {
        val source = id
        val temporary = draft
        if (temporary || source != target) {
            withContext(Dispatchers.IO) {
                val image = readPortrait(context, source, temporary)
                check(!temporary || image != null)
                writePortrait(context, target, image)
            }
        }
        reset(context)
    }

    companion object {
        val Saver = listSaver<PortraitEdit, Any>(
            save = { listOf(it.id, it.draft) },
            restore = { PortraitEdit(it[0] as String, it[1] as Boolean) }
        )
    }
}

@Composable
internal fun rememberPortrait(id: String, draft: Boolean = false): Bitmap? {
    val context = LocalContext.current
    val revision by portraitRevision.collectAsState()
    return key(id, draft) {
        produceState<Bitmap?>(null, revision) {
            if (id.isNotEmpty()) value = withContext(Dispatchers.IO) { readPortrait(context, id, draft) }
        }.value
    }
}

@Composable
internal fun BotAvatar(bot: LittleTerra, size: Dp, photo: Bitmap? = rememberPortrait(bot.id)) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center) {
        if (photo == null) Text(bot.avatar, fontSize = (size.value * .52f).sp, maxLines = 1)
        else Image(photo.asImageBitmap(), stringResource(R.string.lt_portrait),
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
