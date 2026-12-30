package dev.terra.code

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.CharacterCodingException

class PadToolsTest {
    @Test fun importAcceptsUtf8AndBomWithoutAlteringWhitespaceOrLineEndings() {
        val raw = "\tпервая строка\r\n    ♟️\n🚀\n"
        assertArrayEquals(raw.toByteArray(), encodePadDocument(raw))
        assertEquals(raw, readPadDocument(encodePadDocument(raw).inputStream()))
        val chunks = object : ByteArrayInputStream(("\uFEFF" + raw).toByteArray()) {
            override fun read(buffer: ByteArray, off: Int, len: Int) = super.read(buffer, off, minOf(len, 2))
        }
        assertEquals(raw, readPadDocument(chunks))
        assertEquals("", readPadDocument(byteArrayOf().inputStream()))
    }

    @Test fun malformedUtf8NulAndBrokenSurrogatesFailInsteadOfBeingReplaced() {
        for (data in listOf(byteArrayOf(0xC3.toByte(), 0x28), byteArrayOf(1,0,2),
            byteArrayOf(0xF0.toByte(), 0x9F.toByte()))) {
            assertThrows(CharacterCodingException::class.java) { readPadDocument(data.inputStream()) }
        }
        assertThrows(CharacterCodingException::class.java) { encodePadDocument("\uD800") }
        assertThrows(CharacterCodingException::class.java) { encodePadDocument("a\u0000b") }
    }

    @Test fun fileLimitWorksInBytesAndCharactersForUnknownSizeStreams() {
        val largest = "文".repeat(12_000)
        assertEquals(largest, readPadDocument(("\uFEFF" + largest).byteInputStream()))
        assertThrows(IllegalArgumentException::class.java) {
            readPadDocument("a".repeat(12_001).byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) { encodePadDocument(largest + "x") }
        val stream = ByteArray(100_000) { 'x'.code.toByte() }.inputStream()
        assertThrows(IllegalArgumentException::class.java) { readPadDocument(stream) }
        assertTrue(stream.available() >= 63_996)
    }

    @Test fun providerLabelsNeverBecomePathsAndAreSafeToDisplay() {
        assertEquals("snippet.txt", padDisplayName(null))
        assertEquals("snippet.txt", padDisplayName(" .. "))
        assertEquals("hello.py", padDisplayName(" /he\\llo\n.\u202Epy "))
        val prefix = "A".repeat(63)
        assertEquals(prefix, padDisplayName(prefix + "🌙"))
    }

    @Test fun searchIsCaseSensitiveLiteralAndWrapsBothWays() {
        val source = "a.a A.a a.a"
        assertEquals(listOf(0, 8), padMatches(source, "a.a"))
        assertEquals(listOf(0, 2), padMatches("aaaaa", "aa"))
        assertTrue(padMatches(source, "").isEmpty())
        assertEquals(0, nextPadMatch(1, 2, 1))
        assertEquals(1, nextPadMatch(0, 2, -1))
        assertEquals(-1, nextPadMatch(1, 0, 1))
    }

    @Test fun replacementUsesTheRequestedOccurrenceAndKeepsFormatting() {
        val source = "  x\r\nx\n"
        assertEquals("  x\r\n$1\\\n", replacePadMatches(source, "x", "$1\\", 1))
        assertEquals("  \r\n\n", replacePadMatches(source, "x", "", null))
        assertEquals("  xx\r\nxx\n", replacePadMatches(source, "x", "xx", null))
        assertNull(replacePadMatches(source, "", "ignored", null))
        assertNull(replacePadMatches(source, "x", "y", -1))
        assertNull(replacePadMatches(source, "x", "y", 2))
    }

    @Test fun overLimitReplaceAllIsRejectedBeforeExpansion() {
        val source = "x".repeat(6_000)
        assertEquals(12_000, replacePadMatches(source, "x", "ab", null)?.length)
        assertNull(replacePadMatches(source, "x", "abc", null))
        assertNull(replacePadMatches(source, "x", source, null))
        assertEquals(11_999, replacePadMatches(source, "x", source, 0)?.length)
    }

    @Test fun selectedPatchKeepsEverythingElseIncludingRepeatedMatches() {
        val code = "x = 3\ny = 3\n"
        assertEquals("x = 3\ny = 7\n", padSplice(code, 10, 11, "7"))
        assertNull(padSplice(code, 10, 10, "7"))
        assertNull(padSplice(code, 10, code.length + 1, "7"))
        assertNull(padSplice(code, 10, 11, "7".repeat(12_000)))
        assertNull(padSplice("🚀", 1, 2, "x"))
    }
}
