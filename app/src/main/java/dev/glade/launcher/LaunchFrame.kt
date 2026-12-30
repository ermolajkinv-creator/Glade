package dev.glade.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

internal const val GLYPH_HANDOFF = .055f

// Progress is a time fraction. Shape, wallpaper and artwork have independent
// easing curves, all sampled in the same frame without animating grid layout.
private fun Float.smooth(): Float = coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
private fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t
internal fun launchDepth(progress: Float): Float = (progress * 1.48f).smooth()

internal fun Split.launchPane(size: Size, density: Float, origin: Rect): Rect? {
    fun Pane.area() = Rect(left * density, top * density, size.width - right * density, size.height - bottom * density)
    // Insets are physical even in RTL. Drop a stale off-screen anchor after
    // rotating or folding the device instead of drawing across the seam.
    return apps.area().takeIf { it.contains(origin.center) }
        ?: info?.area()?.takeIf { it.contains(origin.center) }
}

// Begin a reversal at the exact geometry and opacity of the last opening
// frame, including a Home gesture that interrupted the expansion.
private fun openingTravel(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
private fun remaining(t: Float, from: Float) = if (from > 0f) (t / from).smooth() else 0f

internal fun launchCover(effect: LaunchEffect, t: Float, returning: Boolean, from: Float = 1f): Float {
    fun reveal(time: Float) = if (effect == LaunchEffect.DISSOLVE) time.smooth() else (time * 6f).smooth()
    return if (returning) reveal(from) * remaining(t, from) else reveal(t)
}

internal fun launchBounds(
    effect: LaunchEffect, origin: Rect, pane: Rect, time: Float, returning: Boolean = false, from: Float = 1f
): Rect {
    val t = time.coerceIn(0f, 1f)
    // Give the icon time to settle on return. Reversing the opening
    // curve verbatim would squeeze most of that travel into its last frames.
    val travel = if (returning) openingTravel(from) * remaining(t, from) else openingTravel(t)
    return when (effect) {
        LaunchEffect.MORPH -> {
            // Centre travels on a short arc. Width leads height very slightly.
            val x = mix(origin.center.x, pane.center.x, travel)
            val y = mix(origin.center.y, pane.center.y, travel) - pane.height * .042f * 4f * travel * (1f - travel)
            val halfW = mix(origin.width, pane.width, travel) * .5f
            val halfH = mix(origin.height, pane.height, travel * (.65f + .35f * travel)) * .5f
            Rect(x - halfW, y - halfH, x + halfW, y + halfH)
        }
        LaunchEffect.LIFT -> {
            val inset = pane.width * .095f * (1f - travel)
            Rect(pane.left + inset, pane.top + pane.height * (1f - travel),
                pane.right - inset, pane.bottom + pane.height * (1f - travel))
        }
        LaunchEffect.DISSOLVE -> pane
    }
}

// One shader, sampled in the coordinate space of each card.
private val launchLight = Brush.linearGradient(
    listOf(Color.White.copy(.24f), Color.White.copy(.03f), Color.Transparent, Color.Black.copy(.10f)),
    start = Offset.Zero, end = Offset(1f, 1f)
)

internal fun DrawScope.drawLaunchFrame(
    style: Appearance, origin: Rect, pane: Rect, progress: Float, returning: Boolean,
    surface: Color, accent: Color, from: Float = 1f, glyph: DrawScope.(Offset, Float, Float) -> Unit
) {
    if (pane.isEmpty || origin.isEmpty || progress <= 0f) return
    val t = progress.coerceIn(0f, 1f)
    val effect = style.launchEffect
    val card = launchBounds(effect, origin, pane, t, returning, from)
    val side = min(origin.width, origin.height)
    val radius = if (effect == LaunchEffect.DISSOLVE) 0f else {
        val start = if (style.shape == IconShape.CIRCLE) side / 2 else side * .28f
        mix(start, min(32.dp.toPx(), pane.minDimension * .14f), (t * 3f).smooth()) *
            (1f - ((t - .55f) / .45f).smooth())
    }
    val cover = launchCover(effect, t, returning, from)
    val tint = lerp(surface, accent, .10f + .20f * (1f - t))
    val target = min(pane.minDimension * .36f, side.coerceIn(64.dp.toPx(), 90.dp.toPx()))
    val iconSize = mix(side, target, (t * 1.6f).smooth()) * (1f + .11f * 4f * t * (1f - t))
    clipRect(pane.left, pane.top, pane.right, pane.bottom) {
        drawRect(Color.Black, pane.topLeft, pane.size, alpha = .17f * launchDepth(t))
        drawRoundRect(tint, card.topLeft, card.size, CornerRadius(radius), alpha = cover)
        withTransform({
            translate(card.left, card.top)
            scale(card.width, card.height, Offset.Zero)
        }) {
            drawRoundRect(launchLight, Offset.Zero, Size(1f, 1f),
                CornerRadius(radius / card.width, radius / card.height), alpha = cover)
        }
        if (radius > 0) drawRoundRect(Color.White, card.topLeft, card.size, CornerRadius(radius),
            alpha = .48f * cover, style = Stroke(1.dp.toPx()))
        val visibility = when (effect) {
            LaunchEffect.MORPH -> if (t >= GLYPH_HANDOFF) 1f else 0f
            LaunchEffect.LIFT -> (t * 12f).smooth()
            LaunchEffect.DISSOLVE -> (t * 2f).smooth()
        }
        glyph(card.center, iconSize, visibility)
    }
}

// A few samples from the cached software raster, once per flight. No window
// capture, app screenshots or full-screen bitmap allocation.
private fun ImageBitmap?.accent(fallback: Color): Color {
    val bitmap = this?.asAndroidBitmap() ?: return fallback
    var best = fallback
    var score = .09f
    for (column in 1..5) for (row in 1..5) {
        val c = Color(bitmap.getPixel(column * bitmap.width / 6, row * bitmap.height / 6))
        val saturation = (maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)) * c.alpha
        if (saturation > score) { best = c; score = saturation }
    }
    return best
}

@Composable
internal fun FlightLayer(flight: Flight, returning: Boolean) {
    val split = LocalSplit.current
    val palette = MaterialTheme.colorScheme
    val origin = flight.anchor.bounds
    val bitmap = flight.anchor.icon
    val accent = remember(bitmap, palette.primary) { bitmap.accent(palette.primary) }
    val edit = LocalEdits.current[flight.id]
    val style = edit?.shape?.let { flight.style.copy(shape = it) } ?: flight.style
    val shape = style.iconShape()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val mask = remember(bitmap, shape, density, direction) {
        val side = bitmap?.width?.toFloat() ?: 1f
        Path().apply { addOutline(shape.createOutline(Size(side, side), direction, density)) }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = flight.opacity }) {
        val pane = split.launchPane(size, density.density, origin) ?: return@Canvas
        drawLaunchFrame(style, origin, pane, flight.progress, returning, palette.surface, accent, flight.start) { pos, side, opacity ->
            if (bitmap == null) drawCircle(accent, side * .35f, pos, opacity)
            else withTransform({
                translate(pos.x - side / 2, pos.y - side / 2)
                scale(side / bitmap.width, side / bitmap.height, Offset.Zero)
            }) {
                clipPath(mask) { drawImage(bitmap, alpha = opacity, filterQuality = FilterQuality.Low) }
            }
        }
    }
}
