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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
internal fun Glance(state: LauncherState, compact: Boolean, edit: () -> Unit, widgets: () -> Unit) {
    val context = LocalContext.current
    val style = LocalAppearance.current
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale, state.date, compact) {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (compact) "EEEMMMd" else "EEEEMMMMd")
        state.date.format(DateTimeFormatter.ofPattern(pattern, locale))
            .replaceFirstChar { it.titlecase(locale) }
    }
    var alarm by remember { mutableStateOf<AlarmManager.AlarmClockInfo?>(null) }
    LifecycleResumeEffect(state.date) {
        fun refresh() { alarm = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        ContextCompat.registerReceiver(context, receiver,
            IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    val system = style.backdrop == Backdrop.SYSTEM
    val ink = if (system) Color.White else style.backdrop.colors().ink
    val glass = if (system) Color.Black.copy(.45f) else Color.White.copy(.46f)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = if (compact) 2.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clip(style.panelShape())
            .background(if (system) glass else Color.Transparent)
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            val calendar = stringResource(R.string.calendar_today)
            Text(date, color = ink, fontSize = if (compact) 17.sp else 21.sp,
                fontWeight = FontWeight.Medium, lineHeight = 26.sp,
                maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClickLabel = calendar) {
                    context.open(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "content://com.android.calendar/time/" + System.currentTimeMillis())))
                })
            if (!compact) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                state.battery?.let { charge ->
                    val level = NumberFormat.getPercentInstance(locale).format(charge)
                    val label = stringResource(R.string.battery, level)
                    Row(Modifier.clickable { context.open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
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
                        Text(level, style = MaterialTheme.typography.bodyMedium, color = ink)
                    }
                }
                alarm?.let { info ->
                    val time = DateFormat.getTimeFormat(context).format(Date(info.triggerTime))
                    Spacer(Modifier.width(14.dp))
                    val label = stringResource(R.string.terrak_alarm, time)
                    Row(Modifier.clickable {
                        try { info.showIntent?.send() } catch (_: android.app.PendingIntent.CanceledException) {
                            context.notifyUser(R.string.failed)
                        }
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Notifications, label, tint = ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(time, style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.background(glass, CircleShape), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = widgets) {
                Icon(Icons.Default.Add, stringResource(R.string.widget_heading), tint = ink)
            }
            Box(Modifier.width(1.dp).height(18.dp).background(ink.copy(.2f)))
            IconButton(onClick = edit) {
                Icon(Icons.Default.Settings, stringResource(R.string.style), Modifier.size(21.dp), tint = ink)
            }
        }
    }
}

@Composable
internal fun PixelDock(state: LauncherState, byId: Map<String, AppEntry>, model: LauncherViewModel,
                       drag: DesktopDrag, show: (Int) -> Unit, search: () -> Unit) {
    val style = LocalAppearance.current
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val surface = colors.surfaceContainerHigh.copy(.96f)
    val mask = style.panelShape()
    BoxWithConstraints(Modifier.widthIn(max = 556.dp).fillMaxWidth()) {
        val small = maxWidth < 318.dp || maxHeight < 362.dp
        val count = style.dockCount
        val size = if (maxHeight < 362.dp) minOf(50, style.size) else style.size
        Column(Modifier.fillMaxWidth().clip(mask).dockSurface(style, mask)
            .padding(horizontal = if (small) 2.dp else 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                state.slots.take(count).forEachIndexed { index, id ->
                    val entry = byId[id]
                    val action = if (entry == null) Modifier.clickable { show(index) }
                        else Modifier.desktopGesture(drag, Held(entry.id),
                            { context.launchApp(entry, model) }, { show(index) })
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).then(action)
                        .padding(horizontal = if (small) 2.dp else 4.dp),
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.iconTile(size), contentAlignment = Alignment.Center) {
                            if (entry != null) AppIcon(entry, model, entry.label)
                            else Box(Modifier.fillMaxSize().background(surface.copy(.78f), style.iconShape()),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, stringResource(R.string.pick, index + 1), tint = colors.onSurface)
                            }
                        }
                    }
                }
            }
            if (style.search) {
                Spacer(Modifier.height(if (small) 6.dp else 14.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp).heightIn(min = 54.dp)
                    .clip(CircleShape).background(surface).padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 50.dp).clickable(onClick = search)
                        .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, null, tint = colors.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.search), color = colors.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge)
                    }
                    IconButton(onClick = { show(ADD_HOME) }) {
                        Icon(Icons.Default.Add, stringResource(R.string.pin), tint = colors.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { show(ALL_APPS) }) {
                        val all = stringResource(R.string.all_apps)
                        val ink = colors.onSecondaryContainer
                        Canvas(Modifier.size(20.dp).semantics { contentDescription = all }) {
                            val step = this.size.width / 3
                            repeat(9) { drawCircle(ink, step * .26f,
                                Offset((it % 3 + .5f) * step, (it / 3 + .5f) * step)) }
                        }
                    }
                }
            } else IconButton(onClick = { show(ALL_APPS) }, modifier = Modifier.height(40.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.all_apps),
                    tint = if (style.backdrop == Backdrop.SYSTEM || style.opacity > 50 && style.dock)
                        Color.White else style.backdrop.colors().ink)
            }
        }
    }
}
