@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package dev.glade.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private val model by viewModels<LauncherViewModel>()
    private var isHome by mutableStateOf(false)
    private var drawer by mutableStateOf(false)
    private var slot by mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isHome = intent.hasCategory(Intent.CATEGORY_HOME)
        enableEdgeToEdge()
        drawer = savedInstanceState?.getBoolean("drawer") ?: false
        slot = savedInstanceState?.getInt("slot", -1) ?: -1
        setContent {
            GladeTheme {
                val state by model.state.collectAsStateWithLifecycle()
                BackHandler(enabled = !drawer && isHome) { /* Stay on Home. */ }
                Home(state, model) { target ->
                    slot = target
                    drawer = true
                }
                if (drawer) {
                    Drawer(state, model, slot, dismiss = { drawer = false }) { entry ->
                        if (slot >= 0) model.setFavorite(slot, entry)
                        else if (entry != null) {
                            launchApp(entry)
                        }
                        drawer = false
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("drawer", drawer)
        outState.putInt("slot", slot)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isHome = intent.hasCategory(Intent.CATEGORY_HOME)
        drawer = false
    }
}

private fun Context.launchApp(entry: AppEntry) {
    open(Intent.makeMainActivity(entry.component).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    ))
}

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(this, R.string.failed, Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, R.string.failed, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun Home(state: LauncherState, model: LauncherViewModel, show: (Int) -> Unit) {
    val context = LocalContext.current
    val latestShow by rememberUpdatedState(show)
    val color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .89f)
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale, state.date) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd")
        state.date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    val favorites = remember(state.apps, state.slots) {
        val byId = state.apps.associateBy { it.id }
        state.slots.map { byId[it] }
    }
    Column(
        Modifier.fillMaxSize().pointerInput(Unit) {
            val threshold = 48.dp.toPx()
            var distance = 0f
            detectVerticalDragGestures(
                onDragStart = { distance = 0f },
                onDragEnd = { if (distance <= -threshold) latestShow(-1) }
            ) { change, delta ->
                change.consume()
                distance += delta
            }
        }.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth()) {
            Surface(shape = RoundedCornerShape(28.dp), color = color, contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 3.dp) {
                Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Text(date, style = MaterialTheme.typography.headlineMedium)
                    state.battery?.let {
                        Text(
                            stringResource(R.string.battery, NumberFormat.getPercentInstance(locale).format(it)),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        FilledTonalIconButton(onClick = { show(-1) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.all_apps))
        }
        Spacer(Modifier.height(10.dp))
        Surface(shape = RoundedCornerShape(28.dp), color = color, contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 6.dp) {
            Row(
                Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                favorites.forEachIndexed { index, entry ->
                    Box(
                        Modifier.weight(1f).height(64.dp).clip(CircleShape).combinedClickable(
                            onLongClickLabel = stringResource(R.string.edit),
                            onLongClick = { show(index) },
                            onClick = {
                                if (entry == null) show(index)
                                else context.launchApp(entry)
                            }
                        ), contentAlignment = Alignment.Center
                    ) {
                        if (entry == null) {
                            Icon(Icons.Default.Add, stringResource(R.string.pick, index + 1),
                                Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                    .padding(12.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        } else AppIcon(entry, model, entry.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(entry: AppEntry, model: LauncherViewModel, description: String?) {
    key(entry) {
        val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
            value = model.icon(entry)
        }
        val icon = bitmap
        if (icon == null) Icon(Icons.Default.AccountBox, description, Modifier.size(52.dp))
        else Image(icon, description, Modifier.size(52.dp))
    }
}

@Composable
private fun Drawer(
    state: LauncherState,
    model: LauncherViewModel,
    slot: Int,
    dismiss: () -> Unit,
    select: (AppEntry?) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, state.apps) { state.apps.matching(query) { it.label } }
    val grid = rememberLazyGridState()
    LaunchedEffect(query) { grid.scrollToItem(0) }
    val offset = remember { Animatable(72f) }
    LaunchedEffect(Unit) {
        offset.animateTo(0f, spring(dampingRatio = .82f, stiffness = 330f))
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.graphicsLayer { translationY = offset.value.dp.toPx() },
        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .97f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp
    ) {
        Column(
            Modifier.fillMaxHeight(.94f).imePadding().padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (slot >= 0) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pick, slot + 1), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium)
                    if (state.slots[slot] != null) {
                        TextButton(onClick = { select(null) }) { Text(stringResource(R.string.remove)) }
                    }
                }
            }
            val focus = LocalFocusManager.current
            // Keep results in the grid so search never replaces the sheet with a second overlay.
            SearchBar(
                inputField = {
                    SearchBarDefaults.InputField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = { focus.clearFocus() },
                        expanded = false,
                        onExpandedChange = {},
                        placeholder = { Text(stringResource(R.string.search)) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, stringResource(R.string.clear))
                            }
                        }
                    )
                },
                expanded = false,
                onExpandedChange = {},
                modifier = Modifier.fillMaxWidth(),
                windowInsets = WindowInsets(0)
            ) {}
            Spacer(Modifier.height(16.dp))
            if (state.failed) TextButton(onClick = model::refresh) { Text(stringResource(R.string.retry)) }
            when {
                state.loading && state.apps.isEmpty() -> CircularProgressIndicator()
                results.isEmpty() && !state.failed -> Text(stringResource(R.string.empty))
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    state = grid,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(results, key = { it.id }) { entry ->
                        AppCell(entry, model) { select(entry) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCell(entry: AppEntry, model: LauncherViewModel, select: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val uri = Uri.fromParts("package", entry.component.packageName, null)
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .combinedClickable(onClick = select, onLongClick = { menu = true })
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppIcon(entry, model, null)
            Spacer(Modifier.height(6.dp))
            Text(entry.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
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
