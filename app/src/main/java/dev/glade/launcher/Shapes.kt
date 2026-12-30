package dev.glade.launcher

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Coordinates in a 100 × 100 tile. Rotate the top-right quarter once at startup,
// so drawing a grid of icons needs no trig, path sampling or extra bitmaps.
private fun symmetricMask(top: Float, vararg quarter: Float): Shape {
    val points = buildList {
        var arc = quarter.asList().chunked(2) { (x, y) -> Offset(x, y) }
        repeat(4) {
            addAll(arc)
            arc = arc.map { Offset(100f - it.y, it.x) }
        }
    }
    return GenericShape { size, _ ->
        val w = size.width / 100f
        val h = size.height / 100f
        moveTo(50f * w, top * h)
        for (i in points.indices step 3) {
            val a = points[i]
            val b = points[i + 1]
            val end = points[i + 2]
            cubicTo(a.x * w, a.y * h, b.x * w, b.y * h, end.x * w, end.y * h)
        }
        close()
    }
}

private val soft = RoundedCornerShape(28)
private val tile = RoundedCornerShape(12)
private val leaf = RoundedCornerShape(50, 14, 50, 14)
private val squircle = symmetricMask(0f, 93f, 0f, 100f, 7f, 100f, 50f)
private val flower = symmetricMask(0f,
    57f, 0f, 62f, 9f, 66.3f, 10.7f,
    70.6f, 12.4f, 80.4f, 9.6f, 85.4f, 14.6f,
    90.4f, 19.6f, 87.6f, 29.4f, 89.3f, 33.7f,
    91f, 38f, 100f, 43f, 100f, 50f)
private val clover = symmetricMask(8f,
    59f, 8f, 62f, 0f, 74f, 0f,
    89f, 0f, 100f, 11f, 100f, 26f,
    100f, 38f, 92f, 41f, 92f, 50f)
private val diamond = symmetricMask(0f,
    60f, 0f, 70f, 10f, 80f, 20f,
    90f, 30f, 100f, 40f, 100f, 50f)

internal fun Appearance.iconShape(): Shape = when (shape) {
    IconShape.CIRCLE -> CircleShape
    IconShape.SOFT -> soft
    IconShape.TILE -> tile
    IconShape.SQUIRCLE -> squircle
    IconShape.FLOWER -> flower
    IconShape.CLOVER -> clover
    IconShape.DIAMOND -> diamond
    IconShape.LEAF -> leaf
}

private val roundedPanel = RoundedCornerShape(28.dp)
private val compactPanel = RoundedCornerShape(12.dp)
private val leafPanel = RoundedCornerShape(34.dp, 10.dp, 34.dp, 10.dp)

internal fun Appearance.panelShape(): Shape = when (panel) {
    PanelShape.ROUNDED -> roundedPanel
    PanelShape.COMPACT -> compactPanel
    PanelShape.LEAF -> leafPanel
}
