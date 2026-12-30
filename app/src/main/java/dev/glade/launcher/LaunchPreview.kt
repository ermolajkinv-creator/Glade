package dev.glade.launcher

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun LaunchPreview(style: Appearance, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    var returning by remember { mutableStateOf(false) }
    var replay by remember { mutableIntStateOf(0) }
    val request = Triple(style.launchEffect, style.returnMotion, replay)
    var previous by remember { mutableStateOf(request) }
    val enabled = style.animateLaunch()
    LaunchedEffect(request, enabled) {
        val changed = previous != request
        previous = request
        progress.snapTo(0f)
        if (!changed || !enabled || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val timing = tween<Float>(style.launchMillis, easing = LinearEasing)
        returning = false
        progress.animateTo(1f, timing)
        delay(440)
        if (style.returnMotion) {
            returning = true
            progress.animateTo(0f, timing)
        } else progress.snapTo(0f)
    }

    val palette = MaterialTheme.colorScheme
    val swatch = style.backdrop.colors(style)
    val desc = stringResource(R.string.launch_replay)
    fun depth() = launchDepth(progress.value) * style.backgroundDepth / 100f
    Box(modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(18.dp))
        .semantics { contentDescription = desc }
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = desc) { replay++ }) {
        Box(Modifier.matchParentSize().graphicsLayer {
            scaleX = 1f + .115f * depth()
            scaleY = scaleX
        }.background(swatch.middle).bloomBackdrop(style.backdrop, swatch))
        Canvas(Modifier.matchParentSize()) {
            val side = minOf(size.width / 6f, size.height * .32f)
            if (side <= 0f) return@Canvas
            val dock = Rect(Offset(center.x - 3 * side, size.height * .68f - side * .74f),
                Size(6 * side, side * 1.48f))
            val icon = Offset(center.x - side * .72f, dock.center.y)
            val white = Color.White
            scale(1f - .085f * depth(), pivot = center) {
                val r = side * .58f
                drawRoundRect(swatch.ink, dock.topLeft, dock.size, CornerRadius(r), alpha = .34f)
                drawRoundRect(white, dock.topLeft, dock.size, CornerRadius(r), alpha = .42f, style = Stroke(1.dp.toPx()))
                val camera = icon - Offset(side * 1.44f, 0f)
                drawCircle(Color(0xFFDDDFFF), side / 2, camera)
                drawCircle(Color(0xFF383971), side * .28f, camera)
                drawCircle(white, side * .09f, camera - Offset(side * .1f, side * .1f))
                galleryGlyph(icon, side, 1f)
                val clock = icon + Offset(side * 1.44f, 0f)
                drawCircle(Color(0xFFFFEDCC), side / 2, clock)
                drawLine(Color(0xFF703721), clock, clock - Offset(0f, .3f) * side, side * .08f, StrokeCap.Round)
                drawLine(Color(0xFF703721), clock, clock + Offset(.2f, .11f) * side, side * .08f, StrokeCap.Round)
                val note = clock + Offset(side * .94f, -side / 2)
                drawRoundRect(Color(0xFFC1F7E5), note, Size(side, side), CornerRadius(side * .3f))
                repeat(3) { i -> drawLine(Color(0xFF116258), note + Offset(.26f, .3f + i * .2f) * side,
                    note + Offset(if (i == 2) .52f else .74f, .3f + i * .2f) * side, side * .07f, StrokeCap.Round) }
                repeat(3) { i -> drawCircle(white, side * .066f, Offset(center.x + (i - 1) * side * .27f,
                    dock.top - side * .36f), alpha = if (i == 0) 1f else .5f) }
            }
            if (progress.value > 0f) drawLaunchFrame(style, Rect(icon, side / 2), Rect(Offset.Zero, size),
                progress.value, returning, palette.surface, palette.primary, glyph = DrawScope::galleryGlyph)
        }
    }
}

private fun DrawScope.galleryGlyph(center: Offset, side: Float, alpha: Float) {
    val start = center - Offset(side / 2, side / 2)
    drawRoundRect(Color.White, start, Size(side, side), CornerRadius(side * .29f), alpha = alpha)
    drawCircle(Color(0xFFFFAB24), side * .12f, start + Offset(.67f, .32f) * side, alpha)
    fun hill(x: Float, y: Float, color: Color) {
        val peak = start + Offset(x, y) * side
        val base = start + Offset(x, .76f) * side
        drawPath(Path().apply {
            moveTo(base.x - side * .24f, base.y)
            lineTo(peak.x, peak.y)
            lineTo(base.x + side * .24f, base.y)
            close()
        }, color, alpha)
    }
    hill(.39f, .31f, Color(0xFF5770DF))
    hill(.61f, .46f, Color(0xFF00A786))
}
