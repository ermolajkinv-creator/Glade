package dev.terra.code

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun RulesDialog(threadId: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val library = rememberRules()
    val starters = context.starterRules()
    val active = library.selected(threadId, starters)
    var edit by rememberSaveable(threadId) { mutableStateOf<String?>(null) }
    val canAdd = library.custom.size < RULE_COUNT_LIMIT
    val target = library.custom.find { it.id == edit }
    if (edit != null && (target != null || edit == "" && canAdd)) {
        EditRule(
            target, library.custom + starters,
            cancel = { edit = null },
            save = { title, prompt ->
                context.updateRules { it.save(threadId, target?.id, title, prompt) }
                onClose()
            },
            delete = {
                if (target != null) context.updateRules { it.delete(target.id) }
                edit = null
            }
        )
        return
    }

    fun applyRule(rule: ThreadRule?) {
        context.updateRules { it.select(threadId, rule?.id) }
        onClose()
    }

    InputDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.rule_library)) },
        text = {
            LazyColumn(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(stringResource(R.string.rule_explanation), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item { RuleRow(null, active == null, { applyRule(null) }) }
                if (library.custom.isNotEmpty()) {
                    item { RuleHeading(R.string.rule_mine) }
                    if (!canAdd) item { Text(stringResource(R.string.rule_limit, RULE_COUNT_LIMIT)) }
                    items(library.custom, key = { it.id }) { rule ->
                        RuleRow(rule, active == rule, { applyRule(rule) }, { edit = rule.id })
                    }
                }
                item { RuleHeading(R.string.rule_starter) }
                items(starters, key = { it.id }) { rule ->
                    RuleRow(rule, active == rule, { applyRule(rule) })
                }
            }
        },
        confirmButton = {
            Button(onClick = { edit = "" }, enabled = canAdd) { Text(stringResource(R.string.rule_new)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun RuleHeading(title: Int) {
    Text(stringResource(title), style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 3.dp))
}

@Composable
private fun RuleRow(rule: ThreadRule?, active: Boolean, choose: () -> Unit, edit: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(color = if (active) colors.primaryContainer else colors.surface,
        shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).selectable(active, onClick = choose, role = Role.RadioButton)
                    .heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = active, onClick = null)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(rule?.title ?: stringResource(R.string.rule_none),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (rule != null) Text(rule.prompt, style = MaterialTheme.typography.bodyMedium,
                        color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant)
                }
            }
            if (edit != null && rule != null) IconButton(onClick = edit) {
                Icon(Icons.Default.Edit, stringResource(R.string.rule_edit_named, rule.title),
                    tint = colors.primary)
            }
        }
    }
}

@Composable
private fun EditRule(
    target: ThreadRule?, rules: List<ThreadRule>, cancel: () -> Unit,
    save: (String, String) -> Unit, delete: () -> Unit
) {
    var name by rememberSaveable(target?.id) { mutableStateOf(target?.title.orEmpty()) }
    var prompt by rememberSaveable(target?.id) { mutableStateOf(target?.prompt.orEmpty()) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val duplicate = rules.any { it.id != target?.id && it.title.equals(name.trim(), ignoreCase = true) }
    val validName = name.validRuleInput(RULE_TITLE_LIMIT) && !duplicate
    val validPrompt = prompt.validRuleInput(RULE_PROMPT_LIMIT, multiline = true)
    InputDialog(
        onDismissRequest = cancel,
        title = { Text(stringResource(if (target != null) R.string.rule_edit else R.string.rule_new)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    name, { name = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    isError = name.isNotEmpty() && !validName,
                    label = { Text(stringResource(R.string.rule_name)) },
                    placeholder = { Text(stringResource(R.string.rule_name_example)) },
                    supportingText = {
                        Text(when {
                            duplicate -> stringResource(R.string.rule_title_used)
                            name.isNotEmpty() && !validName -> stringResource(R.string.rule_invalid)
                            else -> "${name.length}/$RULE_TITLE_LIMIT"
                        })
                    }
                )
                OutlinedTextField(
                    prompt, { prompt = it }, minLines = 3, maxLines = 7,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    isError = prompt.isNotEmpty() && !validPrompt,
                    label = { Text(stringResource(R.string.rule_instruction)) },
                    placeholder = { Text(stringResource(R.string.rule_example)) },
                    supportingText = {
                        Text(if (prompt.isNotEmpty() && !validPrompt && prompt.length <= RULE_PROMPT_LIMIT)
                            stringResource(R.string.rule_invalid) else "${prompt.length}/$RULE_PROMPT_LIMIT")
                    }
                )
                if (target != null) {
                    Text(stringResource(R.string.rule_edit_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { confirming = true }) {
                        Text(stringResource(R.string.rule_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { save(name, prompt) }, enabled = validName && validPrompt,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Text(stringResource(R.string.rule_save_apply))
            }
        },
        dismissButton = { TextButton(onClick = cancel) { Text(stringResource(R.string.chat_cancel)) } }
    )
    if (confirming && target != null) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.rule_delete_confirm, target.title)) },
            text = { Text(stringResource(R.string.rule_delete_note)) },
            confirmButton = {
                TextButton(onClick = delete) {
                    Text(stringResource(R.string.rule_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.chat_cancel)) }
            }
        )
    }
}
