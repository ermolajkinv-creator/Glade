package dev.terra.code

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp

internal enum class Glyph {
    Atom, Bubble, History, Tools, Gallery, Code, Bot, Book, Summary, Plan, Note, Globe, Plus, Arrow, Mic
}

/** Single-stroke symbols sized to the text in the sidebar and the composer. */
@Composable
internal fun GlyphIcon(icon: Glyph, side: Int = 19, ink: Color = LocalContentColor.current) {
    Canvas(Modifier.size(side.dp)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            val stroke = Stroke(width = 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Int, y: Int, u: Int, v: Int) = drawLine(ink, Offset(x.toFloat(), y.toFloat()),
                Offset(u.toFloat(), v.toFloat()), stroke.width, StrokeCap.Round)
            fun shape(block: Path.() -> Unit) = drawPath(Path().apply(block), ink, style = stroke)
            fun circle(x: Float, y: Float, r: Float) = drawCircle(ink, r, Offset(x, y), style = stroke)
            when (icon) {
                Glyph.Atom -> {
                    for (n in 0..2) rotate(n * 60f + 30f, Offset(12f,12f)) {
                        drawOval(ink, Offset(1.5f, 8f), Size(21f, 8f), style = stroke.copyThin())
                    }
                    drawCircle(ink, 1.9f, Offset(12f,12f))
                }
                Glyph.Bubble -> shape {
                    moveTo(4f, 16f)
                    cubicTo(-2f, 2f, 20f,-3f,21f,11f)
                    cubicTo(21.3f,17f,17f,21f,10f,20f)
                    lineTo(3f,22f)
                    close()
                }
                Glyph.History -> {
                    drawArc(ink, 222f, 320f, false, Offset(3f,3f),Size(18f,18f),style=stroke)
                    line(3,3,3,9); line(3,9,8,9); line(12,7,12,12); line(12,12,16,14)
                }
                Glyph.Tools -> {
                    line(2,7,9,7); line(9,4,9,10); line(13,7,22,7)
                    line(2,17,13,17); line(16,14,16,20); line(16,17,22,17)
                }
                Glyph.Gallery -> for (x in listOf(3f,14f)) for (y in listOf(3f,14f))
                    drawRect(ink, Offset(x,y), Size(7f,7f), style = stroke)
                Glyph.Code -> {
                    line(7,6,2,12); line(2,12,7,18); line(17,6,22,12); line(22,12,17,18); line(14,4,10,20)
                }
                Glyph.Bot -> {
                    drawRoundRect(ink, Offset(2.5f,7f), Size(19f,14f), CornerRadius(5f), style = stroke)
                    line(12,3,12,7); line(8,13,8,15); line(16,13,16,15); circle(12f,2.6f,1f)
                }
                Glyph.Book -> {
                    shape {
                        moveTo(12f,6f); quadraticTo(7f,3f,2f,5f); lineTo(2f,19f)
                        quadraticTo(7f,17f,12f,20f); quadraticTo(17f,17f,22f,19f); lineTo(22f,5f)
                        quadraticTo(17f,3f,12f,6f); close()
                    }
                    line(12,6,12,20)
                }
                Glyph.Summary -> { line(3,6,21,6); line(3,12,17,12); line(3,18,12,18) }
                Glyph.Plan -> for (y in listOf(5,12,19)) {
                    line(3,y,5,y+1); line(5,y+1,7,y-2); line(11,y,21,y)
                }
                Glyph.Note -> {
                    shape {
                        moveTo(13f,3f); lineTo(3f,3f); lineTo(3f,21f); lineTo(20f,21f); lineTo(20f,11f)
                        moveTo(8f,16f); lineTo(9f,12f); lineTo(19f,2f); lineTo(22f,5f)
                        lineTo(12f,15f); close()
                    }
                }
                Glyph.Globe -> {
                    circle(12f,12f,10f)
                    drawOval(ink, Offset(7f,2f), Size(10f,20f), style=stroke)
                    line(2,12,22,12)
                }
                Glyph.Plus -> { line(12,4,12,20); line(4,12,20,12) }
                Glyph.Arrow -> { line(12,21,12,3); line(4,11,12,3); line(12,3,20,11) }
                Glyph.Mic -> {
                    drawRoundRect(ink, Offset(8f,2f),Size(8f,13f),CornerRadius(4f),style=stroke)
                    drawArc(ink, 0f,180f,false,Offset(4f,3f),Size(16f,16f),style=stroke)
                    line(12,19,12,22)
                }
            }
        }
    }
}

private fun Stroke.copyThin() = Stroke(width = 1.3f, cap = cap, join = join)
