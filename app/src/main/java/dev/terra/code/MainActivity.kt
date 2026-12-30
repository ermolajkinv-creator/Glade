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
                background = Color(0xFF101619), surface = Color(0xFF101619), onSurface = Color(0xFFF0F5F5),
                surfaceContainer = Color(0xFF1F292D), surfaceContainerHigh = Color(0xFF263034),
                surfaceContainerLow = Color(0xFF172023), primary = Color(0xFF77E7C8),
                onPrimary = Color(0xFF033B30), primaryContainer = Color(0xFF164D43),
                onPrimaryContainer = Color(0xFFADF8E2), secondaryContainer = Color(0xFF2C3947),
                onSecondaryContainer = Color(0xFFDCE7FE), secondary = Color(0xFFB5C9ED),
                onSurfaceVariant = Color(0xFFB4C4C7), outlineVariant = Color(0xFF38474B)
            ) else lightColorScheme(
                background = Color(0xFFF7FAFC), surface = Color(0xFFF7FAFC), onSurface = Color(0xFF15282E),
                surfaceContainer = Color(0xFFE9EFF2), surfaceContainerHigh = Color(0xFFE1E9EB),
                surfaceContainerLow = Color(0xFFF1F6F7), primary = Color(0xFF006B5A),
                onPrimary = Color.White, primaryContainer = Color(0xFFB7F3E2),
                onPrimaryContainer = Color(0xFF003B30), secondaryContainer = Color(0xFFE1E8FA),
                onSecondaryContainer = Color(0xFF1C334D), secondary = Color(0xFF355D97),
                onSurfaceVariant = Color(0xFF455A62), outlineVariant = Color(0xFFC9D5D8)
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                        TerraChat(Modifier.widthIn(max = 756.dp).fillMaxSize())
                    }
                }
            }
        }
    }
}
