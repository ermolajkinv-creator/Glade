package dev.terra.code

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.NumberFormat

@Composable
internal fun ModelHubDialog(onDismiss: () -> Unit, onSelect: (HubFile) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<HubRepo>>(emptyList()) }
    var repo by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<HubFile>>(emptyList()) }
    var hint by remember { mutableIntStateOf(R.string.hub_intro) }
    var worker by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val color = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val numbers = remember { NumberFormat.getIntegerInstance() }
    fun back() {
        worker?.cancel()
        worker = null
        if (repo == null) onDismiss()
        else {
            repo = null
            files = emptyList()
            hint = if (results.isEmpty()) R.string.hub_intro else 0
        }
    }

    fun request(query: String, fromList: Boolean = false) {
        if (worker != null) return
        val term = query.trim()
        if (!fromList) {
            text = term
            results = emptyList()
        }
        val link = when {
            fromList -> HubRef(term)
            term.contains("://") || term.startsWith("huggingface.co/") || term.contains('?') -> {
                parseHubLink(term) ?: run {
                    hint = R.string.hub_bad_link
                    return
                }
            }
            term.length > 96 -> {
                hint = R.string.hub_bad_link
                return
            }
            else -> null
        }
        repo = link?.repo
        hint = 0
        files = emptyList()
        worker = scope.launch {
            try {
                if (link == null) {
                    results = ModelHub.find(term)
                    if (results.isEmpty()) hint = R.string.hub_empty
                } else {
                    files = ModelHub.files(link)
                    if (files.isEmpty()) hint = R.string.hub_no_files
                    else if (link.file != null) onSelect(files.first())
                }
                worker = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                hint = R.string.hub_error
                worker = null
            }
        }
    }

    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focus = LocalFocusManager.current
        fun submit(query: String) {
            focus.clearFocus()
            request(query)
        }
        Surface(
            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(.94f).imePadding().fillMaxHeight(.88f),
            shape = RoundedCornerShape(26.dp),
            color = color.surface
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (repo != null) IconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.hub_back))
                    }
                    Text("Hugging Face", modifier = Modifier.weight(1f), style = type.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, stringResource(R.string.hub_close))
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    if (repo == null) {
                        item {
                            OutlinedTextField(
                                value = text, onValueChange = { if (it.length <= 960) text = it },
                                enabled = worker == null, singleLine = true,
                                shape = RoundedCornerShape(17.dp),
                                label = { Text(stringResource(R.string.hub_query)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submit(text) }),
                                trailingIcon = {
                                    IconButton({ submit(text) }, enabled = worker == null) {
                                        Icon(Icons.Default.Search, stringResource(R.string.hub_search), tint = color.primary)
                                    }
                                }
                            )
                        }
                        item {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("", "0.5B", "1B", "1.5B", "3B").forEach { label ->
                                    SuggestionChip(
                                        onClick = { submit(label) }, enabled = worker == null,
                                        label = { Text(label.ifEmpty { stringResource(R.string.hub_popular) }) }
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            Text(repo.orEmpty(), style = type.titleSmall, color = color.primary)
                            Text(stringResource(R.string.hub_files), style = type.bodySmall, color = color.onSurfaceVariant)
                        }
                    }
                    if (worker != null) {
                        item {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(onClick = ::back) { Text(stringResource(android.R.string.cancel)) }
                        }
                    }
                    if (hint != 0) item {
                        Text(
                            stringResource(hint), modifier = Modifier.padding(vertical = 8.dp),
                            style = type.bodyMedium, color = color.onSurfaceVariant
                        )
                    }
                    if (repo == null) {
                        items(results, key = { it.id }) { result ->
                            HubRow(
                                result.id, stringResource(R.string.hub_downloads, numbers.format(result.downloads))
                            ) { request(result.id, fromList = true) }
                        }
                    } else {
                        items(files, key = { it.file }) { file ->
                            HubRow(file.file, Formatter.formatShortFileSize(context, file.size)) { onSelect(file) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubRow(title: String, detail: String, action: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable(onClick = action).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
