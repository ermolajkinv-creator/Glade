package dev.terra.code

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

import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun TerraChat(modifier: Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("terra_chat", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val palette = MaterialTheme.colorScheme
    val local = remember { supportsLocalGguf() }
    val transfer by ModelTransfer.state.collectAsStateWithLifecycle()
    val fileName = remember(transfer.revision) { if (local) context.terraModelName() else "" }
    var preferFile by remember { mutableStateOf(prefs.getBoolean("local", fileName.isNotEmpty())) }
    var gpu by remember { mutableStateOf(prefs.getBoolean("gpu", true)) }
    var nano by remember { mutableStateOf(NanoStatus.CHECKING) }
    var installingNano by remember { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var studio by rememberSaveable { mutableStateOf(false) }
    val onScreen by OverlayLink.active.collectAsStateWithLifecycle()
    val revision by OverlayLink.revision.collectAsStateWithLifecycle()
    var tools by rememberSaveable { mutableStateOf(false) }
    var manager by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    var editCode by rememberSaveable { mutableStateOf(false) }
    var proposal by rememberSaveable { mutableStateOf<String?>(null) }
    var presetDialog by rememberSaveable { mutableStateOf(false) }
    var chooseStyle by rememberSaveable { mutableStateOf(false) }
    val rules = remember { ChatRules.templates(context) }
    val presets = remember(rules.saved) { chatModes(rules.saved) }
    var id by rememberSaveable { mutableStateOf(prefs.getString("mode", null)) }
    val mode = presets.firstOrNull { it.id == id }
    val ru = LocalConfiguration.current.locales[0].language == "ru"
    var bots by remember { mutableStateOf(readBots(prefs.getString("bots", null))) }
    var selected by remember { mutableStateOf(prefs.getString("bot", null)) }
    val bot = bots.find { it.id == selected } ?: bots.firstOrNull()
    var space by remember {
        val last = Space.entries.find { it.name == prefs.getString("space", null) }
        mutableStateOf(last?.takeUnless { it == Space.BOTS && bot == null } ?: Space.CHAT)
    }
    val owner = space.owner(bot)
    val storage = remember(owner) { Dialogs(context, owner) }
    var chat by remember(owner) { mutableStateOf(storage.open()) }
    LaunchedEffect(revision) {
        if (space == Space.BOTS && revision > 0) storage.peek(chat.id)?.let { chat = it }
    }
    // Keep each draft in its own state from the first keystroke. A disposed
    // subcomposition must never write a blank input over a returning draft.
    val drafts = remember { mutableMapOf<String, MutableState<String>>() }
    val draftKey = "$owner/${chat.id}"
    var text by drafts.getOrPut(draftKey) { mutableStateOf("") }

    var pending by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var worker by remember { mutableStateOf<Job?>(null) }
    val busy = worker != null
    val hasFile = fileName.isNotBlank()
    val useFile = hasFile && (preferFile || nano == NanoStatus.MISSING || nano == NanoStatus.DOWNLOADABLE)
    val ready = useFile || nano == NanoStatus.READY
    val modelTitle = if (useFile) fileName else if (ready) "AICore" else stringResource(R.string.chat_model)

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
    fun switch(next: Space) {
        focus.clearFocus()
        failed = false
        if (next == Space.BOTS && bots.isEmpty()) {
            manager = true
            return
        }
        space = next
        prefs.edit().putString("space", next.name).apply()
    }
    fun chooseBot(value: String) {
        selected = value
        prefs.edit().putString("bot", value).apply()
        manager = false
        switch(Space.BOTS)
    }
    fun persist(value: Conversation) {
        storage.save(value)
        chat = value
    }
    fun startNew() {
        focus.clearFocus()
        if (storage.index().size >= Dialogs.MAX) {
            context.notifyUser(R.string.ai_full)
            history = true
        } else {
            if (chat.title.isEmpty() && chat.messages.isEmpty()) drafts.remove(draftKey)
            chat = storage.open(null)
            failed = false
            history = false
        }
    }
    fun send(input: String = text, replace: Boolean = false) {
        val question = input.trim()
        if (question.isEmpty() || busy) return
        if (question.length > 2048) {
            context.notifyUser(R.string.ai_full_input)
            return
        }
        if (space == Space.CHAT && !replace) {
            val slash = modeCommand(question)
            val command = presets.find { it.command == slash }
            if (slash == "/exit" || command != null) {
                selectMode(command?.id)
                text = ""
                return
            }
        }
        focus.clearFocus()
        if (!replace) text = input
        if (!ready || transfer.busy) {
            settings = true
            return
        }
        if (OverlayLink.generating) return context.notifyUser(R.string.lt_wait)
        val snapshot = if (space == Space.BOTS) storage.peek(chat.id) ?: chat else chat
        val instruction = instructions(space, bot, mode?.instruction, ru)
        val previous = (if (replace) snapshot.messages.dropLast(1) else snapshot.messages).contextWindow(question)
        val gguf = useFile
        pending = question
        partial = ""
        failed = false
        OverlayLink.generating = true
        worker = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val answer = if (gguf) {
                    generateGguf(context, context.terraModel(), gpu, instruction, previous, question) { partial = it }
                } else askNano(instruction, previous, question)
                ensureActive()
                check(answer.isNotBlank())
                persist(snapshot.answered(question, answer, replace))
                if (space == Space.BOTS && bot != null) OverlayLink.service.get()?.receive(bot.id, answer)
                if (!replace) text = ""
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            catch (_: LinkageError) { failed = true }
            finally {
                OverlayLink.generating = false
                worker = null
                pending = ""
                partial = ""
            }
        }
        worker?.start()
    }

    LaunchedEffect(Unit) { nano = withTimeoutOrNull(6000L) { checkNano() } ?: NanoStatus.MISSING }
    // AICore can already be downloading on behalf of another app. Recheck
    // while the picker is open, including after a process restart.
    LaunchedEffect(settings, nano, installingNano) {
        while (settings && nano == NanoStatus.DOWNLOADING && !installingNano) {
            delay(4000)
            nano = withTimeoutOrNull(6000L) { checkNano() } ?: NanoStatus.MISSING
        }
    }
    if (studio && bot != null && space == Space.BOTS) CharacterScreen(bot) { studio = false }
    if (manager) LittleTerraManager(bots, selected, ::chooseBot, { value ->
        bots = listOf(value) + bots.filterNot { it.id == value.id }
        prefs.edit().putString("bots", bots.encodeBots()).apply()
        if (onScreen == value.id) OverlayLink.start(context, value)
        chooseBot(value.id)
    }, { key ->
        bots.find { it.id == key }?.let {
            val owned = Dialogs(context, Space.BOTS.owner(it))
            val prefix = Space.BOTS.owner(it) + "/"
            drafts.keys.removeAll { k -> k.startsWith(prefix) }
            if (space == Space.BOTS && bot?.id == key) text = ""
            if (onScreen == key) OverlayLink.stop(context)
            owned.erase()
            scope.launch(Dispatchers.IO) { deleteSpritePack(context.applicationContext, key) }
        }
        bots = bots.filterNot { it.id == key }
        val change = selected == key || bots.none { it.id == selected }
        if (change) selected = bots.firstOrNull()?.id
        if (bots.isEmpty()) switch(Space.CHAT)
        prefs.edit().putString("bots", bots.encodeBots()).putString("bot", selected).apply()
    }, { manager = false })

    if (history) ChatHistory(storage, chat.id, if (space == Space.BOTS) bot?.name ?: "LittleTerras" else "TerraCode",
        { if (it.id == chat.id) chat = it }, ::startNew, { key ->
        chat = storage.open(key)
        failed = false
        history = false
    }, { key ->
        drafts.remove("$owner/$key")
        if (key == chat.id) text = ""
        storage.remove(key)
        if (chat.id == key) {
            chat = storage.open(storage.index().firstOrNull()?.first)
            failed = false
        }
        history = false
    }, { history = false })
    if (editCode) TerraCodePad(chat.pad.name, chat.pad.source, chat.pad.undo, proposal, { filename, body ->
        persist(chat.copy(title = chat.title.ifBlank { filename }, pad = chat.pad.edit(filename, body)))
    }, { question ->
        editCode = false
        proposal = null
        send(question)
    }, { editCode = false; proposal = null })
    if (chooseStyle) StyleDialog(presets, rules.saved, id, ru, {
        selectMode(it)
        chooseStyle = false
    }, { chooseStyle = false; presetDialog = true }, { chooseStyle = false })
    if (presetDialog) {
        val edit = rules.saved.firstOrNull { it.id == id }
        var name by rememberSaveable { mutableStateOf(edit?.name.orEmpty()) }
        var instructions by rememberSaveable { mutableStateOf(edit?.text.orEmpty()) }
        InputDialog(onDismissRequest = { presetDialog = false },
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
    if (tools) {
        Box(modifier) { TerraTools { tools = false } }
        return
    }
    if (settings) {
        Column(modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { settings = false }) { Text(stringResource(R.string.chat_ready)) }
            Text("Gemini Nano · AICore", style = MaterialTheme.typography.titleMedium)
            if (nano == NanoStatus.MISSING) Text(stringResource(R.string.chat_unavailable), style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = {
                if (nano == NanoStatus.READY) selectFile(false)
                else {
                    val download = nano == NanoStatus.DOWNLOADABLE
                    nano = if (download) NanoStatus.DOWNLOADING else NanoStatus.CHECKING
                    installingNano = download
                    scope.launch {
                        try {
                            nano = withTimeoutOrNull(if (download) 1_800_000L else 10_000L) {
                                checkNano(download)
                            } ?: NanoStatus.MISSING
                            if (nano == NanoStatus.READY && settings && !busy) selectFile(false)
                        } finally {
                            installingNano = false
                        }
                    }
                }
            }, enabled = nano != NanoStatus.CHECKING && nano != NanoStatus.DOWNLOADING) {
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
                    if (context.terraModelName().isNotBlank()) selectFile(true)
                }
            } else Text(stringResource(R.string.chat_abi))
            Text(stringResource(R.string.chat_compact), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
        return
    }

    val list = rememberLazyListState()
    LaunchedEffect(chat.id, chat.messages, pending, failed) { list.scrollToItem(0) }
    val persona = bot?.takeIf { space == Space.BOTS }
    fun models() { focus.clearFocus(); settings = true }
    fun editor(value: String? = null) {
        focus.clearFocus()
        proposal = value
        editCode = true
    }
    // Recreate the subcomposition on identity changes. Callbacks and IME
    // state must always belong to the same conversation as the visible tab.
    key(owner, chat.id, persona) {
        BoxWithConstraints(modifier.padding(horizontal = 14.dp)) {
            val shortPane = maxHeight < 460.dp
            val tabSize = if (maxWidth < 326.dp) 12.sp else 14.sp
            val compact = maxHeight < 355.dp && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !busy, onClick = { focus.clearFocus(); history = true }) {
                        Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.ai_history))
                    }
                    Surface(onClick = ::models, enabled = !busy, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f), color = palette.surface) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                            Column(Modifier.weight(1f, fill = false)) {
                                Text("TerraCode", style = MaterialTheme.typography.titleLarge, maxLines = 1,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                Text(if (transfer.busy) stringResource(R.string.chat_loading) else modelTitle,
                                    style = MaterialTheme.typography.labelMedium, color = palette.primary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.chat_model), Modifier.size(19.dp))
                        }
                    }
                    IconButton(enabled = !busy, onClick = { focus.clearFocus(); tools = true }) {
                        Icon(Icons.Default.Build, stringResource(R.string.ai_tools))
                    }
                    FilledTonalIconButton(enabled = !busy, onClick = ::startNew) {
                        Icon(Icons.Default.Add, stringResource(R.string.ai_new))
                    }
                }

                if (!compact) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().clip(CircleShape).background(palette.surfaceContainer).padding(4.dp)) {
                        Space.entries.forEach { tab ->
                            val active = tab == space
                            val label = when (tab) {
                                Space.CHAT -> stringResource(R.string.tc_chat)
                                Space.CODE -> "TerraCode"
                                Space.BOTS -> "LittleTerras"
                            }
                            Surface(onClick = {
                                if (tab == Space.BOTS && active) manager = true else switch(tab)
                            }, enabled = !busy, shape = CircleShape,
                                color = if (active) palette.primary else androidx.compose.ui.graphics.Color.Transparent,
                                contentColor = if (active) palette.onPrimary else palette.onSurfaceVariant,
                                modifier = Modifier.weight(if (tab == Space.CHAT) .78f else 1.11f).semantics { this.selected = active }) {
                                Box(Modifier.height(42.dp), contentAlignment = Alignment.Center) {
                                    Text(label, fontSize = tabSize,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    ChatControls(space, persona, mode?.let {
                        if (ru || rules.saved.any { custom -> custom.id == it.id }) it.title else it.command
                    }, chat, !busy, onScreen != null && persona?.id == onScreen,
                        { focus.clearFocus(); studio = true }, { OverlayLink.stop(context) }) {
                        focus.clearFocus()
                        when (space) {
                            Space.CHAT -> chooseStyle = true
                            Space.CODE -> editor()
                            Space.BOTS -> manager = true
                        }
                    }
                }
                if (failed) {
                    Text(stringResource(R.string.chat_failed), color = palette.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (chat.messages.isEmpty() && !busy) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Welcome(space, persona, ready, shortPane, local && !hasFile && !transfer.busy, ::models,
                            { ModelTransfer.start(context, qwenModel); models() }, { text = it }, { editor() })
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (busy) item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Message(pending, mine = true)
                                Message(partial.ifBlank { stringResource(R.string.chat_generating) }, mine = false, persona = persona)
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                        }
                        chat.messages.asReversed().forEachIndexed { index, turn ->
                            item {
                                Message(turn.answer, mine = false, persona = persona,
                                    review = if (space == Space.CODE && !busy) { code -> editor(code) } else null,
                                    again = if (!busy && index == 0) { { send(turn.question, replace = true) } } else null,
                                    edit = if (!busy) { { text = turn.question } } else null)
                            }
                            item { Message(turn.question, mine = true) }
                        }
                        if (persona != null && persona.greeting.isNotBlank()) item {
                            Message(persona.greeting, mine = false, persona = persona)
                        }
                    }
                }
                if (transfer.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                InputLine(text, { text = it; failed = false }, busy, compact, space, persona,
                    submit = { send() }, stop = { worker?.cancel() })
            }
        }
    }
}
