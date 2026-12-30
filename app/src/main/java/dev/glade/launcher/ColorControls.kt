@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.glade.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

private val swatches = listOf(
    0x246859, 0x4267C5, 0x8952B7, 0xBB476B, 0xCE682E, 0x596066,
    0x85ECD3, 0x95CDFF, 0xD5B8FF, 0xFFB2C4, 0xFFD188, 0xEDF1F5,
    0x000000, 0x18223E, 0x594135, 0xFFFFFF
)

private fun Int.hex() = String.format(Locale.ROOT, "%06X", this)

/** RGB overrides only. Null delegates to the current palette or app icon. */
@Composable
internal fun ColorPicker(selected: Int?, onPick: (Int?) -> Unit) {
    var input by rememberSaveable { mutableStateOf<String?>(null) }
    var editingColor by rememberSaveable { mutableStateOf(selected) }
    // A draft reset or preset picked on another tab may replace this color.
    LaunchedEffect(selected) {
        if (editingColor != selected) {
            input = null
            editingColor = selected
        }
    }
    val colors = MaterialTheme.colorScheme
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.Center) {
        FilterChip(selected == null && input == null, { input = null; onPick(null) },
            { Text(stringResource(R.string.auto)) })
        FilterChip(input != null, { input = selected?.hex().orEmpty() },
            { Text(stringResource(R.string.custom)) })
        if (selected != null) {
            Text("#" + selected.hex(), Modifier.align(Alignment.CenterVertically),
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
    input?.let { hex ->
        val invalid = parseRGB(hex) == null
        OutlinedTextField(value = hex, onValueChange = { value ->
            input = value.take(8)
            parseRGB(value)?.let {
                editingColor = it
                onPick(it)
            }
        }, label = { Text(stringResource(R.string.custom)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), isError = invalid && hex.isNotEmpty(),
            placeholder = { Text("#246859") },
            supportingText = { if (invalid) Text(stringResource(R.string.hex_hint)) })
    }
    FlowRow(Modifier.fillMaxWidth().selectableGroup()) {
        for (rgb in swatches) {
            val active = selected == rgb
            val desc = stringResource(R.string.swatch, rgb.hex())
            val shade = rgb.asColor()
            Box(Modifier.size(48.dp).clip(CircleShape)
                .selectable(active, role = Role.RadioButton) { input = null; onPick(rgb) }
                .semantics { contentDescription = desc }.padding(3.dp)
                .then(if (active) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
                .padding(4.dp).border(1.dp, colors.outline.copy(alpha = .24f), CircleShape)
                .background(shade, CircleShape), contentAlignment = Alignment.Center) {
                if (active) Icon(Icons.Default.Check, null, Modifier.size(20.dp),
                    tint = if (shade.luminance() > .18f) Color.Black else Color.White)
            }
        }
    }
}

/** Keep target selection and side effects together. Picking a color makes the element visible. */
internal enum class ColorTarget(val label: Int) {
    ACCENT(R.string.color), INK(R.string.color_ink), PAPER(R.string.color_paper),
    LABELS(R.string.color_labels), DOCK(R.string.color_dock), SEARCH(R.string.color_search),
    FOLDER(R.string.color_folder), DRAWER(R.string.color_drawer),
    TOP(R.string.color_top), BOTTOM(R.string.color_bottom);

    fun read(s: Appearance): Int? = when (this) {
        ACCENT -> s.accent
        INK -> s.iconInk
        PAPER -> s.iconPaper
        LABELS -> s.labelColor
        DOCK -> s.dockColor
        SEARCH -> s.searchColor
        FOLDER -> s.folderColor
        DRAWER -> s.drawerColor
        TOP -> s.gradientTop
        BOTTOM -> s.gradientBottom
    }

    fun apply(s: Appearance, rgb: Int?) = when (this) {
        ACCENT -> s.copy(accent = rgb)
        INK -> s.copy(iconInk = rgb, themed = s.themed || rgb != null)
        PAPER -> s.copy(iconPaper = rgb, themed = s.themed || rgb != null)
        LABELS -> s.copy(labelColor = rgb)
        DOCK -> s.copy(dockColor = rgb, dock = s.dock || rgb != null,
            opacity = if (rgb != null && s.opacity == 0) 55 else s.opacity)
        SEARCH -> s.copy(searchColor = rgb, search = s.search || rgb != null)
        FOLDER -> s.copy(folderColor = rgb)
        DRAWER -> s.copy(drawerColor = rgb)
        TOP -> s.copy(gradientTop = rgb ?: Appearance().gradientTop, backdrop = Backdrop.GRADIENT)
        BOTTOM -> s.copy(gradientBottom = rgb ?: Appearance().gradientBottom, backdrop = Backdrop.GRADIENT)
    }
}

@Composable
private fun TargetDot(rgb: Int?) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(22.dp).border(1.dp, colors.outlineVariant, CircleShape)
        .background(rgb?.asColor() ?: colors.surface, CircleShape), contentAlignment = Alignment.Center) {
        if (rgb == null) Box(Modifier.size(10.dp).background(colors.primary, CircleShape))
    }
}

@Composable
internal fun ColorControls(draft: Appearance, edit: (Appearance) -> Unit,
                           target: ColorTarget, choose: (ColorTarget) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Choices(R.string.color_theme, draft.tone, listOf(Tone.SYSTEM to R.string.tone_system,
        Tone.LIGHT to R.string.tone_light, Tone.DARK to R.string.tone_dark)) {
        edit(draft.copy(tone = it))
    }
    Section(R.string.color_target)
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Surface(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp), color = colors.surfaceContainerHigh) {
            Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TargetDot(target.read(draft))
                Text(stringResource(target.label), Modifier.weight(1f), maxLines = 2,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Icon(Icons.Default.KeyboardArrowDown, null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 420.dp)) {
            for (choice in ColorTarget.entries) {
                DropdownMenuItem(text = { Text(stringResource(choice.label)) },
                    leadingIcon = { TargetDot(choice.read(draft)) },
                    trailingIcon = { if (choice == target) Icon(Icons.Default.Check, null) },
                    onClick = { choose(choice); expanded = false })
            }
        }
    }
    key(target) {
        ColorPicker(target.read(draft)) { edit(target.apply(draft, it)) }
    }
    if (target == ColorTarget.TOP || target == ColorTarget.BOTTOM) {
        Hint(R.string.gradient_hint)
    } else if (target == ColorTarget.INK || target == ColorTarget.PAPER) {
        Hint(R.string.paint_hint)
        if (draft.iconInk != null && draft.iconPaper != null) {
            val ink = draft.iconInk.asColor().luminance()
            val paper = draft.iconPaper.asColor().luminance()
            if ((maxOf(ink, paper) + .05f) / (minOf(ink, paper) + .05f) < 2.8f) {
                Text(stringResource(R.string.color_contrast), style = MaterialTheme.typography.bodySmall,
                    color = colors.error)
            }
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    TextButton(onClick = {
        val standard = Appearance()
        edit(draft.copy(accent = null, iconInk = null, iconPaper = null, labelColor = null,
            dockColor = null, searchColor = null, drawerColor = null, folderColor = null,
            gradientTop = standard.gradientTop, gradientBottom = standard.gradientBottom))
    }) { Text(stringResource(R.string.clear_colors)) }
}
