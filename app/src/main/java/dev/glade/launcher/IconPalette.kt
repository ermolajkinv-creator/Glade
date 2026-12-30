package dev.glade.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal enum class AppColor { FOLLOW, ORIGINAL, CUSTOM }
internal data class Duotone(val ink: Int, val paper: Int) {
    fun reversed() = Duotone(paper, ink)
}

internal fun Int.opaque() = this or (0xFF shl 24)
internal fun Int.asColor() = Color(opaque())
internal fun Color.readableText() = if (luminance() > .179f) Color(0xFF080B13) else Color.White

private val pastel = listOf(
    Duotone(0x572249, 0xFFD8EA), Duotone(0x223264, 0xDAE3FF),
    Duotone(0x074640, 0xAFF3DC), Duotone(0x522477, 0xEEDAFF),
    Duotone(0x533202, 0xFFEBAD), Duotone(0x792F1C, 0xFFDCCF),
    Duotone(0x103F56, 0xBCEDFF), Duotone(0x2F4805, 0xDBF6AC)
)
private val vivid = listOf(
    Duotone(0xFF76BA, 0x401130), Duotone(0x8EC5FF, 0x0B2554),
    Duotone(0x44FFD1, 0x0C373A), Duotone(0xCEA3FF, 0x341354),
    Duotone(0xFFE043, 0x362513), Duotone(0xFF9A69, 0x4B1E1C),
    Duotone(0x50DCF9, 0x122F52), Duotone(0xBFF944, 0x243605)
)

// Keep a stable color for each component across the dock, folders, filtering and reorders.
internal fun Appearance.tileColors(id: String, edit: AppStyle?, theme: Duotone, dark: Boolean): Duotone? {
    if (edit?.colorMode == AppColor.ORIGINAL || (!themed && edit?.colorMode != AppColor.CUSTOM)) return null
    val hash = id.hashCode()
    val key = (hash xor (hash ushr 16)) and Int.MAX_VALUE
    val palette = when (paint) {
        IconPaint.THEME -> theme
        IconPaint.PASTEL -> pastel[key % pastel.size]
        IconPaint.VIVID -> vivid[key % vivid.size].let { if (key and 8 == 0) it else it.reversed() }
        IconPaint.MONO -> if (dark) Duotone(0xF9F9F9, 0x202126) else Duotone(0x202126, 0xF9F9F9)
        IconPaint.INVERTED -> theme.reversed()
    }
    val overrides = edit?.takeIf { it.colorMode == AppColor.CUSTOM }
    val ink = overrides?.ink ?: iconInk
    val paper = overrides?.paper ?: iconPaper
    val picked = Duotone((ink ?: palette.ink).opaque(), (paper ?: palette.paper).opaque())
    // Keep an automatic channel legible after changing only its counterpart.
    val foreground = picked.ink.asColor().luminance()
    val background = picked.paper.asColor().luminance()
    val contrast = (maxOf(foreground, background) + .05f) / (minOf(foreground, background) + .05f)
    val result = when {
        contrast >= 2.8f -> picked
        ink == null -> picked.copy(ink = if (background > .179f) 0xFF0D111B.toInt() else -1)
        paper == null -> picked.copy(paper = if (foreground > .179f) 0xFF0D111B.toInt() else -1)
        else -> picked
    }
    return if (overrides?.flip == true) result.reversed() else result
}
