@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.glade.launcher

import android.text.format.DateFormat
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.unit.Velocity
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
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
    show: (Int) -> Unit, search: () -> Unit, openFolder: (Int) -> Unit
) {
    val byId = remember(state.apps) { state.apps.associateBy { it.id } }
    val style = LocalAppearance.current
    val split = LocalSplit.current
    val context = LocalContext.current
    val bloom = style.backdrop.colors()
    val scroll = rememberScrollState()
    val infoScroll = rememberScrollState()
    val edge = with(LocalDensity.current) { 50.dp.toPx() }
    var options by remember { mutableStateOf(false) }
    val tools = LocalTerraTools.current
    val invoke by rememberUpdatedState<(HomeAction) -> Unit> { action ->
        when (action) {
            HomeAction.TERRACODE, HomeAction.CALCULATOR, HomeAction.NOTES -> tools(action)
            HomeAction.APPS -> show(ALL_APPS)
            HomeAction.SEARCH -> search()
            HomeAction.STYLE -> editStyle()
            HomeAction.WIDGETS -> pickWidget()
            HomeAction.SETTINGS -> context.open(Intent(Settings.ACTION_SETTINGS))
            HomeAction.NONE -> Unit
        }
    }
    val gesture by rememberUpdatedState<(Float) -> Unit> { dy ->
        if (!drag.moving && !options) {
            if (dy < -edge) invoke(HomeAction.APPS)
            else if (dy > edge) invoke(style.swipeDown)
        }
    }
    // A tall list of widgets keeps scrolling normally. Only the unused part
    // of a swipe at either end can trigger a home screen gesture.
    val overscroll = remember(drag) {
        object : NestedScrollConnection {
            var distance = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && !drag.moving) {
                    if (consumed.y != 0f || available.y * distance < 0f) distance = 0f
                    distance += available.y
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                gesture(distance)
                distance = 0f
                return Velocity.Zero
            }
        }
    }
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
    val press = Modifier.pointerInput(drag) {
        var dx = 0f
        detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
            if (dx > 62.dp.toPx() && !drag.moving && !options) invoke(HomeAction.TERRACODE)
        }) { _, delta -> dx += delta }
    }.pointerInput(drag, style.doubleTap) {
        detectTapGestures(onLongPress = { options = true },
            onDoubleTap = if (style.doubleTap == HomeAction.NONE) null else { _ -> invoke(style.doubleTap) })
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable fun Info(compact: Boolean, width: androidx.compose.ui.unit.Dp) {
        when (style.header) {
            Header.GLANCE -> Glance(state, compact, editStyle, pickWidget)
            Header.FLOWER -> if (compact) Glance(state, true, editStyle, pickWidget)
                else BloomHeader(state, bloom, editStyle, pickWidget)
            Header.DIGITAL -> ClockPanel(state, compact, editStyle, pickWidget)
            Header.HIDDEN -> Unit
        }
        val offsets = remember { mutableMapOf<Int, Int>() }
        LaunchedEffect(widgetAdded) {
            if (widgetAdded > 0) {
                withFrameNanos { }
                val panel = if (split.info == null) scroll else infoScroll
                offsets[widgetAdded]?.let { panel.animateScrollTo(it, tween(style.motion.duration(250))) }
            }
        }
        val twoAcross = width >= 576.dp
        var rowStart by remember { mutableIntStateOf(0) }
        FlowRow(Modifier.fillMaxWidth().onGloballyPositioned {
            rowStart = it.positionInParent().y.roundToInt()
        }, horizontalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2) {
            state.desktop.widgets.forEachIndexed { index, placed ->
                key(placed.id) {
                    val half = twoAcross && !placed.wide
                    val span = if (half) (width - 13.dp) / 2 else width
                    WidgetPanel(placed, index, state.desktop.widgets.size, widgets, model, twoAcross,
                        Modifier.width(span).onGloballyPositioned {
                            offsets[placed.id] = rowStart + it.positionInParent().y.roundToInt()
                        })
                }
            }
        }
    }

    val depth = LocalDepth.current
    Box(Modifier.fillMaxSize().depthLayer(depth, wallpaper = true).bloomBackdrop(style.backdrop, bloom))
    Box(Modifier.fillMaxSize().depthLayer(depth, wallpaper = false)
        .nestedScroll(overscroll).pointerInput(drag) {
            var distance = 0f
            detectVerticalDragGestures(onDragStart = { distance = 0f },
                onDragEnd = { gesture(distance) }) { _, delta -> distance += delta }
        }) {
        split.info?.let { info ->
            BoxWithConstraints(Modifier.fillMaxSize().pane(info).safeDrawingPadding()
                .padding(12.dp)) {
                val width = maxWidth
                val height = maxHeight
                val compact = height < 300.dp || maxWidth < 260.dp
                Column(Modifier.fillMaxWidth().verticalScroll(infoScroll).heightIn(min = height).then(press),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Info(compact, width)
                    if (state.desktop.widgets.isEmpty() && !compact) {
                        if (style.header == Header.GLANCE) {
                            // Leave room for the entire widget action above a tabletop hinge.
                            val face = (height - 210.dp).coerceIn(84.dp, 174.dp)
                            Spacer(Modifier.height(if (height < 400.dp) 14.dp else 32.dp))
                            BloomClock(Modifier.size(face),
                                bloom.light, bloom.dark, bloom.ink)
                        }
                        Spacer(Modifier.height(20.dp))
                        FilledTonalButton(onClick = pickWidget) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.widget_heading))
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxSize().pane(split.apps).safeDrawingPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).widthIn(max = 1040.dp).fillMaxWidth()
                .onGloballyPositioned { drag.viewport = it.boundsInRoot() }) {
                val compact = maxHeight < 320.dp || maxWidth < 260.dp
                val width = maxWidth
                val height = maxHeight
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = height).then(press),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (split.info == null) Info(compact, width)
                    Spacer(Modifier.height(if (compact) 4.dp else 12.dp))
                    DesktopGrid(state, model, drag, byId, show, openFolder)
                }
            }
            PixelDock(state, byId, model, drag, show, search)
        }
    }
    if (options) HomeOptions({ options = false }, editStyle, pickWidget, show, state.canUndo) {
        model.undoDesktop()
        context.notifyUser(R.string.undo_done)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeOptions(close: () -> Unit, style: () -> Unit, widget: () -> Unit,
                        show: (Int) -> Unit, canUndo: Boolean, undo: () -> Unit) {
    val tools = LocalTerraTools.current
    val locked = LocalAppearance.current.lockLayout
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.home_options), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
            DropdownMenuItem(text = { Text(stringResource(R.string.style)) },
                leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { close(); style() })
            DropdownMenuItem(text = { Text("TerraCode") },
                leadingIcon = { Icon(Icons.Default.Star, null) }, onClick = { close(); tools(HomeAction.TERRACODE) })
            if (!locked && canUndo) DropdownMenuItem(text = { Text(stringResource(R.string.undo_move)) },
                leadingIcon = { Icon(Icons.Default.Refresh, null) }, onClick = { close(); undo() })
            if (!locked) DropdownMenuItem(text = { Text(stringResource(R.string.widget_heading)) },
                leadingIcon = { Icon(Icons.Default.AddCircle, null) }, onClick = { close(); widget() })
            if (!locked) DropdownMenuItem(text = { Text(stringResource(R.string.pin)) },
                leadingIcon = { Icon(Icons.Default.Add, null) }, onClick = { close(); show(ADD_HOME) })
        }
    }
}

@Composable
private fun BloomHeader(state: LauncherState, colors: BloomColors, editStyle: () -> Unit, pickWidget: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale, state.date) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEMMMd")
        state.date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    val wallpaper = LocalAppearance.current.backdrop == Backdrop.SYSTEM
    val buttons = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = colors.light.copy(alpha = .92f), contentColor = colors.ink)
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 432.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            val face = Modifier.weight(1f, fill = false).sizeIn(maxWidth = 154.dp).aspectRatio(1f)
            BloomClock(face, colors.light, colors.dark, colors.ink)
            if (LocalAppearance.current.showBattery) BloomBattery(state.battery, face, colors.light, colors.dark, colors.ink)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = editStyle, colors = buttons) {
                    Icon(Icons.Default.Settings, stringResource(R.string.style))
                }
                FilledTonalIconButton(onClick = pickWidget, colors = buttons) {
                    Icon(Icons.Default.AddCircle, stringResource(R.string.widget_heading))
                }
            }
        }
        Text(date, Modifier.padding(top = 5.dp).background(colors.light.copy(alpha = if (wallpaper) .94f else .70f),
            CircleShape).padding(horizontal = 14.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelLarge, color = colors.ink, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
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
                    if (LocalAppearance.current.showBattery) state.battery?.let {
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
                        model: LauncherViewModel, twoAcross: Boolean, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    val id = placed.id
    val height by animateDpAsState(placed.height.dp, tween(LocalAppearance.current.motion.duration(220)), label = "Widget height")
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(top = 12.dp).clip(LocalAppearance.current.panelShape())
        .background(scheme.surfaceContainer.copy(alpha = .92f))) {
        HostedWidget(widgets, id, Modifier.fillMaxWidth().height(height))
        if (!LocalAppearance.current.lockLayout) Box(Modifier.align(Alignment.TopEnd)) {
            FilledTonalIconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, stringResource(R.string.edit_widget))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                fun change(transform: (Desktop) -> Desktop) {
                    menu = false
                    model.editDesktop(change = transform)
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.taller)) },
                    enabled = placed.height < 400, onClick = { change { it.resize(id, placed.height + 48) } })
                DropdownMenuItem(text = { Text(stringResource(R.string.shorter)) },
                    enabled = placed.height > 96, onClick = { change { it.resize(id, placed.height - 48) } })
                if (twoAcross) {
                    DropdownMenuItem(text = { Text(stringResource(if (placed.wide) R.string.widget_half
                        else R.string.widget_full)) }, onClick = { change { it.setWide(id, !placed.wide) } })
                }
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
    val tinted = style.backdrop != Backdrop.SYSTEM
    val labelInk = style.labelColor?.asColor() ?: if (tinted) style.backdrop.colors().ink else Color.White
    val highlight = labelInk.readableText()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = if (style.boldLabels) FontWeight.Bold else FontWeight.Normal,
        shadow = Shadow(highlight.copy(alpha = .72f), Offset.Zero, 3f)
    )
    val context = LocalContext.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fitted = style.fitted(maxWidth.value.toInt())
        val columns = fitted.columns
        val rows = maxOf(3, (home.cells.keys.maxOrNull() ?: 0) / columns + 1 +
            if (drag.moving && home.cells.isNotEmpty()) 1 else 0)
            .coerceAtMost(ceil(MAX_CELLS / columns.toDouble()).toInt())
        val rowHeight = with(density) {
            (fitted.size.dp + style.rowGap.dp + if (style.labels)
                maxOf(34.dp, (style.labelSize + 4).sp.toDp() + 14.dp) else 16.dp).roundToPx()
        }
        val step = constraints.maxWidth.toFloat() / columns
        val tileWidth = maxWidth / columns
        fun position(i: Int) = IntOffset((i % columns * step).roundToInt(), i / columns * rowHeight)
        val tileHeight = with(density) { rowHeight.toDp() }
        val hover = drag.target
        Box(Modifier.fillMaxWidth().height(tileHeight * rows).onGloballyPositioned {
            drag.grid = DropGrid(it.positionInRoot(), it.size.width, rowHeight, columns, rows)
        }) {
            if (!style.lockLayout && home.cells.isEmpty() && !drag.moving && home.widgets.isEmpty()) {
                FilledTonalButton(onClick = { show(ADD_HOME) },
                    modifier = Modifier.align(if (LocalSplit.current.info != null) Alignment.TopCenter
                        else Alignment.BottomCenter).padding(vertical = 12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.surface.copy(.76f), contentColor = scheme.onSurface)) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_apps))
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
                val pos by animateIntOffsetAsState(position(cell), tween(style.motion.duration(245)), label = "Shortcut")
                val scale by animateFloatAsState(when {
                    drag.held?.source == cell -> .78f
                    hover == cell -> 1.12f
                    else -> 1f
                }, tween(style.motion.duration(145)), label = "Drop")
                var menu by remember { mutableStateOf(false) }
                val entry = byId[item.key]
                val launch = rememberLauncher(entry, model)
                val title = if (item.folder) item.title.ifBlank { stringResource(R.string.folder) }
                    else entry?.caption(state.edits) ?: item.key.substringBefore('/')
                Box(Modifier.offset { pos }.size(tileWidth, tileHeight).graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (drag.held?.source == cell) .5f else 1f
                }) {
                    Column(Modifier.fillMaxSize()
                        .desktopGesture(drag, Held(item.key, cell, item.folder), click = {
                            if (item.folder) openFolder(cell)
                            else if (entry != null) launch()
                            else menu = true
                        }, menu = {
                            if (style.lockLayout && item.folder) context.notifyUser(R.string.home_locked)
                            else menu = true
                        }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        CompositionLocalProvider(LocalAppearance provides fitted) {
                            if (item.folder) FolderIcon(item, byId, model, title)
                            else if (entry != null) Box(Modifier.heightIn(max = (fitted.size + 8).dp)) {
                                AppIcon(entry, model, if (style.labels) null else title)
                            }
                            else Icon(Icons.Default.AccountBox, title, Modifier.size(fitted.size.dp))
                        }
                        if (style.labels) {
                            Spacer(Modifier.height(4.dp))
                            Text(title, Modifier.padding(horizontal = 1.dp)
                                .then(if (style.labelPills) Modifier.background(highlight.copy(
                                    alpha = if (tinted) .42f else .62f), CircleShape)
                                    .padding(horizontal = 4.dp, vertical = 1.dp) else Modifier),
                                color = labelInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = labelStyle, fontSize = style.labelSize.sp, lineHeight = (style.labelSize + 4).sp)
                        }
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (!item.folder && entry != null) IconEditAction(entry.id) { menu = false }
                        if (!style.lockLayout && item.folder) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.edit_folder)) }, onClick = {
                                menu = false
                                openFolder(cell)
                            })
                        }
                        if (!style.lockLayout) DropdownMenuItem(text = { Text(stringResource(
                            if (item.folder) R.string.add_to_folder else R.string.make_folder)) }, onClick = {
                            menu = false
                            show(addToFolder(cell))
                        })
                        if (!style.lockLayout) DropdownMenuItem(text = { Text(stringResource(R.string.unpin)) }, onClick = {
                            menu = false
                            model.editDesktop { it.copy(cells = it.cells - cell) }
                        })
                    }
                }
            }
        }
    }
}
