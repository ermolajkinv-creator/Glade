package dev.terra.code

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ModelManager(modifier: Modifier, onChanged: () -> Unit) {
    val context = LocalContext.current
    val transfer by ModelTransfer.state.collectAsStateWithLifecycle()
    val other by LiteTransfer.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf<ModelSource?>(null) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var previousRevision by remember { mutableLongStateOf(transfer.revision) }
    LaunchedEffect(transfer.revision) {
        if (previousRevision != transfer.revision) {
            previousRevision = transfer.revision
            onChanged()
        }
    }

    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            choosing = true
            try {
                choice = withContext(Dispatchers.IO) { context.selectedModelFile(uri, "GGUF") }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                context.notifyUser(R.string.model_file_error)
            } finally { choosing = false }
        }
    }

    val installed = remember(transfer.revision) { context.terraModelName() }
    val modelSize = remember(transfer.revision) { context.terraModel().length() }
    fun size(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)
    val color = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("GGUF · llama.cpp", style = type.titleMedium)
        if (installed.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp), color = color.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(installed, style = type.titleSmall)
                        Text(stringResource(R.string.model_storage, size(modelSize)), style = type.bodySmall)
                    }
                    if (!transfer.busy && !other.busy) IconButton(onClick = { removing = true }) {
                        Icon(Icons.Default.Delete, stringResource(R.string.model_delete), tint = color.error)
                    }
                }
            }
        } else if (!transfer.busy) {
            Text(stringResource(R.string.model_privacy), style = type.bodySmall, color = color.onSurfaceVariant)
        }
        if (transfer.message != 0)
            Text(stringResource(transfer.message), style = type.bodyMedium, color = color.onSurface)
        if (transfer.busy) {
            if (transfer.total > 0) {
                val fraction = (transfer.bytes.toFloat() / transfer.total).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                Text("${size(transfer.bytes)} / ${size(transfer.total)} · ${(fraction * 100).toInt()}%",
                    style = type.labelLarge)
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (transfer.bytes > 0) Text(size(transfer.bytes), style = type.labelLarge)
            }
            if (transfer.message != R.string.model_removing) {
                TextButton(onClick = { ModelTransfer.cancel() }) { Text(stringResource(R.string.model_stop)) }
            }
        } else {
            Button(
                onClick = { choice = qwenModel }, enabled = !choosing && !other.busy, modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.hub_qwen, size(qwenModel.size))) }
            OutlinedButton(
                onClick = { browsing = true }, enabled = !choosing && !other.busy, modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.hub_open)) }
            OutlinedButton(
                onClick = {
                    try { importFile.launch(arrayOf("*/*")) }
                    catch (_: Exception) { context.notifyUser(R.string.model_file_error) }
                }, enabled = !choosing && !other.busy, modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.model_import)) }
            Text(stringResource(R.string.model_compatibility), style = type.bodySmall, color = color.onSurfaceVariant)
        }
    }
    if (browsing && !transfer.busy) {
        ModelHubDialog(onDismiss = { browsing = false }) { file ->
            choice = ModelSource(null, file.file.substringAfterLast('/'), file.size, file)
        }
    }
    val pending = choice
    if (pending != null || removing) {
        fun dismiss() { choice = null; removing = false }
        AlertDialog(
            onDismissRequest = ::dismiss,
            title = { Text(stringResource(if (pending == null) R.string.model_delete else R.string.model_install)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(pending?.remote?.file ?: pending?.title ?: installed, style = type.titleSmall)
                    pending?.remote?.let { file ->
                        Text(file.repo, style = type.labelLarge, color = color.primary)
                        Text(stringResource(R.string.hub_check), style = type.bodySmall)
                    }
                    if (pending != null) {
                        if (pending == qwenModel) Text(stringResource(R.string.model_info))
                        Text(if (pending.size > 0) size(pending.size) else stringResource(R.string.model_unknown_size))
                        Text(stringResource(if (pending.uri == null) R.string.model_traffic else R.string.model_trust))
                        if (installed.isNotEmpty()) Text(stringResource(R.string.model_replace))
                    } else Text(stringResource(R.string.model_remove_prompt))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dismiss()
                    browsing = false
                    ModelTransfer.start(context, pending)
                }, enabled = !transfer.busy && !other.busy) {
                    Text(stringResource(if (pending == null) R.string.model_delete else R.string.model_install))
                }
            },
            dismissButton = {
                TextButton(onClick = ::dismiss) { Text(stringResource(android.R.string.cancel)) }
            }
        )
    }
}
