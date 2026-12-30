package dev.terra.code

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localmind.chat.ChatMode
import com.localmind.chat.ChatRule

@Composable
internal fun ChatControls(space: Space, bot: LittleTerra?, style: String?, chat: Conversation,
                          enabled: Boolean, active: Boolean, studio: () -> Unit, stop: () -> Unit, action: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (bot != null) {
            BotAvatar(bot, 28.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(when {
            bot != null -> bot.name
            space == Space.CODE -> chat.pad.name
            else -> chat.title.ifBlank { stringResource(R.string.ai_new) }
        }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontFamily = if (space == Space.CODE) FontFamily.Monospace else FontFamily.Default,
            style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
        if (bot != null) {
            val show = stringResource(R.string.lt_studio)
            FilledTonalButton(onClick = studio, enabled = enabled,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.semantics { contentDescription = show }) {
                Text(if (active) stringResource(R.string.lt_onscreen) else show,
                    maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
            if (active) IconButton(onClick = stop) {
                Icon(Icons.Default.Close, stringResource(R.string.lt_stop), Modifier.size(19.dp))
            }
        }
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
        Box(Modifier.fillMaxWidth().padding(start = 32.dp), contentAlignment = Alignment.CenterEnd) {
            Surface(Modifier.widthIn(max = 530.dp), shape = RoundedCornerShape(21.dp, 21.dp, 4.dp, 21.dp),
                color = c.primaryContainer) {
                SelectionContainer { Text(body, Modifier.padding(14.dp)) }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (persona != null) BotAvatar(persona, 26.dp)
                Text(persona?.name ?: "✦  TerraCode", style = MaterialTheme.typography.labelLarge, color = c.primary)
            }
            remember(body) { answerPieces(body) }.forEach { piece ->
                if (piece.language == null) SelectionContainer { Text(piece.body) }
                else Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF202020),
                    contentColor = Color(0xFFE2F1F4)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(piece.language.ifBlank { stringResource(R.string.ai_code) }, color = Color(0xFFD4D4D4),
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
