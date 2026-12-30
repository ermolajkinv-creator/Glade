package dev.terra.code

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun LitePhase.modelLabel(model: String): String {
    val prefix = when (this) {
        LitePhase.IDLE -> return model
        LitePhase.GPU -> "GPU"
        LitePhase.CPU -> "CPU"
        LitePhase.STARTING_GPU -> stringResource(R.string.lite_open_gpu)
        LitePhase.STARTING_CPU -> stringResource(R.string.lite_open_cpu)
        LitePhase.RETRY_CPU -> stringResource(R.string.lite_retry_cpu)
        LitePhase.FALLBACK -> stringResource(R.string.lite_fallback)
        LitePhase.FAILED -> stringResource(R.string.lite_error)
    }
    return "$prefix · $model"
}

@Composable
internal fun LiteControls(
    preferGpu: Boolean, phase: LitePhase, change: (Boolean) -> Unit, openGallery: () -> Unit
) {
    val color = MaterialTheme.colorScheme
    val enabled = phase !in listOf(LitePhase.STARTING_GPU, LitePhase.STARTING_CPU, LitePhase.RETRY_CPU)
    Row(
        Modifier.fillMaxWidth().toggleable(preferGpu, enabled, Role.Switch, change)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.lite_gpu), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(if (preferGpu) R.string.lite_gpu_info else R.string.lite_cpu_info),
                color = color.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = preferGpu, onCheckedChange = null, enabled = enabled)
    }
    if (phase == LitePhase.FALLBACK || phase == LitePhase.FAILED) {
        Text(stringResource(if (phase == LitePhase.FALLBACK) R.string.lite_fallback_info else R.string.lite_failed_info),
            style = MaterialTheme.typography.bodyMedium, color = color.onSurfaceVariant)
        if (phase == LitePhase.FALLBACK) {
            TextButton(onClick = { change(true) }) { Text(stringResource(R.string.lite_retry_gpu)) }
        }
    }
    FilledTonalButton(onClick = openGallery, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.lite_catalog))
    }
}
