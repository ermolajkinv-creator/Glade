package dev.terra.code

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class LiteDownloadsTest {
    @Test fun everyDownloadIsPinnedAndSeparateFromTheBrowserOnlyEntries() {
        val models = liteCatalog.filterNot { it.gated }
        assertTrue(models.size >= 14)
        assertEquals(2, models.count { it.gpu })
        assertEquals(setOf(2481831936L, 3486040064L, 2386877044L, 3357796980L),
            models.filter { it.title.startsWith("Gemma 4") }.map { it.model.size }.toSet())
        assertEquals(liteCatalog.size, liteCatalog.distinctBy { it.model.file }.size)
        for ((_, file) in liteCatalog) {
            assertTrue(file.sha256.matches(Regex("[0-9a-f]{64}")))
            assertTrue(file.commit.matches(Regex("[0-9a-f]{40}")))
            assertEquals(HubRef(file.repo, file.commit, file.file), parseLiteLink(file.url))
        }
    }

    @Test fun onlyPlainHubModelFileLinksAreAccepted() {
        val repo = "team/q8"
        val prefix = "https://huggingface.co/$repo"
        val expected = HubRef(repo, "main", "cpu/Chat 1.litertlm")
        assertEquals(expected, parseLiteLink("$prefix/blob/main/cpu/Chat%201.litertlm"))
        assertEquals(expected, parseLiteLink("$prefix/resolve/main/cpu/Chat%201.litertlm?download=true"))
        listOf(
            "$prefix/blob/main/bad.gguf", "$prefix/blob/main/../bad.litertlm",
            "$prefix/resolve/main/chat.litertlm?token=example", "$prefix/blob/main/a%2fb.litertlm",
            "https://huggingface.co.example.org/$repo/resolve/main/a.litertlm",
            "https://someone@huggingface.co/$repo/resolve/main/a.litertlm",
            "http://huggingface.co/$repo/resolve/main/a.litertlm"
        ).forEach { assertNull(it, parseLiteLink(it)) }
    }

    @Test fun metadataPinsTheRequestedFileWithoutFallingBack() {
        val ref = HubRef("team/chat", "main", "model.litertlm")
        val response = """{"sha":"${"b".repeat(40)}","id":"team/chat","gated":false,
          "siblings":[{"rfilename":"model.litertlm","size":80000,"lfs":{"sha256":"${"a".repeat(64)}","size":80000}}]}"""
        val entry = liteMetadata(ref, response)
        assertEquals(80000L, entry.model.size)
        assertFalse(entry.gated)
        assertTrue(liteMetadata(ref, response.replace("false", "\"auto\"")).gated)
        assertThrows(IllegalArgumentException::class.java) { liteMetadata(ref.copy(repo = "other/chat"), response) }
        assertThrows(IllegalArgumentException::class.java) { liteMetadata(ref.copy(revision = "a".repeat(40)), response) }
        assertThrows(IllegalArgumentException::class.java) { liteMetadata(ref, response.replaceFirst("80000", "123")) }
    }

    private fun staged(bytes: ByteArray, file: HubFile) {
        val tmp = File.createTempFile("lite-download", ".part")
        try {
            var progress = 0L
            val source = ModelSource(null, file.file, file.size, file)
            runBlocking { copyLitePayload(ByteArrayInputStream(bytes), source, tmp) { progress = it } }
            assertEquals(file.size, progress)
            assertArrayEquals(bytes, tmp.readBytes())
        } finally { tmp.delete() }
    }

    @Test fun streamingIncludesTheHeaderAndRejectsChangedOrIncompleteData() {
        val data = ByteArray(300000)
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("LITERTLM".toByteArray())
            putInt(8, 1)
            putLong(24, 144L)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        val file = liteCatalog.first().model.copy(size = data.size.toLong(), sha256 = digest)
        staged(data, file)
        assertThrows(LiteSizeError::class.java) { staged(data.copyOf(200000), file) }
        assertThrows(LiteSizeError::class.java) { staged(data.copyOf(300001), file) }
        data[50] = 45
        assertThrows(LiteDigestError::class.java) { staged(data, file) }
        data[0] = 0
        assertThrows(IllegalArgumentException::class.java) { staged(data, file) }
    }
}
