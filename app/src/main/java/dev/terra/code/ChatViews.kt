package dev.terra.code

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localmind.chat.ChatMode
import com.localmind.chat.ChatRule

@Composable
internal fun ChatControls(space: Space, bot: LittleTerra?, style: String?, chat: Conversation,
                          enabled: Boolean, action: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(when {
            bot != null -> bot.avatar + "  " + bot.name
            space == Space.CODE -> chat.pad.name
            else -> chat.title.ifBlank { stringResource(R.string.ai_new) }
        }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontFamily = if (space == Space.CODE) FontFamily.Monospace else FontFamily.Default,
            style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
        val label = when (space) {
            Space.CHAT -> style ?: stringResource(R.string.ai_presets)
            Space.CODE -> stringResource(R.string.ai_pad)
            Space.BOTS -> stringResource(R.string.ai_manage)
        }
        TextButton(onClick = action, enabled = enabled, modifier = Modifier.widthIn(max = 170.dp)
            .semantics { contentDescription = label }) {
            Text(label, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(if (space == Space.CODE) Icons.Default.Edit else Icons.Default.KeyboardArrowDown,
                null, Modifier.padding(start = 4.dp).size(17.dp))
        }
    }
}

@Composable
internal fun Welcome(space: Space, bot: LittleTerra?, ready: Boolean, shortPane: Boolean, quick: Boolean, models: () -> Unit,
                     download: () -> Unit, fill: (String) -> Unit, openEditor: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val code = space == Space.CODE
    if (shortPane) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (bot != null) Text(bot.greeting.ifBlank { stringResource(R.string.ai_default_hi, bot.name) },
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            if (!ready) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (quick) Button(download) { Text(stringResource(R.string.ai_quick)) }
                    TextButton(onClick = models) { Text(stringResource(R.string.chat_setup)) }
                }
            } else if (bot == null) {
                Text(stringResource(if (code) R.string.ai_code_title else R.string.ai_ask),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
        return
    }
    Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(80.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(if (code) listOf(Color(0xFFD4D9FF), Color(0xFF99BCFA))
                else listOf(Color(0xFFB4F5DB), Color(0xFF65D7CD)))), contentAlignment = Alignment.Center) {
            Text(bot?.avatar ?: if (code) "</>" else "✦", color = Color(0xFF0B393C),
                fontSize = if (code) 27.sp else 42.sp, lineHeight = 48.sp,
                fontFamily = if (code) FontFamily.Monospace else FontFamily.Default, fontWeight = FontWeight.Bold)
        }
        Text(bot?.name ?: stringResource(if (code) R.string.ai_code_title else R.string.ai_ask),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center)
        if (bot != null || code) Text(if (bot == null) stringResource(R.string.ai_code_sub)
            else bot.greeting.ifBlank { stringResource(R.string.ai_default_hi, bot.name) },
            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge,
            color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        if (code) {
            FilledTonalButton(onClick = openEditor) { Text(stringResource(R.string.ai_pad_open)) }
        }
        if (!ready) {
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = c.surfaceContainer) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.ai_pick), style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center, color = c.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    if (quick) Button(download, Modifier.fillMaxWidth()) { Text(stringResource(R.string.ai_quick)) }
                    TextButton(onClick = models) { Text(stringResource(R.string.chat_setup)) }
                }
            }
        } else if (bot == null) {
            val options = if (code) listOf(R.string.ai_example_code to R.string.ai_example_code_q,
                R.string.ai_example_code2 to R.string.ai_example_code2_q)
                else listOf(R.string.ai_example_chat to R.string.ai_example_chat_q,
                    R.string.ai_example_chat2 to R.string.ai_example_chat2_q)
            options.forEach { (title, question) ->
                val prompt = stringResource(question)
                Surface(onClick = { fill(prompt) }, shape = RoundedCornerShape(18.dp), color = c.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text("↗", fontSize = 21.sp, color = c.primary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun InputLine(text: String, change: (String) -> Unit, busy: Boolean, compact: Boolean, space: Space,
                       bot: LittleTerra?, submit: () -> Unit, stop: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    fun update(value: String) {
        if (value.length > 2048) ctx.notifyUser(R.string.ai_full_input) else change(value)
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { update(it) }
        }
    }
    val code = space == Space.CODE
    val hint = when {
        code -> stringResource(R.string.ai_code_hint)
        bot != null -> stringResource(R.string.ai_bot_hint, bot.name)
        else -> stringResource(R.string.ai_hint)
    }
    Column {
        if (text.length > 1800) Text("${text.length} / 2048", Modifier.align(Alignment.End),
            style = MaterialTheme.typography.labelSmall)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(28.dp))
            .background(c.surfaceContainer).padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TextField(if (busy) "" else text, ::update, Modifier.weight(1f), enabled = !busy,
                placeholder = { Text(if (busy) stringResource(R.string.chat_generating) else hint,
                    maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
                maxLines = if (compact) 2 else 5,
                keyboardOptions = KeyboardOptions(imeAction = if (code) ImeAction.Default else ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (!busy) submit() }))
            if (!busy && text.isBlank()) IconButton(onClick = {
                try {
                    mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                } catch (_: Exception) { ctx.notifyUser(R.string.ai_voice_error) }
            }) {
                val label = stringResource(R.string.ai_talk)
                Canvas(Modifier.size(22.dp).semantics { contentDescription = label }) {
                    val u = size.width / 24f
                    val ink = c.onSurfaceVariant
                    drawRoundRect(ink, androidx.compose.ui.geometry.Offset(8*u, u),
                        androidx.compose.ui.geometry.Size(8*u, 13*u), androidx.compose.ui.geometry.CornerRadius(4*u))
                    drawArc(ink, 0f, 180f, false, androidx.compose.ui.geometry.Offset(4*u, 3*u),
                        androidx.compose.ui.geometry.Size(16*u, 15*u), style = androidx.compose.ui.graphics.drawscope.Stroke(2*u))
                    drawLine(ink, androidx.compose.ui.geometry.Offset(12*u,18*u), androidx.compose.ui.geometry.Offset(12*u,23*u), 2*u)
                }
            }
            FilledIconButton(onClick = { if (busy) stop() else submit() }, enabled = busy || text.isNotBlank()) {
                Icon(if (busy) Icons.Default.Close else Icons.Default.KeyboardArrowUp,
                    stringResource(if (busy) R.string.chat_stop else R.string.chat_send))
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CopyAction(value: String, tint: Color = MaterialTheme.colorScheme.primary) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    TextButton(colors = ButtonDefaults.textButtonColors(contentColor = tint), onClick = {
        clipboard.setText(AnnotatedString(value))
        if (android.os.Build.VERSION.SDK_INT < 33) ctx.notifyUser(R.string.ai_copied)
    }) { Text(stringResource(R.string.ai_copy)) }
}

@Composable
internal fun Message(body: String, mine: Boolean, persona: LittleTerra? = null,
                     review: ((String) -> Unit)? = null, again: (() -> Unit)? = null, edit: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    if (mine) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(Modifier.fillMaxWidth(.87f), shape = RoundedCornerShape(21.dp, 21.dp, 4.dp, 21.dp),
                color = c.primaryContainer) {
                SelectionContainer { Text(body, Modifier.padding(14.dp)) }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (persona == null) "✦  TerraCode" else persona.avatar + "  " + persona.name,
                style = MaterialTheme.typography.labelLarge, color = c.primary)
            remember(body) { answerPieces(body) }.forEach { piece ->
                if (piece.language == null) SelectionContainer { Text(piece.body) }
                else Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF131F25),
                    contentColor = Color(0xFFE2F1F4)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(piece.language.ifBlank { stringResource(R.string.ai_code) }, color = Color(0xFF8BF0D5),
                            style = MaterialTheme.typography.labelMedium)
                        SelectionContainer {
                            Text(piece.body, Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                                fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            CopyAction(piece.body, Color.White)
                            if (review != null && piece.complete && piece.body.length <= 12000) {
                                FilledTonalButton(onClick = { review(piece.body) }) { Text(stringResource(R.string.ai_review)) }
                            }
                        }
                    }
                }
            }
            if (edit != null || again != null) Row(verticalAlignment = Alignment.CenterVertically) {
                CopyAction(body)
                if (edit != null) IconButton(onClick = edit) {
                    Icon(Icons.Default.Edit, stringResource(R.string.ai_edit), Modifier.size(19.dp))
                }
                if (again != null) IconButton(onClick = again) {
                    Icon(Icons.Default.Refresh, stringResource(R.string.ai_again), Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
internal fun ChatHistory(entries: List<Pair<String, String>>, selected: String,
                         create: () -> Unit, select: (String) -> Unit, delete: (String) -> Unit,
                         close: () -> Unit) {
    var confirm by remember { mutableStateOf<String?>(null) }
    val c = MaterialTheme.colorScheme
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.ai_history)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entries.isEmpty()) item { Text(stringResource(R.string.ai_no_chats)) }
                if (entries.size >= Dialogs.MAX) item { Text(stringResource(R.string.ai_full)) }
                items(entries, key = { it.first }) { (key, title) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                        .background(if (key == selected) c.primaryContainer else Color.Transparent),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(title.ifBlank { stringResource(R.string.ai_empty) }, Modifier.weight(1f)
                            .clickable { select(key) }.padding(12.dp), maxLines = 2,
                            overflow = TextOverflow.Ellipsis, color = if (key == selected) c.onPrimaryContainer else c.onSurface)
                        IconButton({ confirm = key }) { Icon(Icons.Default.Delete, stringResource(R.string.chat_clear)) }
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
}

@Composable
internal fun StyleDialog(presets: List<ChatMode>, saved: List<ChatRule>, selected: String?, ru: Boolean,
                         select: (String?) -> Unit, edit: () -> Unit, close: () -> Unit) {
    val existing = saved.any { it.id == selected }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.ai_presets)) },
        text = {
            LazyColumn {
                item { TextButton({ select(null) }) { Text(stringResource(R.string.chat_default)) } }
                items(presets.sortedByDescending { p -> saved.any { it.id == p.id } }, key = { it.id }) { p ->
                    Row(Modifier.fillMaxWidth().clickable { select(p.id) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected == p.id, null)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            if (ru || saved.any { it.id == p.id }) Text(p.title)
                            Text(p.command, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(edit, enabled = existing || saved.size < 16) {
            Text(stringResource(if (existing) R.string.chat_custom else R.string.ai_custom))
        } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
