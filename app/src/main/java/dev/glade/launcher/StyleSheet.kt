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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt

private enum class StudioPage(val label: Int) {
    HOME(R.string.studio_home), ICONS(R.string.studio_icons), COLORS(R.string.studio_colors),
    GRID(R.string.studio_grid),
    GESTURES(R.string.studio_gestures), FOLD(R.string.studio_fold)
}

private val presets = listOf(
    R.string.studio_pixel to Appearance(),
    R.string.studio_classic to Appearance(shape = IconShape.SOFT, backdrop = Backdrop.CORAL,
        header = Header.FLOWER, dockCount = 4, opacity = 75),
    R.string.studio_preset_night to Appearance(backdrop = Backdrop.AURORA, tone = Tone.DARK,
        accent = 0x7FC4FF, themed = true, paint = IconPaint.VIVID, glassIcons = true,
        glassFolders = true, glassDock = true, dockRadius = 34, opacity = 55, dockColor = 0x122751,
        searchColor = 0x20385B, drawerColor = 0x0B1935, labelColor = 0xFFFFFF),
    R.string.studio_preset_lilac to Appearance(backdrop = Backdrop.IRIS, tone = Tone.LIGHT,
        accent = 0x7955C4, shape = IconShape.FLOWER, themed = true, paint = IconPaint.PASTEL,
        dockRadius = 40, opacity = 60, dockColor = 0xE9D1FF, searchColor = 0xF9EFFF,
        folderColor = 0xF1DFFF, glassDock = true, glassFolders = true, header = Header.FLOWER),
    R.string.studio_preset_lagoon to Appearance(backdrop = Backdrop.TIDE, shape = IconShape.SQUIRCLE,
        themed = true, iconPaper = 0x04394C, iconInk = 0xA7FFE5, accent = 0x007269,
        dockRadius = 20, dockSize = 90, opacity = 55, glassDock = true,
        searchColor = 0xDAFFF4, labelColor = 0x01202D, labelPills = false),
    R.string.studio_preset_sand to Appearance(backdrop = Backdrop.GRADIENT,
        gradientTop = 0xFBE5C7, gradientBottom = 0xCA8061, accent = 0x9E462D, tone = Tone.LIGHT,
        shape = IconShape.SOFT, panel = PanelShape.COMPACT, themed = true, iconInk = 0x582B22,
        iconPaper = 0xFFF0D7, drawerColor = 0xFFF6E9, dockColor = 0xFFEBCC, dockRadius = 16,
        searchColor = 0xFFFAF1, opacity = 65, boldLabels = false, rowGap = 8)
)
private val slotKeys = listOf("myStyle", "myStyle2", "myStyle3")

@Composable
internal fun StyleSheet(state: LauncherState, model: LauncherViewModel, dismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("dock", Context.MODE_PRIVATE) }
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    val initial = remember(prefs) { slotKeys.map { prefs.getString(it, null) }.toTypedArray() }
    var slots by rememberSaveable { mutableStateOf(initial.copyOf()) }
    var slot by rememberSaveable { mutableIntStateOf(0) }
    val draft = saved?.let { Appearance.decode(it) } ?: state.appearance
    var page by rememberSaveable { mutableStateOf(StudioPage.HOME) }
    var target by rememberSaveable { mutableStateOf(ColorTarget.ACCENT) }
    val pages = rememberSaveableStateHolder()
    fun edit(next: Appearance) { saved = next.encode() }
    fun preset(next: Appearance) { edit(draft.withPreset(next)) }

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
                        TextButton(onClick = { slots = initial.copyOf(); edit(Appearance()) }) {
                            Text(stringResource(R.string.reset))
                        }
                    }
                    if (pinPreview) Preview(page, state, model)
                    StudioTabs(page) { page = it }
                }
                pages.SaveableStateProvider(page.name) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp)) {
                        if (!pinPreview && !WindowInsets.isImeVisible) Preview(page, state, model)
                        when (page) {
                            StudioPage.HOME -> {
                                Section(R.string.studio_presets)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for ((label, sample) in presets) {
                                        FilterChip(draft == draft.withPreset(sample), { preset(sample) },
                                            { Text(stringResource(label)) }, leadingIcon = {
                                                Box(Modifier.size(20.dp).clip(CircleShape)
                                                    .bloomBackdrop(sample.backdrop, sample.backdrop.colors(sample)))
                                            })
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (index in slotKeys.indices) {
                                        val value = slots[index]
                                        FilterChip(slot == index, {
                                            slot = index
                                            value?.let { preset(Appearance.decode(it)) }
                                        }, label = {
                                            Text(if (index == 0) stringResource(R.string.studio_mine)
                                                else stringResource(R.string.studio_slot, index + 1))
                                        }, leadingIcon = if (value == null) null else ({
                                            Icon(Icons.Default.Check, null, Modifier.size(16.dp))
                                        }))
                                    }
                                }
                                val staged = slots[slot] != initial[slot] && slots[slot] == draft.encode()
                                TextButton(onClick = {
                                    slots = slots.copyOf().also { it[slot] = draft.encode() }
                                }, enabled = !staged) {
                                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(when {
                                        staged -> stringResource(R.string.studio_saved)
                                        slot == 0 -> stringResource(R.string.studio_save)
                                        else -> stringResource(R.string.studio_save_slot, slot + 1)
                                    })
                                }
                                HorizontalDivider()
                                BackgroundOptions(draft, ::edit)
                                if (draft.backdrop == Backdrop.GRADIENT) {
                                    TextButton(onClick = { target = ColorTarget.TOP; page = StudioPage.COLORS }) {
                                        Text(stringResource(R.string.gradient_link))
                                    }
                                }
                                Choices(R.string.studio_heading, draft.header, listOf(
                                    Header.GLANCE to R.string.studio_glance, Header.FLOWER to R.string.studio_flower,
                                    Header.DIGITAL to R.string.studio_digital, Header.HIDDEN to R.string.studio_hidden
                                )) { edit(draft.copy(header = it)) }
                                Toggle(R.string.studio_battery, draft.showBattery) { edit(draft.copy(showBattery = it)) }
                                Toggle(R.string.studio_alarm, draft.showAlarm) { edit(draft.copy(showAlarm = it)) }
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
                                Toggle(R.string.themed, draft.themed) { edit(draft.copy(themed = it)) }
                                Choices(R.string.paint_title, draft.paint.takeIf { draft.themed }, listOf(
                                    IconPaint.THEME to R.string.paint_theme, IconPaint.PASTEL to R.string.paint_pastel,
                                    IconPaint.VIVID to R.string.paint_vivid, IconPaint.MONO to R.string.paint_mono,
                                    IconPaint.INVERTED to R.string.paint_inverted
                                )) { if (it != null) edit(draft.copy(paint = it, themed = true)) }
                                if (draft.themed && (draft.iconInk != null || draft.iconPaper != null)) {
                                    Hint(R.string.paint_override)
                                    TextButton(onClick = { edit(draft.copy(iconInk = null, iconPaper = null)) }) {
                                        Text(stringResource(R.string.paint_clear))
                                    }
                                }
                                ShapeOptions(draft, ::edit)
                                Toggle(R.string.labels, draft.labels) { edit(draft.copy(labels = it)) }
                                if (draft.labels || draft.drawerLabels || draft.drawerList) {
                                    NumberSlider(R.string.studio_fonts, draft.labelSize, 10..16,
                                        unit = "${draft.labelSize} sp") { edit(draft.copy(labelSize = it)) }
                                }
                                Toggle(R.string.studio_label_pills, draft.labelPills) { edit(draft.copy(labelPills = it)) }
                                Toggle(R.string.studio_bold, draft.boldLabels) { edit(draft.copy(boldLabels = it)) }
                                HorizontalDivider()
                                Section(R.string.color)
                                ColorPicker(draft.accent) { edit(draft.copy(accent = it)) }
                            }
                            StudioPage.COLORS -> ColorControls(draft, ::edit, target) { target = it }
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
                    Button(onClick = {
                        if (!initial.contentEquals(slots)) prefs.edit {
                            for (i in slotKeys.indices) putString(slotKeys[i], slots[i])
                        }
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
    val height = LocalConfiguration.current.screenHeightDp
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        // Keep every section in sight on cover displays. Scroll on short landscape windows
        // or with large accessibility fonts instead of cutting through a tab label.
        val count = if (maxWidth < (440 * scale).dp && height >= 500) 3 else 6
        val scroll = maxWidth < (70 * count * scale).dp
        val offset = rememberScrollState()
        val tabWidth = (74 * scale).dp
        val target = with(LocalDensity.current) { (tabWidth * (selected.ordinal % count)).roundToPx() }
        LaunchedEffect(selected, scroll, target) {
            if (scroll) offset.scrollTo(target)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(colors.surfaceContainerHigh).padding(3.dp)
            .then(if (scroll) Modifier.horizontalScroll(offset) else Modifier).selectableGroup()) {
            for (pages in StudioPage.entries.chunked(count)) {
                Row(Modifier.fillMaxWidth()) {
                    for (page in pages) {
                        val active = page == selected
                        Box((if (scroll) Modifier.width(tabWidth) else Modifier.weight(1f))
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
        }
    }
}

@Composable
private fun Preview(page: StudioPage, state: LauncherState, model: LauncherViewModel) {
    if (page == StudioPage.GESTURES) return
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center) {
        if (page == StudioPage.FOLD) FoldPreview(LocalAppearance.current)
        else IconPreview(state, model, page)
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
        modifier = Modifier.semantics {
            contentDescription = title
            stateDescription = unit
        },
        valueRange = range.first.toFloat()..range.last.toFloat(), steps = (range.last - range.first) / step - 1)
}

@Composable
internal fun <T> Choices(label: Int, selected: T, options: List<Pair<T, Int>>, change: (T) -> Unit) {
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
    Toggle(R.string.studio_lock, draft.lockLayout) { edit(draft.copy(lockLayout = it)) }
    Columns(R.string.studio_homescreen, draft.columns, listOf(0, 3, 4, 5, 6)) { edit(draft.copy(columns = it)) }
    Columns(R.string.studio_folder, draft.folderColumns, listOf(2, 3, 4)) { edit(draft.copy(folderColumns = it)) }
    Hint(R.string.columns_note)
    Toggle(R.string.studio_glass_folders, draft.glassFolders) { edit(draft.copy(glassFolders = it)) }
    NumberSlider(R.string.studio_gap, draft.rowGap, 0..40, 2, stringResource(R.string.size_value, draft.rowGap)) {
        edit(draft.copy(rowGap = it))
    }
    HorizontalDivider(Modifier.padding(top = 12.dp))
    Toggle(R.string.studio_reach_drawer, draft.reachDrawer) { edit(draft.copy(reachDrawer = it)) }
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
    NumberSlider(R.string.studio_dock_size, draft.dockSize, 60..120, 5, "${draft.dockSize}%") {
        edit(draft.copy(dockSize = it))
    }
    Toggle(R.string.studio_search, draft.search) { edit(draft.copy(search = it)) }
    if (draft.search) Toggle(R.string.studio_above, draft.searchAbove) { edit(draft.copy(searchAbove = it)) }
    Toggle(R.string.studio_glass_dock, draft.glassDock && draft.dock && draft.opacity > 0) { glass ->
        edit(draft.copy(glassDock = glass, dock = glass || draft.dock,
            opacity = if (glass && draft.opacity == 0) 55 else draft.opacity))
    }
    Toggle(R.string.dock, draft.dock && draft.opacity > 0) {
        edit(draft.copy(dock = it, opacity = draft.opacity.takeIf { opacity -> opacity > 0 } ?: 65))
    }
    if (draft.dock && draft.opacity > 0) {
        NumberSlider(R.string.studio_radius, draft.dockRadius, 0..48, 2,
            stringResource(R.string.size_value, draft.dockRadius)) { edit(draft.copy(dockRadius = it)) }
        NumberSlider(R.string.studio_alpha, draft.opacity, 5..100, 5,
            "${draft.opacity}%") { edit(draft.copy(opacity = it)) }
    }
    HorizontalDivider()
    Toggle(R.string.studio_recent, draft.suggestions) { edit(draft.copy(suggestions = it)) }
    Hint(R.string.studio_privacy)
}

@Composable
private fun GestureOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    Choices(R.string.studio_motion, draft.motion, listOf(Motion.STANDARD to R.string.studio_normal,
        Motion.FAST to R.string.studio_fast, Motion.OFF to R.string.studio_off)) {
        edit(draft.copy(motion = it))
    }
    if (draft.motion != Motion.OFF) {
        LaunchOptions(draft, edit)
        Choices(R.string.studio_animate, draft.transition, listOf(Transition.FLUID to R.string.transition_fluid,
            Transition.SLIDE to R.string.transition_slide, Transition.FADE to R.string.transition_fade)) {
            edit(draft.copy(transition = it))
        }
        NumberSlider(R.string.studio_spring, draft.springiness, 0..100, 5, "${draft.springiness}%") {
            edit(draft.copy(springiness = it))
        }
        NumberSlider(R.string.studio_depth, draft.backgroundDepth, 0..100, 5, "${draft.backgroundDepth}%") {
            edit(draft.copy(backgroundDepth = it))
        }
    } else Hint(R.string.launch_off_tip)
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    val actions = listOf(HomeAction.NONE to R.string.studio_none, HomeAction.STYLE to R.string.studio_style,
        HomeAction.APPS to R.string.studio_apps, HomeAction.WIDGETS to R.string.studio_widgets,
        HomeAction.SEARCH to R.string.studio_action_search, HomeAction.SETTINGS to R.string.studio_settings,
        HomeAction.TERRACODE to R.string.studio_code, HomeAction.CALCULATOR to R.string.studio_calc,
        HomeAction.NOTES to R.string.studio_notes)
    Hint(R.string.studio_empty)
    Hint(R.string.studio_code_tip)
    Toggle(R.string.studio_haptic, draft.haptic) { edit(draft.copy(haptic = it)) }
    Choices(R.string.studio_pull, draft.swipeDown, actions) { edit(draft.copy(swipeDown = it)) }
    Choices(R.string.studio_twice, draft.doubleTap, actions) { edit(draft.copy(doubleTap = it)) }
}

@Composable
private fun LaunchOptions(draft: Appearance, edit: (Appearance) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)
        .background(colors.surfaceContainer, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp)) {
        Toggle(R.string.launch_animations, draft.launchZoom) { edit(draft.copy(launchZoom = it)) }
        if (draft.launchZoom) {
            HorizontalDivider()
            Choices(R.string.launch_effect, draft.launchEffect, listOf(
                LaunchEffect.MORPH to R.string.launch_morph,
                LaunchEffect.LIFT to R.string.launch_lift,
                LaunchEffect.DISSOLVE to R.string.launch_dissolve
            )) { edit(draft.copy(launchEffect = it)) }
            LaunchPreview(draft, Modifier.fillMaxWidth().padding(vertical = 6.dp))
            Hint(R.string.launch_replay_tip)
            NumberSlider(R.string.launch_duration, draft.launchDuration,
                launchDurations.first..launchDurations.last, launchDurations.step,
                stringResource(R.string.launch_ms, draft.launchDuration)) {
                edit(draft.copy(launchDuration = it))
            }
            if (draft.motion == Motion.FAST) {
                Text(stringResource(R.string.launch_fast_tip, draft.motion.duration(draft.launchDuration)),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Toggle(R.string.launch_return, draft.returnMotion) { edit(draft.copy(returnMotion = it)) }
        }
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
                Backdrop.AURORA -> R.string.studio_aurora
                Backdrop.GRADIENT -> R.string.studio_gradient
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
private fun IconPreview(state: LauncherState, model: LauncherViewModel, page: StudioPage) {
    val sample = LocalAppearance.current
    val entries = remember(state.apps, state.slots, sample.dockCount) {
        val favorites = state.slots.take(sample.dockCount).mapNotNull { id -> state.apps.find { it.id == id } }
        (favorites + state.apps.take(sample.dockCount)).distinctBy { it.id }.take(sample.dockCount)
    }
    val desc = stringResource(R.string.preview)
    val colors = MaterialTheme.colorScheme
    val size = if (page == StudioPage.ICONS) sample.size else sample.dockIconSize()
    val swatch = sample.backdrop.colors()
    val extras = page == StudioPage.COLORS || page == StudioPage.GRID
    Column(Modifier.widthIn(max = 468.dp).fillMaxWidth().clip(sample.panelShape())
        .semantics { contentDescription = desc }
        .background(colors.surfaceContainerHigh)
        .bloomBackdrop(sample.backdrop, swatch).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (extras && sample.searchAbove) ColorPreviewStrip(sample, swatch)
        Row(Modifier.fillMaxWidth().dockSurface(sample, sample.dockShape())
            .padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalAppearance provides sample.copy(size = size)) {
                repeat(sample.dockCount) { i ->
                    Box(Modifier.weight(1f).heightIn(min = 40.dp, max = 82.dp).padding(horizontal = 3.dp),
                        contentAlignment = Alignment.Center) {
                        val entry = entries.getOrNull(i)
                        if (entry == null) {
                            Box(Modifier.iconTile(size).background(colors.primaryContainer, sample.iconShape()),
                                contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, null, tint = colors.onPrimaryContainer)
                            }
                        } else AppIcon(entry, model, null, registerLaunch = false)
                    }
                }
            }
        }
        if (extras && !sample.searchAbove) ColorPreviewStrip(sample, swatch)
    }
}

@Composable
private fun ColorPreviewStrip(sample: Appearance, swatch: BloomColors) {
    val colors = MaterialTheme.colorScheme
    val drawer = sample.drawerColor?.asColor() ?: colors.surfaceContainer
    val folder = sample.folderColor?.asColor() ?: colors.primaryContainer
    val search = sample.searchColor?.asColor() ?: colors.surfaceContainerHigh
    val label = sample.labelColor?.asColor() ?: if (sample.backdrop == Backdrop.SYSTEM)
        colors.onSurface else swatch.ink
    val tile = RoundedCornerShape(8.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(27.dp).then(if (sample.glassFolders) Modifier.frostedPanel(folder.copy(alpha = .8f), tile)
            else Modifier.background(folder, tile)), contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(2) { Box(Modifier.size(6.dp).background(folder.readableText(), CircleShape)) }
                    }
                }
            }
        }
        Text(stringResource(R.string.preview_label), style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = label,
            fontWeight = if (sample.boldLabels) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.widthIn(max = 84.dp)
                .then(if (sample.labelPills) Modifier.background(label.readableText().copy(.65f), CircleShape)
                    else Modifier).padding(horizontal = 7.dp, vertical = 3.dp))
        if (sample.search) {
            Box(Modifier.weight(1f).height(27.dp).background(search, CircleShape)
                .padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
                Icon(Icons.Default.Search, null, Modifier.size(16.dp), tint = search.readableText())
            }
        } else Spacer(Modifier.weight(1f))
        Box(Modifier.size(27.dp).background(drawer, tile), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Menu, null, Modifier.size(16.dp), tint = drawer.readableText())
        }
    }
}

@Composable
internal fun Hint(label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Section(label: Int) {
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
