package dev.terra.code

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

// Exact, non-overlapping literal matches. A code fragment may itself contain a
// regular expression, backslash or dollar sign. Never interpret it here.
internal fun padMatches(source: String, term: String): List<Int> = buildList {
    if (term.isEmpty()) return@buildList
    var from = 0
    while (true) {
        val offset = source.indexOf(term, from)
        if (offset < 0) break
        add(offset)
        from = offset + term.length
    }
}

internal fun nextPadMatch(current: Int, count: Int, step: Int): Int = when {
    count <= 0 -> -1
    current !in 0 until count -> if (step < 0) count - 1 else 0
    else -> (current + step + count) % count
}

// A one-character match may occur 12,000 times. Reject an oversized expansion
// before allocating a large String or replacing only part of the text.
internal fun replacePadMatches(source: String, term: String, replacement: String, index: Int?): String? {
    val starts = padMatches(source, term)
    if (starts.isEmpty() || (index != null && index !in starts.indices)) return null
    val count = if (index == null) starts.size else 1
    if (source.length + count.toLong() * (replacement.length - term.length) > PAD_SOURCE_LIMIT) return null
    return if (index == null) source.replace(term, replacement)
        else source.replaceRange(starts[index], starts[index] + term.length, replacement)
}

@Composable
internal fun PadSearch(
    source: String, select: (start: Int, end: Int, focus: Boolean) -> Unit,
    edit: (text: String, cursor: Int) -> Unit
) {
    var term by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var position by rememberSaveable { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    val matches = remember(source, term) { padMatches(source, term) }
    val index = if (matches.isEmpty()) -1 else position.coerceIn(matches.indices)
    val canReplace = index >= 0 && replacement != term

    fun jump(step: Int) {
        val next = nextPadMatch(index, matches.size, step)
        if (next < 0) return
        position = next
        select(matches[next], matches[next] + term.length, true)
    }
    fun replace(all: Boolean) {
        confirm = false
        if (!canReplace) return
        val updated = replacePadMatches(source, term, replacement, if (all) null else index)
        overflow = updated == null
        if (updated != null) {
            val cursor = matches[if (all) 0 else index] + replacement.length
            val next = padMatches(updated, term)
            position = next.indexOfFirst { it >= cursor }.coerceAtLeast(0)
            edit(updated, cursor)
            if (next.isNotEmpty()) select(next[position], next[position] + term.length, false)
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(term, { value ->
            term = value
            overflow = false
            position = 0
            padMatches(source, value).firstOrNull()?.let { select(it, it + value.length, false) }
        }, Modifier.weight(1f), singleLine = true,
            label = { Text(stringResource(R.string.pad_find)) },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { jump(0) }))
        IconButton(onClick = { jump(-1) }, enabled = matches.isNotEmpty()) {
            Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.pad_previous))
        }
        IconButton(onClick = { jump(1) }, enabled = matches.isNotEmpty()) {
            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.pad_next))
        }
    }
    OutlinedTextField(replacement, { replacement = it; overflow = false }, Modifier.fillMaxWidth(),
        singleLine = true, label = { Text(stringResource(R.string.pad_replacement)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.pad_count, index + 1, matches.size), style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f))
        TextButton(onClick = { replace(false) }, enabled = canReplace) {
            Text(stringResource(R.string.pad_replace_one))
        }
        TextButton(onClick = { confirm = true }, enabled = canReplace) {
            Text(stringResource(R.string.pad_replace_all))
        }
    }
    if (overflow) Text(stringResource(R.string.pad_invalid_code), color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall)
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.pad_confirm_all, matches.size)) },
        confirmButton = { TextButton(onClick = { replace(true) }) { Text(stringResource(R.string.pad_replace_one)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.pad_cancel)) } }
    )
}
