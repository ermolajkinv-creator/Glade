package dev.terra.code

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun WebChoice(space: Space, current: WebMode, question: String?, choose: (WebMode?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { choose(null) },
        icon = { GlyphIcon(Glyph.Globe, 25, colors.primary) },
        title = { Text(stringResource(R.string.lm_web_consent)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (question != null) {
                    Surface(color = colors.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
                        Text(question, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(stringResource(R.string.lm_web_notice))
                Text(stringResource(when (space) {
                    Space.CHAT -> R.string.web_chat
                    Space.CODE -> R.string.web_code
                    Space.BOTS -> R.string.web_bot
                }), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (current != WebMode.AUTO) {
                    Button({ choose(WebMode.AUTO) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.web_auto_enable))
                    }
                }
                FilledTonalButton({ choose(WebMode.ONCE) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.lm_web_enable))
                }
                if (current != WebMode.OFF) {
                    OutlinedButton({ choose(WebMode.OFF) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.web_off))
                    }
                }
            }
        },
        confirmButton = { TextButton({ choose(null) }) { Text(stringResource(R.string.chat_cancel)) } }
    )
}
