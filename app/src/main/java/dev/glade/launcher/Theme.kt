package dev.glade.launcher

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils

internal val LocalAppearance = compositionLocalOf { Appearance() }
internal val LocalDarkTheme = compositionLocalOf { false }

private fun palette(rgb: Int, dark: Boolean): ColorScheme {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rgb or 0xff000000.toInt(), hsl)
    // Keep distinct ink and paper even for very pale, black or neon custom swatches.
    fun tone(lightness: Float, saturation: Float = 1f): Color = Color(ColorUtils.HSLToColor(
        floatArrayOf(hsl[0], hsl[1].coerceAtMost(.76f) * saturation, lightness)
    ))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val ink = tone(if (dark) .94f else .10f, .22f)
    val primary = tone(if (dark) .78f else .29f)
    val paper = tone(if (dark) .20f else .86f)
    val surface = tone(if (dark) .065f else .985f, .22f)
    return base.copy(
        primary = primary, onPrimary = if (dark) Color.Black else Color.White,
        primaryContainer = paper, onPrimaryContainer = ink,
        secondary = primary, onSecondary = if (dark) Color.Black else Color.White,
        secondaryContainer = paper, onSecondaryContainer = ink,
        surface = surface, background = surface, surfaceTint = primary,
        onSurface = ink, onBackground = ink,
        surfaceContainerLowest = tone(if (dark) .04f else 1f, .12f),
        surfaceContainerLow = tone(if (dark) .09f else .97f, .17f),
        surfaceContainer = tone(if (dark) .12f else .94f, .19f),
        surfaceContainerHigh = tone(if (dark) .15f else .92f, .19f),
        surfaceContainerHighest = tone(if (dark) .18f else .90f, .19f),
        surfaceVariant = tone(if (dark) .21f else .88f, .24f),
        onSurfaceVariant = tone(if (dark) .80f else .30f, .22f),
        outline = tone(if (dark) .65f else .42f, .25f),
        outlineVariant = tone(if (dark) .28f else .80f, .22f)
    )
}

@Composable
internal fun GladeTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = when (appearance.tone) {
        Tone.LIGHT -> false
        Tone.DARK -> true
        Tone.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = if (appearance.accent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else remember(appearance.accent, dark) { palette(appearance.accent ?: 0x425CA5, dark) }
    CompositionLocalProvider(LocalAppearance provides appearance, LocalDarkTheme provides dark) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
