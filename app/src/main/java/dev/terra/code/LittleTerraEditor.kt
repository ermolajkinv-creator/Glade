package dev.terra.code

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val faces = listOf("✦", "🌙", "♟", "🦉", "🌱", "🐱", "🦊", "🎨", "🐼", "🚀", "🎧", "🌊")

private val botDraftSaver = listSaver<LittleTerra?, String>(
    save = { bot ->
        if (bot == null) emptyList()
        else listOf(bot.id, bot.name, bot.personality, bot.style, bot.greeting, bot.avatar, bot.bio, bot.memory)
    },
    restore = { LittleTerra(it[0], it[1], it[2], it[3], it[4], it[5], it.getOrNull(6).orEmpty(), it.getOrNull(7).orEmpty()) }
)

// Avoid leaving half a UTF-16 surrogate when an emoji reaches a field limit.
private fun String.limitedTo(length: Int) = take(length).dropLastWhile { it.isHighSurrogate() }

private fun LittleTerra.freshCopy(bots: List<LittleTerra>): LittleTerra {
    var candidate = name
    var index = 2
    while (bots.any { it.name == candidate }) {
        val suffix = " " + index++
        candidate = name.limitedTo(32 - suffix.length).trimEnd() + suffix
    }
    return copy(id = UUID.randomUUID().toString(), name = candidate, memory = "")
}

@Composable
internal fun LittleTerraManager(
    bots: List<LittleTerra>,
    selected: String?,
    onChoose: (String) -> Unit,
    onSave: (LittleTerra) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit
) {
    var draft by rememberSaveable(stateSaver = botDraftSaver) { mutableStateOf<LittleTerra?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val portrait = rememberSaveable(saver = PortraitEdit.Saver) { PortraitEdit() }
    val item = draft
    val original = bots.firstOrNull { it.id == item?.id }
    val canAdd = bots.size < 16
    val color = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    fun back() {
        if (portrait.busy) return
        when {
            deleting -> deleting = false
            item != null -> {
                portrait.reset(context)
                draft = null
            }
            else -> onClose()
        }
    }

    Dialog(onDismissRequest = ::back, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClick = ::back
            ))
            Surface(
                modifier = Modifier.safeDrawingPadding().imePadding().padding(10.dp)
                    .widthIn(max = 492.dp).fillMaxWidth().heightIn(max = 702.dp),
                color = color.surfaceContainerLow, shape = RoundedCornerShape(28.dp)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (item != null) {
                            IconButton(onClick = ::back) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(android.R.string.cancel))
                            }
                        }
                        val title = when {
                            item == null -> R.string.lt_title
                            deleting -> R.string.lt_delete
                            original != null -> R.string.lt_edit_title
                            else -> R.string.lt_new
                        }
                        Text(stringResource(title), style = type.titleLarge, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (item == null) {
                            IconButton(onClick = ::back) {
                                Icon(Icons.Default.Close, stringResource(android.R.string.cancel))
                            }
                        } else if (!deleting) {
                            TextButton(
                                enabled = !portrait.busy && item.name.isNotBlank() && item.personality.isNotBlank() &&
                                    (original != null || canAdd),
                                onClick = {
                                    portrait.busy = true
                                    scope.launch {
                                        try { portrait.commit(context, item.id) }
                                        catch (e: CancellationException) { throw e }
                                        catch (_: Exception) {
                                            portrait.error = R.string.lt_portrait_error
                                            context.notifyUser(portrait.error)
                                            return@launch
                                        } finally { portrait.busy = false }
                                        onSave(item.copy(name = item.name.trim(), personality = item.personality.trim(),
                                            bio = item.bio.trim(), memory = item.memory.trim(),
                                            style = item.style.trim(), greeting = item.greeting.trim()))
                                    }
                                }
                            ) { Text(stringResource(R.string.lt_save)) }
                        }
                    }
                    if (deleting && original != null) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.lt_delete_message, original.name))
                            Button(modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(
                                containerColor = color.error, contentColor = color.onError
                            ), onClick = {
                                deleting = false
                                portrait.reset(context)
                                draft = null
                                onDelete(original.id)
                            }) { Text(stringResource(R.string.lt_confirm_delete)) }
                            TextButton(onClick = ::back, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(android.R.string.cancel))
                            }
                        }
                    } else if (item != null) {
                        key(item.id) {
                            BotFields(item, portrait, { draft = it }, if (original == null) null else { { deleting = true } },
                                if (original == null || !canAdd) null else { { draft = item.freshCopy(bots) } })
                        }
                    } else {
                        Column(
                            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (bots.isEmpty()) Text(stringResource(R.string.lt_intro),
                                style = type.bodyMedium, color = color.onSurfaceVariant)
                            bots.forEach { bot ->
                                key(bot.id) {
                                    BotRow(bot, selected == bot.id, { onChoose(bot.id) }, {
                                        portrait.reset(context, bot.id)
                                        draft = bot
                                    })
                                }
                            }
                            if (canAdd) {
                                Text(stringResource(R.string.lt_examples), style = type.labelLarge,
                                    color = color.primary, modifier = Modifier.padding(top = 8.dp))
                                for (sample in sampleBots()) {
                                    BotRow(sample, false, { draft = sample.freshCopy(bots) }, null)
                                }
                            } else Text(stringResource(R.string.lt_max), style = type.bodyMedium)
                        }
                        if (canAdd) Button(onClick = {
                            draft = LittleTerra(UUID.randomUUID().toString(), "", "")
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lt_new))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sampleBots() = listOf(
    LittleTerra("", stringResource(R.string.lt_lyra), stringResource(R.string.lt_lyra_trait),
        stringResource(R.string.lt_lyra_style), stringResource(R.string.lt_lyra_hello), "🌙"),
    LittleTerra("", stringResource(R.string.lt_rocky), stringResource(R.string.lt_rocky_trait),
        stringResource(R.string.lt_rocky_style), stringResource(R.string.lt_rocky_hello), "♟"),
    LittleTerra("", stringResource(R.string.lt_owl), stringResource(R.string.lt_owl_trait),
        stringResource(R.string.lt_owl_style), stringResource(R.string.lt_owl_hello), "🦉")
)

@Composable
private fun BotRow(bot: LittleTerra, active: Boolean, choose: () -> Unit, edit: (() -> Unit)?) {
    val color = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val shape = RoundedCornerShape(20.dp)
    val action = if (edit == null) Modifier.clickable(onClick = choose)
        else Modifier.selectable(selected = active, onClick = choose)
    Row(Modifier.fillMaxWidth().clip(shape)
        .background(if (active) color.primaryContainer else color.surfaceContainerHigh)
        .then(action).padding(start = 10.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BotAvatar(bot, 42.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(bot.name, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, false), color = if (active) color.onPrimaryContainer else color.onSurface)
                if (active) Icon(Icons.Default.Check, null, Modifier.padding(start = 4.dp).size(16.dp),
                    tint = color.onPrimaryContainer)
            }
            Text(bot.personality, style = type.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (active) color.onPrimaryContainer else color.onSurfaceVariant)
        }
        if (edit != null) IconButton(onClick = edit) {
            Icon(Icons.Default.Edit, stringResource(R.string.lt_edit, bot.name), Modifier.size(20.dp),
                tint = if (active) color.onPrimaryContainer else color.onSurfaceVariant)
        } else Icon(Icons.Default.Add, null, Modifier.padding(horizontal = 12.dp), tint = color.primary)
    }
}

@Composable
private fun BotFields(
    bot: LittleTerra, portrait: PortraitEdit, update: (LittleTerra) -> Unit, delete: (() -> Unit)?, duplicate: (() -> Unit)?
) {
    val color = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val photo = rememberPortrait(portrait.id, portrait.draft)
    val actions = rememberPhotoActions(false, 1, portrait.busy, { portrait.busy = it }, { portrait.error = it }) {
        portrait.stage(context, it.single())
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.lt_hint), style = type.bodyMedium, color = color.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotAvatar(bot, 56.dp, photo)
            FilledTonalButton(onClick = actions.camera, enabled = !portrait.busy,
                modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                Text(stringResource(R.string.lt_camera))
            }
            OutlinedButton(onClick = actions.gallery, enabled = !portrait.busy,
                modifier = Modifier.weight(1f), contentPadding = PaddingValues(6.dp)) {
                Text(stringResource(R.string.lt_gallery))
            }
            if (photo != null) IconButton(onClick = { portrait.reset(context) }, enabled = !portrait.busy) {
                Icon(Icons.Default.Close, stringResource(R.string.lt_portrait_remove))
            }
        }
        if (portrait.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (portrait.error != 0) Text(stringResource(portrait.error), style = type.bodySmall, color = color.error)
        else if (photo != null) Text(stringResource(R.string.lt_portrait_hint),
            style = type.bodySmall, color = color.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            faces.forEach { emoji ->
                val selected = photo == null && bot.avatar == emoji
                Box(Modifier.size(48.dp).clip(CircleShape)
                    .background(if (selected) color.primary else color.surfaceContainerHigh)
                    .selectable(selected, enabled = !portrait.busy, role = Role.RadioButton) {
                        portrait.reset(context)
                        update(bot.copy(avatar = emoji))
                    },
                    contentAlignment = Alignment.Center) {
                    Text(emoji, style = type.titleLarge, color = if (selected) color.onPrimary else color.onSurface)
                }
            }
        }
        BotField(bot.name, R.string.lt_name, null, 32, 1) { update(bot.copy(name = it)) }
        BotField(bot.personality, R.string.lt_personality, R.string.lt_personality_hint, 500, 5) {
            update(bot.copy(personality = it))
        }
        BotField(bot.bio, R.string.lt_bio, R.string.lt_bio_hint, 600, 5) { update(bot.copy(bio = it)) }
        BotField(bot.style, R.string.lt_style, R.string.lt_style_hint, 160, 3) { update(bot.copy(style = it)) }
        BotField(bot.greeting, R.string.lt_greeting, R.string.lt_greeting_hint, 200, 3) {
            update(bot.copy(greeting = it))
        }
        BotField(bot.memory, R.string.lt_memory, R.string.lt_memory_hint, 320, 4) {
            update(bot.copy(memory = it))
        }
        Text(stringResource(R.string.lt_memory_about), style = type.bodySmall, color = color.onSurfaceVariant)
        if (duplicate != null) OutlinedButton(onClick = duplicate, enabled = !portrait.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.lt_duplicate))
        }
        if (delete != null) TextButton(onClick = delete, enabled = !portrait.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.lt_delete), color = color.error)
        }
    }
}

@Composable
private fun BotField(value: String, title: Int, hint: Int?, limit: Int, lines: Int, change: (String) -> Unit) {
    OutlinedTextField(
        value, onValueChange = { change(it.limitedTo(limit)) }, modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(title)) },
        placeholder = { if (hint != null) Text(stringResource(hint)) },
        shape = RoundedCornerShape(18.dp), singleLine = lines == 1, maxLines = lines,
        minLines = if (lines == 5) 3 else 1,
        keyboardOptions = if (lines == 1) KeyboardOptions(imeAction = ImeAction.Next) else KeyboardOptions.Default
    )
    if (value.length >= limit - 16) Text("${value.length} / $limit",
        style = MaterialTheme.typography.labelSmall,
        color = if (value.length == limit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
}
