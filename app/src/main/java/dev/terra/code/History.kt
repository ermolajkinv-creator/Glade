package dev.terra.code

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal fun Conversation.includes(query: String): Boolean {
    val term = query.trim()
    return title.contains(term, true) ||
        (pad.source.isNotBlank() && (pad.name.contains(term, true) || pad.source.contains(term, true))) ||
        messages.any { it.question.contains(term, true) || it.answer.contains(term, true) }
}

// Export only the selected chat. Profile, memory, undo buffer and other threads stay private.
internal fun Conversation.markdown(who: String, ru: Boolean) = buildString {
    appendLine("# ${title.ifBlank { "TerraCode" }}")
    for (turn in messages) {
        appendLine()
        appendLine(if (ru) "## Вы" else "## You")
        appendLine()
        appendLine(turn.question)
        appendLine()
        appendLine("## $who")
        appendLine()
        appendLine(turn.answer)
        turn.sources.forEachIndexed { index, hit -> appendLine("${index + 1}. <${hit.url}>") }
    }
    if (pad.source.isNotBlank()) {
        val fence = "~".repeat(maxOf(3, (Regex("~+").findAll(pad.source).maxOfOrNull { it.value.length } ?: 0) + 1))
        appendLine()
        appendLine("## ${pad.name}")
        appendLine(fence)
        appendLine(pad.source)
        appendLine(fence)
    }
}

@Composable
internal fun ChatHistory(storage: Dialogs, selected: String, who: String, renamed: (Conversation) -> Unit,
                         create: () -> Unit, select: (String) -> Unit, delete: (String) -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    val ru = LocalConfiguration.current.locales[0].language == "ru"
    val scope = rememberCoroutineScope()
    val revision by OverlayLink.revision.collectAsState()
    var update by remember { mutableIntStateOf(0) }
    val entries = remember(update, revision, storage) { storage.index().sortedByDescending { storage.pinned(it.first) } }
    var query by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var exportId by rememberSaveable { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val id = exportId
        exportId = null
        if (uri != null && id != null) scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val text = checkNotNull(storage.peek(id)).markdown(who, ru)
                    checkNotNull(ctx.contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8)
                        .use { it.write(text) }
                }
                R.string.hist_done
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { R.string.hist_error }
            ctx.notifyUser(result)
        }
    }
    var matches by remember { mutableStateOf(entries) }
    LaunchedEffect(query, entries, revision) {
        if (query.isBlank()) return@LaunchedEffect
        val term = query.trim()
        delay(120)
        matches = withContext(Dispatchers.Default) {
            entries.filter { (id, title) ->
                ensureActive()
                title.contains(term, true) || storage.peek(id)?.includes(term) == true
            }
        }
    }
    val found = if (query.isBlank()) entries else matches
    val c = MaterialTheme.colorScheme
    InputDialog(onDismissRequest = close, title = { Text(stringResource(R.string.ai_history)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entries.isEmpty()) Text(stringResource(R.string.ai_no_chats))
                else OutlinedTextField(query, { query = it.take(100) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                    placeholder = { Text(stringResource(R.string.hist_find), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, stringResource(android.R.string.cancel))
                        }
                    })
                if (entries.size >= Dialogs.MAX) Text(stringResource(R.string.ai_full))
                if (query.isNotBlank() && found.isEmpty()) Text(stringResource(R.string.hist_no))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(found, key = { it.first }) { (key, title) ->
                        var menu by remember { mutableStateOf(false) }
                        val pinned = storage.pinned(key)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                            .background(if (key == selected) c.primaryContainer else c.surfaceContainerHigh),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (pinned) Icon(Icons.Default.Star, stringResource(R.string.hist_pin),
                                Modifier.padding(start = 9.dp).size(16.dp), tint = c.primary)
                            Text(title.ifBlank { stringResource(R.string.ai_empty) }, Modifier.weight(1f)
                                .clickable { select(key) }.padding(12.dp), maxLines = 2,
                                overflow = TextOverflow.Ellipsis, color = if (key == selected) c.onPrimaryContainer else c.onSurface)
                            Box {
                                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.hist_menu)) }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(if (pinned) R.string.hist_unpin else R.string.hist_pin)) },
                                        onClick = { menu = false; storage.pin(key, !pinned); update++ })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.hist_rename)) },
                                        onClick = { menu = false; name = title; edit = key })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.hist_export)) },
                                        onClick = {
                                            menu = false
                                            exportId = key
                                            try { export.launch("TerraCode-${key.take(8)}.md") }
                                            catch (_: RuntimeException) { ctx.notifyUser(R.string.hist_error) }
                                        })
                                }
                            }
                            IconButton({ confirm = key }) { Icon(Icons.Default.Delete, stringResource(R.string.chat_clear)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(create, enabled = entries.size < Dialogs.MAX) { Text(stringResource(R.string.ai_new)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
    confirm?.let { key ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(stringResource(R.string.ai_discard)) },
            text = { Text(stringResource(R.string.ai_discard_note)) },
            confirmButton = { TextButton({ delete(key) }) { Text(stringResource(R.string.chat_clear)) } },
            dismissButton = { TextButton({ confirm = null }) { Text(stringResource(R.string.chat_cancel)) } })
    }
    edit?.let { key ->
        InputDialog(onDismissRequest = { edit = null }, title = { Text(stringResource(R.string.hist_rename)) },
            text = { OutlinedTextField(name, { name = it.take(48) }, singleLine = true, label = { Text(stringResource(R.string.chat_title)) }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                storage.rename(key, name)?.let(renamed)
                update++
                edit = null
            }) { Text(stringResource(R.string.chat_save)) } },
            dismissButton = { TextButton({ edit = null }) { Text(stringResource(R.string.chat_cancel)) } })
    }
}

// A bounded card avoids intrinsic measurement of text fields and lazy lists
// inside platform alert windows. Keep the actions reachable above the IME.
@Composable
internal fun InputDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null, onClick = onDismissRequest
            ))
            Surface(Modifier.safeDrawingPadding().imePadding().padding(12.dp).widthIn(max = 470.dp)
                .fillMaxWidth().heightIn(max = 640.dp), shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically) {
                        dismissButton()
                        confirmButton()
                    }
                }
            }
        }
    }
}
