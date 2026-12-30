package dev.terra.code

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.visitGalleryPage(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: RuntimeException) {
        notifyUser(R.string.gal_browser_error)
    }
}

@Composable
internal fun Gallery(
    modifier: Modifier, close: () -> Unit, models: () -> Unit, prompts: () -> Unit,
    onSelectLite: () -> Unit = {}
) {
    val c = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    var external by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<GalleryModel?>(null) }
    var paste by rememberSaveable { mutableStateOf(false) }
    var installing by rememberSaveable { mutableStateOf<String?>(null) }
    var previous by rememberSaveable { mutableLongStateOf(-1L) }
    val transfer by LiteTransfer.state.collectAsStateWithLifecycle()
    val other by ModelTransfer.state.collectAsStateWithLifecycle()
    val installed = remember(transfer.revision) { context.liteName() }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(transfer.busy, transfer.revision, external) {
        if (transfer.busy && !external) list.scrollToItem(0)
        if (!transfer.busy && installing != null) {
            val activated = transfer.revision > previous && installed == installing
            installing = null
            if (activated) onSelectLite()
        }
    }
    BackHandler(onBack = close)
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        val width = Modifier.widthIn(max = 680.dp).fillMaxWidth()
        Row(width.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ai_back))
            }
            Text(stringResource(R.string.lm_gallery), Modifier.weight(1f).semantics { heading() },
                style = type.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Surface(modifier = width.padding(horizontal = 16.dp), shape = CircleShape, color = c.surfaceContainer) {
            Row(Modifier.padding(4.dp).selectableGroup()) {
                listOf(R.string.gal_chat, R.string.gal_media).forEachIndexed { index, label ->
                    val active = external == (index == 1)
                    Surface(Modifier.weight(1f), color = if (active) c.primary else c.surfaceContainer, shape = CircleShape) {
                        Box(Modifier.selectable(active, role = Role.Tab) { external = index == 1 }
                            .heightIn(min = 46.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center) {
                            Text(stringResource(label), style = type.labelLarge)
                        }
                    }
                }
            }
        }
        key(external) {
            LazyColumn(width.weight(1f), state = if (external) androidx.compose.foundation.lazy.rememberLazyListState() else list,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (external) {
                    item { ExternalGallery() }
                } else {
                    if (transfer.busy || transfer.message != 0 || installed.isNotEmpty()) item {
                        GalleryProgress(transfer, installed, onSelectLite)
                    }
                    item {
                        Text(stringResource(R.string.gal_intro), style = type.bodyMedium, color = c.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            FilledTonalButton(onClick = models, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.gal_import))
                            }
                            OutlinedButton(onClick = { paste = true }, modifier = Modifier.weight(1f),
                                enabled = !transfer.busy && !other.busy) { Text(stringResource(R.string.gal_link)) }
                        }
                    }
                    item { GalleryTitle(R.string.gal_public) }
                    items(liteCatalog.filterNot { it.gated }, key = { it.model.file }) { model ->
                        ModelEntry(model) { selected = model }
                    }
                    item {
                        GalleryTitle(R.string.gal_sign_in)
                        Text(stringResource(R.string.gal_license), color = c.onSurfaceVariant, style = type.bodyMedium)
                    }
                    items(liteCatalog.filter { it.gated }, key = { it.model.file }) { model ->
                        ModelEntry(model) { selected = model }
                    }
                    item {
                        TextButton(onClick = prompts, modifier = Modifier.fillMaxWidth()) {
                            GlyphIcon(Glyph.Book, 18)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.lm_presets))
                        }
                    }
                    item {
                        Text(stringResource(R.string.gal_requirements), color = c.onSurfaceVariant,
                            style = type.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        }
    }
    if (paste) LiteLinkDialog({ paste = false }) {
        paste = false
        selected = it
    }
    selected?.let { model ->
        val file = model.model
        var space by remember(model) { mutableLongStateOf(-1L) }
        LaunchedEffect(model) {
            if (!model.gated) space = withContext(Dispatchers.IO) { context.filesDir.usableSpace }
        }
        val enough = supportsLocalGguf() && space > file.size + LITE_SPARE
        InputDialog(
            onDismissRequest = { selected = null },
            title = { Text(model.title) },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Hugging Face  ·  " + Formatter.formatFileSize(context, file.size), fontWeight = FontWeight.Medium)
                    Text(file.repo, style = type.bodySmall)
                    Text(file.file, style = type.bodySmall, color = c.onSurfaceVariant)
                    if (!supportsLocalGguf()) Text(stringResource(R.string.chat_abi), color = c.error)
                    if (model.gated) {
                        Text(stringResource(R.string.gal_license))
                    } else {
                        if (space >= 0) Text(
                            stringResource(R.string.gal_space, Formatter.formatFileSize(context, space)),
                            color = if (enough) c.onSurface else c.error, style = type.bodyMedium
                        )
                        if (space >= 0 && !enough) Text(stringResource(R.string.model_space), color = c.error)
                        if (installed.isNotEmpty()) Text(stringResource(R.string.gal_replace, installed))
                        Text(stringResource(R.string.gal_verify), style = type.bodyMedium)
                        Text("SHA-256 · " + file.sha256, color = c.onSurfaceVariant, style = type.bodySmall)
                        if (model.gpu) Text(stringResource(R.string.gal_gpu_hint))
                    }
                    Text(stringResource(R.string.gal_requirements), color = c.onSurfaceVariant, style = type.bodySmall)
                    OutlinedButton(onClick = { context.visitGalleryPage(model.page) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (model.gated) R.string.gal_access else R.string.gal_card))
                    }
                }
            },
            confirmButton = {
                if (model.gated) Button(onClick = { context.visitGalleryPage(file.url + "?download=true") }) {
                    Text(stringResource(R.string.gal_browser))
                } else Button(
                    enabled = enough && !transfer.busy && !other.busy,
                    onClick = {
                        previous = transfer.revision
                        val title = file.file.substringAfterLast('/')
                        LiteTransfer.start(context, ModelSource(null, title, file.size, file))
                        if (LiteTransfer.state.value.busy) installing = title
                        selected = null
                    }
                ) { Text(stringResource(R.string.gal_download)) }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.close)) } }
        )
    }
}

@Composable
private fun GalleryProgress(status: ModelStatus, name: String, onSelectLite: () -> Unit) {
    val context = LocalContext.current
    val style = MaterialTheme.typography
    fun size(n: Long) = Formatter.formatShortFileSize(context, n)
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (status.message != 0) Text(stringResource(status.message), style = style.bodyMedium)
            if (status.busy) {
                LiteTransfer.pendingName?.let { Text(it, style = style.titleSmall) }
                if (status.total > 0) {
                    val progress = (status.bytes.toFloat() / status.total).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("${size(status.bytes)} / ${size(status.total)} · ${(progress * 100).toInt()}%", style = style.labelLarge)
                } else LinearProgressIndicator(Modifier.fillMaxWidth())
                if (status.message != R.string.model_removing) TextButton(onClick = LiteTransfer::cancel) {
                    Text(stringResource(R.string.model_stop))
                }
            } else if (name.isNotEmpty()) {
                Text(name, style = style.titleSmall)
                Button(onClick = onSelectLite, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.lm_lite_use))
                }
            }
        }
    }
}

@Composable
private fun LiteLinkDialog(close: () -> Unit, ready: (GalleryModel) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var value by remember { mutableStateOf("") }
    var error by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    InputDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.gal_link)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = value, onValueChange = { value = it.take(960); error = 0 },
                    label = { Text(stringResource(R.string.gal_url)) }, enabled = !loading,
                    maxLines = 4, modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.gal_link_help), style = MaterialTheme.typography.bodySmall)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error != 0) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                if (error == R.string.gal_link_error) parseLiteLink(value)?.let { ref ->
                    TextButton(onClick = { context.visitGalleryPage("https://huggingface.co/${ref.repo}") }) {
                        Text(stringResource(R.string.gal_card))
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = !loading, onClick = {
                if (parseLiteLink(value) == null) error = R.string.gal_link_invalid
                else scope.launch {
                    error = 0
                    loading = true
                    try { ready(inspectLiteLink(value)) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = R.string.gal_link_error }
                    finally { loading = false }
                }
            }) { Text(stringResource(R.string.gal_check)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun GalleryTitle(label: Int) {
    Text(stringResource(label), modifier = Modifier.padding(vertical = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ModelEntry(model: GalleryModel, pick: () -> Unit) {
    Surface(onClick = pick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(15.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.Atom, side = 24)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(model.title, style = MaterialTheme.typography.titleSmall)
                val hint = when {
                    model.gated -> R.string.gal_auth
                    model.gpu -> R.string.gal_gpu
                    model.title.startsWith("Gemma 4") -> R.string.gal_full
                    model.title.contains("Coder") -> R.string.gal_coder
                    model.model.size < 700_000_000 -> R.string.gal_small
                    else -> R.string.gal_lite
                }
                Text(Formatter.formatFileSize(LocalContext.current, model.model.size) + "  ·  " + stringResource(hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ExternalGallery() {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(color = c.surfaceContainerLow, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlyphIcon(Glyph.Gallery, side = 28)
            Text("Google AI Edge Gallery", style = type.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.lm_gallery_about), color = c.onSurfaceVariant, style = type.bodyMedium)
            Text(stringResource(R.string.gal_external), color = c.onSurfaceVariant, style = type.bodyMedium)
            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                context.visitGalleryPage("https://github.com/google-ai-edge/gallery")
            }) { Text(stringResource(R.string.gal_official)) }
        }
    }
    GalleryTitle(R.string.lm_gallery_intro)
    listOf(
        Triple(Glyph.Gallery, "Ask Image", R.string.gal_image),
        Triple(Glyph.Mic, "Audio Scribe", R.string.gal_audio),
        Triple(Glyph.History, "Video Moment Finder", R.string.gal_video)
    ).forEach { (icon, name, description) ->
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlyphIcon(icon, side = 22)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = type.titleMedium)
                Text(stringResource(description), color = c.onSurfaceVariant, style = type.bodyMedium)
            }
        }
    }
}
