package dev.terra.code

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private const val PAD_REQUEST_LIMIT = 2048

internal data class PadLine(val sign: Char, val content: String)

// Keep blank lines and terminal newlines. For a very large changed middle,
// show the old and new ranges verbatim rather than allocate a quadratic table.
internal fun padDiff(before: String, after: String): List<PadLine> {
    fun lines(text: String) = if (text.isEmpty()) emptyList() else text.split('\n')
    val a = lines(before)
    val b = lines(after)
    var left = 0
    var right = 0
    var endA = a.size
    var endB = b.size
    return buildList {
        while (left < endA && right < endB && a[left] == b[right]) {
            add(PadLine(' ', a[left++]))
            right++
        }
        while (endA > left && endB > right && a[endA - 1] == b[endB - 1]) {
            endA--
            endB--
        }
        val rows = endA - left + 1
        val cols = endB - right + 1
        if (rows > 1 && cols > 1 && rows.toLong() * cols <= 160_000) {
            val common = IntArray(rows * cols)
            for (i in rows - 2 downTo 0) for (j in cols - 2 downTo 0) {
                val k = i * cols + j
                common[k] = if (a[left + i] == b[right + j]) 1 + common[k + cols + 1]
                    else maxOf(common[k + cols], common[k + 1])
            }
            var k = 0
            while (left < endA && right < endB) {
                when {
                    a[left] == b[right] -> {
                        add(PadLine(' ', a[left++]))
                        right++
                        k += cols + 1
                    }
                    common[k + cols] >= common[k + 1] -> {
                        add(PadLine('-', a[left++]))
                        k += cols
                    }
                    else -> {
                        add(PadLine('+', b[right++]))
                        k++
                    }
                }
            }
        }
        while (left < endA) add(PadLine('-', a[left++]))
        while (right < endB) add(PadLine('+', b[right++]))
        while (left < a.size) add(PadLine(' ', a[left++]))
    }
}

// Count exactly the text the chat will receive, including the task and fences.
internal fun padQuestion(name: String, source: String, instruction: String, task: String): String {
    val mark = '`'
    var fenceSize = 3
    var run = 0
    for (c in source) {
        run = if (c == mark) run + 1 else 0
        fenceSize = maxOf(fenceSize, run + 1)
    }
    val fence = mark.toString().repeat(fenceSize)
    return buildString {
        appendLine(instruction)
        if (task.isNotBlank()) appendLine(task.trim())
        appendLine(name.trim())
        appendLine(fence)
        appendLine(source)
        append(fence)
    }
}

internal fun canAskPad(name: String, source: String, task: String, question: String): Boolean =
    name.isNotBlank() && name.length <= 64 && (source.isNotBlank() || task.isNotBlank()) &&
        source.length <= PAD_SOURCE_LIMIT && question.length <= PAD_REQUEST_LIMIT

// A returned block is not bound to a particular revision or conversation
// turn. Require an explicit selection on the current draft before splicing.
internal fun padSplice(code: String, start: Int, end: Int, snippet: String): String? {
    if (start < 0 || end > code.length || end <= start || snippet.isBlank()) return null
    if (code.length - (end - start) + snippet.length > PAD_SOURCE_LIMIT) return null
    if (code[start].isLowSurrogate() || code[end - 1].isHighSurrogate()) return null
    return code.replaceRange(start, end, snippet)
}

private enum class PadAction(val label: Int, val instruction: Int) {
    EXPLAIN(R.string.pad_explain, R.string.pad_explain_prompt),
    REVIEW(R.string.pad_review, R.string.pad_review_prompt),
    IMPROVE(R.string.pad_improve, R.string.pad_improve_prompt),
    COMPLETE(R.string.pad_complete, R.string.pad_complete_prompt)
}

@Composable
internal fun TerraCodePad(
    fileName: String, code: String, previous: String?, proposal: String?,
    onSave: (name: String, source: String) -> Unit, onAsk: (question: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val originalName = fileName.ifBlank { "main.py" }
    var name by rememberSaveable { mutableStateOf(originalName) }
    var editor by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(code)) }
    val source = editor.text
    val codeFocus = remember { FocusRequester() }
    var searching by rememberSaveable { mutableStateOf(false) }
    var undoSource by rememberSaveable { mutableStateOf<String?>(null) }
    var undoName by rememberSaveable { mutableStateOf<String?>(null) }
    // A pinned copy survives focus leaving the field to type a task. After
    // modifying the document we require a new selection or an explicit reset.
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var pinned by rememberSaveable { mutableStateOf<String?>(null) }
    var task by rememberSaveable { mutableStateOf("") }
    var action by rememberSaveable { mutableStateOf(if (code.isBlank()) PadAction.COMPLETE else PadAction.EXPLAIN) }
    var rejected by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val reviewing = proposal != null
    var manualRange by rememberSaveable { mutableStateOf(false) }
    var selectedPatch by rememberSaveable { mutableStateOf<String?>(null) }
    val changed = source != code || name != originalName
    val validName = name.isNotBlank() && name.length <= 64 && name.none { it.isISOControl() }
    fun editDocument(text: String, cursor: Int, title: String = name) {
        undoSource = editor.text
        undoName = name
        name = title
        editor = TextFieldValue(text, TextRange(cursor))
        rejected = false
        pinned = null
    }
    fun close() {
        if (!reviewing && (changed || task.isNotBlank())) confirm = true else onDismiss()
    }
    fun copy() {
        val clip = ClipData.newPlainText(name, proposal ?: source)
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.pad_copied, Toast.LENGTH_SHORT).show()
    }

    Dialog(onDismissRequest = ::close, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        Surface(modifier = Modifier.safeDrawingPadding().imePadding().padding(10.dp).widthIn(max = 600.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLow) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("</>", Modifier.background(colors.primaryContainer, RoundedCornerShape(12.dp)).padding(8.dp),
                        fontFamily = FontFamily.Monospace, color = colors.onPrimaryContainer, style = type.titleMedium)
                    Text(stringResource(if (reviewing) R.string.pad_changes else R.string.pad_editor),
                        Modifier.weight(1f).padding(start = 10.dp), style = type.titleMedium)
                    if (!reviewing) {
                        IconButton(onClick = { searching = !searching }) {
                            Icon(Icons.Default.Search, stringResource(R.string.pad_search),
                                tint = if (searching) colors.primary else colors.onSurfaceVariant)
                        }
                        PadFiles(name, source, validName && !rejected) { title, body ->
                            editDocument(body, 0, title)
                            searching = false
                        }
                    }
                    IconButton(onClick = ::close) {
                        Icon(Icons.Default.Close, stringResource(R.string.pad_close))
                    }
                }
                if (proposal != null) {
                    Text(name, style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (code.isNotEmpty()) {
                        Text(stringResource(if (manualRange) R.string.pad_range_notice else R.string.pad_review_notice),
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                        TextButton(onClick = {
                            manualRange = !manualRange
                            selectedPatch = null
                        }) {
                            Text(stringResource(if (manualRange) R.string.pad_whole_file else R.string.pad_pick_range))
                        }
                    }
                    val result = if (manualRange) selectedPatch else proposal
                    if (manualRange && result == null) {
                        OutlinedTextField(editor, { if (it.text == code) editor = it },
                            Modifier.fillMaxWidth(), readOnly = true, minLines = 4, maxLines = 9,
                            label = { Text(stringResource(R.string.pad_code)) },
                            textStyle = type.bodySmall.copy(fontFamily = FontFamily.Monospace))
                        val range = editor.selection
                        val preview = padSplice(code, range.min, range.max, proposal)
                        if (!range.collapsed && preview == null) {
                            Text(stringResource(R.string.pad_invalid_code), color = colors.error, style = type.bodySmall)
                        }
                        FilledTonalButton(onClick = { selectedPatch = preview }, enabled = preview != null,
                            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.pad_preview_range)) }
                    } else if (result != null) {
                        when {
                            result.length > PAD_SOURCE_LIMIT -> Text(stringResource(R.string.pad_invalid_code), color = colors.error)
                            result == code || result.isBlank() -> Text(stringResource(R.string.pad_unchanged))
                            else -> PadChanges(code, result)
                        }
                        if (manualRange) TextButton(onClick = { selectedPatch = null }) {
                            Text(stringResource(R.string.pad_reselect_range))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = ::copy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.pad_copy))
                        }
                        Button(onClick = { confirm = true }, modifier = Modifier.weight(1f),
                            enabled = !result.isNullOrBlank() && result != code && result.length <= PAD_SOURCE_LIMIT && validName) {
                            Text(stringResource(R.string.pad_apply))
                        }
                    }
                } else {
                    val input = if (selectedOnly) pinned.orEmpty() else source
                    val instruction = stringResource(if (selectedOnly) action.label else action.instruction) +
                        if (selectedOnly) "\n" + stringResource(R.string.pad_fragment_instruction) else ""
                    val question = padQuestion(name, input, instruction, task)
                    val tooLong = question.length > PAD_REQUEST_LIMIT
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(stringResource(R.string.pad_file)) }, isError = !validName,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next))
                    if (!validName) Text(stringResource(R.string.pad_invalid_name), color = colors.error, style = type.bodySmall)
                    if (searching) PadSearch(source, select = { start, end, focus ->
                        editor = editor.copy(selection = TextRange(start, end), composition = null)
                        if (focus) codeFocus.requestFocus()
                    }, edit = { body, cursor -> editDocument(body, cursor) })
                    OutlinedTextField(editor, {
                        rejected = it.text.length > PAD_SOURCE_LIMIT
                        if (!rejected) {
                            if (editor.text != it.text) pinned = null
                            editor = it
                        }
                    }, Modifier.fillMaxWidth().focusRequester(codeFocus), minLines = 4, maxLines = 9, isError = rejected,
                        label = { Text(stringResource(R.string.pad_code)) },
                        textStyle = type.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                    if (rejected) Text(stringResource(R.string.pad_invalid_code), color = colors.error, style = type.bodySmall)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = ::copy, enabled = source.isNotEmpty(), contentPadding = PaddingValues(6.dp)) {
                            Text(stringResource(R.string.pad_copy))
                        }
                        Spacer(Modifier.weight(1f))
                        val restore = undoSource ?: previous
                        if (restore != null) {
                            TextButton(onClick = {
                                name = undoName ?: name
                                editor = TextFieldValue(restore)
                                pinned = null
                                rejected = false
                                undoSource = null
                                undoName = null
                            }, enabled = source != restore || (undoName != null && undoName != name),
                                contentPadding = PaddingValues(6.dp)) {
                                Text(stringResource(R.string.pad_undo))
                            }
                        }
                    }
                    if (previous != null && previous == source && previous != code) {
                        Text(stringResource(R.string.pad_revert_hint), style = type.bodySmall, color = colors.primary)
                    }
                    val range = editor.selection
                    if (!range.collapsed && (!selectedOnly || pinned == null)) {
                        FilledTonalButton(onClick = {
                            pinned = source.substring(range.min, range.max)
                            selectedOnly = true
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.pad_only_selection)) }
                    }
                    if (selectedOnly) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.pad_fragment_count, input.length),
                                modifier = Modifier.weight(1f), color = colors.primary, style = type.labelLarge)
                            TextButton(onClick = { pinned = null; selectedOnly = false }) {
                                Text(stringResource(R.string.pad_whole_file))
                            }
                        }
                        Text(if (input.isEmpty()) stringResource(R.string.pad_reselect) else input,
                            maxLines = 3, overflow = TextOverflow.Ellipsis, style = type.bodySmall,
                            fontFamily = FontFamily.Monospace, color = colors.onSurfaceVariant)
                    }
                    PadActions(action) { action = it }
                    OutlinedTextField(task, { task = it }, Modifier.fillMaxWidth(), maxLines = 3,
                        label = { Text(stringResource(R.string.pad_task)) },
                        placeholder = { Text(stringResource(R.string.pad_task_hint)) })
                    Text(stringResource(if (tooLong) R.string.pad_too_long else R.string.pad_chars, question.length),
                        style = type.bodySmall, color = if (tooLong) colors.error else colors.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            onSave(name.trim(), source)
                            onDismiss()
                        }, modifier = Modifier.weight(1f), enabled = validName && !rejected,
                            contentPadding = PaddingValues(8.dp)) {
                            Text(stringResource(R.string.pad_save))
                        }
                        Button(onClick = {
                            if (changed || fileName.isBlank()) onSave(name.trim(), source)
                            onAsk(question)
                        }, enabled = validName && !rejected && (!selectedOnly || input.isNotBlank()) &&
                            canAskPad(name, input, task, question),
                            modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                            Text(stringResource(R.string.pad_ask))
                        }
                    }
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(if (reviewing) R.string.pad_changes else R.string.pad_discard)) },
            text = {
                if (reviewing) Text(stringResource(if (manualRange) R.string.pad_confirm_range else R.string.pad_confirm, name))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    if (proposal != null) {
                        val target = if (manualRange) selectedPatch else proposal
                        if (target == null || target.isBlank() || target.length > PAD_SOURCE_LIMIT) return@TextButton
                        onSave(name.trim(), target)
                    }
                    onDismiss()
                }) { Text(stringResource(if (reviewing) R.string.pad_replace else R.string.pad_leave)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.pad_cancel)) }
            }
        )
    }
}

@Composable
private fun PadActions(selected: PadAction, onSelect: (PadAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (pair in PadAction.entries.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (choice in pair) {
                    val active = choice == selected
                    Surface(selected = active, onClick = { onSelect(choice) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) colors.primaryContainer else colors.surfaceContainerHigh,
                        contentColor = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant) {
                        Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(choice.label), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PadChanges(code: String, proposal: String) {
    val lines = remember(code, proposal) { padDiff(code, proposal) }
    val start = remember(lines) { (lines.indexOfFirst { it.sign != ' ' } - 2).coerceAtLeast(0) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val colors = MaterialTheme.colorScheme
    Text(stringResource(R.string.pad_change_counts, lines.count { it.sign == '+' }, lines.count { it.sign == '-' }),
        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerHigh) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp), state = state,
            contentPadding = PaddingValues(vertical = 8.dp)) {
            items(lines) { line ->
                val background = when (line.sign) {
                    '-' -> colors.errorContainer
                    '+' -> Color(0x3318B886)
                    else -> Color.Transparent
                }
                Text(line.sign + " " + line.content.replace("\r", "␍"),
                    Modifier.fillMaxWidth().background(background).padding(horizontal = 8.dp, vertical = 2.dp),
                    fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    color = if (line.sign == '-') colors.onErrorContainer else colors.onSurface)
            }
        }
    }
}
