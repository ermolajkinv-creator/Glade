package dev.glade.launcher

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TerraGgufTest {
    @get:Rule val folder = TemporaryFolder()

    // Two small F32 tensors and an array of tokenizer strings, including an empty token.
    private fun fixture(version: Int = 3, start: Long = 32, width: Long = 8, template: String? = "chat"): File {
        val b = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
        fun text(value: String) {
            val encoded = value.encodeToByteArray()
            b.putLong(encoded.size.toLong()).put(encoded)
        }
        b.putInt(0x46554747).putInt(version).putLong(2).putLong(if (template == null) 2L else 3L)
        text("general.architecture")
        b.putInt(8)
        text("llama")
        if (template != null) {
            text("tokenizer.chat_template")
            b.putInt(8)
            text(template)
        }
        text("tokenizer.ggml.tokens")
        b.putInt(9).putInt(8).putLong(3)
        text("A")
        text("")
        text("Б")
        repeat(2) { i ->
            text("tensor.$i")
            b.putInt(1).putLong(width).putInt(0).putLong(if (i == 0) 0 else start)
        }
        val end = (b.position() + 31) / 32 * 32 + 64
        return folder.newFile().also { it.writeBytes(b.array().copyOf(end)) }
    }

    @Test fun noChatTemplateCannotReplaceAWorkingModel() {
        for (invalid in listOf(null, "", "   ")) {
            assertThrows(MissingChatTemplate::class.java) { checkTerraGguf(fixture(template = invalid)) }
        }
    }

    @Test fun smallCompleteFiles() {
        checkTerraGguf(fixture(2))
        checkTerraGguf(fixture(3))
    }

    @Test fun truncatedTensorOrHeader() {
        val good = fixture().readBytes()
        for (length in listOf(0, 4, 72, good.size - 1)) {
            val file = folder.newFile().apply { writeBytes(good.copyOf(length)) }
            assertThrows(IllegalArgumentException::class.java) { checkTerraGguf(file) }
        }
    }

    @Test fun invalidAlignmentOverlapAndUnsupportedVersion() {
        for (file in listOf(fixture(4), fixture(start = 0), fixture(start = 1),
            fixture(start = 128), fixture(width = Long.MAX_VALUE), fixture(width = 0))) {
            assertThrows(IllegalArgumentException::class.java) { checkTerraGguf(file) }
        }
    }

    @Test fun cancellationAndUnrelatedFiles() {
        val model = fixture()
        assertThrows(CancellationException::class.java) {
            checkTerraGguf(model) { throw CancellationException() }
        }
        model.writeBytes(ByteArray(1024))
        assertThrows(IllegalArgumentException::class.java) { checkTerraGguf(model) }
    }
}
