package dev.glade.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** Artwork belongs to this window only. SYSTEM leaves the wallpaper window exposed. */
internal data class BloomColors(
    val top: Color, val middle: Color, val bottom: Color,
    val light: Color, val dark: Color, val ink: Color
)

private val mist = BloomColors(Color(0xFFD4E5FF), Color(0xFF7797FF), Color(0xFF9AE5FF),
    Color(0xFFDCE8FF), Color(0xFF324B9A), Color(0xFF14284D))
private val coral = BloomColors(Color(0xFFFFC4B2), Color(0xFFFF435C), Color(0xFFFF829C),
    Color(0xFFFFD1BD), Color(0xFF83382F), Color(0xFF411311))
private val iris = BloomColors(Color(0xFFEBC4FF), Color(0xFF9575FF), Color(0xFFFF96C6),
    Color(0xFFF3D6FF), Color(0xFF502783), Color(0xFF210D3D))
private val tide = BloomColors(Color(0xFFACF7E0), Color(0xFF37BCD2), Color(0xFF6CA8FF),
    Color(0xFFBEFBE9), Color(0xFF07516D), Color(0xFF062835))

@Composable
internal fun Backdrop.colors(): BloomColors = when (this) {
    Backdrop.MIST -> mist
    Backdrop.CORAL -> coral
    Backdrop.IRIS -> iris
    Backdrop.TIDE -> tide
    Backdrop.SYSTEM -> {
        val c = MaterialTheme.colorScheme
        if (isSystemInDarkTheme()) BloomColors(c.surfaceContainer, c.surfaceVariant, c.surfaceContainerHigh,
            c.primary, c.primaryContainer, c.surface) else BloomColors(
            c.surfaceContainer, c.surfaceVariant, c.surfaceContainerHigh, c.primaryContainer, c.primary, c.onPrimaryContainer)
    }
}

// The shader, paths and grid are kept in the draw cache. No bitmaps or frame timer.
internal fun Modifier.bloomBackdrop(which: Backdrop, colors: BloomColors): Modifier {
    if (which == Backdrop.SYSTEM) return this
    if (which == Backdrop.MIST) return mistBackdrop()
    return drawWithCache {
        val w = size.width
        val h = size.height
        if (w == 0f || h == 0f) return@drawWithCache onDrawBehind {}
        val field = Brush.linearGradient(listOf(colors.top, colors.middle, colors.bottom),
            start = Offset(w * .1f, 0f), end = Offset(w * .65f, h))
        val light = Brush.radialGradient(listOf(colors.light, colors.light.copy(alpha = 0f)),
            Offset(w * -.08f, h * .71f), radius = w * .95f)
        val flare = Brush.radialGradient(listOf(colors.top, colors.top.copy(alpha = 0f)),
            Offset(w * 1.06f, h * .23f), radius = w * .56f)
        val ribbon = Path().apply {
            moveTo(0f, .29f * h)
            cubicTo(w * .43f, h * .08f, w * .69f, h * .51f, w, h * .32f)
            lineTo(w, .77f * h)
            cubicTo(.72f * w, .94f * h, .2f * w, .46f * h, 0f, .59f * h)
            close()
        }
        val step = (w / 18f).coerceIn(5.dp.toPx(), 38.dp.toPx())
        val topTint = Color.White.copy(alpha = .051f)
        val veil = Brush.verticalGradient(listOf(Color.Transparent, colors.ink.copy(alpha = .2f)),
            startY = h * .76f)
        onDrawBehind {
            drawRect(field)
            drawRect(light)
            drawRect(flare)
            drawPath(ribbon, colors.middle.copy(alpha = .36f))
            // A woven highlight at the corners echoes the pixel pattern in the wallpaper.
            repeat(12) { n ->
                val t = (12 - n) / 12f
                drawRect(topTint, Offset(n * step, 0f), Size(step * .56f, h), alpha = t)
                drawRect(topTint, Offset(0f, n * step), Size(w, step * .56f), alpha = t)
                drawRect(topTint, Offset(0f, h - (n + 1) * step), Size(w, step * .56f), alpha = t)
            }
            drawRect(veil)
        }
    }
}

@Composable
internal fun Modifier.dockSurface(style: Appearance, shape: Shape): Modifier {
    if (!style.dock || style.opacity == 0) return this
    val alpha = style.opacity / 100f
    if (style.backdrop == Backdrop.SYSTEM) {
        return background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = alpha), shape)
    }
    val colors = style.backdrop.colors()
    return background(Brush.verticalGradient(listOf(
        colors.ink.copy(alpha = alpha * .78f), colors.ink.copy(alpha = alpha)
    )), shape)
}
