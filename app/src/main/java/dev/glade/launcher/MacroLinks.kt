package dev.glade.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

private const val MACRO_PACKAGE = "com.arlosoft.macrodroid"
private const val MACRO_PREFIX = "dev.glade.launcher.home.MACRO."
private val macroIdPattern = Regex("[A-Za-z][A-Za-z0-9_]{0,47}")

/** Only this app's action namespace is allowed. No component, URI or extras are user supplied. */
@ConsistentCopyVisibility
internal data class MacroLink private constructor(val label: String, val id: String) {
    val action: String get() = MACRO_PREFIX + id

    companion object {
        fun parse(name: String, trigger: String): MacroLink? {
            val label = name.trim()
            val id = trigger.trim().removePrefix(MACRO_PREFIX)
            if (label.length !in 1..64 || label.any { it.isISOControl() }) return null
            return if (macroIdPattern.matches(id)) MacroLink(label, id) else null
        }
    }
}

internal fun List<MacroLink>.findMacro(query: String): MacroLink? {
    val token = query.trim()
    return firstOrNull { it.label.equals(token, ignoreCase = true) }
        ?: firstOrNull { it.id == token || it.action == token }
}

internal fun List<MacroLink>.conflicts(link: MacroLink) = any {
    it.label.equals(link.label, ignoreCase = true) || it.id.equals(link.id, ignoreCase = true)
}

@Suppress("DEPRECATION")
private fun Context.hasMacroDroid() = try {
    packageManager.getApplicationInfo(MACRO_PACKAGE, 0).enabled
} catch (_: PackageManager.NameNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

private fun Context.requestMacro(link: MacroLink): Int {
    if (!hasMacroDroid()) return R.string.macro_missing
    return try {
        sendBroadcast(Intent(link.action).setPackage(MACRO_PACKAGE))
        // sendBroadcast has no result. Only the receiver can report execution.
        R.string.macro_sent
    } catch (_: SecurityException) {
        R.string.macro_failed
    }
}

private enum class LinkAction { SEND, REMOVE }

@Composable
internal fun MacroPane(initial: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("terrak_macro_links", Context.MODE_PRIVATE) }
    var links by remember(prefs) { mutableStateOf(prefs.all.mapNotNull { (id, value) ->
        (value as? String)?.let { MacroLink.parse(it, id) }
    }.sortedBy { it.label.lowercase() }) }
    var available by remember { mutableStateOf(context.hasMacroDroid()) }
    LifecycleResumeEffect(context) {
        available = context.hasMacroDroid()
        onPauseOrDispose { }
    }

    val match = remember(initial, links) { links.findMacro(initial) }
    var focused by rememberSaveable(initial) { mutableStateOf(match?.id) }
    val ordered = remember(links, focused) { links.sortedBy { it.id != focused } }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable(initial) { mutableStateOf(initial.isNotBlank() && match == null) }
    var name by rememberSaveable(initial) {
        mutableStateOf(if (match == null && initial.trim().length <= 64) initial.trim() else "")
    }
    var trigger by rememberSaveable(initial) { mutableStateOf("") }
    // Never restore a pending confirmation after recreation or infer permission from a query.
    var pending by remember(initial) { mutableStateOf<Pair<String, LinkAction>?>(null) }
    val scroll = rememberLazyListState()
    LaunchedEffect(initial, focused, editing) { scroll.scrollToItem(0) }

    LazyColumn(modifier.fillMaxWidth().heightIn(max = 760.dp).imePadding(), state = scroll,
        contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("macro:header") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!editing) {
                    FilledTonalButton(onClick = { editing = true; pending = null }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.macro_add))
                    }
                }
                TextButton(onClick = { showHelp = !showHelp }) { Text(stringResource(R.string.macro_setup)) }
            }
            if (showHelp) Hint(R.string.macro_guide)
            if (!available) Hint(R.string.macro_missing)
            else TextButton(onClick = {
                val launch = context.packageManager.getLaunchIntentForPackage(MACRO_PACKAGE)
                if (launch != null) context.open(launch) else context.notifyUser(R.string.failed)
            }) { Text(stringResource(R.string.macro_open)) }
        }
        if (editing) item("macro:editor") {
            val draft = MacroLink.parse(name, trigger)
            val conflict = draft != null && links.conflicts(draft)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { if (it.length <= 64) name = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.macro_name)) })
                OutlinedTextField(trigger, { if (it.length <= MACRO_PREFIX.length + 48) trigger = it },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.macro_id)) },
                    isError = conflict || (trigger.isNotBlank() && MacroLink.parse("a", trigger) == null),
                    supportingText = {
                        Text(when {
                            conflict -> stringResource(R.string.macro_taken)
                            draft != null -> draft.action
                            else -> stringResource(R.string.macro_id_tip)
                        })
                    })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { editing = false; name = ""; trigger = "" }) {
                        Text(stringResource(R.string.close))
                    }
                    Button(enabled = draft != null && !conflict, onClick = {
                        if (draft != null && !links.conflicts(draft)) {
                            prefs.edit().putString(draft.id, draft.label).apply()
                            links = links + draft
                            focused = draft.id
                            name = ""
                            trigger = ""
                            editing = false
                        }
                    }) { Text(stringResource(R.string.macro_save)) }
                }
            }
        }
        if (!editing && links.isEmpty()) item("macro:empty") { Hint(R.string.macro_empty) }
        items(ordered, key = { it.id }) { link ->
            val action = pending?.takeIf { it.first == link.id }?.second
            MacroCard(link, focused == link.id, available, action,
                select = { next -> pending = next?.let { link.id to it } },
                confirm = {
                    if (action != null && pending == (link.id to action)) {
                        pending = null
                        when (action) {
                            LinkAction.SEND -> context.notifyUser(context.requestMacro(link))
                            LinkAction.REMOVE -> {
                                prefs.edit().remove(link.id).apply()
                                links = links - link
                                if (focused == link.id) focused = null
                            }
                        }
                    }
                })
        }
        item("macro:note") { Hint(R.string.macro_local) }
    }
}

@Composable
private fun MacroCard(link: MacroLink, highlighted: Boolean, available: Boolean, action: LinkAction?,
                      select: (LinkAction?) -> Unit, confirm: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = if (highlighted) colors.secondaryContainer else colors.surfaceContainerHigh) {
        Column(Modifier.padding(14.dp)) {
            Text(link.label, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text(link.action, style = MaterialTheme.typography.bodySmall)
            if (action == null) {
                TextButton(onClick = {
                    val clip = ClipData.newPlainText("MacroDroid Action", link.action)
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    if (clipboard == null) context.notifyUser(R.string.failed)
                    else try {
                        clipboard.setPrimaryClip(clip)
                        context.notifyUser(R.string.macro_copied)
                    } catch (_: SecurityException) { context.notifyUser(R.string.failed) }
                }) { Text(stringResource(R.string.macro_copy)) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { select(LinkAction.SEND) }, enabled = available) {
                        Text(stringResource(R.string.macro_run))
                    }
                    TextButton(onClick = { select(LinkAction.REMOVE) }) {
                        Text(stringResource(R.string.macro_remove))
                    }
                }
            } else {
                val send = action == LinkAction.SEND
                Text(stringResource(if (send) R.string.macro_confirm else R.string.macro_forget, link.label),
                    modifier = Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = confirm, enabled = !send || available) {
                    Text(stringResource(if (send) R.string.macro_send else R.string.macro_delete))
                }
                TextButton(onClick = { select(null) }) { Text(stringResource(R.string.close)) }
            }
        }
    }
}
