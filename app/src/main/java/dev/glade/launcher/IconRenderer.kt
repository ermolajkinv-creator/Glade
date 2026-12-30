package dev.glade.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.roundToInt

/** Render on a worker thread. The UI clips the finished tile to the selected shape. */
internal fun renderIcon(drawable: Drawable, size: Int, ink: Int?, paper: Int): Bitmap {
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val adaptive = drawable as? AdaptiveIconDrawable
    // Adaptive artwork has a 108 dp viewport for a 72 dp tile. Draw layers directly so
    // a system circle mask never gets baked into a rounded-square Glade tile.
    // Reserve a little extra safe area for the narrow points of the flower and diamond.
    // Expand both layers equally to keep background and foreground details registered.
    val bleed = (size * AdaptiveIconDrawable.getExtraInsetFraction() * .76f).roundToInt()
    fun paint(layer: Drawable?, inset: Int) {
        if (layer == null) return
        val saved = layer.copyBounds()
        try {
            layer.setBounds(inset, inset, size - inset, size - inset)
            layer.draw(canvas)
        } finally {
            layer.bounds = saved
        }
    }

    fun drawArtwork() {
        if (adaptive != null) {
            paint(adaptive.background, -bleed)
            paint(adaptive.foreground, -bleed)
        } else {
            paint(drawable, size / 9)
        }
    }
    if (ink == null) {
        drawArtwork()
        // Transparent legacy icons need a backing so the new silhouette is visible.
        // Choose a dark one for pale artwork without ever tinting the artwork itself.
        if (adaptive == null) {
            val pixels = IntArray(size * size)
            bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
            canvas.drawColor(legacyBackdrop(pixels), PorterDuff.Mode.DST_OVER)
        }
        return bitmap
    }

    val pixels = IntArray(size * size)
    val mono = if (Build.VERSION.SDK_INT >= 33) adaptive?.monochrome else null
    val useMask = if (mono != null) {
        paint(mono, -bleed)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        // A few apps supply empty or fully opaque placeholders in the monochrome slot.
        pixels.any { it ushr 24 > 128 } && pixels.any { it ushr 24 < 128 }
    } else false
    if (!useMask) {
        bitmap.eraseColor(Color.TRANSPARENT)
        drawArtwork()
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
    }
    tintIconPixels(pixels, size, ink, paper, useMask)
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return bitmap
}

private fun Int.channel(shift: Int) = (this ushr shift) and 255

internal fun legacyBackdrop(pixels: IntArray): Int {
    var brightness = 0L
    var count = 0
    for (pixel in pixels) {
        if (pixel ushr 24 < 64) continue
        brightness += 3 * pixel.channel(16) + 6 * pixel.channel(8) + pixel.channel(0)
        count++
    }
    return if (brightness > count * 2050L) 0xff303236.toInt() else Color.WHITE
}

/** Infer the background from the first and last opaque pixel on each scanline.
 * RGB distance keeps marks visible even when the artwork has uniform luminance.
 */
internal fun tintIconPixels(pixels: IntArray, size: Int, ink: Int, paper: Int, useMask: Boolean) {
    var red = 0
    var green = 0
    var blue = 0
    var samples = 0
    if (!useMask) {
        for (row in 0 until size) {
            val start = row * size
            var left = start
            var right = start + size - 1
            while (left <= right && pixels[left] ushr 24 < 192) left++
            if (left > right) continue
            while (right > left && pixels[right] ushr 24 < 192) right--
            red += pixels[left].channel(16) + pixels[right].channel(16)
            green += pixels[left].channel(8) + pixels[right].channel(8)
            blue += pixels[left].channel(0) + pixels[right].channel(0)
            samples += 2
        }
    }
    var peak = 0
    if (samples > 0) {
        red /= samples
        green /= samples
        blue /= samples
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val distance = abs(red - pixel.channel(16)) +
                abs(green - pixel.channel(8)) + abs(blue - pixel.channel(0))
            if (pixel ushr 24 >= 128) peak = maxOf(peak, distance)
            // Reuse the pixel buffer for the alpha and distance passes.
            pixels[i] = (pixel and 0xff000000.toInt()) or distance
        }
    }
    // A themed tile has only 256 possible tint weights, even at 92 dp.
    val ramp = IntArray(256) { weight ->
        fun mix(shift: Int) = (paper.channel(shift) * (255 - weight) +
            ink.channel(shift) * weight + 127) / 255
        (255 shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
    val edge = if (useMask || pixels.none { it ushr 24 < 128 }) 0 else 32
    for (i in pixels.indices) {
        val alpha = pixels[i] ushr 24
        // Nearly flat artwork derives its shape from alpha. Keep a little edge
        // contrast on legacy artwork, e.g. a white glyph inside a colored disc.
        val weight = if (peak < 36) alpha else {
            val contrast = minOf(peak, pixels[i] and 1023)
            alpha * (edge + (255 - edge) * contrast / peak) / 255
        }
        pixels[i] = ramp[weight]
    }
}
