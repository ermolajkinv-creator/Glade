package dev.glade.launcher

import android.app.Application
import android.content.*
import android.content.pm.ResolveInfo
import android.os.BatteryManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.Collator
import java.time.LocalDate

const val SLOT_COUNT = 6

class AppEntry(val component: ComponentName, val label: String, val info: ResolveInfo) {
    val id = component.flattenToString()
}

internal data class LauncherState(
    val appearance: Appearance = Appearance(),
    val desktop: Desktop = Desktop(),
    val expanded: Desktop = desktop,
    val edits: Map<String, AppStyle> = emptyMap(),
    val canUndo: Boolean = false,
    val apps: List<AppEntry> = emptyList(),
    val slots: List<String?> = List(SLOT_COUNT) { null },
    val recent: List<String> = emptyList(),
    val date: LocalDate = LocalDate.now(),
    val battery: Float? = null,
    val loading: Boolean = true,
    val failed: Boolean = false
)

internal fun batteryFraction(level: Int, scale: Int): Float? =
    if (scale > 0 && level in 0..scale) level.toFloat() / scale else null

private fun Intent.charge() = batteryFraction(
    getIntExtra(BatteryManager.EXTRA_LEVEL, -1), getIntExtra(BatteryManager.EXTRA_SCALE, 0)
)

internal fun List<String?>.assign(slot: Int, id: String?) =
    mapIndexed { index, old ->
        when {
            index == slot -> id
            old == id -> null
            else -> old
        }
    }

internal fun <T> List<T>.matching(query: String, label: (T) -> String): List<T> {
    val term = query.trim()
    return if (term.isEmpty()) this else filter { label(it).contains(term, ignoreCase = true) }
}

internal fun List<String>.opened(id: String) = (listOf(id) + (this - id)).take(SLOT_COUNT)

class LauncherViewModel(private val app: Application) : AndroidViewModel(app) {
    // Open both files before reading them. The very first frame should use the
    // saved icon size, wallpaper and favorites, including after Activity recreation.
    private val layout = app.getSharedPreferences("workspace", Context.MODE_PRIVATE)
    private val prefs = app.getSharedPreferences("dock", Context.MODE_PRIVATE)
    private val savedStyle = Appearance.decode(prefs.getString("appearance", null))
    private val cover = Desktop.decode(layout.getString("layout", null))
    private var inner = false
    private var beforeEdit: Pair<Desktop, Desktop>? = null
    private val mutable = MutableStateFlow(LauncherState(
        desktop = cover,
        expanded = layout.getString("expanded", null)?.let { Desktop.decode(it).mirrorContent(cover) } ?: cover,
        edits = decodeEdits(prefs.getString("icon_edits", null)),
        slots = List(SLOT_COUNT) { prefs.getString("slot$it", null) },
        appearance = savedStyle,
        recent = if (savedStyle.suggestions) List(SLOT_COUNT) { prefs.getString("recent$it", null) }
            .filterNotNull() else emptyList()
    ))
    internal val state = mutable.asStateFlow()
    private data class IconKey(val entry: AppEntry, val pixels: Int, val ink: Int?, val paper: Int)
    private val icons = object : LruCache<IconKey, ImageBitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: IconKey, value: ImageBitmap) = value.width * value.height * 4
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    private val renderer = Dispatchers.Default.limitedParallelism(2)
    private var scan: Job? = null
    @OptIn(ExperimentalCoroutinesApi::class)
    private val storage = Dispatchers.IO.limitedParallelism(1)

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> intent.charge()?.let { charge ->
                    mutable.update { it.copy(battery = charge) }
                }
                Intent.ACTION_PACKAGE_REMOVED -> {
                    if (!intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                        intent.data?.schemeSpecificPart?.let { pkg ->
                            beforeEdit = null
                            mutable.update { it.copy(canUndo = false) }
                            editDesktop(record = false) { current ->
                                current.cells.values.flatMap { it.apps }
                                    .filter { it.substringBefore('/') == pkg }
                                    .fold(current) { home, id -> home.without(id) }
                            }
                        }
                    }
                    refresh()
                }
                Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> mutable.update { it.copy(date = LocalDate.now()) }
                else -> refresh()
            }
        }
    }

    init {
        // Older versions can return the sticky snapshot without delivering it
        // to the private receiver until the battery level changes.
        val snapshot = register(IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        viewModelScope.launch(storage) {
            val charge = snapshot?.charge() ?: app.getSystemService(BatteryManager::class.java)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.let { batteryFraction(it, 100) }
            mutable.update { it.copy(battery = it.battery ?: charge) }
        }
        register(IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_EXTERNAL_APPLICATIONS_AVAILABLE)
            addAction(Intent.ACTION_EXTERNAL_APPLICATIONS_UNAVAILABLE)
        })
        register(IntentFilter().apply {
            addDataScheme("package")
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
        })
        refresh()
    }

    private fun register(filter: IntentFilter): Intent? =
        ContextCompat.registerReceiver(app, events, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

    override fun onCleared() {
        app.unregisterReceiver(events)
        super.onCleared()
    }

    fun refresh() {
        scan?.cancel()
        scan = viewModelScope.launch {
            mutable.update { it.copy(loading = true, failed = false) }
            try {
                val apps = withContext(Dispatchers.IO) {
                    val pm = app.packageManager
                    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val collator = Collator.getInstance()
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, 0).mapNotNull { item ->
                        ensureActive()
                        val activity = item.activityInfo
                        if (!activity.exported || activity.packageName == app.packageName) return@mapNotNull null
                        val label = try {
                            item.loadLabel(pm).toString().trim().ifBlank { activity.packageName }
                        } catch (_: RuntimeException) { activity.packageName }
                        AppEntry(ComponentName(activity.packageName, activity.name), label, item)
                    }.distinctBy { it.id }.sortedWith(compareBy(collator) { it.label })
                }
                if (apps.isNotEmpty() && !prefs.contains("initialized")) {
                    // Never overwrite an existing layout, even if a few slots are empty.
                    if (prefs.all.isEmpty() && !layout.contains("layout")) {
                        val favorites = withContext(Dispatchers.IO) { initialFavorites(app, apps) }
                        if (prefs.all.isEmpty()) saveSlots(favorites)
                    }
                    prefs.edit { putBoolean("initialized", true) }
                }
                mutable.update { it.copy(apps = apps, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                mutable.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    // Workspace actions, including widget results, always run on the main thread.
    // apply() updates the shared in-memory snapshot before queuing the disk write.
    @androidx.annotation.MainThread
    internal fun editDesktop(record: Boolean = true, change: (Desktop) -> Desktop): Boolean {
        val snapshot = state.value
        val old = if (inner) snapshot.expanded else snapshot.desktop
        val updated = change(old)
        if (updated == old) return false
        val outer = if (inner) snapshot.desktop.mirrorContent(updated) else updated
        val expanded = if (inner) updated else snapshot.expanded.mirrorContent(updated)
        // Never restore deleted widget IDs or undo an uninstall.
        beforeEdit = if (record && old.widgets.map { it.id }.toSet() == updated.widgets.map { it.id }.toSet())
            snapshot.desktop to snapshot.expanded else null
        storeBoards(outer, expanded)
        return true
    }

    @androidx.annotation.MainThread
    internal fun undoDesktop() {
        val (outer, expanded) = beforeEdit ?: return
        beforeEdit = null
        storeBoards(outer, expanded)
    }

    private fun storeBoards(outer: Desktop, expanded: Desktop) {
        layout.edit {
            putString("layout", outer.encode())
            putString("expanded", expanded.encode())
        }
        mutable.update { it.copy(desktop = outer, expanded = expanded, canUndo = beforeEdit != null) }
    }

    @androidx.annotation.MainThread
    internal fun display(inner: Boolean) { this.inner = inner }

    @androidx.annotation.MainThread
    internal fun editIcon(id: String, style: AppStyle) {
        val current = state.value.edits
        val edits = if (style == AppStyle()) current - id else current + (id to style)
        prefs.edit { putString("icon_edits", encodeEdits(edits)) }
        mutable.update { it.copy(edits = edits) }
    }

    @androidx.annotation.MainThread
    fun setFavorite(slot: Int, entry: AppEntry?) {
        if (slot !in 0 until SLOT_COUNT) return
        saveSlots(mutable.value.slots.assign(slot, entry?.id))
    }

    private fun saveSlots(slots: List<String?>) {
        prefs.edit {
            slots.forEachIndexed { index, id -> putString("slot$index", id) }
        }
        mutable.update { it.copy(slots = slots) }
    }

    fun launched(id: String) {
        if (!state.value.appearance.suggestions) return
        val recent = state.value.recent.opened(id)
        prefs.edit { recent.forEachIndexed { index, item -> putString("recent$index", item) } }
        mutable.update { it.copy(recent = recent) }
    }

    @androidx.annotation.MainThread
    internal fun applyAppearance(appearance: Appearance) {
        // SharedPreferences.apply publishes in memory now and writes to disk asynchronously.
        prefs.edit {
            putString("appearance", appearance.encode())
            if (!appearance.suggestions) repeat(SLOT_COUNT) { remove("recent$it") }
        }
        mutable.update { it.copy(appearance = appearance,
            recent = if (appearance.suggestions) it.recent else emptyList()) }
    }

    internal suspend fun icon(entry: AppEntry, ink: Int?, paper: Int, rasterDp: Int): ImageBitmap? {
        val size = (rasterDp * app.resources.displayMetrics.density).toInt().coerceIn(1, 288)
        val key = IconKey(entry, size, ink, if (ink == null) 0 else paper)
        icons.get(key)?.let { return it }
        return withContext(renderer) {
            try {
                icons.get(key) ?: renderIcon(entry.info.loadIcon(app.packageManager), size, ink, paper)
                    .asImageBitmap().also { icons.put(key, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                null // The package may disappear while an icon is loading.
            }
        }
    }
}

// Resolve standard Android actions on the very first install. Never open an intent
// or pick an arbitrary third-party app as a fallback for a missing role.
@Suppress("DEPRECATION")
private fun initialFavorites(app: Application, entries: List<AppEntry>): List<String?> {
    val pm = app.packageManager
    val known = entries.associateBy { it.component.packageName }
    val chosen = LinkedHashSet<String>()
    val actions = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
        Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.org")),
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
        Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
        Intent(android.provider.Settings.ACTION_SETTINGS),
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
    )
    for (intent in actions) {
        val pkg = runCatching { pm.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName }.getOrNull()
        known[pkg]?.let { chosen += it.id }
        if (chosen.size == 5) break
    }
    return List(SLOT_COUNT) { chosen.elementAtOrNull(it) }
}
