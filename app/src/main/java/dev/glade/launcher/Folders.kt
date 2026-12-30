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
import androidx.compose.ui.window.Dialog

@Composable
internal fun FolderIcon(item: HomeItem, byId: Map<String, AppEntry>, model: LauncherViewModel, title: String? = null) {
    val style = LocalAppearance.current
    val size = style.size.dp
    Column(Modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer,
        style.iconShape()).padding(size * .13f)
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
internal fun FolderDialog(state: LauncherState, model: LauncherViewModel, cell: Int,
                          close: () -> Unit, add: () -> Unit) {
    val item = state.desktop.cells[cell]
    if (item == null || !item.folder) {
        LaunchedEffect(Unit) { close() }
        return
    }
    val byId = remember(state.apps) { state.apps.associateBy { it.id } }
    val title = item.title.ifBlank { stringResource(R.string.folder) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(item.title) }
    val style = LocalAppearance.current
    val context = LocalContext.current
    Dialog(onDismissRequest = close) {
        val scale = remember { Animatable(.86f) }
        LaunchedEffect(Unit) { scale.animateTo(1f, tween(style.motion.duration(200))) }
        Surface(Modifier.fillMaxWidth().graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }, shape = style.panelShape(), color = MaterialTheme.colorScheme.surfaceContainer) {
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
                        Text(title, Modifier.weight(1f).clickable { editing = true },
                            style = MaterialTheme.typography.titleLarge, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { editing = true }) {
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
                        Box(Modifier.animateItem()) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .combinedClickable(onClick = {
                                    if (entry == null) menu = true else {
                                        close()
                                        context.launchApp(entry, model)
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
                                DropdownMenuItem(text = { Text(stringResource(R.string.extract)) }, onClick = {
                                    menu = false
                                    val at = state.desktop.freeCell()
                                    if (at == null) context.notifyUser(R.string.no_space)
                                    else model.editDesktop { it.place(id, at) }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.remove_member)) }, onClick = {
                                    menu = false
                                    model.editDesktop { it.without(id) }
                                })
                            }
                        }
                    }
                }
                FilledTonalButton(onClick = add, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.add_to_folder))
                }
            }
        }
    }
}
