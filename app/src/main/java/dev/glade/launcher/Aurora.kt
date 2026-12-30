package dev.glade.launcher

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale

private class AuroraLayer(val path: Path, val brush: Brush, val style: DrawStyle = Fill)

/**
 * The two curtains are drawn in a 1000 × 1000 coordinate system. The bend in
 * each stays visible when the device folds, instead of cropping a fixed bitmap.
 * The view caches all paths, shaders and fine highlights between size changes.
 */
internal fun Modifier.auroraBackdrop() = drawWithCache {
    val layers = mutableListOf<AuroraLayer>()
    val board = Path().apply { addRect(Rect(0f, 0f, 1000f, 1000f)) }
    fun field(brush: Brush) { layers += AuroraLayer(board, brush) }
    fun ramp(vararg stops: Pair<Float, Color>) = Brush.verticalGradient(*stops, endY = 1000f)
    fun halo(x: Float, y: Float, radius: Float, tint: Color) {
        val path = Path().apply { addRect(Rect(x - radius, y - radius, x + radius, y + radius)) }
        val glow = Brush.radialGradient(listOf(tint, tint.copy(0f)), Offset(x, y), radius)
        layers += AuroraLayer(path, glow)
    }

    // Interpolate corresponding control points of two joined cubic Béziers.
    // The tight contour spacing near the tips creates the bright optical edge.
    fun silk(front: FloatArray, back: FloatArray, mirror: Boolean, vararg bands: Pair<Float, Brush>) {
        fun x(value: Float) = if (mirror) 1000f - value else value
        fun edge(t: Float, closeEdge: Boolean) = Path().apply {
            fun coordinate(i: Int) = front[i] + (back[i] - front[i]) * t
            moveTo(x(coordinate(0)), coordinate(1))
            for (i in 2 until front.size step 6) {
                cubicTo(x(coordinate(i)), coordinate(i + 1), x(coordinate(i + 2)),
                    coordinate(i + 3), x(coordinate(i + 4)), coordinate(i + 5))
            }
            if (closeEdge) {
                lineTo(x(coordinate(front.size - 2)), 1260f)
                lineTo(x(-500f), 1260f)
                lineTo(x(-500f), -400f)
                close()
            }
        }
        for ((t, brush) in bands) layers += AuroraLayer(edge(t, true), brush)
        val thin = Stroke(width = 1.1f)
        fun glint(t: Float, opacity: Float) {
            layers += AuroraLayer(edge(t, false), SolidColor(Color.White.copy(opacity)), thin)
        }
        glint(.096f, .26f)
        glint(.104f, .11f)
        glint(.342f, .17f)
        glint(.694f, .1f)
        glint(.716f, .09f)
    }

    field(ramp(
            0f to Color(0xFF05102A), .35f to Color(0xFF0F2147), .62f to Color(0xFF111036),
            1f to Color(0xFF0A102A)))
    halo(790f, 300f, 440f, Color(0x910C63B5))
    halo(400f, 645f, 330f, Color(0x79914CD4))
    val a = floatArrayOf(1010f, -90f, 1380f, 300f, 211f, 228f, 147f, 453f, 90f, 634f, 1057f, 487f, 1120f, 830f)
    val b = floatArrayOf(440f, -90f, 900f, 313f, -228f, 63f, -193f, 421f, -200f, 730f, 706f, 835f, 470f, 1240f)
    silk(a, b, false,
        0f to ramp(
            0f to Color(0xFF0C2F6A), .24f to Color(0xFF3E67E1), .349f to Color(0xFF81FFF0),
            .422f to Color(0xFFD4FFFC), .525f to Color(0xFF826CF9), .66f to Color(0xFFF48DC8),
            .82f to Color(0xFF4B2D81)),
        .009f to ramp(
            0f to Color(0xFF0F3456), .267f to Color(0xFF31DCD6), .334f to Color(0xFF66FFEB),
            .43f to Color(0xFF8EF2FF), .53f to Color(0xFF7268E4), .66f to Color(0xFFBD68CB),
            .82f to Color(0xFF562B85)),
        .036f to ramp(
            0f to Color(0xFF042247), .275f to Color(0xFF0886AA), .345f to Color(0xFF11A7C9),
            .48f to Color(0xFF246CB4), .53f to Color(0xFF353998), .68f to Color(0xFF973A9A),
            .86f to Color(0xFF401F7C)),
        .16f to ramp(
            0f to Color(0xFF041637), .255f to Color(0xFF076399), .429f to Color(0xFF2543A4),
            .534f to Color(0xFF56289F), .68f to Color(0xFF692782), .86f to Color(0xFF271D61)),
        .46f to ramp(
            0f to Color(0xFF081B36), .23f to Color(0xFF074C87), .39f to Color(0xFF183B8B),
            .51f to Color(0xFF4A30A5), .76f to Color(0xFF321D6F), .9f to Color(0xFF16154D)),
        1f to ramp(
            0f to Color(0xFF09182C), .32f to Color(0xFF122240), .74f to Color(0xFF0D1537),
            1f to Color(0xFF081229)),
    )

    val c = floatArrayOf(-200f, 34f, -53f, 496f, 876f, 352f, 676f, 614f, 568f, 744f, -34f, 732f, -138f, 1050f)
    val d = floatArrayOf(-590f, 296f, -410f, 582f, 378f, 531f, 316f, 642f, 276f, 724f, -122f, 641f, -360f, 802f)
    silk(c, d, true,
        0f to ramp(
            .22f to Color(0x00174D71), .472f to Color(0x664AADFF), .563f to Color(0xFFFFBEDA),
            .657f to Color(0xFFFFF0DE), .731f to Color(0xFFFF8FC7), .846f to Color(0xFF534ACE),
            .95f to Color(0xFF190F66)),
        .015f to ramp(
            .24f to Color(0x00337DBA), .433f to Color(0x55376DEB), .56f to Color(0xFFFE9EFD),
            .657f to Color(0xFFFFC598), .76f to Color(0xFFF277EA), .879f to Color(0xFF3431B5),
            .96f to Color(0xFF190E44)),
        .055f to ramp(
            .24f to Color(0x00337DBA), .443f to Color(0x334C46C5), .557f to Color(0xFF9F42DA),
            .642f to Color(0xFFF270A9), .731f to Color(0xFFCC5DCD), .805f to Color(0xFF6049E3),
            .925f to Color(0xFF281D81)),
        .22f to ramp(
            .27f to Color(0x00337DBA), .447f to Color(0x334C46C5), .562f to Color(0xFF7F2CA9),
            .69f to Color(0xFFB94DC4), .788f to Color(0xFF523FBB), .92f to Color(0xFF181254)),
        .6f to ramp(
            .27f to Color(0x00337DBA), .5f to Color(0x334C46C5), .649f to Color(0xFF412392),
            .74f to Color(0xFF5E3BCF), .876f to Color(0xFF1F1972)),
        1f to ramp(
            .27f to Color(0x00337DBA), .54f to Color(0x55301EA9), .685f to Color(0xFF251E79),
            .8f to Color(0xFF19134C), .92f to Color(0xFF111347)),
    )

    halo(293f, 390f, 220f, Color(0x320FD9D1))
    halo(787f, 239f, 170f, Color(0x2853FDE9))
    halo(313f, 594f, 190f, Color(0x39FFBE88))
    halo(700f, 581f, 200f, Color(0x2EFC6BB7))
    field(ramp(
            0f to Color(0xBE060C21), .267f to Color(0x00061122), .694f to Color(0x00051023),
            .99f to Color(0xDE080D2B)))

    onDrawBehind {
        if (size.width > 0f && size.height > 0f) {
            clipRect {
                scale(size.width / 1000f, size.height / 1000f, pivot = Offset.Zero) {
                    for (layer in layers) drawPath(layer.path, layer.brush, style = layer.style)
                }
            }
        }
    }
}
