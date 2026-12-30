@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.glade.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.util.Locale
import kotlin.math.roundToInt

private val swatches = listOf(0x246859, 0x4267C5, 0x8952B7, 0xBB476B, 0xCE682E, 0x596066)
private fun Int.hex() = String.format(Locale.ROOT, "%06X", this)

private enum class StudioPage(val label: Int) {
    HOME(R.string.studio_home), ICONS(R.string.studio_icons), GRID(R.string.studio_grid),
    GESTURES(R.string.studio_gestures), FOLD(R.string.studio_fold)
}

private val classic = Appearance(shape = IconShape.SOFT, backdrop = Backdrop.CORAL,
    header = Header.FLOWER, dockCount = 4, opacity = 75)

@Composable
internal fun StyleSheet(state: LauncherState, model: LauncherViewModel, dismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("dock", Context.MODE_PRIVATE) }
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val mine = pending ?: remember(prefs) { prefs.getString("myStyle", null) }
    val draft = saved?.let { Appearance.decode(it) } ?: state.appearance
    var page by rememberSaveable { mutableStateOf(StudioPage.HOME) }
    val pages = rememberSaveableStateHolder()
    var custom by rememberSaveable { mutableStateOf(false) }
    var hex by rememberSaveable { mutableStateOf("") }
    val invalid = custom && parseRGB(hex) == null
    fun edit(next: Appearance) { saved = next.encode() }
    fun preset(next: Appearance) { custom = false; edit(next) }

    val pinPreview = LocalConfiguration.current.screenHeightDp >= 620 &&
        LocalDensity.current.fontScale <= 1.35f && !WindowInsets.isImeVisible
    GladeTheme(draft) {
        val colors = MaterialTheme.colorScheme
        ModalBottomSheet(onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface, contentColor = colors.onSurface) {
            Column(Modifier.fillMaxHeight(.97f).imePadding()) {
                if (!WindowInsets.isImeVisible) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.style), Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineSmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { pending = null; preset(Appearance()) }) {
                            Text(stringResource(R.string.reset))
                        }
                    }
                    if (pinPreview) Preview(page, state, model)
                    StudioTabs(page) { next ->
                        // An unfinished hex entry never blocks Apply on another page.
                        if (next != page && invalid) custom = false
                        page = next
                    }
                }
                pages.SaveableStateProvider(page.name) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp)) {
                        if (!pinPreview && !WindowInsets.isImeVisible) Preview(page, state, model)
                        when (page) {
                            StudioPage.HOME -> {
                                Section(R.string.studio_presets)
                                val pixel = draft.withPreset(Appearance())
                                val legacy = draft.withPreset(classic)
                                val personal = mine?.let { draft.withPreset(Appearance.decode(it)) }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(draft == pixel, { preset(pixel) },
                                        { Text(stringResource(R.string.studio_pixel)) })
                                    FilterChip(draft == legacy, { preset(legacy) },
                                        { Text(stringResource(R.string.studio_classic)) })
                                    FilterChip(draft == personal && draft != pixel && draft != legacy,
                                        { personal?.let(::preset) }, { Text(stringResource(R.string.studio_mine)) },
                                        enabled = personal != null)
                                }
                                TextButton(onClick = { pending = draft.encode() },
                                    enabled = pending != draft.encode()) {
                                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(if (pending == draft.encode()) R.string.studio_saved
                                        else R.string.studio_save))
                                }
                                HorizontalDivider()
                                BackgroundOptions(draft, ::edit)
                                Choices(R.string.studio_heading, draft.header, listOf(
                                    Header.GLANCE to R.string.studio_glance, Header.FLOWER to R.string.studio_flower,
                                    Header.DIGITAL to R.string.studio_digital, Header.HIDDEN to R.string.studio_hidden
                                )) { edit(draft.copy(header = it)) }
                                PanelOptions(draft, ::edit)
                                TextButton(onClick = { context.open(Intent(Settings.ACTION_HOME_SETTINGS)) }) {
                                    Icon(Icons.Default.Home, null)
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(R.string.default_home))
                                }
                            }
                            StudioPage.ICONS -> {
                                NumberSlider(R.string.size, draft.size, 40..MAX_ICON_DP, 4,
                                    stringResource(R.string.size_value, draft.size)) { edit(draft.copy(size = it)) }
                                Toggle(R.string.studio_glass, draft.glassIcons) { edit(draft.copy(glassIcons = it)) }
                                if (draft.motion != Motion.OFF) {
                                    Toggle(R.string.studio_bounce, draft.iconBounce) { edit(draft.copy(iconBounce = it)) }
                                } else Hint(R.string.studio_no_bounce)
                                ShapeOptions(draft, ::edit)
                                Toggle(R.string.labels, draft.labels) { edit(draft.copy(labels = it)) }
                                if (draft.labels || draft.drawerLabels || draft.drawerList) {
                                    NumberSlider(R.string.studio_fonts, draft.labelSize, 10..16,
                                        unit = "${draft.labelSize} sp") { edit(draft.copy(labelSize = it)) }
                                }
                                HorizontalDivider()
                                Toggle(R.string.themed, draft.themed) { edit(draft.copy(themed = it)) }
                                Section(R.string.color)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = draft.accent == null && !custom, onClick = {
                                        custom = false
                                        edit(draft.copy(accent = null))
                                    }, label = { Text(stringResource(R.string.follow)) })
                                    FilterChip(selected = custom || (draft.accent != null && draft.accent !in swatches),
                                        onClick = {
                                            hex = (draft.accent ?: swatches.first()).hex()
                                            custom = true
                                            edit(draft.copy(accent = parseRGB(hex)))
                                        }, label = { Text(stringResource(R.string.custom)) })
                                }
                                Swatches(if (custom) null else draft.accent) {
                                    custom = false
                                    edit(draft.copy(accent = it))
                                }
                                if (custom) OutlinedTextField(value = hex, onValueChange = { input ->
                                    hex = input.take(8)
                                    parseRGB(hex)?.let { edit(draft.copy(accent = it)) }
                                }, label = { Text(stringResource(R.string.custom)) }, singleLine = true,
                                    modifier = Modifier.fillMaxWidth(), isError = invalid,
                                    supportingText = { if (invalid) Text(stringResource(R.string.hex_hint)) })
                            }
                            StudioPage.GRID -> GridOptions(draft, ::edit)
                            StudioPage.GESTURES -> GestureOptions(draft, ::edit)
                            StudioPage.FOLD -> FoldOptions(draft, ::edit)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = dismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.close))
                    }
                    Button(enabled = !invalid, onClick = {
                        pending?.let { prefs.edit { putString("myStyle", it) } }
                        model.applyAppearance(draft)
                        dismiss()
                    }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.apply)) }
                }
            }
        }
    }
}

@Composable
private fun StudioTabs(selected: StudioPage, select: (StudioPage) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scroll = LocalConfiguration.current.screenWidthDp < 350 || LocalDensity.current.fontScale > 1.15f
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
        .clip(CircleShape).background(colors.surfaceContainerHigh).padding(3.dp)
        .then(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
        .selectableGroup()) {
        for (page in StudioPage.entries) {
            val active = page == selected
            Box((if (scroll) Modifier.widthIn(min = 70.dp) else Modifier.weight(1f))
                .heightIn(min = 48.dp).clip(CircleShape)
                .background(if (active) colors.primary else Color.Transparent)
                .selectable(active, role = Role.Tab) { select(page) }.padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center) {
                Text(stringResource(page.label), style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, color = if (active) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Preview(page: StudioPage, state: LauncherState, model: LauncherViewModel) {
    if (page == StudioPage.GESTURES) return
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center) {
        if (page == StudioPage.FOLD) FoldPreview(LocalAppearance.current)
        else IconPreview(state, model)
    }
}

@Composable
private fun NumberSlider(label: Int, value: Int, range: IntRange, step: Int = 1, unit: String,
                         change: (Int) -> Unit) {
    val title = stringResource(label)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Section(label) }
        Text(unit, color = MaterialTheme.colorScheme.primary)
    }
    Slider(value = value.toFloat(), onValueChange = { change(it.roundToInt()) },
        modifier = Modifier.semantics { contentDescription = title },
        valueRange = range.first.toFloat()..range.last.toFloat(), steps = (range.last - range.first) / step - 1)
}

@Composable
private fun <T> Choices(label: Int, selected: T, options: List<Pair<T, Int>>, change: (T) -> Unit) {
    Section(label)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, text) in options) {
            FilterChip(selected == value, { change(value) }, { Text(stringResource(text)) })
        }
    }
}

@Composable
private fun Columns(label: Int, selected: Int, choices: List<Int>, change: (Int) -> Unit) {
    Section(label)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in choices) {
            FilterChip(selected == n, { change(n) }, { Text(if (n == 0) stringResource(R.string.auto) else n.toString()) })
        }
    }
}

@Composable
private fun GridOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    Columns(R.string.studio_homescreen, draft.columns, listOf(0, 3, 4, 5, 6)) { edit(draft.copy(columns = it)) }
    Columns(R.string.studio_folder, draft.folderColumns, listOf(2, 3, 4)) { edit(draft.copy(folderColumns = it)) }
    Hint(R.string.columns_note)
    HorizontalDivider(Modifier.padding(top = 12.dp))
    Choices(R.string.studio_drawer_mode, draft.drawerList,
        listOf(false to R.string.studio_tiles, true to R.string.studio_list)) {
        edit(draft.copy(drawerList = it))
    }
    if (draft.drawerList) {
        Hint(R.string.studio_list_tip)
    } else {
        Columns(R.string.studio_drawer, draft.drawerColumns, listOf(0, 3, 4, 5, 6, 7, 8)) {
            edit(draft.copy(drawerColumns = it))
        }
        Toggle(R.string.studio_drawer_labels, draft.drawerLabels) { edit(draft.copy(drawerLabels = it)) }
    }
    HorizontalDivider(Modifier.padding(top = 12.dp))
    Columns(R.string.studio_dock, draft.dockCount, listOf(3, 4, 5, 6)) { edit(draft.copy(dockCount = it)) }
    Toggle(R.string.studio_search, draft.search) { edit(draft.copy(search = it)) }
    Toggle(R.string.dock, draft.dock && draft.opacity > 0) {
        edit(draft.copy(dock = it, opacity = draft.opacity.takeIf { opacity -> opacity > 0 } ?: 65))
    }
    if (draft.dock && draft.opacity > 0) {
        NumberSlider(R.string.studio_alpha, draft.opacity, 5..100, 5,
            "${draft.opacity}%") { edit(draft.copy(opacity = it)) }
    }
    HorizontalDivider()
    Toggle(R.string.studio_recent, draft.suggestions) { edit(draft.copy(suggestions = it)) }
    Hint(R.string.studio_privacy)
}

@Composable
private fun GestureOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    val actions = listOf(HomeAction.NONE to R.string.studio_none, HomeAction.STYLE to R.string.studio_style,
        HomeAction.APPS to R.string.studio_apps, HomeAction.WIDGETS to R.string.studio_widgets,
        HomeAction.SEARCH to R.string.studio_action_search, HomeAction.SETTINGS to R.string.studio_settings)
    Hint(R.string.studio_empty)
    Choices(R.string.studio_pull, draft.swipeDown, actions) { edit(draft.copy(swipeDown = it)) }
    Choices(R.string.studio_twice, draft.doubleTap, actions) { edit(draft.copy(doubleTap = it)) }
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    Choices(R.string.studio_motion, draft.motion, listOf(Motion.STANDARD to R.string.studio_normal,
        Motion.FAST to R.string.studio_fast, Motion.OFF to R.string.studio_off)) {
        edit(draft.copy(motion = it))
    }
}

@Composable
private fun FoldOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    Choices(R.string.studio_fold_title, draft.fold, listOf(
        FoldMode.AUTO to R.string.auto, FoldMode.SINGLE to R.string.studio_single,
        FoldMode.DUAL to R.string.studio_dual)) { edit(draft.copy(fold = it)) }
    Hint(when (draft.fold) {
        FoldMode.AUTO -> R.string.studio_auto_tip
        FoldMode.SINGLE -> R.string.studio_single_tip
        FoldMode.DUAL -> R.string.studio_dual_tip
    })
    if (draft.fold != FoldMode.SINGLE) {
        Toggle(R.string.studio_swap, draft.swapPanes) { edit(draft.copy(swapPanes = it)) }
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)
        .background(colors.surfaceContainer, RoundedCornerShape(24.dp)).padding(16.dp)) {
        Text(stringResource(R.string.studio_inner), style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface)
        Spacer(Modifier.height(6.dp))
        Hint(R.string.studio_fold_tip)
        val automatic = draft.autoInnerSize()
        Toggle(R.string.studio_inner_custom, draft.innerSize != 0) { custom ->
            val start = (automatic / 4f).roundToInt() * 4
            edit(draft.copy(innerSize = if (custom) start else 0))
        }
        if (draft.innerSize == 0) {
            Text(stringResource(R.string.studio_inner_auto_size, automatic),
                style = MaterialTheme.typography.bodySmall, color = colors.primary)
        } else {
            NumberSlider(R.string.studio_inner_size, draft.innerSize, 40..MAX_ICON_DP, 4,
                stringResource(R.string.size_value, draft.innerSize)) { edit(draft.copy(innerSize = it)) }
        }
        val choices = listOf(0, 4, 5, 6, 7, 8, 9, 10)
        Columns(R.string.studio_inner_home, draft.innerColumns, choices) { edit(draft.copy(innerColumns = it)) }
        if (draft.drawerList) {
            Hint(R.string.studio_list_tip)
        } else {
            Columns(R.string.studio_inner_drawer, draft.innerDrawerColumns, choices) {
                edit(draft.copy(innerDrawerColumns = it))
            }
        }
    }
    Hint(R.string.studio_shared_tip)
}

@Composable
private fun FoldPreview(style: Appearance) {
    // Show the cover next to a fully open device, even when editing on a narrow phone.
    val inner = style.forDisplay(true)
    Row(Modifier.widthIn(max = 380.dp).fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp))
        .padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        FoldSample(style, false, Modifier.weight(1f))
        FoldSample(inner, true, Modifier.weight(1.7f))
    }
}

@Composable
private fun FoldSample(style: Appearance, inner: Boolean, modifier: Modifier) {
    val split = inner && style.fold == FoldMode.DUAL
    val colors = MaterialTheme.colorScheme
    val swatch = style.backdrop.colors()
    val ink = if (style.backdrop == Backdrop.SYSTEM) colors.primary else swatch.ink
    val frame = RoundedCornerShape(12.dp)
    // Keep the relative icon sizes and previews readable at high grid densities.
    val width = if (inner && !split) 720 else 360
    val count = style.fitted(width).columns
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.widthIn(max = if (inner) 168.dp else 82.dp).fillMaxWidth().height(64.dp)
            .clip(frame).background(colors.surfaceContainerHighest)
            .bloomBackdrop(style.backdrop, swatch).border(1.dp, colors.outlineVariant, frame)
            .padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(if (split) 2 else 1) { pane ->
                val widgets = split && (pane == 1) == style.swapPanes
                if (widgets) {
                    Column(Modifier.weight(1f).fillMaxHeight().background(ink.copy(alpha = .14f),
                        RoundedCornerShape(7.dp)).padding(5.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                        Box(Modifier.fillMaxWidth(.7f).height(5.dp).background(ink, CircleShape))
                        Box(Modifier.fillMaxWidth().height(24.dp).background(ink.copy(alpha = .52f),
                            RoundedCornerShape(5.dp)))
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                        repeat(2) {
                            Row(Modifier.fillMaxWidth()) {
                                repeat(count) {
                                    Box(Modifier.weight(1f).height(16.dp), contentAlignment = Alignment.Center) {
                                        Box(Modifier.sizeIn(maxWidth = (style.size / 6f).dp,
                                            maxHeight = (style.size / 6f).dp).aspectRatio(1f)
                                            .background(ink, style.iconShape()))
                                    }
                                }
                            }
                        }
                        if (style.search) Box(Modifier.fillMaxWidth(.94f).height(6.dp)
                            .background(ink.copy(alpha = .52f), CircleShape))
                    }
                }
            }
        }
        Text(stringResource(if (inner) R.string.studio_open else R.string.studio_cover),
            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BackgroundOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    Section(R.string.bloom_title)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (choice in Backdrop.entries) {
            val label = when (choice) {
                Backdrop.MIST -> R.string.studio_mist
                Backdrop.CORAL -> R.string.bloom_coral
                Backdrop.IRIS -> R.string.bloom_iris
                Backdrop.TIDE -> R.string.bloom_tide
                Backdrop.SYSTEM -> R.string.bloom_system
            }
            val selected = draft.backdrop == choice
            FilterChip(selected = selected, onClick = { edit(draft.copy(backdrop = choice)) },
                label = { Text(stringResource(label)) },
                leadingIcon = {
                    if (choice == Backdrop.SYSTEM) Icon(Icons.Default.Home, null, Modifier.size(20.dp))
                    else Box(Modifier.size(22.dp).clip(CircleShape)
                        .bloomBackdrop(choice, choice.colors()), contentAlignment = Alignment.Center) {
                        if (selected) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = Color.Black)
                    }
                })
        }
    }
    Hint(R.string.bloom_scope)
}

@Composable
private fun Swatches(selectedRGB: Int?, pick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    FlowRow(Modifier.selectableGroup()) {
        swatches.forEach { rgb ->
            val selected = rgb == selectedRGB
            val desc = stringResource(R.string.swatch, rgb.hex())
            Box(Modifier.size(48.dp).clip(CircleShape)
                .selectable(selected, role = Role.RadioButton) {
                    pick(rgb)
                }.semantics { contentDescription = desc }.padding(4.dp)
                .then(if (selected) Modifier.border(2.dp, colors.primary, CircleShape)
                    else Modifier)
                .padding(4.dp).background(Color(rgb or 0xff000000.toInt()), CircleShape),
                contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun ShapeOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    Section(R.string.shape)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconShape.entries.forEach { shape ->
            val label = when (shape) {
                IconShape.CIRCLE -> R.string.circle
                IconShape.SOFT -> R.string.soft
                IconShape.TILE -> R.string.tile
                IconShape.SQUIRCLE -> R.string.shape_squircle
                IconShape.FLOWER -> R.string.shape_flower
                IconShape.CLOVER -> R.string.shape_clover
                IconShape.DIAMOND -> R.string.shape_diamond
                IconShape.LEAF -> R.string.shape_leaf
            }
            val option = draft.copy(shape = shape)
            ShapeOption(label, option.iconShape(), draft.shape == shape) { edit(option) }
        }
    }
}

@Composable
private fun PanelOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    Section(R.string.panel_style)
    Text(stringResource(R.string.panel_scope), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PanelShape.entries.forEach { panel ->
            // Proportional corners keep each miniature distinct at just 22 dp.
            val (label, sample) = when (panel) {
                PanelShape.ROUNDED -> R.string.panel_rounded to RoundedCornerShape(34)
                PanelShape.COMPACT -> R.string.panel_compact to RoundedCornerShape(14)
                PanelShape.LEAF -> R.string.panel_leaf to RoundedCornerShape(42, 12, 42, 12)
            }
            ShapeOption(label, sample, draft.panel == panel, wide = true) { edit(draft.copy(panel = panel)) }
        }
    }
}

@Composable
private fun ShapeOption(label: Int, mask: Shape, selected: Boolean, wide: Boolean = false, change: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilterChip(selected = selected, onClick = change, label = { Text(stringResource(label)) },
        leadingIcon = {
            Box(Modifier.size(if (wide) 32.dp else 22.dp, 22.dp)
                .background(colors.primary, mask), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = colors.onPrimary)
            }
        })
}


@Composable
private fun IconPreview(state: LauncherState, model: LauncherViewModel) {
    val sample = LocalAppearance.current
    val entries = remember(state.apps, state.slots, sample.dockCount) {
        val favorites = state.slots.take(sample.dockCount).mapNotNull { id -> state.apps.find { it.id == id } }
        (favorites + state.apps.take(sample.dockCount)).distinctBy { it.id }.take(sample.dockCount)
    }
    val desc = stringResource(R.string.preview)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.widthIn(max = 468.dp).fillMaxWidth().clip(sample.panelShape())
        .semantics { contentDescription = desc }
        .background(colors.surfaceContainerHigh)
        .bloomBackdrop(sample.backdrop, sample.backdrop.colors())
        .padding(5.dp).dockSurface(sample, sample.panelShape())
        .padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(sample.dockCount) { i ->
            Box(Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                val entry = entries.getOrNull(i)
                if (entry == null) {
                    Box(Modifier.iconTile(sample.size).background(colors.primaryContainer, sample.iconShape()),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, null, tint = colors.onPrimaryContainer)
                    }
                } else AppIcon(entry, model, null)
            }
        }
    }
}

@Composable
private fun Hint(label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(label: Int) {
    Text(stringResource(label), Modifier.padding(top = 8.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Toggle(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp)
        .toggleable(value = checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
