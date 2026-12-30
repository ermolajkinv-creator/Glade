package dev.terra.code

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun MindPanel(
    modifier: Modifier, space: Space, enabled: Boolean, recent: List<Pair<String, String>>,
    selectedId: String, onNew: () -> Unit, switch: (Space) -> Unit, history: () -> Unit,
    tools: () -> Unit, gallery: () -> Unit, open: (String) -> Unit
) {
    val c = MaterialTheme.colorScheme
    Column(modifier.fillMaxHeight().background(c.surfaceContainerLowest)
        .verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 13.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 7.dp).heightIn(min = 45.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphIcon(Glyph.Atom, 26)
            Text("TerraCode", fontSize = 21.sp, letterSpacing = (-.65).sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(15.dp))
        PanelAction(Glyph.Plus, stringResource(R.string.ai_new), enabled, onNew, prominent = true)
        Spacer(Modifier.height(14.dp))
        PanelAction(Glyph.Bubble, stringResource(R.string.lm_dialog), enabled, { switch(Space.CHAT) }, space == Space.CHAT)
        PanelAction(Glyph.History, stringResource(R.string.lm_history), enabled, history)
        PanelAction(Glyph.Tools, stringResource(R.string.ai_tools), enabled, tools)
        PanelAction(Glyph.Gallery, stringResource(R.string.lm_gallery), enabled, gallery)
        PanelAction(Glyph.Code, stringResource(R.string.lm_code), enabled, { switch(Space.CODE) }, space == Space.CODE)
        PanelAction(Glyph.Bot, "LittleTerras", enabled, { switch(Space.BOTS) }, space == Space.BOTS)
        HorizontalDivider(Modifier.padding(vertical = 14.dp))
        Text(stringResource(R.string.lm_recent), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 9.dp, bottom = 5.dp))
        if (recent.isEmpty()) Text(stringResource(R.string.lm_no_recent), Modifier.padding(9.dp),
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        for ((key, title) in recent.take(8)) {
            val current = key == selectedId
            Text(title.ifBlank { stringResource(R.string.ai_empty) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (current) c.surfaceContainerHighest else Color.Transparent)
                    .semantics { selected = current }.clickable(enabled = enabled) { open(key) }
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                fontSize = 15.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
internal fun PanelAction(glyph: Glyph, label: String, enabled: Boolean, action: () -> Unit,
                         active: Boolean = false, prominent: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val bg = when {
        prominent -> c.primary
        active -> c.surfaceContainerHighest
        else -> Color.Transparent
    }
    val fg = if (prominent) c.onPrimary else c.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(12.dp)).background(bg)
        .semantics { selected = active }.clickable(enabled = enabled, onClick = action)
        .heightIn(min = 41.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(glyph, 17, fg)
        Text(label, fontSize = if (glyph == Glyph.Gallery) 14.sp else 15.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = fg, fontWeight = if (prominent || active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
internal fun MindHeader(wide: Boolean, title: String, model: String, enabled: Boolean, showMenu: () -> Unit,
                        openModel: () -> Unit, newChat: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = if (wide) 24.dp else 4.dp, end = 8.dp, top = 4.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!wide) IconButton(onClick = showMenu) { Icon(Icons.Default.Menu, stringResource(R.string.lm_menu)) }
        val modelLabel = stringResource(R.string.chat_model)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = openModel)
            .semantics { contentDescription = modelLabel }.padding(vertical = 3.dp)) {
            Text(title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(model, Modifier.weight(1f, fill = false), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.padding(start = 3.dp).size(15.dp), tint = c.onSurfaceVariant)
            }
        }
        if (!wide) IconButton(onClick = newChat, enabled = enabled) {
            Icon(Icons.Default.Add, stringResource(R.string.ai_new))
        }
    }
}
