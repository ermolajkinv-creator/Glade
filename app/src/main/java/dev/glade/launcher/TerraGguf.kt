package dev.glade.launcher

import java.io.DataInputStream
import java.io.EOFException
import java.io.File

/**
 * A bounded, streaming GGUF v2/v3 check before replacing the active model. The
 * inference engine still decides whether it supports a particular architecture.
 * Token lists and tensor payloads are never materialized here.
 */
internal fun checkTerraGguf(file: File, checkCancelled: () -> Unit = {}) {
    val size = file.length()
    require(size in 64L..(64L shl 30))
    DataInputStream(file.inputStream().buffered(128 * 1024)).use { input ->
        try {
            GgufReader(input, size, checkCancelled).read()
        } catch (_: EOFException) {
            throw IllegalArgumentException("Incomplete GGUF")
        }
    }
}

internal class MissingChatTemplate : IllegalArgumentException("Expected a GGUF chat model")

private class GgufReader(
    private val input: DataInputStream,
    private val size: Long,
    private val checkCancelled: () -> Unit
) {
    private var offset = 0L
    private var alignment = 32
    private var architecture = false
    private var hasTemplate = false

    private fun int(): Int {
        offset += 4
        return Integer.reverseBytes(input.readInt())
    }

    private fun long(): Long {
        offset += 8
        return java.lang.Long.reverseBytes(input.readLong())
    }

    private fun skip(bytes: Long) {
        require(bytes in 0..(size - offset))
        var left = bytes
        while (left > 0) {
            val n = input.skip(left)
            if (n <= 0) throw EOFException()
            left -= n
        }
        offset += bytes
    }

    private fun string(): String {
        val n = long()
        require(n in 1..1024)
        val data = ByteArray(n.toInt())
        input.readFully(data)
        offset += n
        return data.decodeToString()
    }

    private fun skipValues(type: Int, count: Long) {
        require(count in 0..8_000_000L)
        when (type) {
            0, 1, 7 -> skip(count)
            2, 3 -> skip(count * 2)
            4, 5, 6 -> skip(count * 4)
            10, 11, 12 -> skip(count * 8)
            8 -> repeat(count.toInt()) { i ->
                if (i % 1024 == 0) checkCancelled()
                skip(long())
            }
            else -> throw IllegalArgumentException("Invalid GGUF metadata")
        }
    }

    fun read() {
        require(int() == 0x46554747 && int() in 2..3)
        val tensors = long()
        val fields = long()
        require(tensors in 1..100_000L && fields in 1..100_000L)
        repeat(fields.toInt()) {
            checkCancelled()
            val key = string()
            val type = int()
            when (key) {
                "general.architecture" -> {
                    require(type == 8 && string().isNotBlank())
                    architecture = true
                }
                "tokenizer.chat_template" -> {
                    require(type == 8)
                    val length = long()
                    require(length in 0..1_048_576)
                    val text = ByteArray(length.toInt())
                    input.readFully(text)
                    offset += length
                    hasTemplate = text.decodeToString().isNotBlank()
                }
                "general.alignment" -> {
                    require(type == 4)
                    alignment = int()
                    require(alignment in 1..65536 && (alignment and (alignment - 1)) == 0)
                }
                "split.count" -> {
                    require(type == 2 && java.lang.Short.reverseBytes(input.readShort()).toInt() == 1)
                    offset += 2
                }
                else -> if (type == 9) skipValues(int(), long()) else skipValues(type, 1)
            }
        }
        require(architecture)
        // The native chat entry point requires a template even on base models
        // that are otherwise well-formed. Reject these before swapping files.
        if (!hasTemplate) throw MissingChatTemplate()
        val ranges = ArrayList<LongRange>(tensors.toInt())
        val names = HashSet<String>()
        repeat(tensors.toInt()) {
            checkCancelled()
            require(names.add(string()))
            val dimensions = int()
            require(dimensions in 1..4)
            var elements = 1L
            var width = 0L
            repeat(dimensions) { i ->
                val length = long()
                require(length in 1..Int.MAX_VALUE.toLong() && elements <= size * 8 / length)
                if (i == 0) width = length
                elements *= length
            }
            val type = int()
            val start = long()
            require(start in 0 until size && start % alignment == 0L)
            val (block, bytes) = layout(type)
            require(width % block == 0L)
            val length = elements / block * bytes
            ranges.add(start until start + length)
        }
        val tableEnd = (offset + alignment - 1) / alignment * alignment
        var previous = -1L
        for (range in ranges.sortedBy { it.first }) {
            require(range.first > previous && range.last < size - tableEnd)
            previous = range.last
        }
    }

    // Elements per quantization block and bytes per block for the common ggml types.
    private fun layout(type: Int): Pair<Int, Int> = when (type) {
        0, 26 -> 1 to 4
        1, 25, 30 -> 1 to 2
        2, 20 -> 32 to 18
        3 -> 32 to 20
        6 -> 32 to 22
        7 -> 32 to 24
        8 -> 32 to 34
        9 -> 32 to 40
        10 -> 256 to 84
        11, 21 -> 256 to 110
        12 -> 256 to 144
        13 -> 256 to 176
        14 -> 256 to 210
        15 -> 256 to 292
        16 -> 256 to 66
        17 -> 256 to 74
        18 -> 256 to 98
        19 -> 256 to 50
        22 -> 256 to 82
        23 -> 256 to 136
        24 -> 1 to 1
        27, 28 -> 1 to 8
        29 -> 256 to 56
        34 -> 256 to 54
        35 -> 256 to 66
        else -> throw IllegalArgumentException("Unsupported GGUF tensor type")
    }
}
