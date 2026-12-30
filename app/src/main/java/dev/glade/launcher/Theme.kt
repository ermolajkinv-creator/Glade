package dev.glade.launcher

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF246859), onPrimary = Color.White,
    surface = Color(0xFFF5FBF6), surfaceContainer = Color(0xFFE6F0EA),
    primaryContainer = Color(0xFFB2F1DF), onPrimaryContainer = Color(0xFF00382D)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF93D5C2), onPrimary = Color(0xFF00382D),
    surface = Color(0xFF101513), surfaceContainer = Color(0xFF1C2622),
    primaryContainer = Color(0xFF165043), onPrimaryContainer = Color(0xFFB2F1DF)
)

@Composable
fun GladeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) Dark else Light
    MaterialTheme(colorScheme = scheme, content = content)
}
