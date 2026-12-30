package dev.terra.code

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun Context.notifyUser(label: Int) {
    val app = applicationContext
    val main = android.os.Looper.getMainLooper()
    if (android.os.Looper.myLooper() == main) Toast.makeText(app, label, Toast.LENGTH_SHORT).show()
    else android.os.Handler(main).post { Toast.makeText(app, label, Toast.LENGTH_SHORT).show() }
}

internal fun Context.open(intent: Intent): Boolean {
    try {
        if (this !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    } catch (_: ActivityNotFoundException) {
        notifyUser(R.string.failed)
    } catch (_: SecurityException) {
        notifyUser(R.string.failed)
    }
    return false
}

@Composable
internal fun Hint(label: Int) {
    Text(stringResource(label), Modifier.padding(vertical = 6.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private enum class PocketPage(val brand: Int, val title: Int, val summary: Int) {
    CALCULATOR(R.string.tool_calc, R.string.pocket_calculator, R.string.tool_calc_summary),
    NOTES(R.string.tool_notes, R.string.pocket_notes, R.string.tool_notes_summary),
    MACRO(R.string.tool_macro, R.string.tool_macro, R.string.tool_macro_summary)
}

private data class ToolApp(val label: String, val component: ComponentName)
private val launchPrefix = Regex("^(?:open|launch|show|открой|открыть|покажи|запусти|запустить) +", RegexOption.IGNORE_CASE)

// Query only visible launcher activities, and only after an explicit search.
// The component comes from PackageManager, never from chat or user-supplied intent data.
@Suppress("DEPRECATION")
private fun Context.searchTools(text: String): List<ToolApp> {
    val term = text.trim().replaceFirst(launchPrefix, "").trim()
    if (term.isEmpty()) return emptyList()
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val pm = packageManager
    return pm.queryIntentActivities(launcher, 0).mapNotNull { result ->
        val activity = result.activityInfo ?: return@mapNotNull null
        if (!activity.exported || !activity.enabled || activity.packageName == packageName) return@mapNotNull null
        val label = result.loadLabel(pm).toString().filterNot(Char::isISOControl).trim()
            .take(100).ifBlank { activity.packageName }
        if (!label.contains(term, true) && !activity.packageName.contains(term, true)) return@mapNotNull null
        ToolApp(label, ComponentName(activity.packageName, activity.name))
    }.distinctBy { it.component }.sortedWith(
        compareBy<ToolApp> { !it.label.equals(term, true) }.thenBy { !it.label.startsWith(term, true) }
            .thenBy { it.label.lowercase() }.thenBy { it.component.packageName }
    )
}

@Composable
internal fun TerraTools(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val palette = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var page by rememberSaveable { mutableStateOf<PocketPage?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    // A restored text field is never a pending confirmation.
    var preview by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<ToolApp?>(null) }
    var failed by remember { mutableStateOf(false) }
    val phone = remember(preview, query) { if (preview) parsePhoneCommand(query) else null }
    val app = chosen
    val list = rememberLazyListState()

    var attempt by remember { mutableIntStateOf(0) }
    // Keep a match list only for the current review. Selecting a result and
    // backing out of its confirmation must not reload the package catalogue.
    val matches = if (preview && phone == null) key(query, attempt) {
        val term = query
        produceState<Result<List<ToolApp>>?>(null) {
            value = withContext(Dispatchers.IO) {
                try { Result.success(context.searchTools(term)) }
                catch (e: SecurityException) { Result.failure(e) }
            }
        }.value
    } else null
    val apps = matches?.getOrNull().orEmpty()

    fun resetPreview() {
        preview = false
        chosen = null
        failed = false
    }
    fun review(value: String) {
        if (value.isBlank()) return
        focus.clearFocus()
        query = value
        preview = true
        failed = false
        chosen = null
    }
    fun back() {
        focus.clearFocus()
        when {
            page != null -> page = null
            chosen != null -> { chosen = null; failed = false }
            preview -> resetPreview()
            else -> onDismiss()
        }
    }
    BackHandler(onBack = ::back)
    LaunchedEffect(preview, app) {
        if (preview) list.scrollToItem(0)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::back) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.tool_back))
            }
            Text(stringResource(page?.brand ?: R.string.tool_title), Modifier.weight(1f),
                style = type.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val body = Modifier.weight(1f).fillMaxWidth()
        when (page) {
            PocketPage.CALCULATOR -> CalculatorPane("", body)
            PocketPage.NOTES -> NotesPane("", body)
            PocketPage.MACRO -> MacroPane("", body)
            null -> LazyColumn(body, state = list, contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("command") {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(256); resetPreview() },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        label = { Text(stringResource(R.string.tool_query), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            FilledIconButton(onClick = { review(query) }, enabled = query.isNotBlank()) {
                                Icon(Icons.Default.Search, stringResource(R.string.tool_preview))
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { review(query) })
                    )
                }
                when {
                    phone != null || app != null -> item("approval") {
                        Surface(color = palette.primaryContainer, shape = RoundedCornerShape(24.dp)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.tool_approval), style = type.labelLarge)
                                Text(app?.label ?: stringResource(requireNotNull(phone).title),
                                    style = type.titleLarge)
                                val detail = app?.component?.packageName ?: phone?.argument.orEmpty()
                                if (detail.isNotEmpty()) Text(detail, style = type.bodyLarge)
                                if (failed) Text(stringResource(R.string.failed), style = type.bodyMedium)
                                Button(onClick = {
                                    if (!preview || chosen != app || parsePhoneCommand(query) != phone) return@Button
                                    val success = when {
                                        phone != null -> context.executePhone(phone)
                                        app != null -> context.open(Intent.makeMainActivity(app.component)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
                                        else -> false
                                    }
                                    if (success) {
                                        resetPreview()
                                        query = ""
                                    } else failed = true
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(if (app == null) R.string.tool_run else R.string.tool_open))
                                }
                                TextButton(onClick = ::back, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(android.R.string.cancel))
                                }
                            }
                        }
                    }
                    preview && matches == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    preview && matches?.isFailure == true -> item {
                        Hint(R.string.failed)
                        TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.tool_retry)) }
                    }
                    preview && apps.isEmpty() -> item { Hint(R.string.tool_empty) }
                    preview -> {
                        item { Text(stringResource(R.string.tool_apps), style = type.titleSmall) }
                        items(apps, key = { it.component.flattenToString() }) { result ->
                            Surface(onClick = { chosen = result }, shape = RoundedCornerShape(18.dp),
                                color = palette.surfaceContainerHigh) {
                                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                    Text(result.label, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        style = type.titleMedium)
                                    Text(result.component.packageName, color = palette.onSurfaceVariant,
                                        style = type.bodySmall)
                                }
                            }
                        }
                    }
                    else -> {
                        item("examples") {
                            Text(stringResource(R.string.tool_example), style = type.labelLarge, color = palette.primary)
                            Row(Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (label in listOf(R.string.tool_timer, R.string.tool_wifi, R.string.tool_alarm,
                                    R.string.tool_volume, R.string.tool_map)) {
                                    val example = stringResource(label)
                                    SuggestionChip(onClick = { review(example) }, label = { Text(example) })
                                }
                            }
                        }
                        items(PocketPage.entries, key = { it.name }) { target ->
                            ToolCard(target) {
                                focus.clearFocus()
                                page = target
                            }
                        }
                    }
                }
                item("privacy") { Hint(R.string.tool_local) }
            }
        }
    }
}

@Composable
private fun ToolCard(item: PocketPage, openPage: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val color = when (item) {
        PocketPage.CALCULATOR -> palette.primaryContainer
        PocketPage.NOTES -> palette.tertiaryContainer
        PocketPage.MACRO -> palette.secondaryContainer
    }
    Surface(onClick = openPage, shape = RoundedCornerShape(24.dp), color = palette.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = color) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    when (item) {
                        PocketPage.CALCULATOR -> Text("±", style = type.headlineMedium)
                        PocketPage.NOTES -> Icon(Icons.Default.Edit, null)
                        PocketPage.MACRO -> Icon(Icons.Default.PlayArrow, null)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(item.title), style = type.titleMedium)
                Text(stringResource(item.summary), style = type.bodyMedium, color = palette.onSurfaceVariant)
            }
        }
    }
}
