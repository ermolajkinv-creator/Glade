package dev.glade.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal val LocalTerraTools = compositionLocalOf<(HomeAction) -> Unit> { {} }

// An optional standard assist entry point. Never run or display instructions from
// the incoming Intent, and never request an assist screenshot or view hierarchy.
class TerraAssistActivity : ComponentActivity() {
    private val model by viewModels<LauncherViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            GladeTheme(state.appearance) {
                FoldWindow(this@TerraAssistActivity, state.appearance) {
                    CompositionLocalProvider(LocalEdits provides state.edits, LocalScene provides remember { MotionScene() }) {
                        TerraPanel(HomeAction.TERRACODE, state, model, ::finish)
                    }
                }
            }
        }
    }
}

internal enum class ToolPage { ASSIST, CALC, NOTES, MACRO, CHAT }
internal data class ToolRequest(val page: ToolPage, val input: String)
private val toolName = Regex("""^(калькулятор|посчитай|вычисли|сколько будет|calculator|calculate|terracalculator|заметки|заметка|запиши|запомни|создай заметку|notes?|terranotes|макрос|запусти макрос|macrodroid|macro|run macro)(?:[\s:]+|$)""", RegexOption.IGNORE_CASE)
internal fun toolRequest(query: String): ToolRequest? {
    val text = appQuery(query)
    val match = toolName.find(text)
    if (match == null) {
        return if (text.isNotEmpty() && calculate(text) != null) ToolRequest(ToolPage.CALC, text) else null
    }
    val page = when (match.groupValues[1].lowercase()) {
        "заметки", "заметка", "запиши", "запомни", "создай заметку", "notes", "note", "terranotes" -> ToolPage.NOTES
        "макрос", "запусти макрос", "macrodroid", "macro", "run macro" -> ToolPage.MACRO
        else -> ToolPage.CALC
    }
    return ToolRequest(page, text.substring(match.range.last + 1).trim())
}

internal fun appQuery(text: String) = text.trim().replaceFirst(
    Regex("""^(?:открой|открыть|запусти|запустить|open|launch)\s+""", RegexOption.IGNORE_CASE), "")

@Composable
internal fun TerraPanel(start: HomeAction, state: LauncherState, model: LauncherViewModel, close: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(when (start) {
        HomeAction.CALCULATOR -> ToolPage.CALC
        HomeAction.NOTES -> ToolPage.NOTES
        else -> ToolPage.ASSIST
    }) }
    var query by rememberSaveable { mutableStateOf("") }
    var initial by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf(false) }
    var examples by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val style = LocalAppearance.current
    val context = LocalContext.current
    val launch = launchHandler(model)
    val color = MaterialTheme.colorScheme
    fun choose(next: ToolPage, input: String = "") {
        focus.clearFocus()
        initial = input
        review = false
        examples = false
        page = next
    }
    fun submit(input: String = query) {
        query = input
        val request = toolRequest(query)
        when {
            request != null -> choose(request.page, request.input)
            query.isBlank() -> examples = !examples
            parsePhoneCommand(query) == null && state.apps.none {
                val name = appQuery(query)
                name.isNotEmpty() && (it.label.contains(name, true) || it.caption(state.edits).contains(name, true))
            } -> {
                choose(ToolPage.CHAT, query.trim())
                query = ""
            }
            else -> {
                focus.clearFocus()
                examples = false
                review = true
            }
        }
    }
    fun back() {
        when {
            page != ToolPage.ASSIST -> choose(ToolPage.ASSIST)
            examples || review -> { examples = false; review = false }
            else -> close()
        }
    }
    BackHandler { back() }
    val progress = remember { Animatable(if (style.motion == Motion.OFF) 1f else 0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, style.response(220)) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color(0x43000000), .48f to Color(0x5C050811),
            .77f to Color(0xA8131A30), 1f to Color(0xEF081A20)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = stringResource(R.string.tc_cancel), onClick = close))
        BoxWithConstraints(Modifier.fillMaxSize().pane(LocalSplit.current.apps)
            .safeDrawingPadding().imePadding().padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.BottomCenter) {
            val cap = maxHeight
            val wide = maxWidth >= 356.dp
            Column(Modifier.widthIn(max = 548.dp).fillMaxWidth().graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                translationY = 58.dp.toPx() * (1f - progress.value)
                scaleX = .9f + .1f * progress.value
                scaleY = scaleX
                transformOrigin = TransformOrigin(.5f, 1f)
            }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page == ToolPage.ASSIST) {
                    if (review || examples) {
                        Surface(Modifier.fillMaxWidth().weight(1f, false), shape = RoundedCornerShape(28.dp),
                            color = color.surfaceContainerHigh) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("TerraCode", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                                    IconButton(onClick = { back() }) {
                                        Icon(Icons.Default.Close, stringResource(R.string.close))
                                    }
                                }
                                val phone = if (review) parsePhoneCommand(query) else null
                                val term = appQuery(query)
                                val apps = remember(review, term, state.apps, state.edits) {
                                    if (!review || term.isBlank()) emptyList() else state.apps.filter {
                                        it.label.contains(term, true) || it.caption(state.edits).contains(term, true)
                                    }.sortedByDescending {
                                        it.label.equals(term, true) || it.caption(state.edits).equals(term, true)
                                    }.take(6)
                                }
                                when {
                                    examples -> {
                                        Text(stringResource(R.string.tc_help))
                                        listOf(R.string.tc_timer, R.string.tc_volume, R.string.tc_wifi,
                                            R.string.tc_alarm).forEach { label ->
                                            val sample = stringResource(label)
                                            FilledTonalButton(onClick = { submit(sample) },
                                                modifier = Modifier.fillMaxWidth()) { Text(sample) }
                                        }
                                        TextButton(onClick = { context.open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }) {
                                            Text(stringResource(R.string.tc_assist))
                                        }
                                    }
                                    phone != null -> {
                                        Text(stringResource(phone.title) + "  " + phone.argument,
                                            style = MaterialTheme.typography.titleMedium)
                                        Button(onClick = {
                                            if (context.executePhone(phone)) close() else context.notifyUser(R.string.tc_mistake)
                                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tc_run)) }
                                    }
                                    apps.isNotEmpty() -> {
                                        Text(stringResource(R.string.tc_choose))
                                        apps.forEach { entry ->
                                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                                .launchResult(entry.id) { launch(entry); close() }.padding(6.dp),
                                                verticalAlignment = Alignment.CenterVertically) {
                                                Box(Modifier.size(42.dp)) { AppIcon(entry, model, null) }
                                                Text(entry.caption(state.edits), Modifier.weight(1f).padding(start = 12.dp),
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    else -> Text(stringResource(R.string.tc_chathint))
                                }
                                TextButton(onClick = { choose(ToolPage.CHAT, if (review) query else ""); query = "" }) {
                                    Text(stringResource(if (review) R.string.tc_respond else R.string.tc_full))
                                }
                            }
                        }
                    }
                    if (cap > 140.dp || !(review || examples)) {
                        Row(Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(ToolPage.CHAT to stringResource(R.string.tc_chat), ToolPage.CALC to "TerraCalculator", ToolPage.NOTES to "TerraNotes",
                                ToolPage.MACRO to "MacroDroid").forEach { (target, title) ->
                                Surface(onClick = { choose(target) }, shape = CircleShape,
                                    color = Color(0xF422232B), contentColor = Color.White) {
                                    Text(title, Modifier.padding(horizontal = if (wide) 10.dp else 8.dp, vertical = 13.dp),
                                        style = MaterialTheme.typography.labelLarge, fontSize = if (wide) 13.sp else 12.sp)
                                }
                            }
                        }
                    }
                    CommandBar(query, wide, {
                        query = it.take(1024)
                        review = false
                        examples = false
                    }, { examples = !examples; review = false; focus.clearFocus() }, { submit() })
                } else {
                    Surface(Modifier.fillMaxWidth().heightIn(max = minOf(cap, 710.dp)), shape = RoundedCornerShape(30.dp),
                        color = color.surfaceContainerLow) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = ::back) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.tc_back))
                                }
                                Text(when (page) {
                                    ToolPage.CALC -> "TerraCalculator"
                                    ToolPage.NOTES -> "TerraNotes"
                                    ToolPage.MACRO -> "MacroDroid"
                                    else -> "TerraCode"
                                }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = close) { Icon(Icons.Default.Close, stringResource(R.string.tc_cancel)) }
                            }
                            val body = Modifier.weight(1f, fill = false).fillMaxWidth()
                            when (page) {
                                ToolPage.CHAT -> TerraChat(initial, body) { text ->
                                    choose(ToolPage.ASSIST)
                                    submit(text)
                                }
                                ToolPage.CALC -> CalculatorPane(initial, body)
                                ToolPage.NOTES -> NotesPane(initial, body)
                                ToolPage.MACRO -> MacroPane(initial, body)
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandBar(query: String, wide: Boolean, change: (String) -> Unit, more: () -> Unit, submit: () -> Unit) {
    val context = LocalContext.current
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(change)
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val name = stringResource(R.string.tc_input)
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color(0xFF090A10))
        .border(1.dp, Color.White.copy(.28f), CircleShape).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 52.dp).background(Color(0xFF21232B), CircleShape),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = more) {
                val hint = stringResource(R.string.tc_help)
                Canvas(Modifier.size(24.dp).semantics { contentDescription = hint }) {
                    val r = size.width / 2
                    val star = Path().apply {
                        moveTo(r, 0f)
                        quadraticTo(r, r, r*2, r)
                        quadraticTo(r, r, r, r*2)
                        quadraticTo(r, r, 0f, r)
                        quadraticTo(r, r, r, 0f)
                    }
                    drawPath(star, Brush.linearGradient(listOf(Color(0xFF4DEFE1),
                        Color(0xFF8A9AFF), Color(0xFFFF98DE))))
                }
            }
            BasicTextField(query, change, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = name },
                singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                cursorBrush = SolidColor(Color(0xFF92DFFF)),
                decorationBox = { input ->
                    Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(stringResource(R.string.tc_hint), color = Color(0xFFBEC1CE),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        input()
                    }
                })
            if (wide || query.isBlank()) IconButton(onClick = {
                try {
                    mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
                } catch (_: android.content.ActivityNotFoundException) {
                    context.notifyUser(R.string.tc_no_voice)
                } catch (_: SecurityException) { context.notifyUser(R.string.tc_no_voice) }
            }) {
                val hint = stringResource(R.string.tc_talk)
                Canvas(Modifier.size(24.dp).semantics { contentDescription = hint }) {
                    val s = size.width / 24f
                    drawRoundRect(Color.White, Offset(8*s, 2*s), Size(8*s, 13*s), CornerRadius(4*s))
                    drawArc(Color.White, 0f, 180f, false, Offset(5*s, 5*s), Size(14*s, 14*s), style = Stroke(2*s))
                    drawLine(Color.White, Offset(12*s, 19*s), Offset(12*s, 23*s), 2*s)
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        IconButton(onClick = submit, modifier = Modifier.background(
            if (query.isBlank()) Color(0xFF292B36) else Color(0xFFAFE8FE), CircleShape)) {
            Icon(if (query.isBlank()) Icons.Default.Add else Icons.Default.KeyboardArrowUp,
                stringResource(if (query.isBlank()) R.string.tc_panel else R.string.tc_send),
                tint = if (query.isBlank()) Color.White else Color(0xFF0B273A))
        }
    }
}
