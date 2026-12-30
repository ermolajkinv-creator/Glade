package dev.glade.launcher

import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localmind.chat.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun TerraChat(initial: String, modifier: Modifier, tools: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("terra_chat", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val palette = MaterialTheme.colorScheme
    val local = remember { supportsLocalGguf() }
    var fileName by remember { mutableStateOf(if (local) context.terraModelName() else "") }
    var preferFile by remember { mutableStateOf(prefs.getBoolean("local", fileName.isNotEmpty())) }
    var gpu by remember { mutableStateOf(prefs.getBoolean("gpu", true)) }
    var nano by remember { mutableStateOf(NanoStatus.CHECKING) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var presetDialog by rememberSaveable { mutableStateOf(false) }
    val rules = remember { ChatRules.templates(context) }
    val presets = remember(rules.saved) { chatModes(rules.saved) }
    var id by rememberSaveable { mutableStateOf(prefs.getString("mode", null)) }
    val mode = presets.firstOrNull { it.id == id }
    val ru = LocalConfiguration.current.locales[0].language == "ru"
    var exchanges by remember { mutableStateOf(restoreChat(prefs.getString("history", null))) }
    var text by rememberSaveable { mutableStateOf(initial.take(2048)) }
    var sendInitial by rememberSaveable { mutableStateOf(initial.isNotEmpty()) }
    var pending by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var worker by remember { mutableStateOf<Job?>(null) }
    val busy = worker != null
    val hasFile = fileName.isNotBlank()
    val useFile = hasFile && (preferFile || nano == NanoStatus.MISSING || nano == NanoStatus.DOWNLOADABLE)
    val ready = useFile || nano == NanoStatus.READY
    val modelTitle = if (useFile) fileName else if (ready) "AICore" else stringResource(R.string.chat_model)
    val intro = stringResource(R.string.chat_intro)

    fun selectMode(selected: String?) {
        id = selected
        prefs.edit().putString("mode", selected).apply()
    }
    fun selectFile(value: Boolean) {
        preferFile = value
        prefs.edit().putBoolean("local", value).apply()
        settings = false
        failed = false
    }
    fun send(route: Boolean = true) {
        val question = text.trim()
        if (question.isEmpty() || busy) return
        val slash = modeCommand(question)
        val command = presets.find { it.command == slash }
        if (slash == "/exit" || command != null) {
            selectMode(command?.id)
            text = ""
            return
        }
        // Only a user's explicit input can bring up a command preview. A model
        // reply is always inert text, even when it contains a valid command.
        if (route && (parsePhoneCommand(question) != null || toolRequest(question) != null)) {
            tools(question)
            return
        }
        focus.clearFocus()
        if (!ready) {
            settings = true
            return
        }
        val instruction = listOfNotNull(intro, mode?.instruction).joinToString("\n")
        val previous = exchanges.contextWindow(question)
        val gguf = useFile
        pending = question
        partial = ""
        failed = false
        worker = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val answer = if (gguf) {
                    generateGguf(context, context.terraModel(), gpu, instruction, previous, question) { partial = it }
                } else askNano(instruction, previous, question)
                ensureActive()
                check(answer.isNotBlank())
                exchanges = (exchanges + Exchange(question, answer.trim().take(12000))).takeLast(12)
                prefs.edit().putString("history", exchanges.saveChat()).apply()
                text = ""
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            catch (_: LinkageError) { failed = true }
            finally {
                worker = null
                pending = ""
                partial = ""
            }
        }
        worker?.start()
    }

    LaunchedEffect(Unit) {
        nano = withTimeoutOrNull(6000L) { checkNano() } ?: NanoStatus.MISSING
    }
    LaunchedEffect(local) {
        if (local) ModelTransfer.state.map { it.revision }.distinctUntilChanged().collect {
            fileName = context.terraModelName()
        }
    }
    LaunchedEffect(nano) {
        if (sendInitial && (ready || nano != NanoStatus.CHECKING)) {
            sendInitial = false
            if (ready || modeCommand(text) != null) send(route = false)
        }
    }

    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.chat_clear)) },
        text = { Text(stringResource(R.string.chat_forget)) },
        confirmButton = { TextButton(onClick = {
            prefs.edit().remove("history").apply()
            exchanges = emptyList()
            confirm = false
        }) { Text(stringResource(R.string.chat_clear)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.chat_cancel)) } })
    if (presetDialog) {
        val edit = rules.saved.firstOrNull { it.id == id }
        var name by rememberSaveable { mutableStateOf(edit?.name.orEmpty()) }
        var instructions by rememberSaveable { mutableStateOf(edit?.text.orEmpty()) }
        AlertDialog(onDismissRequest = { presetDialog = false },
            title = { Text(stringResource(R.string.chat_custom)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(name, { name = it.take(24) }, singleLine = true,
                        label = { Text(stringResource(R.string.chat_title)) })
                    OutlinedTextField(instructions, { instructions = it.take(500) }, minLines = 2, maxLines = 5,
                        label = { Text(stringResource(R.string.chat_rule)) })
                    if (edit != null) TextButton(onClick = {
                        rules.remove(edit.id)
                        selectMode(null)
                        presetDialog = false
                    }) { Text(stringResource(R.string.chat_remove)) }
                }
            },
            confirmButton = { TextButton(enabled = name.isNotBlank() && instructions.isNotBlank(), onClick = {
                selectMode(rules.save(edit?.id, name, instructions).id)
                presetDialog = false
            }) { Text(stringResource(R.string.chat_save)) } },
            dismissButton = { TextButton(onClick = { presetDialog = false }) { Text(stringResource(R.string.chat_cancel)) } })
    }
    BackHandler(enabled = settings) { settings = false }
    if (settings) {
        Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { settings = false }) { Text(stringResource(R.string.chat_ready)) }
            Text("Gemini Nano · AICore", style = MaterialTheme.typography.titleMedium)
            if (nano == NanoStatus.MISSING) Text(stringResource(R.string.chat_unavailable), style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = {
                if (nano == NanoStatus.READY) selectFile(false)
                else {
                    val download = nano == NanoStatus.DOWNLOADABLE
                    nano = if (download) NanoStatus.DOWNLOADING else NanoStatus.CHECKING
                    scope.launch {
                        nano = checkNano(download)
                        if (nano == NanoStatus.READY) selectFile(false)
                    }
                }
            }, enabled = nano != NanoStatus.CHECKING) {
                Text(stringResource(when (nano) {
                    NanoStatus.READY -> R.string.chat_aicore
                    NanoStatus.DOWNLOADABLE -> R.string.chat_nano
                    NanoStatus.DOWNLOADING -> R.string.chat_loading
                    NanoStatus.CHECKING -> R.string.chat_checking
                    else -> R.string.chat_check
                }))
            }
            HorizontalDivider()
            if (local) {
                if (hasFile && !useFile) FilledTonalButton(onClick = { selectFile(true) }) {
                    Text(stringResource(R.string.chat_gguf))
                }
                if (Build.SUPPORTED_64_BIT_ABIS.firstOrNull() == "arm64-v8a") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.chat_gpu))
                            Text(stringResource(R.string.chat_cpu), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = gpu, onCheckedChange = {
                            gpu = it
                            prefs.edit().putBoolean("gpu", it).apply()
                        })
                    }
                }
                ModelManager(Modifier.fillMaxWidth()) {
                    fileName = context.terraModelName()
                    if (fileName.isNotBlank()) selectFile(true)
                }
            } else Text(stringResource(R.string.chat_abi))
            Text(stringResource(R.string.chat_compact), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
        return
    }

    val list = rememberLazyListState()
    LaunchedEffect(exchanges.size, pending, partial, failed) {
        if (busy || exchanges.isNotEmpty() || failed) list.scrollToItem(0)
    }
    // Keep an empty conversation close to the keyboard. Give a running
    // conversation the complete height of the current pane.
    val empty = exchanges.isEmpty() && !busy && !failed
    val space = if (empty) Modifier.heightIn(max = if (ready) 340.dp else 320.dp) else Modifier
    BoxWithConstraints(modifier.fillMaxWidth().then(space)) {
        val small = maxHeight < 236.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!small && (ready || !empty)) Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = { focus.clearFocus(); settings = true }, enabled = !busy,
                    color = palette.secondaryContainer, shape = CircleShape, modifier = Modifier.weight(1f)) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Settings, stringResource(R.string.chat_model), Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(modelTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    }
                }
                IconButton(enabled = !busy && exchanges.isNotEmpty(), onClick = { confirm = true }) {
                    Icon(Icons.Default.Delete, stringResource(R.string.chat_clear))
                }
            }
            if (!small && ready) Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(mode == null, { selectMode(null) }, enabled = !busy, label = { Text(stringResource(R.string.chat_default)) })
                if (rules.saved.size < 16 || rules.saved.any { it.id == id }) {
                    IconButton(onClick = { presetDialog = true }, enabled = !busy) {
                        Icon(if (rules.saved.any { it.id == id }) Icons.Default.Edit else Icons.Default.Add, stringResource(R.string.chat_custom))
                    }
                }
                presets.sortedByDescending { item -> rules.saved.any { it.id == item.id } }.forEach { item ->
                    FilterChip(id == item.id, { selectMode(item.id) }, enabled = !busy,
                        label = { Text(if (ru || rules.saved.any { it.id == item.id }) item.title else item.command) })
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                if (failed) item {
                    Text(stringResource(R.string.chat_failed), color = palette.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (busy) item {
                    ChatLine(partial.ifBlank { stringResource(R.string.chat_generating) }, false)
                    Spacer(Modifier.height(8.dp))
                    ChatLine(pending, true)
                }
                if (!ready || (exchanges.isEmpty() && !busy && !failed)) item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(palette.primaryContainer.copy(.52f),
                            palette.surfaceContainerHigh))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(if (ready) R.string.chat_empty else R.string.chat_intro_title),
                            style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(if (ready) R.string.chat_welcome else R.string.chat_first),
                            color = palette.onSurfaceVariant)
                        if (!ready) Button(onClick = { focus.clearFocus(); settings = true }) {
                            Text(stringResource(R.string.chat_setup))
                        }
                    }
                }
                exchanges.asReversed().forEach { turn ->
                    item { ChatLine(turn.answer, false) }
                    item { ChatLine(turn.question, true) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(if (busy) "" else text, { text = it.take(2048); failed = false; sendInitial = false },
                    modifier = Modifier.weight(1f), enabled = !busy, shape = RoundedCornerShape(24.dp),
                    placeholder = { Text(stringResource(R.string.chat_prompt), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = if (small) 1 else 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }))
                FilledIconButton(onClick = { if (busy) worker?.cancel() else send() }, enabled = busy || text.isNotBlank()) {
                    Icon(if (busy) Icons.Default.Close else Icons.Default.KeyboardArrowUp,
                        stringResource(if (busy) R.string.chat_stop else R.string.chat_send))
                }
            }
        }
    }
}

@Composable
private fun ChatLine(text: String, mine: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(color = if (mine) colors.primaryContainer else colors.surfaceContainerHigh,
            shape = RoundedCornerShape(20.dp, 20.dp, if (mine) 4.dp else 20.dp, if (mine) 20.dp else 4.dp),
            modifier = Modifier.widthIn(max = 410.dp)) {
            SelectionContainer { Text(text, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
        }
    }
}
