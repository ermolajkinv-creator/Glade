package dev.terra.code

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class LiteFilesTest {
    // One FlatBuffer section. Its start is read from the table, not a hardcoded model offset.
    private fun sample(start: Int = 176): ByteArray {
        val b = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN)
        b.put("LITERTLM".toByteArray())
        b.putInt(8, 1)
        b.putInt(12, 7)
        b.putLong(24, 144L)
        fun table(at: Int, length: Int, vararg fields: Int) {
            val prefix = 4 + fields.size * 2
            val vt = at - prefix
            b.putShort(vt, prefix.toShort())
            b.putShort(vt + 2, length.toShort())
            fields.forEachIndexed { index, field -> b.putShort(vt + 4 + 2 * index, field.toShort()) }
            b.putInt(at, prefix)
        }
        b.putInt(32, 12)
        table(44, 8, 0, 4)
        b.putInt(48, 12)
        table(60, 8, 4)
        b.putInt(64, 4)
        b.putInt(68, 1)
        b.putInt(72, 24)
        table(96, 24, 0, 8, 16, 7)
        b.put(103, 3)
        b.putLong(104, start.toLong())
        b.putLong(112, 256)
        b.position(start + 4)
        b.put("TFL3".toByteArray())
        return b.array()
    }

    private fun inspect(bytes: ByteArray) {
        val file = File.createTempFile("lite", ".litertlm")
        try {
            file.writeBytes(bytes)
            checkLiteFile(file)
        } finally { file.delete() }
    }

    @Test fun workerRevalidatesTheSelectedSlotWithTheRightFormat() {
        val root = java.nio.file.Files.createTempDirectory("slots").toFile()
        try {
            val dir = root.resolve("terracode").also { it.mkdir() }
            val lite = dir.resolve("active.litertlm")
            val gguf = dir.resolve("active.gguf")
            lite.writeBytes(sample())
            gguf.writeBytes("GGUF".toByteArray() + ByteArray(64))
            assertEquals(lite.canonicalFile, validatedModel(root, true))
            assertEquals(gguf.canonicalFile, validatedModel(root, false))
            lite.writeBytes(gguf.readBytes())
            gguf.writeBytes(sample())
            assertThrows(IllegalArgumentException::class.java) { validatedModel(root, true) }
            assertThrows(IllegalArgumentException::class.java) { validatedModel(root, false) }
        } finally { root.deleteRecursively() }
    }

    @Test fun followsDirectoryAndValidatesModelSignature() {
        inspect(sample())
        inspect(sample(216))
    }

    @Test fun refusesTruncatedAndMislabelledFiles() {
        for (size in listOf(0, 15, 64, 192, 255))
            assertThrows(IllegalArgumentException::class.java) { inspect(sample().copyOf(size)) }
        for (index in listOf(0, 8, 32, 68, 72, 103, 180))
            assertThrows(IllegalArgumentException::class.java) { inspect(sample().also { it[index] = 0 }) }
    }

    @Test fun rejectsOverflowAndOverlappingHeader() {
        for ((pos, value) in listOf(24 to Long.MAX_VALUE, 104 to 30L, 112 to Long.MAX_VALUE, 104 to -1L)) {
            val bytes = sample()
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putLong(pos, value)
            assertThrows(IllegalArgumentException::class.java) { inspect(bytes) }
        }
    }
}
