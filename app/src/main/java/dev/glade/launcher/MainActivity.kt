package dev.glade.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal const val ALL_APPS = -1
internal const val ADD_HOME = -2
// Positive values select a dock slot. Extra negative values identify a folder cell.
internal fun addToFolder(cell: Int) = -3 - cell

class MainActivity : ComponentActivity() {
    private val model by viewModels<LauncherViewModel>()
    private var isHome by mutableStateOf(false)
    private var styling by mutableStateOf(false)
    private var picking by mutableStateOf(false)
    private var drawer by mutableStateOf(false)
    private var searching by mutableStateOf(false)
    private var slot by mutableIntStateOf(ALL_APPS)
    private var folder by mutableIntStateOf(-1)
    private var reset by mutableIntStateOf(0)
    private var widgetAdded by mutableIntStateOf(0)
    private val widgets = WidgetController(this) { id ->
        model.editDesktop { it.addWidget(id) }.also { success ->
            if (success) widgetAdded = id
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.start()
    }

    override fun onStop() {
        widgets.stop()
        super.onStop()
    }

    @Suppress("DEPRECATION")
    @Deprecated("AppWidgetHost uses the platform configuration result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgets.handleResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isHome = intent.hasCategory(Intent.CATEGORY_HOME)
        enableEdgeToEdge()
        drawer = savedInstanceState?.getBoolean("drawer") ?: false
        searching = savedInstanceState?.getBoolean("searching") ?: false
        slot = savedInstanceState?.getInt("slot", ALL_APPS) ?: ALL_APPS
        styling = savedInstanceState?.getBoolean("styling") ?: false
        picking = savedInstanceState?.getBoolean("picking") ?: false
        folder = savedInstanceState?.getInt("folder", -1) ?: -1
        setContent {
            val base by model.state.collectAsStateWithLifecycle()
            var editor by rememberSaveable(reset) { mutableStateOf<String?>(null) }
            var tool by rememberSaveable(reset) { mutableStateOf<HomeAction?>(null) }
            val scene = remember { MotionScene() }
            GladeTheme(base.appearance) {
                FoldWindow(this@MainActivity, base.appearance) {
                    CompositionLocalProvider(LocalEdits provides base.edits, LocalEditIcon provides { editor = it },
                        LocalScene provides scene, LocalTerraTools provides { tool = it }) {
                        Home(base, tool != null)
                        tool?.let { TerraPanel(it, base, model) { tool = null } }
                        val selected = editor
                        if (selected != null) {
                            val entry = base.apps.find { it.id == selected }
                            if (entry != null) IconEditor(entry, model) { editor = null }
                            else if (!base.loading) LaunchedEffect(selected) { editor = null }
                        }
                        LaunchHost(scene)
                    }
                }
            }
        }
    }

    @Composable
    private fun Home(base: LauncherState, assistant: Boolean) {
        val inner = LocalInner.current
        val state = if (inner) base.copy(desktop = base.expanded) else base
        SideEffect { model.display(inner) }
        var previous by rememberSaveable { mutableStateOf(inner) }
        val areas = LocalSplit.current
        val drag = remember(reset) { DesktopDrag() }
        val focus = LocalFocusManager.current
        var concealed by remember { mutableStateOf(false) }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(drag.moving) {
            if (drag.moving) {
                if (drawer) concealed = true
                focus.clearFocus()
                keyboard?.hide()
            }
        }
        fun show(target: Int) {
            if (target != ALL_APPS && state.appearance.lockLayout) {
                notifyUser(R.string.home_locked)
                return
            }
            searching = false
            slot = target
            concealed = false
            drawer = true
        }
        fun add(entry: AppEntry, group: Int? = null) {
            val home = state.desktop
            when {
                group != null && group in home.cells -> {
                    if (!model.editDesktop { it.place(entry.id, group) }) notifyUser(R.string.already_here)
                    else folder = group
                }
                home.indexOf(entry.id) != null -> notifyUser(R.string.already_here)
                home.freeCell() == null -> notifyUser(R.string.no_space)
                else -> model.editDesktop { it.place(entry.id, home.freeCell()!!) }
            }
            drawer = false
        }
        drag.onDrop = { held, target ->
            if (target != null) {
                model.editDesktop { it.place(held.key, target, held.folder) }
            } else if (held.source == null && state.desktop.indexOf(held.key) == null) {
                val vacant = state.desktop.freeCell()
                if (vacant == null) notifyUser(R.string.no_space)
                else model.editDesktop { it.place(held.key, vacant) }
            }
            if (drawer) concealed = true
            drawer = false
        }
        drag.onCancel = { concealed = false }
        // Remap an open folder by its contents. A saved cell number alone could
        // open a different folder (or place an app into it) after unfolding.
        fun moveCell(at: Int): Int {
            if (previous == inner || at < 0) return at
            val old = if (previous) base.expanded else base.desktop
            return old.cells[at]?.let { state.desktop.indexOf(it.key) } ?: -1
        }
        val activeFolder = moveCell(folder)
        val addCell = if (slot <= -3) moveCell(-3 - slot) else -1
        val activeSlot = if (slot > -3) slot else if (addCell >= 0) addToFolder(addCell) else ALL_APPS
        SideEffect {
            if (previous != inner) {
                folder = activeFolder
                if (slot <= -3 && addCell < 0) drawer = false
                slot = activeSlot
                previous = inner
            }
        }
        LaunchedEffect(inner, areas) {
            if (drag.moving) drag.cancel()
        }
        BackHandler(enabled = isHome || drawer || drag.moving || activeFolder >= 0) {
            when {
                drag.moving -> drag.cancel()
                activeFolder >= 0 -> folder = -1
                else -> drawer = false
            }
        }
        val style = state.appearance
        val launch = launchHandler(model)
        SceneLayers((drawer && !concealed) || assistant, activeFolder >= 0) {
            Workspace(state, model, drag, widgets, widgetAdded,
                editStyle = { styling = true }, pickWidget = {
                    if (style.lockLayout) notifyUser(R.string.home_locked) else picking = true
                }, show = ::show, search = { show(ALL_APPS); searching = true }, openFolder = { folder = it })
        }
        // Keep the initiating pointer target mounted until the gesture ends.
        // A second Dialog window would cancel the pointer as the drawer closes.
        if (areas.info != null && drawer && !concealed) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(.14f))
                .clickable { drawer = false })
        }
        AnimatedVisibility(
            visible = drawer,
            modifier = Modifier.fillMaxSize().pane(areas.apps)
                .graphicsLayer { alpha = if (concealed) 0f else 1f },
            enter = style.drawerEnter(), exit = style.drawerExit()
        ) {
            Drawer(state, model, drag, activeSlot, searching, dismiss = { drawer = false },
                pin = { add(it) }) { entry ->
                when {
                    activeSlot >= 0 -> model.setFavorite(activeSlot, entry)
                    entry == null -> Unit
                    activeSlot == ALL_APPS -> launch(entry)
                    activeSlot == ADD_HOME -> add(entry)
                    else -> add(entry, addCell)
                }
                drawer = false
            }
        }
        DragPreview(drag, state, model)
        when {
            styling -> StyleSheet(state, model) { styling = false }
            picking -> WidgetPicker(widgets) { picking = false }
            else -> FolderLayer(state, model, activeFolder, close = { folder = -1 },
                add = { show(addToFolder(activeFolder)); folder = -1 })
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("drawer", drawer)
        outState.putBoolean("styling", styling)
        outState.putBoolean("picking", picking)
        outState.putBoolean("searching", searching)
        outState.putInt("slot", slot)
        outState.putInt("folder", folder)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isHome = intent.hasCategory(Intent.CATEGORY_HOME)
        drawer = false
        styling = false
        picking = false
        folder = -1
        reset++
    }
}

internal fun Context.notifyUser(label: Int) = Toast.makeText(this, label, Toast.LENGTH_SHORT).show()

internal fun Motion.duration(ms: Int) = when (this) {
    Motion.OFF -> 0
    Motion.FAST -> ms / 2
    Motion.STANDARD -> ms
}

internal fun Context.open(intent: Intent, options: Bundle? = null): Boolean {
    try {
        startActivity(intent, options)
        return true
    } catch (_: android.content.ActivityNotFoundException) {
        notifyUser(R.string.failed)
    } catch (_: SecurityException) {
        notifyUser(R.string.failed)
    }
    return false
}

// Clamp to the shorter side of the available cell. Using size() alone can
// stretch square artwork in the dock, small folders, and the settings preview.
internal fun Modifier.iconTile(dp: Int) = sizeIn(maxWidth = dp.dp, maxHeight = dp.dp).aspectRatio(1f)

@Composable
internal fun AppIcon(entry: AppEntry, model: LauncherViewModel, description: String?, registerLaunch: Boolean = true) {
    val style = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val edit = LocalEdits.current[entry.id]
    val dark = LocalDarkTheme.current
    val paint = remember(entry.id, style, edit, colors, dark) {
        style.tileColors(entry.id, edit,
            Duotone(colors.onPrimaryContainer.toArgb(), colors.primaryContainer.toArgb()), dark)
    }
    val ink = paint?.ink
    val paper = paint?.paper ?: 0
    // Three cached resolutions keep the size slider from triggering a redraw at every step.
    val rasterDp = when {
        style.size <= 56 -> 56
        style.size <= DEFAULT_ICON_DP -> DEFAULT_ICON_DP
        else -> MAX_ICON_DP
    }
    // Keep the previous raster visible while the replacement is tinted on the worker.
    key(entry.id) {
        val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, entry, paint, rasterDp) {
            value = model.icon(entry, ink, paper, rasterDp)
        }
        val icon = bitmap
        val mask = edit?.shape?.let { style.copy(shape = it) } ?: style
        val side = style.size * (edit?.scale ?: 100) / 100
        val shape = mask.iconShape()
        val anchor = if (registerLaunch) LocalScene.current.anchors.register(entry.id, icon) else Modifier
        val tile = Modifier.iconTile(side).then(anchor).clip(shape).then(
            if (style.glassIcons) Modifier.border(1.dp, Color.White.copy(.46f), shape).drawWithCache {
                val reflection = Brush.linearGradient(
                    0f to Color.White.copy(.43f), .45f to Color.White.copy(.12f),
                    .46f to Color.Transparent, .84f to Color.Black.copy(.13f), 1f to Color.White.copy(.25f))
                onDrawWithContent { drawContent(); drawRect(reflection) }
            }
            else if (ink == null || style.backdrop == Backdrop.SYSTEM) Modifier
            else Modifier.drawWithCache {
                val gloss = Brush.verticalGradient(listOf(
                    Color.White.copy(alpha = .14f), Color.Transparent, Color.Black.copy(alpha = .10f)))
                onDrawWithContent { drawContent(); drawRect(gloss) }
            }
        )
        if (icon == null) Icon(Icons.Default.AccountBox, description, tile)
        else Image(icon, description, tile)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Drawer(
    state: LauncherState,
    model: LauncherViewModel,
    drag: DesktopDrag,
    slot: Int,
    searching: Boolean,
    dismiss: () -> Unit,
    pin: (AppEntry) -> Unit,
    select: (AppEntry?) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val ordered = remember(state.apps, state.edits) {
        if (state.edits.isEmpty()) state.apps else state.apps.sortedWith(
            compareBy(java.text.Collator.getInstance()) { it.caption(state.edits) })
    }
    val results = remember(query, ordered) {
        ordered.matching(query) { it.label + "\n" + it.caption(state.edits) }
    }
    val style = LocalAppearance.current
    val grid = rememberLazyGridState()
    val suggested = remember(state.apps, state.recent) {
        state.recent.mapNotNull { id -> state.apps.find { it.id == id } }
    }
    val request = remember { FocusRequester() }
    LaunchedEffect(searching) { if (searching) request.requestFocus() }
    LaunchedEffect(query) { grid.scrollToItem(0) }
    val scheme = MaterialTheme.colorScheme
    val surface = style.drawerColor?.asColor() ?: scheme.surfaceContainer
    val content = if (style.drawerColor == null) scheme.onSurface else surface.readableText()
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    DrawerSheet(surface, content, dismiss) {
        if (slot != ALL_APPS) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val title = when {
                    slot >= 0 -> stringResource(R.string.pick, slot + 1)
                    slot == ADD_HOME -> stringResource(R.string.pin)
                    else -> stringResource(R.string.add_to_folder)
                }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (slot >= 0 && state.slots[slot] != null) {
                    TextButton(onClick = { select(null) }) { Text(stringResource(R.string.remove)) }
                }
            }
        }
        if (state.failed) TextButton(onClick = model::refresh) { Text(stringResource(R.string.retry)) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val tiles = style.copy(drawerList = false).fitted(maxWidth.value.toInt(), drawer = true)
            val fitted = if (style.drawerList) style.copy(columns = 1, size = 48) else tiles
            val hasRecent = slot == ALL_APPS && query.isBlank() && style.suggestions &&
                suggested.isNotEmpty() && !typing
            val pinned = hasRecent && maxHeight >= (tiles.size + 180).dp
            val titleColor = if (style.drawerColor == null) scheme.primary else content
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        state.loading && state.apps.isEmpty() -> CircularProgressIndicator()
                        results.isEmpty() && !state.failed -> Text(stringResource(R.string.empty))
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(fitted.columns), state = grid,
                            modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp,
                                if (query.isBlank()) Alignment.Top else Alignment.Bottom)
                        ) {
                            // A short landscape pane needs all of its height to scroll.
                            if (hasRecent && !pinned) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Text(stringResource(R.string.recent), Modifier.padding(start = 8.dp),
                                        style = MaterialTheme.typography.labelLarge, color = titleColor)
                                }
                                items(suggested.take(if (style.drawerList) 3 else fitted.columns),
                                    key = { "recent-" + it.id }) { entry ->
                                    AppCell(entry, model, drag, fitted, Modifier, pin = { pin(entry) }) { select(entry) }
                                }
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    HorizontalDivider(Modifier.padding(horizontal = 8.dp))
                                }
                            }
                            items(results, key = { it.id }) { entry ->
                                AppCell(entry, model, drag, fitted,
                                    modifier = if (style.motion == Motion.OFF) Modifier else Modifier.animateItem(),
                                    pin = { pin(entry) }) { select(entry) }
                            }
                        }
                    }
                }
                if (pinned) {
                    HorizontalDivider(Modifier.padding(horizontal = 8.dp))
                    Text(stringResource(R.string.recent), Modifier.padding(start = 8.dp, top = 8.dp),
                        style = MaterialTheme.typography.labelLarge, color = titleColor)
                    Row(Modifier.fillMaxWidth()) {
                        suggested.take(tiles.columns).forEach { entry ->
                            key(entry.id) {
                                AppCell(entry, model, drag, tiles, Modifier.weight(1f),
                                    pin = { pin(entry) }) { select(entry) }
                            }
                        }
                        if (suggested.size < tiles.columns) Spacer(Modifier.weight((tiles.columns - suggested.size).toFloat()))
                    }
                }
            }
        }
        val focus = LocalFocusManager.current
        val searchLabel = stringResource(R.string.search)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchBar(
                inputField = {
                    SearchBarDefaults.InputField(
                        modifier = Modifier.focusRequester(request).semantics { contentDescription = searchLabel },
                        query = query, onQueryChange = { query = it },
                        onSearch = {
                            focus.clearFocus()
                            if (query.isNotBlank()) results.firstOrNull()?.let { select(it) }
                        },
                        expanded = false, onExpandedChange = {},
                        placeholder = {
                            Text(stringResource(R.string.studio_action_search), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, stringResource(R.string.clear))
                            }
                        }
                    )
                },
                expanded = false, onExpandedChange = {},
                modifier = Modifier.weight(1f), windowInsets = WindowInsets(0)
            ) {}
            IconButton(onClick = {
                model.applyAppearance(state.appearance.copy(drawerList = !style.drawerList))
            }, modifier = Modifier.padding(top = 6.dp)) {
                if (style.drawerList) GridIcon(stringResource(R.string.studio_tiles))
                else Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.studio_list))
            }
            IconButton(onClick = dismiss, modifier = Modifier.padding(top = 6.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.hide_drawer))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AppCell(entry: AppEntry, model: LauncherViewModel, drag: DesktopDrag, style: Appearance,
                    modifier: Modifier, pin: () -> Unit, select: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val uri = Uri.fromParts("package", entry.component.packageName, null)
    Box(modifier) {
        val title = entry.caption(LocalEdits.current)
        val action = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .desktopGesture(drag, Held(entry.id), select) { menu = true }
        CompositionLocalProvider(LocalAppearance provides style) {
            if (style.drawerList) {
                Row(action.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                        AppIcon(entry, model, null)
                    }
                    Text(title, Modifier.padding(start = 16.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Column(action.padding(horizontal = 2.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height((style.size + 8).dp), contentAlignment = Alignment.Center) {
                        AppIcon(entry, model, if (style.drawerLabels) null else title)
                    }
                    if (style.drawerLabels) {
                        Spacer(Modifier.height(2.dp))
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium, fontSize = style.labelSize.sp)
                    }
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (!style.lockLayout) DropdownMenuItem(text = { Text(stringResource(R.string.pin)) }, onClick = {
                menu = false
                pin()
            })
            IconEditAction(entry.id) { menu = false }
            DropdownMenuItem(text = { Text(stringResource(R.string.info)) }, onClick = {
                menu = false
                context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.uninstall)) }, onClick = {
                menu = false
                context.open(Intent(Intent.ACTION_DELETE, uri))
            })
        }
    }
}

@Composable
internal fun IconEditAction(id: String, dismiss: () -> Unit) {
    val edit = LocalEditIcon.current
    DropdownMenuItem(text = { Text(stringResource(R.string.edit_icon)) }, onClick = {
        dismiss()
        edit(id)
    })
}
