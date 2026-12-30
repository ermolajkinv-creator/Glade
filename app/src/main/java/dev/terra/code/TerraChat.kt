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
    val liteState by LiteTransfer.state.collectAsStateWithLifecycle()
    val liteName = remember(liteState.revision) { if (local) context.liteName() else "" }
    var savedBackend by remember { mutableStateOf(prefs.getString("engine", null)) }
    val chosen = backendChoice(savedBackend, prefs.getBoolean("local", true), fileName.isNotBlank(), liteName.isNotBlank())
    var preview by remember { mutableStateOf(chosen == BackendChoice.PREVIEW) }
    val transferring = transfer.busy || liteState.busy
    var gpu by remember { mutableStateOf(prefs.getBoolean("gpu", true)) }
    var liteGpu by remember { mutableStateOf(prefs.getBoolean(LITE_GPU_PREF, true)) }
    val liteStatus by liteRuntime.state.collectAsStateWithLifecycle()
    val litePhase = liteStatus.forModel(liteState.revision)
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
    var gallery by rememberSaveable { mutableStateOf(false) }
    var ruleDialog by rememberSaveable { mutableStateOf(false) }
    var quick by rememberSaveable { mutableStateOf(false) }
    var template by rememberSaveable { mutableStateOf<String?>(null) }
    val rules = remember { ChatRules.templates(context) }
    val presets = remember(rules.saved) { chatModes(rules.saved) }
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

    // A selected style belongs to one conversation. Only the existing chat
    // receives the legacy global selection on the first upgrade.
    if (space == Space.CHAT) LaunchedEffect(draftKey) {
        if (prefs.contains("mode")) {
            prefs.edit().putString("mode/$draftKey", prefs.getString("mode", null)).remove("mode").apply()
        }
    }
    var id by remember(draftKey) {
        mutableStateOf(if (space == Space.CHAT) prefs.getString("mode/$draftKey", prefs.getString("mode", null)) else null)
    }
    val mode = presets.firstOrNull { it.id == id }
    val threadRule = currentRule(draftKey)
    var search by remember(draftKey) { mutableStateOf(false) }
    var consent by remember(draftKey) { mutableStateOf(false) }
    var webMode by remember(owner) { mutableStateOf(prefs.webMode(owner)) }
    var approval by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    var webStep by remember { mutableStateOf(WebStep.LOCAL) }
    var webError by remember(draftKey) { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var worker by remember { mutableStateOf<Job?>(null) }
    val busy = worker != null
    val hasFile = fileName.isNotBlank()
    val using = when {
        chosen == BackendChoice.GGUF || chosen == BackendChoice.LITE -> chosen
        nano == NanoStatus.READY -> if (preview) BackendChoice.PREVIEW else BackendChoice.NANO
        hasFile -> BackendChoice.GGUF
        liteName.isNotBlank() -> BackendChoice.LITE
        else -> chosen
    }
    val ready = using == BackendChoice.GGUF || using == BackendChoice.LITE || nano == NanoStatus.READY
    val modelTitle = when {
        liteState.busy && liteState.message != 0 -> {
            val label = stringResource(liteState.message)
            if (liteState.total > 0) "${100L * liteState.bytes / liteState.total}% · $label" else label
        }
        transferring -> stringResource(R.string.model_copying)
        !ready -> stringResource(R.string.lm_pick)
        using == BackendChoice.LITE -> litePhase.modelLabel(liteName)
        using == BackendChoice.GGUF -> fileName
        preview -> "Gemini Nano · Preview"
        else -> "Gemini Nano · AICore"
    }
    fun selectMode(selected: String?) {
        id = selected
        prefs.edit().putString("mode/$draftKey", selected).apply()
    }
    fun selectBackend(value: BackendChoice) {
        savedBackend = value.name
        prefs.edit().putString("engine", value.name).putBoolean("local", value == BackendChoice.GGUF).apply()
        settings = false
        failed = false
    }
    fun selectFile(file: Boolean) = selectBackend(if (file) BackendChoice.GGUF
        else if (preview) BackendChoice.PREVIEW else BackendChoice.NANO)
    fun switch(next: Space) {
        focus.clearFocus()
        search = false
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
            if (chat.title.isEmpty() && chat.messages.isEmpty()) {
                context.clearChatRule(draftKey)
                prefs.edit().remove("mode/$draftKey").apply()
                drafts.remove(draftKey)
            }
            chat = storage.open(null)
            failed = false
            history = false
        }
    }
    fun send(input: String = text, replace: Boolean = false, fromEditor: Boolean = false) {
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
        if (search && !replace && !fromEditor && question.length > WEB_QUERY_LIMIT) {
            webError = R.string.lm_web_limit
            return
        }
        if (!ready || transferring) {
            settings = true
            return
        }
        if (OverlayLink.generating) return context.notifyUser(R.string.lt_wait)
        val snapshot = if (space == Space.BOTS) storage.peek(chat.id) ?: chat else chat
        val instruction = instructions(space, bot, mode?.instruction, ru, threadRule?.prompt)
        // Old messages and the editor's generated file context are never search queries.
        val requestMode = when {
            replace || fromEditor -> WebMode.OFF
            search -> WebMode.ONCE
            else -> webMode
        }
        if (requestMode == WebMode.ONCE) search = false
        webError = 0
        val engine = using
        val customSize = threadRule?.prompt?.length ?: 0
        pending = question
        partial = ""
        failed = false
        OverlayLink.generating = true
        worker = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val historyTurns = if (replace) snapshot.messages.dropLast(1) else snapshot.messages
                val result = answerWithSearch(question, requestMode, ru, context.getString(R.string.lm_web_final),
                    liteModelName = if (engine == BackendChoice.LITE) liteName else "",
                    approve = {
                        val choice = CompletableDeferred<Boolean>()
                        approval = choice
                        try { choice.await() } finally { approval = null }
                    },
                    progress = { step, value -> webStep = step; partial = value }
                ) { prompt, extra, emit ->
                    val previous = historyTurns.contextWindow(prompt, customSize + extra.length)
                    when (engine) {
                        BackendChoice.LITE, BackendChoice.GGUF -> generateGguf(context,
                            if (engine == BackendChoice.LITE) context.liteModel() else context.terraModel(),
                            if (engine == BackendChoice.LITE) liteGpu else gpu,
                            instruction + extra, previous, prompt, emit)
                        else -> askNano(instruction + extra, previous, prompt, engine == BackendChoice.PREVIEW)
                    }
                }
                ensureActive()
                if (result.notice != 0) {
                    webError = result.notice
                    return@launch
                }
                check(result.text.isNotBlank())
                persist(snapshot.answered(question, result.text, replace, result.hits))
                if (space == Space.BOTS && bot != null)
                    OverlayLink.service.get()?.receive(bot.id, result.text, result.hits)
                if (!replace) text = ""
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            catch (_: LinkageError) { failed = true }
            finally {
                OverlayLink.generating = false
                worker = null
                webStep = WebStep.LOCAL
                pending = ""
                partial = ""
            }
        }
        worker?.start()
    }

    LaunchedEffect(preview) {
        nano = NanoStatus.CHECKING
        nano = withTimeoutOrNull(6000L) { checkNano(preview = preview) } ?: NanoStatus.MISSING
    }
    // AICore can already be downloading on behalf of another app. Recheck
    // while the picker is open, including after a process restart.
    LaunchedEffect(settings, nano, installingNano) {
        while (settings && nano == NanoStatus.DOWNLOADING && !installingNano) {
            delay(4000)
            nano = withTimeoutOrNull(6000L) { checkNano(preview = preview) } ?: NanoStatus.MISSING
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
            prefs.edit().remove(webPreference(Space.BOTS.owner(it))).apply()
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
        prefs.edit().remove("mode/$owner/$key").apply()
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
        send(question, fromEditor = true)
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
    if (ruleDialog) RulesDialog(draftKey) { ruleDialog = false }
    if (consent || approval != null) WebChoice(space, webMode, pending.takeIf { approval != null }) { value ->
        consent = false
        if (value == WebMode.AUTO || value == WebMode.OFF) {
            webMode = value
            prefs.edit().putBoolean(webPreference(owner), value == WebMode.AUTO).apply()
            webError = 0
        }
        val waiting = approval
        if (waiting != null) {
            approval = null
            waiting.complete(value == WebMode.AUTO || value == WebMode.ONCE)
        } else if (value == WebMode.ONCE) search = true
    }
    template?.let { current ->
        PromptPicker(ru, current, { template = null }, if (space == Space.CHAT) {
            { template = null; chooseStyle = true }
        } else null, { selectMode(it); template = null }) { value ->
            val inserted = draftWithPreset(text, value)
            if (inserted.length > 2048) context.notifyUser(R.string.lm_too_long)
            else { text = inserted; template = null }
        }
    }
    if (quick) AlertDialog(onDismissRequest = { quick = false }, title = { Text(stringResource(R.string.lm_quick)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PanelAction(Glyph.Gallery, stringResource(R.string.lm_presets), true, { quick = false; template = "" })
                if (space == Space.CHAT) PanelAction(Glyph.Note, stringResource(R.string.ai_presets), true,
                    { quick = false; chooseStyle = true })
                PanelAction(Glyph.Code, stringResource(R.string.ai_pad), true, {
                    quick = false; switch(Space.CODE); editCode = true
                })
                PanelAction(Glyph.Bot, "LittleTerras", true, { quick = false; manager = true })
                PanelAction(Glyph.Tools, stringResource(R.string.ai_tools), true, { quick = false; tools = true })
            }
        }, confirmButton = { TextButton({ quick = false }) { Text(stringResource(R.string.close)) } })
    BackHandler(enabled = settings) { settings = false }
    val page = Modifier.widthIn(max = 744.dp).fillMaxSize()
    if (gallery) {
        Gallery(page, { gallery = false }, { gallery = false; settings = true },
            { gallery = false; template = "" }, onSelectLite = { gallery = false; selectBackend(BackendChoice.LITE) })
        return
    }
    if (tools) {
        Box(page) { TerraTools { tools = false } }
        return
    }
    if (settings) {
        Column(page.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lm_models), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { settings = false }) { Text(stringResource(R.string.chat_ready)) }
            }
            Text(modelTitle, style = MaterialTheme.typography.titleSmall, color = palette.onSurfaceVariant)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lm_preview), Modifier.weight(1f))
                Switch(preview, onCheckedChange = {
                    preview = it
                    nano = NanoStatus.CHECKING
                    if (chosen == BackendChoice.PREVIEW || chosen == BackendChoice.NANO) {
                        savedBackend = if (it) BackendChoice.PREVIEW.name else BackendChoice.NANO.name
                        prefs.edit().putString("engine", savedBackend).apply()
                    }
                }, enabled = !installingNano && nano != NanoStatus.CHECKING)
            }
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
                                checkNano(download, preview)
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
                LiteManager(backendControls = {
                    LiteControls(liteGpu, litePhase, change = { enabled ->
                        if (OverlayLink.generating) context.notifyUser(R.string.lt_wait)
                        else {
                            liteGpu = enabled
                            prefs.edit().putBoolean(LITE_GPU_PREF, enabled).apply()
                            liteRuntime.reset()
                        }
                    }, openGallery = { settings = false; gallery = true })
                }) { selectBackend(BackendChoice.LITE) }
                HorizontalDivider()
                if (hasFile && using != BackendChoice.GGUF) FilledTonalButton(onClick = { selectFile(true) }) {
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

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val recent = remember(owner, chat, revision, history) {
        storage.index().sortedByDescending { storage.pinned(it.first) }
    }
    val screenTitle = chat.title.ifBlank {
        when (space) {
            Space.CHAT -> stringResource(R.string.lm_new)
            Space.CODE -> "TerraCode"
            Space.BOTS -> persona?.name ?: "LittleTerras"
        }
    }
    val contextHint = when {
        !ready -> R.string.lm_offline
        using == BackendChoice.LITE -> R.string.lm_context_lite
        using == BackendChoice.GGUF -> R.string.lm_context_gguf
        else -> R.string.lm_context_nano
    }
    BoxWithConstraints(modifier) {
        val wide = maxWidth >= 640.dp
        val compact = maxHeight < 360.dp
        val panelWidth = if (!wide) minOf(295.dp, maxWidth * .87f)
            else (maxWidth * .23f).coerceIn(184.dp, 247.dp)
        LaunchedEffect(wide) { if (wide) drawer.snapTo(DrawerValue.Closed) }
        BackHandler(enabled = !wide && drawer.isOpen) { scope.launch { drawer.close() } }
        fun navigate(action: () -> Unit) {
            focus.clearFocus()
            if (!wide) scope.launch { drawer.snapTo(DrawerValue.Closed) }
            action()
        }
        val panel = @Composable {
            MindPanel(Modifier.width(panelWidth), space, !busy, recent, chat.id,
                onNew = { navigate { startNew() } },
                switch = { tab -> navigate { if (tab == Space.BOTS && space == tab) manager = true else switch(tab) } },
                history = { navigate { history = true } }, tools = { navigate { tools = true } },
                gallery = { navigate { gallery = true } },
                open = { key -> navigate { chat = storage.open(key); failed = false; search = false } })
        }
        val content = @Composable {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                MindHeader(wide, screenTitle, modelTitle, !busy,
                    { focus.clearFocus(); scope.launch { drawer.open() } }, ::models, ::startNew)
                // Switching tabs and threads must never commit a field to a different draft.
                key(owner, chat.id, persona) {
                    Column(Modifier.widthIn(max = 830.dp).fillMaxHeight().fillMaxWidth()
                        .padding(horizontal = if (wide) 12.dp else 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (space != Space.CHAT && (!compact || WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0)) {
                            ChatControls(space, persona, null, chat, !busy, onScreen != null && persona?.id == onScreen,
                                { focus.clearFocus(); studio = true }, { OverlayLink.stop(context) }) {
                                focus.clearFocus()
                                if (space == Space.CODE) editor() else manager = true
                            }
                        }
                        if (failed || webError != 0) Text(
                            stringResource(when {
                                webError != 0 -> webError
                                using == BackendChoice.LITE && litePhase == LitePhase.FAILED -> R.string.lite_failed_info
                                else -> R.string.chat_failed
                            }),
                            modifier = Modifier.fillMaxWidth().padding(6.dp), color = palette.error,
                            style = MaterialTheme.typography.bodyMedium)
                        if (chat.messages.isEmpty() && !busy) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Welcome(space, persona, ru, { template = it }, { template = "" }, { editor() })
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f).widthIn(max = 700.dp).fillMaxWidth(), state = list,
                                reverseLayout = true, contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                if (busy) item {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Message(pending, mine = true)
                                        Message(partial.ifBlank { stringResource(webStep.label) },
                                            mine = false, persona = persona)
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                    }
                                }
                                chat.messages.asReversed().forEachIndexed { index, turn ->
                                    item {
                                        Column {
                                            Message(turn.answer, mine = false, persona = persona,
                                                review = if (space == Space.CODE && !busy) { code -> editor(code) } else null,
                                                again = if (!busy && index == 0 && turn.sources.isEmpty()) {
                                                    { send(turn.question, replace = true) }
                                                } else null,
                                                edit = if (!busy) { { text = turn.question } } else null)
                                            if (turn.sources.isNotEmpty()) SourceLinks(turn.sources)
                                        }
                                    }
                                    item { Message(turn.question, mine = true) }
                                }
                                if (persona != null && persona.greeting.isNotBlank()) item {
                                    Message(persona.greeting, mine = false, persona = persona)
                                }
                            }
                        }
                        if (transferring) {
                            val progress = if (liteState.busy) liteState else transfer
                            if (progress.total > 0) LinearProgressIndicator(
                                progress = { (progress.bytes.toFloat() / progress.total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            ) else LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        InputLine(text, { text = it; failed = false; webError = 0 }, busy, compact, space, persona,
                            submit = { send() }, stop = { worker?.cancel() }, hint = stringResource(contextHint),
                            isSearch = search, automatic = webMode == WebMode.AUTO,
                            search = { focus.clearFocus(); if (search) search = false else consent = true },
                            shortcuts = { focus.clearFocus(); quick = true },
                            rules = { focus.clearFocus(); ruleDialog = true },
                            ruleTitle = threadRule?.title, mode = mode, suggestions = presets,
                            exitMode = { selectMode(null) })
                    }
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                panel()
                VerticalDivider()
                Box(Modifier.weight(1f)) { content() }
            }
        } else {
            ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = !busy, drawerContent = {
                ModalDrawerSheet(Modifier.width(panelWidth), drawerContainerColor = palette.surfaceContainerLowest,
                    windowInsets = WindowInsets(0,0,0,0)) { panel() }
            }) { content() }
        }
    }
}

@Composable
private fun SourceLinks(hits: List<WebHit>) {
    val context = LocalContext.current
    Text(stringResource(R.string.lm_web_sources), style = MaterialTheme.typography.labelLarge)
    hits.forEachIndexed { index, hit ->
        val uri = android.net.Uri.parse(hit.url)
        TextButton(onClick = {
            if (safeResultUrl(hit.url) != null) {
                try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }
                catch (_: Exception) { context.notifyUser(R.string.lm_web_error) }
            }
        }) {
            Text("[${index + 1}] ${uri.host} · ${hit.title}", maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        }
        if (hit.snippet.isNotBlank()) {
            Text(hit.snippet, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
