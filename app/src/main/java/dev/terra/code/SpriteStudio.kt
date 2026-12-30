package dev.terra.code

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable
internal fun SpriteStudio(bot: LittleTerra, onStart: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val color = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var frames by remember(bot.id) { mutableStateOf(emptyList<Bitmap>()) }
    var options by remember(bot.id) { mutableStateOf(SpriteOptions()) }
    var selected by remember(bot.id) { mutableIntStateOf(0) }
    var busy by remember(bot.id) { mutableStateOf(true) }
    var error by remember(bot.id) { mutableIntStateOf(0) }
    var talking by remember(bot.id) { mutableStateOf(false) }

    var audible by remember { mutableStateOf(false) }
    val preview = remember(options.pitch, options.rate, options.speak) {
        LocalSpeaker(context.applicationContext, { on ->
            audible = on
            talking = on
        }, options.pitch, options.rate) {
            error = R.string.lt_voice_fail
        }
    }
    DisposableEffect(preview) { onDispose { preview.close() } }
    LaunchedEffect(bot.id) {
        val saved = withContext(Dispatchers.IO) { readSpriteDraft(context, bot.id) }
        frames = saved.frames
        options = saved.options
        busy = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isEmpty() || busy) return@rememberLauncherForActivityResult
        val before = frames
        val uris = files.distinct().take(SPRITE_LIMIT - before.size)
        busy = true
        error = 0
        scope.launch {
            try {
                val added = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        ensureActive()
                        try { importSprite(context, uri) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }
                        catch (_: OutOfMemoryError) { null }
                    }
                }
                if (added.size != files.size) error = R.string.sprite_invalid
                if (added.isNotEmpty()) {
                    frames = before + added
                    selected = before.size
                    talking = false
                }
            } finally { busy = false }
        }
    }

    fun save(done: () -> Unit) {
        if (busy) return
        busy = true
        error = 0
        preview.stop()
        val snapshot = SpriteDraft(frames, options)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { saveSpriteDraft(context, bot.id, snapshot) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                error = R.string.sprite_failed
                return@launch
            } finally { busy = false }
            done()
        }
    }

    fun move(delta: Int) {
        val target = selected + delta
        if (target !in frames.indices) return
        frames = frames.toMutableList().apply { add(target, removeAt(selected)) }
        selected = target
        talking = false
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = color.surface) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 630.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss, enabled = !busy) {
                            Icon(Icons.Default.Close, stringResource(R.string.close))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.sprite_title), style = type.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bot.name, style = type.bodySmall, color = color.primary, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { save(onDismiss) }, enabled = !busy) {
                            Text(stringResource(R.string.sprite_save))
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SpritePreview(bot, frames, options, selected, talking)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !talking && selected == 0, onClick = {
                                talking = false
                                selected = 0
                            }, label = { Text(stringResource(R.string.sprite_rest)) })
                            FilterChip(selected = talking, enabled = frames.size > 1, onClick = {
                                talking = true
                            }, label = { Text(stringResource(R.string.sprite_talking)) })
                            Spacer(Modifier.weight(1f))
                            Text(stringResource(R.string.sprite_count, frames.size), style = type.labelLarge)
                        }
                        if (frames.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                frames.forEachIndexed { index, image ->
                                    Surface(onClick = { selected = index; talking = false }, enabled = !busy,
                                        modifier = Modifier.size(72.dp), shape = RoundedCornerShape(16.dp),
                                        color = color.surfaceContainerHigh, border = if (index == selected)
                                            BorderStroke(2.dp, color.primary) else null) {
                                        Image(image.asImageBitmap(), stringResource(R.string.sprite_frame, index + 1),
                                            Modifier.fillMaxSize().padding(4.dp))
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.sprite_frame, selected + 1), Modifier.weight(1f),
                                    style = type.titleSmall)
                                IconButton(onClick = { move(-1) }, enabled = !busy && selected > 0) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.sprite_earlier))
                                }
                                IconButton(onClick = { move(1) }, enabled = !busy && selected < frames.lastIndex) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.sprite_later))
                                }
                                IconButton(onClick = {
                                    frames = frames.toMutableList().apply { removeAt(selected) }
                                    selected = selected.coerceAtMost(frames.lastIndex).coerceAtLeast(0)
                                    talking = false
                                }, enabled = !busy) {
                                    Icon(Icons.Default.Delete, stringResource(R.string.sprite_remove), tint = color.error)
                                }
                            }
                        }
                        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy && frames.size < SPRITE_LIMIT,
                            onClick = {
                                try { picker.launch(arrayOf("image/*")) }
                                catch (_: Exception) { error = R.string.sprite_invalid }
                            }) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sprite_import))
                        }
                        Text(stringResource(R.string.sprite_guide), style = type.bodyMedium, color = color.onSurfaceVariant)
                        HorizontalDivider()
                        SpriteSwitch(R.string.sprite_green, options.green, !busy) { options = options.copy(green = it) }
                        if (options.green) {
                            SpriteSlider(R.string.sprite_threshold, options.threshold, 16, 200, !busy) {
                                options = options.copy(threshold = it)
                            }
                            Text(stringResource(R.string.sprite_green_hint), style = type.bodySmall, color = color.onSurfaceVariant)
                        }
                        SpriteSlider(R.string.sprite_size, options.sizeDp, 64, 256, !busy) { options = options.copy(sizeDp = it) }
                        SpriteSlider(R.string.sprite_speed, options.intervalMs, 80, 600, !busy) {
                            options = options.copy(intervalMs = it)
                        }
                        HorizontalDivider()
                        SpriteSwitch(R.string.sprite_speak, options.speak, !busy) { options = options.copy(speak = it) }
                        Text(stringResource(R.string.sprite_voice), style = type.bodyMedium, color = color.onSurfaceVariant)
                        if (options.speak) {
                            SpriteSlider(R.string.lt_pitch, options.pitch, 70, 150, !busy) {
                                options = options.copy(pitch = it)
                            }
                            SpriteSlider(R.string.lt_rate, options.rate, 65, 165, !busy) {
                                options = options.copy(rate = it)
                            }
                            FilledTonalButton(enabled = !busy, onClick = {
                                if (audible) preview.stop()
                                else {
                                    error = 0
                                    preview.say(bot.greeting.ifBlank { context.getString(R.string.ai_default_hi, bot.name) })
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(if (audible) R.string.lt_silence else R.string.lt_preview_voice))
                            }
                        }
                        Text(stringResource(R.string.sprite_permission), style = type.bodySmall, color = color.onSurfaceVariant)
                    }
                    if (error != 0) Text(stringResource(error), color = color.error, style = type.bodySmall)
                    Button(onClick = { save(onStart) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(if (busy) R.string.sprite_busy else R.string.sprite_start))
                    }
                }
            }
        }
    }
}

@Composable
private fun SpritePreview(
    bot: LittleTerra, frames: List<Bitmap>, options: SpriteOptions, selected: Int, talking: Boolean
) {
    val color = MaterialTheme.colorScheme
    var keyed by remember(frames) { mutableStateOf(frames) }
    LaunchedEffect(frames, options.green, options.threshold) {
        if (options.green) {
            delay(85)
            keyed = withContext(Dispatchers.Default) {
                frames.map { frame -> ensureActive(); spriteRendered(frame, options) }
            }
        }
    }
    var tick by remember(talking) { mutableIntStateOf(0) }
    LaunchedEffect(talking, options.intervalMs, frames) {
        if (talking && frames.size > 1) while (isActive) {
            delay(options.intervalMs.toLong())
            tick = (tick + 1) % frames.size
        }
    }
    val index = if (talking) spriteFrameIndex(frames.size, true, tick) else selected
    val image = (if (options.green) keyed else frames).getOrNull(index)
    Surface(shape = RoundedCornerShape(26.dp), color = color.surfaceContainer) {
        Box(Modifier.fillMaxWidth().height(220.dp).drawBehind {
            val tile = 16.dp.toPx()
            for (y in 0..(size.height / tile).toInt()) {
                for (x in y % 2..(size.width / tile).toInt() step 2) {
                    drawRect(color.onSurface.copy(alpha = .05f), Offset(x * tile, y * tile), Size(tile, tile))
                }
            }
        }, contentAlignment = Alignment.Center) {
            if (image == null) Text(bot.avatar, fontSize = (options.sizeDp * .65f).sp)
            else Image(image.asImageBitmap(), bot.name, Modifier.size(options.sizeDp.dp))
        }
    }
}

@Composable
private fun SpriteSlider(title: Int, value: Int, low: Int, high: Int, enabled: Boolean, change: (Int) -> Unit) {
    Column {
        val description = stringResource(title, value)
        Text(description, style = MaterialTheme.typography.titleSmall)
        Slider(value.toFloat(), onValueChange = { change(it.roundToInt()) },
            modifier = Modifier.semantics { contentDescription = description },
            valueRange = low.toFloat()..high.toFloat(), enabled = enabled)
    }
}

@Composable
private fun SpriteSwitch(title: Int, value: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, enabled, Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = value, onCheckedChange = null, enabled = enabled)
    }
}
