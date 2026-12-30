package dev.terra.code

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    // Assist and launcher entries share the same workspace. Never ingest the
    // foreground app, a screenshot or text from an incoming intent.
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scheme = if (isSystemInDarkTheme()) darkColorScheme(
                background = Color(0xFF131313), surface = Color(0xFF131313),
                onBackground = Color(0xFFE9E9E9), onSurface = Color(0xFFE9E9E9),
                surfaceContainerLowest = Color(0xFF1C1C1C), surfaceContainer = Color(0xFF262626),
                surfaceContainerLow = Color(0xFF1D1D1D), surfaceContainerHigh = Color(0xFF303030),
                surfaceContainerHighest = Color(0xFF353535),
                primary = Color(0xFFE2E2E2), onPrimary = Color(0xFF101010),
                primaryContainer = Color(0xFF333333), onPrimaryContainer = Color(0xFFF0F0F0),
                secondaryContainer = Color(0xFF323232), onSecondaryContainer = Color(0xFFF1F1F1),
                secondary = Color(0xFFDADADA), outline = Color(0xFF999999),
                onSurfaceVariant = Color(0xFFC0C0C0), outlineVariant = Color(0xFF494949)
            ) else lightColorScheme(
                background = Color(0xFFFCFCFA), surface = Color(0xFFFCFCFA),
                onBackground = Color(0xFF20201E), onSurface = Color(0xFF20201E),
                surfaceContainerLowest = Color(0xFFF3F3F0), surfaceContainer = Color(0xFFF0F0ED),
                surfaceContainerLow = Color(0xFFF4F4F1), surfaceContainerHigh = Color(0xFFE8E8E5),
                surfaceContainerHighest = Color(0xFFE1E1DD),
                primary = Color(0xFF242422), onPrimary = Color.White,
                primaryContainer = Color(0xFFE8E8E5), onPrimaryContainer = Color(0xFF171715),
                secondaryContainer = Color(0xFFE4E4DF), onSecondaryContainer = Color(0xFF262624),
                secondary = Color(0xFF41413F), outline = Color(0xFF787874),
                onSurfaceVariant = Color(0xFF5C5C58), outlineVariant = Color(0xFFD7D7D1)
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                        TerraChat(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
