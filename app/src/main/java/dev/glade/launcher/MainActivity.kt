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
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
        slot = savedInstanceState?.getInt("slot", ALL_APPS) ?: ALL_APPS
        styling = savedInstanceState?.getBoolean("styling") ?: false
        picking = savedInstanceState?.getBoolean("picking") ?: false
        folder = savedInstanceState?.getInt("folder", -1) ?: -1
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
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
            GladeTheme(state.appearance) {
                BackHandler(enabled = isHome || drawer || drag.moving) {
                    if (drag.moving) drag.cancel() else drawer = false
                }
                Box(Modifier.fillMaxSize()) {
                    Workspace(state, model, drag, widgets, widgetAdded,
                        editStyle = { styling = true }, pickWidget = { picking = true },
                        show = ::show, openFolder = { folder = it })
                    // Keep the initiating pointer target mounted until the gesture ends.
                    // A second Dialog window would cancel the pointer as the drawer closes.
                    AnimatedVisibility(
                        visible = drawer,
                        modifier = Modifier.graphicsLayer { alpha = if (concealed) 0f else 1f },
                        enter = fadeIn(tween(160)) + slideInVertically(spring(.9f, 430f)) { it / 3 },
                        exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 5 }
                    ) {
                        Drawer(state, model, drag, slot, dismiss = { drawer = false },
                            pin = { add(it) }) { entry ->
                            when {
                                slot >= 0 -> model.setFavorite(slot, entry)
                                entry == null -> Unit
                                slot == ALL_APPS -> launchApp(entry)
                                slot == ADD_HOME -> add(entry)
                                else -> add(entry, -3 - slot)
                            }
                            drawer = false
                        }
                    }
                    DragPreview(drag, state, model)
                }
                when {
                    styling -> StyleSheet(state, model) { styling = false }
                    picking -> WidgetPicker(widgets) { picking = false }
                    folder >= 0 -> FolderDialog(state, model, folder, close = { folder = -1 },
                        add = { show(addToFolder(folder)); folder = -1 })
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("drawer", drawer)
        outState.putBoolean("styling", styling)
        outState.putBoolean("picking", picking)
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

internal fun Context.launchApp(entry: AppEntry) {
    open(Intent.makeMainActivity(entry.component).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    ))
}

internal fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        notifyUser(R.string.failed)
    } catch (_: SecurityException) {
        notifyUser(R.string.failed)
    }
}

// Clamp to the shorter side of the available cell. Using size() alone can
// stretch square artwork in the dock, small folders, and the settings preview.
internal fun Modifier.iconTile(dp: Int) = sizeIn(maxWidth = dp.dp, maxHeight = dp.dp).aspectRatio(1f)

@Composable
internal fun AppIcon(entry: AppEntry, model: LauncherViewModel, description: String?) {
    val style = LocalAppearance.current
    val colors = MaterialTheme.colorScheme
    val ink = if (style.themed) colors.onPrimaryContainer.toArgb() else null
    val paper = if (style.themed) colors.primaryContainer.toArgb() else 0
    // Three cached resolutions keep the size slider from triggering a redraw at every step.
    val rasterDp = when {
        style.size <= 56 -> 56
        style.size <= DEFAULT_ICON_DP -> DEFAULT_ICON_DP
        else -> MAX_ICON_DP
    }
    key(entry, ink, paper, rasterDp) {
        val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
            value = model.icon(entry, ink, paper, rasterDp)
        }
        val icon = bitmap
        val tile = Modifier.iconTile(style.size).clip(style.iconShape()).then(
            if (!style.themed || style.backdrop == Backdrop.SYSTEM) Modifier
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
    dismiss: () -> Unit,
    pin: (AppEntry) -> Unit,
    select: (AppEntry?) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, state.apps) { state.apps.matching(query) { it.label } }
    val style = LocalAppearance.current
    val grid = rememberLazyGridState()
    LaunchedEffect(query) { grid.scrollToItem(0) }
    val currentDismiss by rememberUpdatedState(dismiss)
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize().statusBarsPadding(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = scheme.surfaceContainer, contentColor = scheme.onSurface) {
        Column(
            Modifier.fillMaxSize().navigationBarsPadding().imePadding().padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) {
                var dy = 0f
                detectVerticalDragGestures(onDragStart = { dy = 0f },
                    onDragEnd = { if (dy > 32.dp.toPx()) currentDismiss() }) { _, delta -> dy += delta }
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 4.dp).background(scheme.outlineVariant, RoundedCornerShape(50)))
            }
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
            val focus = LocalFocusManager.current
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchBar(
                    inputField = {
                        SearchBarDefaults.InputField(
                            query = query, onQueryChange = { query = it }, onSearch = { focus.clearFocus() },
                            expanded = false, onExpandedChange = {},
                            placeholder = { Text(stringResource(R.string.search)) },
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
                IconButton(onClick = dismiss, modifier = Modifier.padding(top = 6.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.hide_drawer))
                }
            }
            Spacer(Modifier.height(16.dp))
            if (state.failed) TextButton(onClick = model::refresh) { Text(stringResource(R.string.retry)) }
            when {
                state.loading && state.apps.isEmpty() -> CircularProgressIndicator()
                results.isEmpty() && !state.failed -> Text(stringResource(R.string.empty))
                else -> BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val columns = style.grid(maxWidth.value.toInt())
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns), state = grid,
                        modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(results, key = { it.id }) { entry ->
                            AppCell(entry, model, drag, modifier = Modifier.animateItem(),
                                pin = { pin(entry) }) { select(entry) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCell(entry: AppEntry, model: LauncherViewModel, drag: DesktopDrag,
                    modifier: Modifier, pin: () -> Unit, select: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val uri = Uri.fromParts("package", entry.component.packageName, null)
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .desktopGesture(drag, Held(entry.id), select) { menu = true }
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val labels = LocalAppearance.current.labels
            AppIcon(entry, model, if (labels) null else entry.label)
            if (labels) {
                Spacer(Modifier.height(6.dp))
                Text(entry.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.pin)) }, onClick = {
                menu = false
                pin()
            })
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
