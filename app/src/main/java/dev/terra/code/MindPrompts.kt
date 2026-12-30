package dev.terra.code

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localmind.chat.PromptPreset
import com.localmind.chat.PresetField
import com.localmind.chat.builtInPresets

internal fun promptItems(ru: Boolean): List<PromptPreset> {
    if (ru) return builtInPresets
    val tasks = mapOf(
        "explain" to "Explain a topic", "quiz" to "Quiz me", "language" to "Practice a language",
        "summarize" to "Summarize text", "rewrite" to "Rewrite in a different tone", "translate" to "Translate",
        "debug" to "Debug an error", "code" to "Understand code", "device" to "Troubleshoot a device",
        "outline" to "Make a plan", "compare" to "Compare options", "ideas" to "Brainstorm ideas"
    )
    return builtInPresets.map { preset ->
        val title = tasks.getValue(preset.id)
        preset.copy(title = title, instruction = "$title. Use the details below and give a clear, practical answer.",
            subject = PresetField("Topic or text", "What should we work on?"),
            detail = PresetField("Details", "Audience, language or constraints"))
    }
}

@Composable
internal fun Welcome(space: Space, bot: LittleTerra?, ru: Boolean, pick: (String) -> Unit, more: () -> Unit,
                     editor: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val code = space == Space.CODE
    val prompts = remember(ru) { promptItems(ru).associateBy { it.id } }
    val tiles = if (code) listOf("debug" to Glyph.Code, "code" to Glyph.Book,
        "outline" to Glyph.Plan, "compare" to Glyph.Summary) else listOf(
        "explain" to Glyph.Book, "summarize" to Glyph.Summary, "debug" to Glyph.Code, "outline" to Glyph.Plan)
    Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (bot != null) {
            BotAvatar(bot, 82.dp)
            Spacer(Modifier.height(12.dp))
        }
        Text(bot?.name ?: stringResource(if (code) R.string.ai_code_title else R.string.lm_start),
            fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 39.sp, letterSpacing = (-1.1).sp,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(17.dp))
        if (bot != null) {
            Text(bot.greeting.ifBlank { stringResource(R.string.ai_default_hi, bot.name) },
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = c.onSurfaceVariant)
        } else {
            for (row in tiles.chunked(2)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((key, icon) in row) {
                        Surface(onClick = { pick(key) }, color = c.surface, shape = RoundedCornerShape(15.dp),
                            border = BorderStroke(1.dp, c.outlineVariant), modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlyphIcon(icon, 16)
                                Text(prompts.getValue(key).title, fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (code) TextButton(onClick = editor) { Text(stringResource(R.string.ai_pad_open)) }
            TextButton(onClick = more) { Text(stringResource(R.string.lm_presets), fontSize = 15.sp) }
        }
    }
}

@Composable
internal fun PromptPicker(ru: Boolean, selected: String, onClose: () -> Unit, onStyle: (() -> Unit)?,
                          use: (String) -> Unit, insert: (String) -> Unit) {
    val prompts = remember(ru) { promptItems(ru) }
    var key by rememberSaveable { mutableStateOf(selected) }
    val task = prompts.find { it.id == key }
    if (task == null) {
        AlertDialog(onDismissRequest = onClose, title = { Text(stringResource(R.string.lm_presets)) },
            text = {
                LazyColumn {
                    items(prompts, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().clickable { key = p.id }.padding(vertical = 14.dp)) {
                            Text(p.title, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                            if (onStyle != null) Text("/" + when (p.id) {
                                "outline" -> "plan"; "explain" -> "study"; else -> p.id
                            }, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            },
            dismissButton = { if (onStyle != null) TextButton(onStyle) { Text(stringResource(R.string.lm_custom)) } },
            confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } })
        return
    }
    var topic by rememberSaveable(key) { mutableStateOf("") }
    var details by rememberSaveable(key) { mutableStateOf("") }
    val value = task.render(topic, details)
    InputDialog(onDismissRequest = onClose, title = { Text(task.title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(topic, { topic = it.take(2048) }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
                label = { Text(task.subject.label) }, placeholder = { Text(task.subject.hint) })
            OutlinedTextField(details, { details = it.take(512) }, Modifier.fillMaxWidth(), maxLines = 3,
                label = { Text(task.detail.label) }, placeholder = { Text(task.detail.hint) })
            if (onStyle != null) OutlinedButton(onClick = { use(task.id) }, enabled = topic.isBlank() && details.isBlank()) {
                Text(stringResource(R.string.lm_apply))
            }
            if (value.length > 2048) Text(stringResource(R.string.ai_full_input), color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = {
        TextButton(onClick = { insert(value) }, enabled = value.length <= 2048) { Text(stringResource(R.string.lm_insert)) }
    }, dismissButton = { TextButton(onClose) { Text(stringResource(R.string.chat_cancel)) } })
}
