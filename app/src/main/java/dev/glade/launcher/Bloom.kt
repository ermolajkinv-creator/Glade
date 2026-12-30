package dev.glade.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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
private val aurora = BloomColors(Color(0xFF07152A), Color(0xFF296B9E), Color(0xFF101637),
    Color(0xFF174268), Color(0xFF241E51), Color(0xFFF3FBFF))


@Composable
internal fun Backdrop.colors(style: Appearance = LocalAppearance.current): BloomColors = when (this) {
    Backdrop.MIST -> mist
    Backdrop.AURORA -> aurora
    Backdrop.GRADIENT -> {
        val top = style.gradientTop.asColor()
        val bottom = style.gradientBottom.asColor()
        val middle = lerp(top, bottom, .5f)
        val ink = middle.readableText()
        // The dials also use these two tones as faces for the hands and digits.
        val paper = if (ink == Color.White) Color.Black else Color.White
        BloomColors(top, middle, bottom, lerp(top, paper, .59f),
            lerp(bottom, paper, .48f), ink)
    }
    Backdrop.CORAL -> coral
    Backdrop.IRIS -> iris
    Backdrop.TIDE -> tide
    Backdrop.SYSTEM -> {
        val c = MaterialTheme.colorScheme
        if (LocalDarkTheme.current) BloomColors(c.surfaceContainer, c.surfaceVariant, c.surfaceContainerHigh,
            c.primary, c.primaryContainer, c.surface) else BloomColors(
            c.surfaceContainer, c.surfaceVariant, c.surfaceContainerHigh, c.primaryContainer, c.primary, c.onPrimaryContainer)
    }
}

// The shader, paths and grid are kept in the draw cache. No bitmaps or frame timer.
internal fun Modifier.bloomBackdrop(which: Backdrop, colors: BloomColors): Modifier {
    if (which == Backdrop.SYSTEM) return this
    if (which == Backdrop.MIST) return mistBackdrop()
    if (which == Backdrop.AURORA) return auroraBackdrop()
    if (which == Backdrop.GRADIENT) return background(
        Brush.verticalGradient(listOf(colors.top, colors.bottom)))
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

internal fun Appearance.dockShape(): Shape = RoundedCornerShape(dockRadius.dp)

internal fun Appearance.dockIconSize() = (size * dockSize / 100f).roundToInt()

/** A translucent surface with a luminous bevel, independent of OS blur support.
 * The highlights sit behind the icons, so their tint never changes with the glass. */
@Composable
internal fun Modifier.frostedPanel(base: Color, shape: Shape): Modifier {
    val strength = (base.alpha * 3f).coerceIn(0f, 1f)
    val rim = Brush.linearGradient(
        0f to Color.White.copy(.88f * strength),
        .18f to Color.White.copy(.28f * strength),
        .48f to Color.White.copy(.09f * strength),
        .82f to Color.White.copy(.27f * strength),
        1f to Color.White.copy(.64f * strength))
    return border(1.dp, rim, shape).clip(shape).drawWithCache {
        val body = Brush.verticalGradient(
            0f to lerp(base, Color.White.copy(base.alpha), .27f),
            .42f to base,
            .95f to lerp(base, Color.Black.copy(base.alpha), .13f),
            1f to lerp(base, Color.White.copy(base.alpha), .11f))
        val sheen = Brush.linearGradient(
            0f to Color.White.copy(.20f * strength),
            .29f to Color.White.copy(.04f * strength),
            .58f to Color.Transparent,
            .92f to Color.White.copy(.09f * strength),
            1f to Color.White.copy(.16f * strength))
        onDrawBehind {
            drawRect(body)
            drawRect(sheen)
        }
    }
}

@Composable
internal fun Modifier.dockSurface(style: Appearance, shape: Shape): Modifier {
    if (!style.dock || style.opacity == 0) return this
    val alpha = style.opacity / 100f
    val base = style.dockColor?.asColor() ?: when (style.backdrop) {
        Backdrop.SYSTEM -> MaterialTheme.colorScheme.surfaceContainer
        Backdrop.AURORA, Backdrop.GRADIENT -> style.backdrop.colors(style).light
        else -> style.backdrop.colors(style).ink
    }
    if (style.glassDock) return frostedPanel(base.copy(alpha), shape)
    return background(Brush.verticalGradient(listOf(
        base.copy(alpha = alpha * .78f), base.copy(alpha = alpha)
    )), shape)
}
