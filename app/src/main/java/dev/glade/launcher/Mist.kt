package dev.glade.launcher

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale

// Original vector wallpaper. Work in a 500 × 1000 artboard so the diagonal
// composition still fills the screen as the user unfolds the device.
private class Layer(val shape: Path, val brush: Brush, val rim: Color)

private fun ramp(x1: Float, y1: Float, x2: Float, y2: Float, vararg stops: Pair<Float, Color>) =
    Brush.linearGradient(*stops, start = Offset(x1, y1), end = Offset(x2, y2))

internal fun Modifier.mistBackdrop() = drawWithCache {
    val layers = mutableListOf<Layer>()
    fun petal(brush: Brush, rim: Color = Color.Transparent, outline: Path.() -> Unit) {
        layers += Layer(Path().apply { outline(); close() }, brush, rim)
    }

    // Sky
    petal(ramp(60f, 20f, 280f, 920f,
        0f to Color(0xFFD4E5FF), 0.23f to Color(0xFFD7E9FF), 0.53f to Color(0xFFB5C3FD),
        1f to Color(0xFFDDE1FF))) {
        addRect(Rect(0f, 0f, 500f, 1000f))
    }
    petal(Brush.radialGradient(
        0f to Color(0xFFFFF2C8), 0.56f to Color(0xC0FFE5DE), 1f to Color(0x00FFE4EB),
        center = Offset(410f, 210f), radius = 368f)) {
        addRect(Rect(42f, 0f, 500f, 578f))
    }
    petal(ramp(12f, 278f, 98f, 605f,
        0f to Color(0xFFFDF5FF), 0.26f to Color(0xFFB9C6FF), 0.5f to Color(0xFF7895FE),
        0.84f to Color(0xFF355ADE), 1f to Color(0xFF173988)), Color(0x96FFFFFF)) {
        moveTo(-50f, 325f)
        cubicTo(102f, 212f, 235f, 370f, 292f, 526f)
        lineTo(26f, 766f)
        lineTo(-50f, 750f)
    }
    petal(ramp(4f, 335f, 188f, 532f,
        0f to Color(0xFFD9F9FF), 0.32f to Color(0xFF68E9F9), 0.54f to Color(0xFF39BCEB),
        0.8f to Color(0xFF3D69EE), 1f to Color(0xFF2639BA)), Color(0x9AFFFFFF)) {
        moveTo(-50f, 318f)
        cubicTo(113f, 220f, 24f, 445f, 232f, 541f)
        lineTo(129f, 680f)
        lineTo(-50f, 580f)
    }

    // Sail
    petal(ramp(327f, 177f, 188f, 601f,
        0f to Color(0xFFADFBF8), 0.19f to Color(0xFF35ECDA), 0.36f to Color(0xFF43AFF3),
        0.66f to Color(0xFF4762EB), 1f to Color(0xFF2225A1)), Color(0xB0FFFFFF)) {
        moveTo(36f, 581f)
        cubicTo(156f, 486f, 82f, 243f, 356f, 185f)
        cubicTo(470f, 161f, 552f, 227f, 559f, 394f)
        lineTo(543f, 623f)
        lineTo(180f, 677f)
    }
    petal(ramp(210f, 247f, 270f, 334f,
        0f to Color(0x005432B2), 0.54f to Color(0x7A293BAF), 1f to Color(0x00183C8F))) {
        moveTo(68f, 556f)
        cubicTo(186f, 531f, 94f, 160f, 543f, 209f)
        lineTo(550f, 586f)
        lineTo(147f, 691f)
    }
    petal(ramp(173f, 354f, 309f, 491f,
        0f to Color(0xFFF2FBFF), 0.15f to Color(0xFF91C7FF), 0.42f to Color(0xFF7493F4),
        0.67f to Color(0xFF4459C7), 1f to Color(0xFF162380)), Color(0x85FFFFFF)) {
        moveTo(56f, 617f)
        cubicTo(165f, 540f, 175f, 269f, 377f, 219f)
        cubicTo(465f, 197f, 490f, 201f, 559f, 317f)
        lineTo(553f, 630f)
        lineTo(147f, 691f)
    }
    petal(ramp(168f, 335f, 463f, 221f,
        0f to Color(0x00E1FEFF), 0.48f to Color(0x8AD6FBFF), 1f to Color(0x00FFFFFF))) {
        moveTo(67f, 611f)
        cubicTo(222f, 447f, 162f, 226f, 479f, 207f)
        cubicTo(211f, 229f, 207f, 447f, 67f, 611f)
    }

    // Amber petal
    petal(ramp(296f, 332f, 349f, 486f,
        0f to Color(0xFFFFFFDB), 0.33f to Color(0xFFFFDE94), 0.61f to Color(0xFFFF9D60),
        0.82f to Color(0xFFE56152), 1f to Color(0xFF9D335F)), Color(0x9AFFFFFF)) {
        moveTo(110f, 660f)
        cubicTo(184f, 521f, 236f, 361f, 397f, 320f)
        cubicTo(472f, 301f, 521f, 302f, 551f, 293f)
        lineTo(567f, 558f)
        lineTo(391f, 697f)
    }
    petal(ramp(225f, 422f, 423f, 425f,
        0f to Color(0x00FFFFFF), 0.32f to Color(0xADFFF8ED), 1f to Color(0x00FFFFDA))) {
        moveTo(147f, 596f)
        cubicTo(265f, 433f, 263f, 357f, 491f, 318f)
        cubicTo(273f, 361f, 255f, 447f, 147f, 596f)
    }
    petal(ramp(379f, 430f, 449f, 549f,
        0f to Color(0xFFFFF6CB), 0.32f to Color(0xFFFFCC9D), 0.72f to Color(0xFFFF8267),
        1f to Color(0xFFC93361)), Color(0x66FFFFFF)) {
        moveTo(108f, 680f)
        cubicTo(226f, 532f, 395f, 523f, 497f, 354f)
        cubicTo(514f, 326f, 508f, 287f, 566f, 275f)
        lineTo(594f, 652f)
        lineTo(206f, 720f)
    }
    petal(ramp(405f, 437f, 348f, 699f,
        0f to Color(0xFFE5DCFF), 0.21f to Color(0xFFC99CFF), 0.45f to Color(0xFF8363FF),
        0.69f to Color(0xFF6959DC), 1f to Color(0xFF41278D)), Color(0xBBFFFFFF)) {
        moveTo(89f, 665f)
        cubicTo(221f, 475f, 422f, 551f, 535f, 339f)
        lineTo(583f, 700f)
        lineTo(270f, 794f)
    }
    petal(ramp(370f, 389f, 399f, 613f,
        0f to Color(0xFFFFE3FD), 0.46f to Color(0xFFAE8BFF), 0.9f to Color(0xFF5645D2),
        1f to Color(0xFF362A85)), Color(0xA0FFFFFF)) {
        moveTo(37f, 736f)
        cubicTo(241f, 580f, 506f, 636f, 468f, 397f)
        cubicTo(437f, 497f, 197f, 435f, 116f, 659f)
    }
    petal(ramp(284f, 459f, 300f, 538f,
        0f to Color(0x001B1A73), 0.65f to Color(0x8A202087), 1f to Color(0x00202087))) {
        moveTo(93f, 619f)
        cubicTo(217f, 424f, 456f, 566f, 468f, 397f)
        cubicTo(435f, 477f, 364f, 455f, 259f, 490f)
        lineTo(20f, 640f)
    }

    // Seafoam
    petal(ramp(125f, 381f, 12f, 668f,
        0f to Color(0xFFE1FEFF), 0.22f to Color(0xFF75EEF1), 0.47f to Color(0xFF41B6E1),
        0.7f to Color(0xFF4274E9), 1f to Color(0xFF3135B2)), Color(0xBAFFFFFF)) {
        moveTo(-30f, 356f)
        cubicTo(65f, 297f, 144f, 412f, 168f, 502f)
        cubicTo(189f, 582f, 323f, 584f, 366f, 678f)
        lineTo(-33f, 757f)
    }
    petal(ramp(38f, 444f, 94f, 607f,
        0f to Color(0xFFDDFDFF), 0.35f to Color(0xFF77C7FF), 0.8f to Color(0xFF4061DD),
        1f to Color(0xFF3831BD)), Color(0x88FFFFFF)) {
        moveTo(-55f, 434f)
        cubicTo(50f, 514f, 216f, 498f, 238f, 600f)
        lineTo(-21f, 761f)
    }
    petal(ramp(252f, 574f, 315f, 871f,
        0f to Color(0xFFFAD7FD), 0.15f to Color(0xFFC7ABFF), 0.4f to Color(0xFF8A86F5),
        0.63f to Color(0xFF4053D3), 1f to Color(0xFF2D459E)), Color(0x89FFFFFF)) {
        moveTo(-35f, 781f)
        cubicTo(110f, 454f, 468f, 633f, 560f, 461f)
        lineTo(540f, 1050f)
        lineTo(-54f, 1051f)
    }

    // Foreground wave
    petal(ramp(274f, 650f, 160f, 801f,
        0f to Color(0xFFDAEFFF), 0.24f to Color(0xFF99C4FF), 0.58f to Color(0xFF6A88FE),
        0.85f to Color(0xFF615FE5), 1f to Color(0xFF554AC0)), Color(0x9AFFFFFF)) {
        moveTo(-52f, 499f)
        cubicTo(124f, 518f, 170f, 752f, 480f, 664f)
        cubicTo(500f, 659f, 520f, 653f, 572f, 672f)
        lineTo(537f, 1060f)
        lineTo(-40f, 1053f)
    }
    petal(ramp(130f, 599f, 28f, 817f,
        0f to Color(0xFFD4EDFF), 0.28f to Color(0xFF9AE5FF), 0.61f to Color(0xFF7797FF),
        1f to Color(0xFF5874EF)), Color(0x8BFFFFFF)) {
        moveTo(-34f, 507f)
        cubicTo(75f, 532f, 88f, 655f, 154f, 703f)
        cubicTo(260f, 779f, 482f, 834f, 556f, 850f)
        lineTo(540f, 1050f)
        lineTo(-44f, 1050f)
    }
    petal(ramp(114f, 648f, 326f, 784f,
        0f to Color(0x00FFFFFF), 0.59f to Color(0x687BA6FB), 1f to Color(0x00FFFFFF))) {
        moveTo(102f, 649f)
        cubicTo(169f, 746f, 231f, 734f, 373f, 774f)
        cubicTo(246f, 767f, 182f, 766f, 102f, 649f)
    }
    petal(ramp(372f, 668f, 441f, 915f,
        0f to Color(0xFFEDFCF6), 0.37f to Color(0xFF8DDFF6), 0.7f to Color(0xFF46B8F4),
        1f to Color(0xFF3E7DF0)), Color(0x99FFFFFF)) {
        moveTo(-42f, 893f)
        cubicTo(43f, 744f, 450f, 874f, 517f, 618f)
        lineTo(540f, 1050f)
        lineTo(-54f, 1050f)
    }

    // Haze
    petal(Brush.radialGradient(
        0f to Color(0x63B0FDFF), 1f to Color(0x0075FDFF), center = Offset(483f, 681f), radius = 260f)) {
        addRect(Rect(223f, 421f, 500f, 941f))
    }
    petal(Brush.radialGradient(
        0f to Color(0xFCFBFFFF), 1f to Color(0x00E7F9FF), center = Offset(30f, 104f), radius = 161f)) {
        addRect(Rect(0f, 0f, 191f, 265f))
    }
    petal(ramp(200f, 691f, 200f, 1000f,
        0f to Color(0x00D1D6FF), 0.48f to Color(0x6FD6E6FF), 1f to Color(0xCFD5F5FF))) {
        addRect(Rect(0f, 691f, 500f, 1000f))
    }

    val outline = Stroke(width = .95f)
    onDrawBehind {
        if (size.width > 0f && size.height > 0f) {
            clipRect {
                scale(size.width / 500f, size.height / 1000f, pivot = Offset.Zero) {
                    for (layer in layers) {
                        drawPath(layer.shape, layer.brush)
                        if (layer.rim != Color.Transparent) {
                            drawPath(layer.shape, layer.rim, style = outline)
                        }
                    }
                }
            }
        }
    }
}
