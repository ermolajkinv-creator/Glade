@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.glade.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.roundToInt

internal val LocalEdits = compositionLocalOf<Map<String, AppStyle>> { emptyMap() }
internal val LocalEditIcon = compositionLocalOf<(String) -> Unit> { {} }

internal data class AppStyle(
    val alias: String = "",
    val shape: IconShape? = null,
    val scale: Int = 100
) {
    internal fun normalized() = copy(alias = alias.trim().shortName().trimEnd(), scale = scale.coerceIn(70, 120))
}

internal fun AppEntry.caption(edits: Map<String, AppStyle>): String =
    edits[id]?.alias?.takeIf { it.isNotBlank() } ?: label

// Truncate at a Unicode code point boundary, including when a pasted name contains emoji.
private fun String.shortName(): String {
    val end = if (codePointCount(0, length) > 48) offsetByCodePoints(0, 48) else length
    return substring(0, end).replace('\n', ' ').replace('\r', ' ').filterNot { it.isISOControl() }
}

private fun String.validEditKey() = length in 1..512 && isNotBlank() && none { it.isISOControl() }

internal fun encodeEdits(edits: Map<String, AppStyle>): String {
    val result = JSONObject()
    for ((id, item) in edits) {
        val style = item.normalized()
        if (!id.validEditKey() || style == AppStyle()) continue
        val row = JSONObject().put("alias", style.alias).put("scale", style.scale)
        style.shape?.let { row.put("shape", it.name) }
        result.put(id, row)
    }
    return result.toString()
}

internal fun decodeEdits(raw: String?): Map<String, AppStyle> {
    if (raw.isNullOrBlank()) return emptyMap()
    val json = try { JSONObject(raw) } catch (_: JSONException) { return emptyMap() }
    val result = mutableMapOf<String, AppStyle>()
    for (id in json.keys()) {
        if (!id.validEditKey()) continue
        val row = json.optJSONObject(id) ?: continue
        val shape = row.opt("shape") as? String
        val style = AppStyle(
            alias = row.opt("alias") as? String ?: "",
            shape = IconShape.entries.find { it.name == shape },
            scale = row.optInt("scale", 100)
        ).normalized()
        if (style != AppStyle()) result[id] = style
    }
    return result
}

@Composable
internal fun IconEditor(entry: AppEntry, model: LauncherViewModel, close: () -> Unit) {
    val initial = LocalEdits.current[entry.id] ?: AppStyle()
    var alias by rememberSaveable(entry.id) { mutableStateOf(initial.alias) }
    var shape by rememberSaveable(entry.id) { mutableStateOf(initial.shape) }
    var scale by rememberSaveable(entry.id) { mutableIntStateOf(initial.scale) }
    val draft = AppStyle(alias, shape, scale).normalized()
    val colors = MaterialTheme.colorScheme
    val style = LocalAppearance.current
    val scaleText = stringResource(R.string.icon_scale)

    ModalBottomSheet(onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface, contentColor = colors.onSurface) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.edit_icon), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { alias = ""; shape = null; scale = 100 }) {
                    Text(stringResource(R.string.reset))
                }
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    .background(colors.surfaceContainerHigh, RoundedCornerShape(24.dp)).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Only the preview sees the draft. Dismissing leaves every live shortcut untouched.
                    CompositionLocalProvider(LocalEdits provides mapOf(entry.id to draft)) {
                        Box(Modifier.size((style.size * 1.2f).dp), contentAlignment = Alignment.Center) {
                            AppIcon(entry, model, null)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(entry.caption(LocalEdits.current), style = MaterialTheme.typography.titleMedium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(entry.component.packageName, style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                OutlinedTextField(value = alias, onValueChange = { alias = it.shortName() },
                    label = { Text(stringResource(R.string.icon_alias)) },
                    placeholder = { Text(entry.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingText = { Text(stringResource(R.string.icon_alias_hint)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(scaleText, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text("$scale%", color = colors.primary)
                }
                Slider(value = scale.toFloat(), onValueChange = { scale = it.roundToInt() },
                    modifier = Modifier.semantics { contentDescription = scaleText },
                    valueRange = 70f..120f, steps = 9)
                Text(stringResource(R.string.shape), style = MaterialTheme.typography.titleSmall)
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(shape == null, { shape = null }, { Text(stringResource(R.string.icon_default)) })
                    IconShape.entries.forEach { option ->
                        val title = when (option) {
                            IconShape.CIRCLE -> R.string.circle
                            IconShape.SOFT -> R.string.soft
                            IconShape.TILE -> R.string.tile
                            IconShape.SQUIRCLE -> R.string.shape_squircle
                            IconShape.FLOWER -> R.string.shape_flower
                            IconShape.CLOVER -> R.string.shape_clover
                            IconShape.DIAMOND -> R.string.shape_diamond
                            IconShape.LEAF -> R.string.shape_leaf
                        }
                        FilterChip(shape == option, { shape = option }, { Text(stringResource(title)) },
                            leadingIcon = {
                                Box(Modifier.size(18.dp).background(colors.primary, style.copy(shape = option).iconShape()))
                            })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = close, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.close))
                }
                Button(onClick = { model.editIcon(entry.id, draft); close() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.apply))
                }
            }
        }
    }
}
