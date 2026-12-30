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

// Pinned revisions keep file names and byte counts in sync. The user's
// browser handles the license agreement, sign-in and the actual transfer.
private data class GalleryModel(
    val title: String, val repository: String, val revision: String, val file: String,
    val bytes: Long, val gated: Boolean = false
) {
    val page = "https://huggingface.co/litert-community/$repository"
    val download = "$page/resolve/$revision/$file?download=true"
}

private val catalogue = listOf(
    GalleryModel("Gemma 4 E4B IT", "gemma-4-E4B-it-litert-lm", "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e",
        "gemma-4-E4B-it.litertlm", 3486040064L),
    GalleryModel("Gemma 4 E2B IT", "gemma-4-E2B-it-litert-lm", "c6a1202a829ddd234650c1adaebfa7215c935c8b",
        "gemma-4-E2B-it.litertlm", 2481831936L),
    GalleryModel("Qwen3 0.6B · 4-bit", "Qwen3-0.6B", "8d42ab5f1db14cad987fac57aeb17d070f9e180d",
        "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm", 343490560),
    GalleryModel("SmolLM2 360M Instruct", "SmolLM2-360M-Instruct", "327625a06971d1333da38549f7680e30ced80a6e",
        "SmolLM2_360M_instruct.litertlm", 373719040),
    GalleryModel("Granite 4.0 350M", "granite-4.0-350m-litert-lm", "6f1e9bce89b174930a79de82d0dcdede708f8c34",
        "granite-4.0-350m_q8_ekv1280.litertlm", 468209584),
    GalleryModel("Qwen3 0.6B", "Qwen3-0.6B", "8d42ab5f1db14cad987fac57aeb17d070f9e180d",
        "Qwen3-0.6B.litertlm", 613722264),
    GalleryModel("Qwen3 1.7B · 4-bit", "Qwen3-1.7B", "3e71fdc616e563401dead2e0992fbf39c79390f6",
        "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm", 977184032),
    GalleryModel("Qwen2.5 1.5B Instruct", "Qwen2.5-1.5B-Instruct", "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b",
        "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm", 1597922856),
    GalleryModel("Qwen3 1.7B", "Qwen3-1.7B", "3e71fdc616e563401dead2e0992fbf39c79390f6",
        "Qwen3_1.7B.litertlm", 1754890240),
    GalleryModel("DeepSeek R1 Distill Qwen 1.5B", "DeepSeek-R1-Distill-Qwen-1.5B",
        "1e4af2ff557cbb7b7ff12ff4b0a7a1fac1f126a5",
        "DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm", 1833451520),
    GalleryModel("Gemma 3 270M IT", "gemma-3-270m-it", "9d2093270fb5aa49a986b49b5779d763dde7b630",
        "gemma3-270m-it-q8.litertlm", 304005120, gated = true),
    GalleryModel("Gemma 3 1B IT", "Gemma3-1B-IT", "a9bd85643f05cdb1e5cd5af7ba4e74b0e8210ca0",
        "Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm", 584417280, gated = true)
)

private fun Context.visitGalleryPage(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: RuntimeException) {
        notifyUser(R.string.gal_browser_error)
    }
}

@Composable
internal fun Gallery(modifier: Modifier, close: () -> Unit, models: () -> Unit, prompts: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    var external by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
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
            LazyColumn(width.weight(1f), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (external) {
                    item { ExternalGallery() }
                } else {
                    item {
                        Text(stringResource(R.string.gal_intro), style = type.bodyMedium, color = c.onSurfaceVariant)
                        Button(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), onClick = models) {
                            Text(stringResource(R.string.gal_import))
                        }
                        TextButton(onClick = prompts, modifier = Modifier.fillMaxWidth()) {
                            GlyphIcon(Glyph.Book, 18)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.lm_presets))
                        }
                    }
                    item { GalleryTitle(R.string.gal_public) }
                    items(catalogue.filterNot { it.gated }, key = { it.file }) { model ->
                        ModelEntry(model) { selected = model.file }
                    }
                    item {
                        GalleryTitle(R.string.gal_sign_in)
                        Text(stringResource(R.string.gal_license), color = c.onSurfaceVariant, style = type.bodyMedium)
                    }
                    items(catalogue.filter { it.gated }, key = { it.file }) { model ->
                        ModelEntry(model) { selected = model.file }
                    }
                    item {
                        Text(stringResource(R.string.gal_requirements), color = c.onSurfaceVariant,
                            style = type.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        }
    }
    catalogue.find { it.file == selected }?.let { model ->
        InputDialog(
            onDismissRequest = { selected = null },
            title = { Text(model.title) },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Hugging Face  ·  " + Formatter.formatFileSize(context, model.bytes), fontWeight = FontWeight.Medium)
                    Text(model.file, style = type.bodySmall, color = c.onSurfaceVariant)
                    if (model.gated) Text(stringResource(R.string.gal_license))
                    Text(stringResource(R.string.gal_requirements), color = c.onSurfaceVariant)
                    OutlinedButton(onClick = { context.visitGalleryPage(model.page) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (model.gated) R.string.gal_access else R.string.gal_card))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { context.visitGalleryPage(model.download) }) {
                    Text(stringResource(R.string.gal_download))
                }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.close)) } }
        )
    }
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
                Text(Formatter.formatFileSize(LocalContext.current, model.bytes) + "  ·  .litertlm",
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
