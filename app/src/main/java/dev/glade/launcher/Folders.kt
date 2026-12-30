package dev.glade.launcher

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.toSize

@Composable
internal fun FolderIcon(item: HomeItem, byId: Map<String, AppEntry>, model: LauncherViewModel, title: String? = null) {
    val style = LocalAppearance.current
    val size = style.size.dp
    val tint = style.folderColor?.asColor() ?: MaterialTheme.colorScheme.primaryContainer
    val mask = style.iconShape()
    val tile = if (style.glassFolders) Modifier.frostedPanel(tint.copy(.55f), mask)
        else Modifier.background(tint, mask)
    Column(Modifier.size(size).then(tile).padding(size * .13f)
        .clearAndSetSemantics { if (title != null) contentDescription = title },
        verticalArrangement = Arrangement.SpaceEvenly) {
        repeat(2) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                repeat(2) { column ->
                    val id = item.apps.getOrNull(row * 2 + column)
                    Box(Modifier.size(size * .33f)) {
                        byId[id]?.let { AppIcon(it, model, null) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolderLayer(state: LauncherState, model: LauncherViewModel, cell: Int,
                         close: () -> Unit, add: () -> Unit) {
    val style = LocalAppearance.current
    val current = state.desktop.cells[cell]?.takeIf { it.folder }
    var previous by remember { mutableStateOf<HomeItem?>(null) }
    if (current != null) SideEffect { previous = current }
    if (cell >= 0 && current == null) LaunchedEffect(cell) { close() }
    val scene = LocalScene.current
    val origin = scene.folderOrigin
    val pane = LocalSplit.current.apps
    AnimatedVisibility(visible = current != null,
        enter = EnterTransition.None, exit = ExitTransition.None) {
        val progress by transition.animateFloat(transitionSpec = {
            style.response(220, targetState == EnterExitState.Visible)
        }, label = "Folder") { if (it == EnterExitState.Visible) 1f else 0f }
        val visible = current ?: previous ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
                .background(Color.Black.copy(.34f))
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, onClick = close))
            Box(Modifier.fillMaxSize().pane(pane).safeDrawingPadding().imePadding()
                .padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                val frame = remember { Frame() }
                val panel = Modifier.widthIn(max = 434.dp).fillMaxWidth()
                    .onGloballyPositioned { frame.center = it.positionInRoot() + it.size.toSize().center }
                    .graphicsLayer {
                        val t = progress
                        alpha = (t * 1.8f).coerceIn(0f, 1f)
                        when (style.transition) {
                            Transition.FLUID -> {
                                val center = frame.center
                                val start = origin?.center ?: center
                                val from = ((origin?.width ?: 0f) / size.width.coerceAtLeast(1f)).coerceIn(.18f, .52f)
                                scaleX = from + (1f - from) * t
                                scaleY = scaleX
                                translationX = (start.x - center.x) * (1f - t)
                                translationY = (start.y - center.y) * (1f - t)
                            }
                            Transition.SLIDE -> translationY = (1f - t) * 90.dp.toPx()
                            Transition.FADE -> alpha = t.coerceIn(0f, 1f)
                        }
                    }
                FolderContents(visible, state, model, cell, close, add, panel)
            }
        }
    }
}

private class Frame { var center = Offset.Zero }
private class IconFrame { var coordinates: LayoutCoordinates? = null }

@Composable
private fun FolderContents(item: HomeItem, state: LauncherState, model: LauncherViewModel, cell: Int,
                           close: () -> Unit, add: () -> Unit, modifier: Modifier) {
    val byId = remember(state.apps) { state.apps.associateBy { it.id } }
    val title = item.title.ifBlank { stringResource(R.string.folder) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(item.title) }
    val style = LocalAppearance.current
    val context = LocalContext.current
    val tint = style.folderColor?.asColor() ?: MaterialTheme.colorScheme.surfaceContainer
    val shape = style.panelShape()
    val glass = if (style.glassFolders) Modifier.frostedPanel(tint.copy(.86f), shape) else Modifier
    Surface(modifier.then(glass), shape = shape, color = if (style.glassFolders) Color.Transparent else tint,
        contentColor = if (style.folderColor != null) tint.readableText() else MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.padding(16.dp)) {
            if (editing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(40) },
                        label = { Text(stringResource(R.string.folder_title)) },
                        modifier = Modifier.weight(1f), singleLine = true)
                    IconButton(onClick = {
                        model.editDesktop { it.rename(cell, name) }
                        editing = false
                    }) { Icon(Icons.Default.Check, stringResource(R.string.apply)) }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).clickable(enabled = !style.lockLayout) { editing = true },
                        style = MaterialTheme.typography.titleLarge, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (!style.lockLayout) IconButton(onClick = { editing = true }) {
                        Icon(Icons.Default.Edit, stringResource(R.string.rename))
                    }
                    IconButton(onClick = close) {
                        Icon(Icons.Default.Close, stringResource(R.string.close))
                    }
                }
            }
            LazyVerticalGrid(columns = GridCells.Fixed(style.folderColumns),
                modifier = Modifier.weight(1f, fill = false).heightIn(max = 410.dp),
                contentPadding = PaddingValues(vertical = 8.dp)) {
                items(item.apps, key = { it }) { id ->
                    val entry = byId[id]
                    val label = entry?.caption(state.edits) ?: id.substringBefore('/')
                    var menu by remember { mutableStateOf(false) }
                    val launch = rememberLauncher(entry, model)
                    val scene = LocalScene.current
                    val frame = remember { IconFrame() }
                    Box(if (style.motion == Motion.OFF) Modifier else Modifier.animateItem()) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .onGloballyPositioned { frame.coordinates = it }
                            .combinedClickable(onClick = {
                                if (entry == null) menu = true else {
                                    scene.mark(entry.id, frame.coordinates)
                                    launch()
                                    close()
                                }
                            }, onLongClick = { menu = true }).padding(vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            if (entry != null) AppIcon(entry, model, null)
                            else Icon(Icons.Default.AccountBox, null, Modifier.size(style.size.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium, fontSize = style.labelSize.sp)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (entry != null) IconEditAction(id) { menu = false }
                            if (!style.lockLayout) DropdownMenuItem(text = { Text(stringResource(R.string.extract)) }, onClick = {
                                menu = false
                                val at = state.desktop.freeCell()
                                if (at == null) context.notifyUser(R.string.no_space)
                                else model.editDesktop { it.place(id, at) }
                            })
                            if (!style.lockLayout) DropdownMenuItem(text = { Text(stringResource(R.string.remove_member)) }, onClick = {
                                menu = false
                                model.editDesktop { it.without(id) }
                            })
                        }
                    }
                }
            }
            if (!style.lockLayout) FilledTonalButton(onClick = add, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_to_folder))
            }
        }
    }
}
