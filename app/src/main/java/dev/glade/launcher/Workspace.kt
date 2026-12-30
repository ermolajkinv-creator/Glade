@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.glade.launcher

import android.text.format.DateFormat
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.isActive

@Composable
internal fun Workspace(
    state: LauncherState, model: LauncherViewModel, drag: DesktopDrag, widgets: WidgetController,
    widgetAdded: Int, editStyle: () -> Unit, pickWidget: () -> Unit,
    show: (Int) -> Unit, openFolder: (Int) -> Unit
) {
    val byId = remember(state.apps) { state.apps.associateBy { it.id } }
    val scroll = rememberScrollState()
    val latestShow by rememberUpdatedState(show)
    val latestStyle by rememberUpdatedState(editStyle)
    val style = LocalAppearance.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current
    val edge = with(density) { 50.dp.toPx() }
    LaunchedEffect(drag.moving) {
        if (!drag.moving) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { }
            val y = drag.point.y
            val area = drag.viewport
            when {
                y < area.top + edge -> scroll.scrollBy(-edge * .12f)
                y > area.bottom - edge -> scroll.scrollBy(edge * .12f)
            }
        }
    }
    Column(
        Modifier.fillMaxSize().pointerInput(drag) {
            var distance = 0f
            detectVerticalDragGestures(onDragStart = { distance = 0f },
                onDragEnd = { if (!drag.moving && distance < -48.dp.toPx()) latestShow(ALL_APPS) }
            ) { _, delta -> distance += delta }
        }.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth()
            .onGloballyPositioned { drag.viewport = it.boundsInRoot() }) {
            val compact = maxHeight < 320.dp
            val height = maxHeight
            val widgetOffsets = remember { mutableMapOf<Int, Int>() }
            LaunchedEffect(widgetAdded) {
                if (widgetAdded > 0) {
                    withFrameNanos { }
                    widgetOffsets[widgetAdded]?.let { scroll.animateScrollTo(it) }
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = height)
                .pointerInput(Unit) { detectTapGestures(onLongPress = { latestStyle() }) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                ClockPanel(state, compact, editStyle, pickWidget)
                state.desktop.widgets.forEachIndexed { index, placed ->
                    key(placed.id) {
                        WidgetPanel(placed, index, state.desktop.widgets.size, widgets, model,
                            Modifier.onGloballyPositioned {
                                widgetOffsets[placed.id] = it.positionInParent().y.roundToInt()
                            })
                    }
                }
                Spacer(Modifier.height(12.dp))
                DesktopGrid(state, model, drag, byId, show, openFolder)
            }
        }
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { show(ALL_APPS) }) {
                Icon(Icons.Default.KeyboardArrowUp, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.all_apps), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalIconButton(onClick = { show(ADD_HOME) }) {
                Icon(Icons.Default.Add, stringResource(R.string.pin))
            }
        }
        Surface(shape = style.panelShape(), color = if (style.dock)
            scheme.surfaceContainer.copy(alpha = .94f) else Color.Transparent,
            contentColor = scheme.onSurface) {
            Row(Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(10.dp)) {
                state.slots.forEachIndexed { index, id ->
                    val entry = byId[id]
                    val action = if (entry == null) Modifier.clickable { show(index) }
                        else Modifier.desktopGesture(drag, Held(entry.id),
                            { context.launchApp(entry) }, { show(index) })
                    Box(Modifier.weight(1f).height(64.dp).then(action),
                        contentAlignment = Alignment.Center) {
                        if (entry != null) AppIcon(entry, model, entry.label)
                        else Icon(Icons.Default.Add, stringResource(R.string.pick, index + 1),
                            Modifier.background(scheme.primaryContainer, style.iconShape()).padding(12.dp),
                            tint = scheme.onPrimaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockPanel(state: LauncherState, compact: Boolean, editStyle: () -> Unit, pickWidget: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale, state.date) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEMMMd")
        state.date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    val scheme = MaterialTheme.colorScheme
    val clockColor = scheme.onSurface.toArgb()
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Surface(Modifier.weight(1f, fill = false).animateContentSize(),
            shape = LocalAppearance.current.panelShape(),
            color = scheme.surfaceContainer.copy(alpha = .94f), contentColor = scheme.onSurface) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = if (compact) 7.dp else 15.dp)) {
                AndroidView(factory = {
                    android.widget.TextClock(it).apply {
                        format12Hour = "h:mm a"
                        format24Hour = "HH:mm"
                        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                        maxLines = 1
                        setHorizontallyScrolling(false)
                        setAutoSizeTextTypeUniformWithConfiguration(16, 50, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                    }
                }, modifier = Modifier.width(210.dp).height(if (compact) 38.dp else 64.dp),
                    update = { it.setTextColor(clockColor) })
                if (!compact) {
                    Text(date, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    state.battery?.let {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LinearProgressIndicator(progress = { it }, modifier = Modifier.width(48.dp),
                                color = scheme.primary, trackColor = scheme.primaryContainer)
                            Text(stringResource(R.string.battery, NumberFormat.getPercentInstance(locale).format(it)),
                                style = MaterialTheme.typography.labelLarge, color = scheme.primary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalIconButton(onClick = editStyle, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Settings, stringResource(R.string.style))
            }
            FilledTonalIconButton(onClick = pickWidget, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.AddCircle, stringResource(R.string.widget_heading))
            }
        }
    }
}

@Composable
private fun WidgetPanel(placed: PlacedWidget, index: Int, count: Int, widgets: WidgetController,
                        model: LauncherViewModel, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    val id = placed.id
    val height by animateDpAsState(placed.height.dp, spring(.94f, 450f), label = "Widget height")
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(top = 12.dp).clip(LocalAppearance.current.panelShape())
        .background(scheme.surfaceContainer.copy(alpha = .92f))) {
        HostedWidget(widgets, id, Modifier.fillMaxWidth().height(height))
        Box(Modifier.align(Alignment.TopEnd)) {
            FilledTonalIconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, stringResource(R.string.edit_widget))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                fun change(transform: (Desktop) -> Desktop) {
                    menu = false
                    model.editDesktop(transform)
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.taller)) },
                    enabled = placed.height < 400, onClick = { change { it.resize(id, placed.height + 48) } })
                DropdownMenuItem(text = { Text(stringResource(R.string.shorter)) },
                    enabled = placed.height > 96, onClick = { change { it.resize(id, placed.height - 48) } })
                if (count > 1) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.higher)) }, enabled = index > 0,
                        onClick = { change { it.moveWidget(id, -1) } })
                    DropdownMenuItem(text = { Text(stringResource(R.string.lower)) }, enabled = index + 1 < count,
                        onClick = { change { it.moveWidget(id, 1) } })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.remove_widget), color = scheme.error) },
                    onClick = {
                        change { it.copy(widgets = it.widgets - placed) }
                        widgets.remove(id)
                    })
            }
        }
    }
}

@Composable
private fun DesktopGrid(state: LauncherState, model: LauncherViewModel, drag: DesktopDrag,
                        byId: Map<String, AppEntry>, show: (Int) -> Unit, openFolder: (Int) -> Unit) {
    val style = LocalAppearance.current
    val scheme = MaterialTheme.colorScheme
    val home = state.desktop
    val context = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = style.grid(maxWidth.value.toInt()).coerceAtMost(6)
        val rows = maxOf(3, (home.cells.keys.maxOrNull() ?: 0) / columns + 1 +
            if (drag.moving && home.cells.isNotEmpty()) 1 else 0)
            .coerceAtMost(ceil(MAX_CELLS / columns.toDouble()).toInt())
        val rowHeight = with(density) {
            (style.size.dp + if (style.labels) 44.dp else 24.dp).roundToPx()
        }
        val step = constraints.maxWidth.toFloat() / columns
        val tileWidth = maxWidth / columns
        fun position(i: Int) = IntOffset((i % columns * step).roundToInt(), i / columns * rowHeight)
        val tileHeight = with(density) { rowHeight.toDp() }
        val hover = drag.target
        Box(Modifier.fillMaxWidth().height(tileHeight * rows).onGloballyPositioned {
            drag.grid = DropGrid(it.positionInRoot(), it.size.width, rowHeight, columns, rows)
        }) {
            if (home.cells.isEmpty() && !drag.moving && home.widgets.isEmpty()) {
                Surface(onClick = { show(ADD_HOME) },
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 4.dp),
                    color = scheme.surfaceContainer.copy(alpha = .92f),
                    shape = style.panelShape()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, null, tint = scheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.add_apps), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.drag_tip), style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (drag.moving) {
                for (i in 0 until minOf(MAX_CELLS, rows * columns)) {
                    Box(Modifier.offset { position(i) }.size(tileWidth, tileHeight).padding(5.dp)
                        .background(if (i == hover) scheme.primaryContainer.copy(alpha = .88f)
                            else scheme.surface.copy(alpha = .29f), RoundedCornerShape(22.dp)))
                }
            }
            for ((cell, item) in home.cells) key(item.key) {
                val pos by animateIntOffsetAsState(position(cell), spring(.80f, 480f), label = "Shortcut")
                val scale by animateFloatAsState(when {
                    drag.held?.source == cell -> .78f
                    hover == cell -> 1.12f
                    else -> 1f
                }, spring(.8f, 520f), label = "Drop")
                var menu by remember { mutableStateOf(false) }
                val entry = byId[item.key]
                val title = if (item.folder) item.title.ifBlank { stringResource(R.string.folder) }
                    else entry?.label ?: item.key.substringBefore('/')
                Box(Modifier.offset { pos }.size(tileWidth, tileHeight).graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (drag.held?.source == cell) .5f else 1f
                }) {
                    Column(Modifier.fillMaxSize()
                        .desktopGesture(drag, Held(item.key, cell, item.folder), click = {
                            if (item.folder) openFolder(cell)
                            else if (entry != null) context.launchApp(entry)
                            else menu = true
                        }, menu = { menu = true }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        if (item.folder) FolderIcon(item, byId, model, title)
                        else if (entry != null) AppIcon(entry, model, if (style.labels) null else title)
                        else Icon(Icons.Default.AccountBox, title, Modifier.size(style.size.dp))
                        if (style.labels) {
                            Spacer(Modifier.height(4.dp))
                            Text(title, Modifier.padding(horizontal = 1.dp)
                                .background(Color.Black.copy(alpha = .54f), CircleShape)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (item.folder) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.edit_folder)) }, onClick = {
                                menu = false
                                openFolder(cell)
                            })
                        }
                        DropdownMenuItem(text = { Text(stringResource(
                            if (item.folder) R.string.add_to_folder else R.string.make_folder)) }, onClick = {
                            menu = false
                            show(addToFolder(cell))
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.unpin)) }, onClick = {
                            menu = false
                            model.editDesktop { it.copy(cells = it.cells - cell) }
                        })
                    }
                }
            }
        }
    }
}
