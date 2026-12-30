package dev.terra.code

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localmind.chat.ChatMode

@Composable
internal fun InputLine(text: String, change: (String) -> Unit, busy: Boolean, compact: Boolean, space: Space,
                       bot: LittleTerra?, submit: () -> Unit, stop: () -> Unit, hint: String,
                       isSearch: Boolean, automatic: Boolean, search: () -> Unit, shortcuts: () -> Unit, rules: () -> Unit,
                       ruleTitle: String?, mode: ChatMode?, suggestions: List<ChatMode>, exitMode: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    fun update(value: String) {
        if (value.length > 2048) ctx.notifyUser(R.string.ai_full_input) else change(value)
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
                update(if (text.isBlank()) it else text.trimEnd() + " " + it)
            }
        }
    }
    val code = space == Space.CODE
    val placeholder = when {
        busy -> stringResource(R.string.chat_generating)
        code -> stringResource(R.string.ai_code_hint)
        bot != null -> stringResource(R.string.ai_bot_hint, bot.name)
        else -> stringResource(R.string.lm_message)
    }
    val opts = if (space == Space.CHAT && text.startsWith("/") && !busy)
        (suggestions.map { it.command } + "/exit").filter { it.startsWith(text.trim(), true) } else emptyList()
    if (opts.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        opts.forEach { command -> SuggestionChip(onClick = { change(command) }, label = { Text(command) }) }
    }
    Surface(shape = RoundedCornerShape(if (compact) 18.dp else 25.dp),
        border = BorderStroke(1.dp, c.outlineVariant), color = c.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp, top = 3.dp)) {
        Column(Modifier.padding(start = 9.dp, end = 7.dp, top = if (compact) 1.dp else 6.dp, bottom = 3.dp)) {
            if (!compact && (ruleTitle != null || mode != null)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (mode != null) AssistChip(exitMode, { Text(mode.command) }, enabled = !busy,
                        trailingIcon = { Icon(Icons.Default.Close, stringResource(R.string.lm_exit), Modifier.size(15.dp)) })
                    if (ruleTitle != null) AssistChip(rules, { Text(ruleTitle) }, enabled = !busy,
                        leadingIcon = { GlyphIcon(Glyph.Note, 14) })
                }
            }
            @Composable fun Field(modifier: Modifier) {
                val label = stringResource(R.string.ai_question)
                BasicTextField(if (busy) "" else text, ::update, modifier.semantics { contentDescription = label },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
                    cursorBrush = SolidColor(c.primary), enabled = !busy, maxLines = if (compact) 2 else 4,
                    keyboardOptions = KeyboardOptions(imeAction = if (code) ImeAction.Default else ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (!busy) submit() })) { field ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 4.dp, vertical = 7.dp),
                        contentAlignment = Alignment.CenterStart) {
                        if (busy || text.isEmpty()) Text(placeholder, color = c.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                }
            }
            if (!compact) {
                Field(Modifier.fillMaxWidth())
                Text(if (text.length > 1800) "${text.length} / 2048" else hint,
                    Modifier.padding(start = 4.dp, end = 5.dp), color = c.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium, fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val active = isSearch || automatic
                val searchName = stringResource(if (automatic && !isSearch) R.string.web_auto else R.string.lm_search)
                if (compact) {
                    IconButton(search, Modifier.size(40.dp).semantics {
                        contentDescription = searchName
                        selected = active
                    }, enabled = !busy) {
                        GlyphIcon(Glyph.Globe, 18, if (active) c.primary else c.onSurfaceVariant)
                    }
                    Field(Modifier.weight(1f))
                } else {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        val pick = stringResource(R.string.lm_quick)
                        val note = stringResource(R.string.rule_library)
                        IconButton(shortcuts, Modifier.size(42.dp).semantics { contentDescription = pick }, enabled = !busy) {
                            GlyphIcon(Glyph.Gallery, 17)
                        }
                        IconButton(rules, Modifier.size(42.dp).semantics { contentDescription = note }, enabled = !busy) {
                            GlyphIcon(Glyph.Note, 18)
                        }
                        Row(Modifier.clip(CircleShape).background(if (active) c.primary else c.surfaceContainerLowest)
                            .semantics { selected = active }.clickable(enabled = !busy, onClick = search)
                            .padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            val ink = if (active) c.onPrimary else c.onSurfaceVariant
                            GlyphIcon(Glyph.Globe, 15, ink)
                            Text(searchName, Modifier.padding(start = 6.dp),
                                style = MaterialTheme.typography.labelLarge, color = ink)
                        }
                    }
                    val label = stringResource(R.string.ai_talk)
                    if (!busy) IconButton(onClick = {
                        try {
                            mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
                        } catch (_: Exception) { ctx.notifyUser(R.string.ai_voice_error) }
                    }, modifier = Modifier.size(40.dp).semantics { contentDescription = label }) {
                        GlyphIcon(Glyph.Mic, 18, c.onSurfaceVariant)
                    }
                }
                val desc = stringResource(if (busy) R.string.chat_stop else R.string.chat_send)
                FilledIconButton(onClick = { if (busy) stop() else submit() },
                    enabled = busy || text.isNotBlank(), modifier = Modifier.size(40.dp).semantics { contentDescription = desc },
                    colors = IconButtonDefaults.filledIconButtonColors(disabledContainerColor = c.surfaceContainerHighest,
                        disabledContentColor = c.onSurfaceVariant)) {
                    if (busy) Icon(Icons.Default.Close, null) else GlyphIcon(Glyph.Arrow, 16)
                }
            }
        }
    }
}
