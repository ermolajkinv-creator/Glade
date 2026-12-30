package dev.terra.code

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

internal const val SPRITE_LIMIT = 6
internal const val SPRITE_EDGE = 384
private const val IMAGE_LIMIT = 16 * 1024 * 1024
private const val PACK_VERSION = 2

internal data class SpritePack(
    val frames: List<Bitmap>, val sizeDp: Int, val intervalMs: Int, val speak: Boolean,
    val pitch: Int = 100, val rate: Int = 100
)

internal data class SpriteOptions(
    val sizeDp: Int = 132, val intervalMs: Int = 180, val speak: Boolean = true,
    val green: Boolean = false, val threshold: Int = 50, val pitch: Int = 100, val rate: Int = 100
) {
    fun bounded() = copy(sizeDp = sizeDp.coerceIn(64, 256), intervalMs = intervalMs.coerceIn(80, 600),
        threshold = threshold.coerceIn(16, 200), pitch = pitch.coerceIn(70, 150), rate = rate.coerceIn(65, 165))
}

internal data class SpriteDraft(val frames: List<Bitmap> = emptyList(), val options: SpriteOptions = SpriteOptions())

internal fun spriteFrameIndex(count: Int, talking: Boolean, tick: Int): Int =
    if (!talking || count < 2) 0 else Math.floorMod(tick, count)

// Only green-dominant pixels fade. Feather the edge without destroying source alpha.
internal fun spritePixel(argb: Int, threshold: Int): Int {
    val r = argb ushr 16 and 255
    val g = argb ushr 8 and 255
    val b = argb and 255
    val alpha = argb ushr 24
    val amount = (g - maxOf(r, b) - threshold + 12).coerceIn(0, 24)
    if (amount == 0) return argb
    if (amount == 24 || alpha == 0) return 0
    return ((alpha * (24 - amount) / 24) shl 24) or (argb and 0xffffff)
}

internal fun spriteRendered(source: Bitmap, options: SpriteOptions): Bitmap {
    if (!options.green) return source
    val w = source.width
    val h = source.height
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) pixels[i] = spritePixel(pixels[i], options.threshold)
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

private fun orientation(file: File): Matrix {
    val tag = try {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: java.io.IOException) { ExifInterface.ORIENTATION_NORMAL }
    return Matrix().apply {
        when (tag) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
        }
    }
}

internal fun spriteSample(width: Int, height: Int): Int {
    require(width in 1..32768 && height in 1..32768 && width.toLong() * height <= 128_000_000L)
    var sample = 1
    while (maxOf(width, height) >= SPRITE_EDGE * sample * 2) sample *= 2
    return sample
}

// Import a private preview, not the original document, its path or its EXIF metadata.
internal fun importSprite(context: Context, uri: Uri): Bitmap {
    require(uri.scheme == "content")
    val file = File.createTempFile("sprite-", ".tmp", context.cacheDir)
    try {
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(16384)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(n > 0 && total <= IMAGE_LIMIT)
                    out.write(buffer, 0, n)
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = spriteSample(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val matrix = orientation(file)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path, options))
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest > SPRITE_EDGE) {
            val scale = SPRITE_EDGE.toFloat() / longest
            matrix.postScale(scale, scale)
        }
        val frame = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (frame !== bitmap) bitmap.recycle()
        return frame
    } finally { file.delete() }
}

private val packLock = Any()
private fun storage(context: Context, botId: String): AtomicFile {
    require(botId.matches(Regex("[a-zA-Z0-9_-]{1,36}")))
    return AtomicFile(File(context.filesDir, "sprites/$botId.bin"))
}

// Store the normalized originals and settings in one transaction. Re-keying a
// green backdrop never compounds losses or requires access to the picked URI.
internal fun saveSpriteDraft(context: Context, botId: String, data: SpriteDraft) = synchronized(packLock) {
    require(data.frames.size <= SPRITE_LIMIT)
    val storage = storage(context, botId)
    val file = storage.startWrite()
    try {
        val out = DataOutputStream(file)
        out.writeInt(PACK_VERSION)
        with(data.options.bounded()) {
            out.writeInt(sizeDp)
            out.writeInt(intervalMs)
            out.writeBoolean(speak)
            out.writeBoolean(green)
            out.writeInt(threshold)
            out.writeInt(pitch)
            out.writeInt(rate)
        }
        out.writeInt(data.frames.size)
        data.frames.forEach { bitmap ->
            require(maxOf(bitmap.width, bitmap.height) <= SPRITE_EDGE)
            val bytes = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
            out.writeInt(bytes.size())
            bytes.writeTo(out)
        }
        out.flush()
        storage.finishWrite(file)
    } catch (e: Throwable) {
        storage.failWrite(file)
        throw e
    }
}

internal fun readSpriteDraft(context: Context, botId: String): SpriteDraft = synchronized(packLock) {
    try {
        DataInputStream(storage(context, botId).openRead().buffered()).use { input ->
            val version = input.readInt()
            require(version in 1..PACK_VERSION)
            val options = SpriteOptions(input.readInt(), input.readInt(), input.readBoolean(),
                input.readBoolean(), input.readInt(), if (version >= 2) input.readInt() else 100,
                if (version >= 2) input.readInt() else 100).bounded()
            val count = input.readInt()
            require(count in 0..SPRITE_LIMIT)
            val frames = List(count) {
                val length = input.readInt()
                require(length in 1..1_048_576)
                val bytes = ByteArray(length)
                input.readFully(bytes)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, length, bounds)
                require(bounds.outWidth in 1..SPRITE_EDGE && bounds.outHeight in 1..SPRITE_EDGE)
                requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, length))
            }
            SpriteDraft(frames, options)
        }
    } catch (_: Exception) { SpriteDraft() }
}

internal fun loadSpritePack(context: Context, botId: String): SpritePack {
    val data = readSpriteDraft(context, botId)
    with(data.options) {
        val frames = data.frames.ifEmpty { listOfNotNull(readPortrait(context, botId)) }
        return SpritePack(frames.map { spriteRendered(it, this) }, sizeDp, intervalMs, speak, pitch, rate)
    }
}

internal fun deleteSpritePack(context: Context, botId: String) = synchronized(packLock) {
    storage(context, botId).delete()
    writePortrait(context, botId, null)
}
