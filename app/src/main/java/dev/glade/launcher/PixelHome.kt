package dev.glade.launcher

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.text.format.DateFormat
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Date

@Composable
private fun nextAlarm(): AlarmManager.AlarmClockInfo? {
    val context = LocalContext.current
    var alarm by remember { mutableStateOf<AlarmManager.AlarmClockInfo?>(null) }
    LifecycleResumeEffect(context) {
        fun refresh() { alarm = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        ContextCompat.registerReceiver(context, receiver,
            IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return alarm
}

@Composable
internal fun Glance(state: LauncherState, compact: Boolean, edit: () -> Unit, widgets: () -> Unit) {
    val context = LocalContext.current
    val style = LocalAppearance.current
    val locale = LocalConfiguration.current.locales[0]
    val alarm = if (style.showAlarm && !compact) nextAlarm() else null
    val charge = state.battery?.takeIf { style.showBattery && !compact && it.isFinite() }?.coerceIn(0f, 1f)
    val bloom = style.backdrop.colors()
    val ink = when (style.backdrop) {
        Backdrop.SYSTEM -> Color.White
        Backdrop.GRADIENT -> bloom.top.readableText()
        else -> bloom.ink
    }
    val dark = ink.luminance() > .5f
    val glass = if (dark) Color.Black.copy(.56f) else Color.White.copy(.56f)
    val backed = style.backdrop == Backdrop.SYSTEM || style.backdrop == Backdrop.GRADIENT
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = if (compact) 2.dp else 10.dp)) {
        val tight = compact || maxWidth < 338.dp
        val date = remember(locale, state.date, tight) {
            val pattern = DateFormat.getBestDateTimePattern(locale, if (tight) "EEEMMMd" else "EEEEMMMMd")
            state.date.format(DateTimeFormatter.ofPattern(pattern, locale))
                .replaceFirstChar { it.titlecase(locale) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(style.panelShape())
                .background(if (backed) glass else Color.Transparent)
                .padding(start = if (tight) 6.dp else 12.dp, end = 4.dp)) {
                val calendar = stringResource(R.string.calendar_today)
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = calendar) {
                    context.open(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "content://com.android.calendar/time/" + System.currentTimeMillis())))
                }, contentAlignment = Alignment.CenterStart) {
                    Text(date, color = ink, fontSize = if (tight) 17.sp else 21.sp,
                        fontWeight = FontWeight.Medium, lineHeight = 24.sp,
                        maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                }
                if (charge != null || alarm != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (charge != null) BatteryIndicator(charge, ink, locale)
                        if (alarm != null) {
                            if (charge != null) Spacer(Modifier.width(if (tight) 4.dp else 14.dp))
                            val time = DateFormat.getTimeFormat(context).format(Date(alarm.triggerTime))
                            val label = stringResource(R.string.terrak_alarm, time)
                            Row(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable {
                                try {
                                    alarm.showIntent?.send() ?: context.open(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
                                } catch (_: android.app.PendingIntent.CanceledException) {
                                    context.notifyUser(R.string.failed)
                                }
                            }, verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Notifications, label, tint = ink, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(time, style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Row(Modifier.background(glass, CircleShape), verticalAlignment = Alignment.CenterVertically) {
                if (!style.lockLayout) {
                    IconButton(onClick = widgets) {
                        Icon(Icons.Default.Add, stringResource(R.string.widget_heading), tint = ink)
                    }
                    Box(Modifier.width(1.dp).height(18.dp).background(ink.copy(.2f)))
                }
                IconButton(onClick = edit) {
                    Icon(Icons.Default.Settings, stringResource(R.string.style), Modifier.size(21.dp), tint = ink)
                }
            }
        }
    }
}

@Composable
private fun BatteryIndicator(charge: Float, ink: Color, locale: java.util.Locale) {
    val context = LocalContext.current
    val level = remember(charge, locale) { NumberFormat.getPercentInstance(locale).format(charge) }
    val label = stringResource(R.string.battery, level)
    Row(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .clickable { context.open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
        .clearAndSetSemantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(20.dp, 12.dp)) {
            val h = size.height
            val w = size.width
            val radius = CornerRadius(h * .22f)
            drawRoundRect(ink, Offset(.8.dp.toPx(), .8.dp.toPx()),
                Size(w * .85f, h - 1.6.dp.toPx()), radius, Stroke(1.4.dp.toPx()))
            drawRoundRect(ink, Offset(2.5.dp.toPx(), 2.5.dp.toPx()),
                Size(w * .68f * charge, h - 5.dp.toPx()), CornerRadius(1.dp.toPx()))
            drawRoundRect(ink, Offset(.94f * w, h * .33f), Size(w * .06f, h * .34f), radius)
        }
        Spacer(Modifier.width(6.dp))
        Text(level, style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1)
    }
}

@Composable
internal fun PixelDock(state: LauncherState, byId: Map<String, AppEntry>, model: LauncherViewModel,
                       drag: DesktopDrag, show: (Int) -> Unit, search: () -> Unit) {
    val style = LocalAppearance.current
    val mask = style.dockShape()
    BoxWithConstraints(Modifier.widthIn(max = 556.dp).fillMaxWidth()) {
        val short = maxHeight < 362.dp
        val small = maxWidth < 318.dp || short
        val inset = if (small) 2.dp else 6.dp
        val room = (maxWidth - inset * 2).coerceAtLeast(0.dp)
        val count = style.dockCount
        val columns = (room / 48.dp).toInt().coerceIn(1, count)
        // Do not shrink targets on a closed cover display. For short split-screen
        // windows keep one horizontally scrollable row to preserve space above.
        val wrap = columns < count && !short
        val rows = if (wrap) (count + columns - 1) / columns else 1
        val perRow = (count + rows - 1) / rows
        val size = style.dockIconSize().coerceAtMost(if (short || wrap) 48 else Int.MAX_VALUE)
        val spacing = if (small) 6.dp else 12.dp
        val slots = state.slots.take(count)
        val populated = !style.lockLayout || slots.any { byId[it] != null }
        Column(Modifier.fillMaxWidth().dockSurface(style, mask)
            .padding(horizontal = inset, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (style.search && style.searchAbove) {
                DockSearch(show, search)
                if (populated) Spacer(Modifier.height(spacing))
            }
            if (populated) CompositionLocalProvider(LocalAppearance provides style.copy(size = size)) {
                repeat(rows) { row ->
                    val start = row * perRow
                    val end = minOf(start + perRow, count)
                    val overflow = short && columns < count
                    val panel = if (overflow) Modifier.horizontalScroll(rememberScrollState()).width(48.dp * count)
                        else Modifier.fillMaxWidth((end - start).toFloat() / perRow)
                    Row(panel, verticalAlignment = Alignment.CenterVertically) {
                        for (index in start until end) {
                            val entry = byId[slots.getOrNull(index)]
                            val launch = rememberLauncher(entry, model)
                            val action = when {
                                entry != null -> Modifier.desktopGesture(drag, Held(entry.id), launch) { show(index) }
                                style.lockLayout -> Modifier
                                else -> Modifier.clickable { show(index) }
                            }
                            Box(Modifier.weight(1f).heightIn(min = 48.dp).then(action)
                                .padding(horizontal = if (small) 2.dp else 4.dp),
                                contentAlignment = Alignment.Center) {
                                if (entry != null) AppIcon(entry, model, entry.caption(state.edits))
                                else if (!style.lockLayout) {
                                    val colors = MaterialTheme.colorScheme
                                    Box(Modifier.iconTile(size).background(
                                        colors.surfaceContainerHigh.copy(.87f), style.iconShape()),
                                        contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Add, stringResource(R.string.pick, index + 1), tint = colors.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!style.search) {
                val colors = MaterialTheme.colorScheme
                IconButton(onClick = { show(ALL_APPS) }) {
                    Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.all_apps),
                        Modifier.background(colors.surfaceContainerHigh.copy(.95f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 2.dp), tint = colors.onSurface)
                }
            } else if (!style.searchAbove) {
                if (populated) Spacer(Modifier.height(spacing))
                DockSearch(show, search)
            }
        }
    }
}

@Composable
private fun DockSearch(show: (Int) -> Unit, search: () -> Unit) {
    val style = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val custom = style.searchColor?.asColor()
    val surface = custom ?: colors.surfaceContainerHigh.copy(.96f)
    val ink = custom?.readableText() ?: colors.onSurface
    val field = stringResource(R.string.search)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val canPin = !style.lockLayout && maxWidth >= 160.dp
        val canSuggest = maxWidth >= 326.dp
        val iconOnly = maxWidth < if (canPin) 232.dp else 184.dp
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 3.dp)
            .clip(CircleShape).background(surface).padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 50.dp).clickable(onClick = search)
                .padding(start = if (iconOnly) 0.dp else 12.dp),
                horizontalArrangement = if (iconOnly) Arrangement.Center else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, if (iconOnly) field else null, tint = ink)
                if (!iconOnly) {
                    Spacer(Modifier.width(10.dp))
                    Text(field, color = custom?.readableText() ?: colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (canSuggest) TerraCodeButton(ink)
            if (canPin) {
                IconButton(onClick = { show(ADD_HOME) }) {
                    Icon(Icons.Default.Add, stringResource(R.string.pin), tint = ink)
                }
            }
            FilledTonalIconButton(onClick = { show(ALL_APPS) }, colors = if (custom == null)
                IconButtonDefaults.filledTonalIconButtonColors() else
                IconButtonDefaults.filledTonalIconButtonColors(containerColor = ink, contentColor = custom)) {
                GridIcon(stringResource(R.string.all_apps))
            }
        }
    }
}

@Composable
private fun TerraCodeButton(ink: Color) {
    val tools = LocalTerraTools.current
    val light = ink.luminance() > .5f
    val fill = remember(light) {
        Brush.linearGradient(if (light)
            listOf(Color(0xFF77FCE5), Color(0xFF9AB7FF), Color(0xFFFFBDF4))
        else listOf(Color(0xFF00786C), Color(0xFF4648C0), Color(0xFFA22F9E)),
            start = Offset(8f, 9f), end = Offset(32f, 32f))
    }
    val star = remember {
        Path().apply {
            fun spark(x: Float, y: Float, r: Float) {
                val a = r * .26f
                moveTo(x, y - r)
                cubicTo(x + a, y - a, x + a, y - a, x + r, y)
                cubicTo(x + a, y + a, x + a, y + a, x, y + r)
                cubicTo(x - a, y + a, x - a, y + a, x - r, y)
                cubicTo(x - a, y - a, x - a, y - a, x, y - r)
                close()
            }
            spark(18f, 21.5f, 12f)
            spark(28f, 11f, 5f)
        }
    }
    IconButton(onClick = { tools(HomeAction.TERRACODE) }) {
        Canvas(Modifier.size(40.dp).semantics { contentDescription = "TerraCode" }) {
            drawCircle(ink.copy(alpha = .065f))
            scale(size.minDimension / 40f, pivot = Offset.Zero) { drawPath(star, fill) }
        }
    }
}

@Composable
internal fun GridIcon(description: String) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(20.dp).semantics { contentDescription = description }) {
        val step = size.width / 3
        repeat(9) { drawCircle(ink, step * .26f,
            Offset((it % 3 + .5f) * step, (it / 3 + .5f) * step)) }
    }
}
