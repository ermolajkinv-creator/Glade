package dev.glade.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.math.BigDecimal
import java.math.MathContext
import java.util.UUID
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val MAX_EXPRESSION = 180
private const val MAX_NOTE = 20000
private const val HISTORY_SIZE = 12

// A standalone percentage on the right of + or − is relative to the running total.
// Products, quotients and stand-alone percentages use the fractional value.
private data class Term(val value: BigDecimal, val percent: Boolean = false)

private class Arithmetic(private val text: String) {
    private var at = 0

    private fun take(token: Char): Boolean {
        while (at < text.length && text[at].isWhitespace()) at++
        if (text.getOrNull(at) != token) return false
        at++
        return true
    }

    private fun digits() {
        while (at < text.length && text[at] in '0'..'9') at++
    }

    private fun factor(depth: Int): Term {
        require(depth <= 24)
        val negative = take('-')
        if (!negative) take('+')
        val atom = if (take('(')) {
            val nested = sum(depth + 1)
            require(take(')'))
            nested
        } else {
            val start = at
            digits()
            if (text.getOrNull(at) == '.') {
                at++
                digits()
            }
            Term(text.substring(start, at).toBigDecimal())
        }
        val value = if (negative) atom.value.negate() else atom.value
        return if (take('%')) Term(value.movePointLeft(2), true) else Term(value, atom.percent)
    }

    private fun product(depth: Int): Term {
        var result = factor(depth)
        while (true) {
            result = when {
                take('*') -> Term(result.value * factor(depth).value)
                take('/') -> Term(result.value.divide(factor(depth).value, MathContext.DECIMAL128))
                else -> return result
            }
        }
    }

    private fun sum(depth: Int): Term {
        var result = product(depth)
        while (true) {
            val subtract = when {
                take('+') -> false
                take('-') -> true
                else -> return result
            }
            val term = product(depth)
            val delta = if (term.percent) term.value * result.value else term.value
            result = Term(if (subtract) result.value - delta else result.value + delta)
        }
    }

    fun read(): String {
        val value = sum(0).value
        require(at == text.length)
        val display = if (value.scale() > 0) value.round(MathContext.DECIMAL64) else value
        return display.stripTrailingZeros().toPlainString()
    }
}

/** Plain decimal text for copying, reusing in an expression or showing a command preview. */
internal fun calculate(expression: String): String? {
    if (expression.length !in 1..MAX_EXPRESSION) return null
    val normalized = expression.replace(',', '.').replace('×', '*')
        .replace('÷', '/').replace('−', '-')
    return try {
        Arithmetic(normalized).read().takeIf { it.length <= MAX_EXPRESSION }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

private fun readArray(raw: String?): JSONArray = try {
    if (raw == null) JSONArray() else JSONArray(raw)
} catch (_: JSONException) {
    JSONArray()
}

private fun Context.pocket() = getSharedPreferences("terrak_pocket", Context.MODE_PRIVATE)

private fun Context.copyPocket(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, text))
    if (android.os.Build.VERSION.SDK_INT < 33) notifyUser(R.string.pocket_copied)
}

private fun field(text: String) = TextFieldValue(text, TextRange(text.length))

private val keypad = listOf(
    listOf("C", "(", ")", "⌫"),
    listOf("7", "8", "9", "÷"),
    listOf("4", "5", "6", "×"),
    listOf("1", "2", "3", "−"),
    listOf("%", "0", ".", "+")
)

@Composable
internal fun CalculatorPane(initial: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val prefs = remember(context) { context.pocket() }
    val colors = MaterialTheme.colorScheme
    var history by remember(prefs) {
        val entries = readArray(prefs.getString("history", null))
        mutableStateOf((0 until entries.length()).mapNotNull { entries.opt(it) as? String }
            .filter { calculate(it) != null }.distinct().take(HISTORY_SIZE))
    }
    fun store(entries: List<String>) {
        history = entries
        prefs.edit { putString("history", JSONArray(entries).toString()) }
    }
    var input by rememberSaveable(initial, stateSaver = TextFieldValue.Saver) { mutableStateOf(field(initial)) }
    val answer = remember(input.text) { calculate(input.text) }
    var finished by rememberSaveable(initial) { mutableStateOf(false) }
    var error by rememberSaveable(initial) { mutableStateOf(false) }
    fun edit(next: TextFieldValue) {
        input = next
        finished = false
        error = false
    }
    fun evaluate() {
        focus.clearFocus()
        if (answer == null) {
            error = true
            return
        }
        val text = input.text.trim()
        store((listOf(text) + history.filterNot { it == text }).take(HISTORY_SIZE))
        finished = true
    }
    fun press(key: String) {
        focus.clearFocus()
        if (key == "C") {
            edit(field(""))
            return
        }
        val base = when {
            !finished || key == "⌫" -> input
            key in listOf("+", "−", "×", "÷", "%") -> field(answer.orEmpty())
            else -> field("")
        }
        val end = base.selection.max
        val start = if (key == "⌫" && base.selection.collapsed && end > 0)
            base.text.offsetByCodePoints(end, -1) else base.selection.min
        val insert = if (key == "⌫") "" else key
        val text = base.text.replaceRange(start, end, insert)
        if (text.length <= MAX_EXPRESSION || key == "⌫") edit(TextFieldValue(text, TextRange(start + insert.length)))
        else error = true
    }

    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pocket_calculator), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge)
                TextButton(enabled = answer != null, onClick = { answer?.let(context::copyPocket) }) {
                    Text(stringResource(R.string.pocket_copy))
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.End) {
                    OutlinedTextField(value = input, onValueChange = { edit(it) }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, isError = error || input.text.length > MAX_EXPRESSION,
                        label = { Text(stringResource(R.string.pocket_expression)) }, placeholder = { Text("(12 + 8) × 3") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { evaluate() }))
                    Spacer(Modifier.height(8.dp))
                    when {
                        input.text.length > MAX_EXPRESSION -> Text(stringResource(R.string.pocket_limit, MAX_EXPRESSION), color = colors.error)
                        error -> Text(stringResource(R.string.pocket_invalid), color = colors.error)
                        else -> Text(answer ?: if (input.text.isBlank()) "0" else "…",
                            style = MaterialTheme.typography.headlineLarge, color = colors.primary,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (line in keypad) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (key in line) {
                            val label = when (key) {
                                "C" -> stringResource(R.string.pocket_clear)
                                "⌫" -> stringResource(R.string.pocket_backspace)
                                else -> key
                            }
                            val digit = key.first().isDigit() || key == "."
                            Surface(onClick = { press(key) }, shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp).semantics { contentDescription = label },
                                color = when {
                                    key == "C" -> colors.errorContainer
                                    digit -> colors.surfaceContainerHigh
                                    else -> colors.primaryContainer
                                }) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(key, style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                }
                Button(onClick = ::evaluate, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Text("=", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        if (history.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pocket_history), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { store(emptyList()) }) { Text(stringResource(R.string.pocket_clear)) }
                }
            }
            items(history, key = { it }) { text ->
                Surface(onClick = { edit(field(text)) }, shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceContainerHigh) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(text, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("= " + calculate(text), Modifier.widthIn(max = 112.dp), maxLines = 2,
                            overflow = TextOverflow.Ellipsis, color = colors.primary)
                    }
                }
            }
        }
    }
}

internal data class PocketNote(val id: String, val body: String, val time: Long)

internal fun decodeNotes(raw: String?): List<PocketNote> {
    val items = readArray(raw)
    val ids = mutableSetOf<String>()
    return buildList {
        for (i in 0 until items.length()) {
            val row = items.optJSONObject(i) ?: continue
            val id = row.opt("id") as? String ?: continue
            val body = row.opt("body") as? String ?: continue
            if (id.isBlank() || body.isBlank() || !ids.add(id)) continue
            add(PocketNote(id, body, row.optLong("time")))
        }
    }
}

internal fun encodeNotes(notes: List<PocketNote>): String = JSONArray().apply {
    notes.forEach { note ->
        put(JSONObject().put("id", note.id).put("body", note.body).put("time", note.time))
    }
}.toString()

@Composable
internal fun NotesPane(initial: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { context.pocket() }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    var notes by remember(prefs) { mutableStateOf(decodeNotes(prefs.getString("notes", null))) }
    var query by rememberSaveable { mutableStateOf("") }
    // null shows the list, an empty ID is a new, unsaved draft.
    var selected by rememberSaveable(initial) { mutableStateOf(if (initial.isBlank()) null else "") }
    var body by rememberSaveable(initial) { mutableStateOf(initial) }
    var confirming by rememberSaveable(initial) { mutableStateOf(false) }
    fun open(note: PocketNote?) {
        focus.clearFocus()
        confirming = false
        selected = note?.id.orEmpty()
        body = note?.body.orEmpty()
    }
    fun closeEditor() {
        focus.clearFocus()
        confirming = false
        selected = null
        body = ""
    }
    fun store(next: List<PocketNote>) {
        prefs.edit { putString("notes", encodeNotes(next)) }
        notes = next
        query = ""
        closeEditor()
    }
    val id = selected
    val results = remember(notes, query) {
        notes.filter { it.body.contains(query.trim(), ignoreCase = true) }
    }
    key(id) {
        LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pocket_notes), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge)
                    if (id == null) {
                        FilledTonalButton(onClick = { open(null) }) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.pocket_new))
                        }
                    } else {
                        TextButton(onClick = ::closeEditor) { Text(stringResource(R.string.close)) }
                    }
                }
            }
            if (id == null) {
                if (notes.isNotEmpty()) item {
                    OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                        shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        label = { Text(stringResource(R.string.pocket_search)) })
                }
                if (results.isEmpty()) item {
                    Text(stringResource(if (notes.isEmpty()) R.string.pocket_empty else R.string.pocket_no_results),
                        color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                }
                items(results, key = { it.id }) { note ->
                    Surface(onClick = { open(note) }, color = colors.surfaceContainerHigh,
                        shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            val lines = note.body.trim().lines()
                            Text(lines.first(), style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (lines.size > 1) Text(lines.drop(1).joinToString(" "),
                                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(6.dp))
                            Text(android.text.format.DateUtils.formatDateTime(context, note.time,
                                android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME),
                                color = colors.primary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else if (confirming) {
                item {
                    Surface(color = colors.errorContainer, shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(stringResource(R.string.pocket_confirm), style = MaterialTheme.typography.titleMedium)
                            Text(body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { confirming = false }) {
                                    Text(stringResource(R.string.pocket_keep))
                                }
                                Button(onClick = { store(notes.filterNot { it.id == id }) },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.error)) {
                                    Text(stringResource(R.string.pocket_delete))
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    OutlinedTextField(value = body, onValueChange = { body = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.pocket_text)) },
                        placeholder = { Text(stringResource(R.string.pocket_hint)) },
                        shape = RoundedCornerShape(20.dp), minLines = 4, maxLines = 9,
                        isError = body.length > MAX_NOTE, supportingText = {
                            if (body.length > MAX_NOTE) Text(stringResource(R.string.pocket_limit, MAX_NOTE))
                        })
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (id.isNotEmpty()) IconButton(onClick = {
                            focus.clearFocus()
                            confirming = true
                        }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.pocket_delete), tint = colors.error)
                        }
                        TextButton(enabled = body.isNotBlank(), onClick = { context.copyPocket(body) }) {
                            Text(stringResource(R.string.pocket_copy))
                        }
                        Spacer(Modifier.weight(1f))
                        Button(enabled = body.isNotBlank() && body.length <= MAX_NOTE, onClick = {
                            val note = PocketNote(id.ifEmpty { UUID.randomUUID().toString() }, body, System.currentTimeMillis())
                            store(listOf(note) + notes.filterNot { it.id == id })
                        }) {
                            Text(stringResource(R.string.pocket_save))
                        }
                    }
                }
            }
        }
    }
}
