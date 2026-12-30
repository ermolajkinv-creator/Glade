@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.glade.launcher

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

private val swatches = listOf(0x246859, 0x4267C5, 0x8952B7, 0xBB476B, 0xCE682E, 0x596066)
private fun Int.hex() = String.format(Locale.ROOT, "%06X", this)

@Composable
internal fun StyleSheet(state: LauncherState, model: LauncherViewModel, dismiss: () -> Unit) {
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    val draft = saved?.let { Appearance.decode(it) } ?: state.appearance
    fun edit(next: Appearance) { saved = next.encode() }
    var custom by rememberSaveable { mutableStateOf(false) }
    var hex by rememberSaveable { mutableStateOf("") }
    val invalid = custom && parseRGB(hex) == null
    val context = LocalContext.current
    // Keep the preview in sight while scrolling on phones. Give that space back
    // to the controls in landscape, under the keyboard or with large text.
    val pinPreview = LocalConfiguration.current.screenHeightDp >= 540 &&
        LocalDensity.current.fontScale <= 1.35f && !WindowInsets.isImeVisible
    GladeTheme(draft) {
        val colors = MaterialTheme.colorScheme
        ModalBottomSheet(
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
            contentColor = colors.onSurface
        ) {
            Column(Modifier.fillMaxHeight(.95f).imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.style), Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = { custom = false; edit(Appearance()) }) {
                        Text(stringResource(R.string.reset))
                    }
                }
                if (pinPreview) Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    IconPreview(state, model)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)) {
                    if (!pinPreview) IconPreview(state, model)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Section(R.string.size)
                        Text(stringResource(R.string.size_value, draft.size), color = colors.primary)
                    }
                    Slider(value = draft.size.toFloat(), onValueChange = { edit(draft.copy(size = it.roundToInt())) },
                        valueRange = 40f..MAX_ICON_DP.toFloat(), steps = (MAX_ICON_DP - 40) / 4 - 1)
                    Section(R.string.bloom_title)
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (choice in Backdrop.entries) {
                            val label = when (choice) {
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
                    Text(stringResource(R.string.bloom_scope), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    Toggle(R.string.bloom_dials, draft.dials) { edit(draft.copy(dials = it)) }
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
                    FlowRow(Modifier.selectableGroup()) {
                        swatches.forEach { rgb ->
                            val selected = !custom && rgb == draft.accent
                            val desc = stringResource(R.string.swatch, rgb.hex())
                            Box(Modifier.size(48.dp).clip(CircleShape)
                                .selectable(selected, role = Role.RadioButton) {
                                    custom = false
                                    edit(draft.copy(accent = rgb))
                                }.semantics { contentDescription = desc }.padding(4.dp)
                                .then(if (selected) Modifier.border(2.dp, colors.primary, CircleShape)
                                    else Modifier)
                                .padding(4.dp).background(Color(rgb or 0xff000000.toInt()), CircleShape),
                                contentAlignment = Alignment.Center) {
                                if (selected) Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = Color.White)
                            }
                        }
                    }
                    if (custom) {
                        OutlinedTextField(value = hex, onValueChange = { input ->
                            hex = input.take(8)
                            parseRGB(hex)?.let { edit(draft.copy(accent = it)) }
                        }, label = { Text(stringResource(R.string.custom)) }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), isError = invalid,
                            supportingText = { if (invalid) Text(stringResource(R.string.hex_hint)) })
                    }
                    ShapeOptions(draft, ::edit)
                    Section(R.string.columns)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (count in listOf(0, 3, 4, 5, 6)) {
                            FilterChip(selected = draft.columns == count,
                                onClick = { edit(draft.copy(columns = count)) },
                                label = { Text(if (count == 0) stringResource(R.string.auto) else count.toString()) })
                        }
                    }
                    if (draft.columns != 0) Text(stringResource(R.string.columns_note),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Toggle(R.string.labels, draft.labels) { edit(draft.copy(labels = it)) }
                    Toggle(R.string.dock, draft.dock) { edit(draft.copy(dock = it)) }
                    HorizontalDivider()
                    TextButton(onClick = { context.open(Intent(Settings.ACTION_HOME_SETTINGS)) }) {
                        Icon(Icons.Default.Home, null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.default_home))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = dismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.close))
                    }
                    Button(enabled = !invalid, onClick = {
                        model.applyAppearance(draft)
                        dismiss()
                    }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.apply)) }
                }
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
    val scale by animateFloatAsState(if (selected) 1f else .83f,
        spring(dampingRatio = .58f, stiffness = 520f), label = "Shape selection")
    FilterChip(selected = selected, onClick = change, label = { Text(stringResource(label)) },
        leadingIcon = {
            Box(Modifier.size(if (wide) 32.dp else 22.dp, 22.dp)
                .scale(scale).background(colors.primary, mask), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = colors.onPrimary)
            }
        })
}

@Composable
private fun IconPreview(state: LauncherState, model: LauncherViewModel) {
    val style = LocalAppearance.current
    val entries = remember(state.apps, state.slots) {
        val favorites = state.slots.mapNotNull { id -> state.apps.find { it.id == id } }
        (favorites + state.apps.take(SLOT_COUNT)).distinctBy { it.id }.take(SLOT_COUNT)
    }
    val desc = stringResource(R.string.preview)
    AnimatedContent(
        targetState = style.copy(columns = 0, labels = true),
        transitionSpec = {
            (fadeIn(tween(190)) + scaleIn(tween(230), initialScale = .94f)) togetherWith fadeOut(tween(150))
        },
        label = "Dock preview",
        modifier = Modifier.semantics { contentDescription = desc }
    ) { sample ->
        GladeTheme(sample) {
            val colors = MaterialTheme.colorScheme
            Row(Modifier.fillMaxWidth().clip(sample.panelShape())
                .bloomBackdrop(sample.backdrop, sample.backdrop.colors())
                .padding(5.dp).dockSurface(sample, sample.panelShape())
                .padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(SLOT_COUNT) { i ->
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
    }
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
