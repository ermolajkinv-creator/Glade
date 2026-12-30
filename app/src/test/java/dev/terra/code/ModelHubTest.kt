package dev.terra.code

import java.net.URL
import org.junit.Assert.*
import org.junit.Test

class ModelHubTest {
    private val repo = "Family/Chat-1.5B-GGUF"
    private val base = "https://huggingface.co/$repo"
    private val sha = "a".repeat(40)
    private val digest = "f".repeat(64)

    @Test fun acceptsPublicPagesAndPinnedFileLinks() {
        assertEquals(HubRef(repo), parseHubLink("$base/"))
        assertEquals(HubRef(repo, "main", "q4.gguf"), parseHubLink("$base/blob/main/q4.gguf?download=true"))
        assertEquals(HubRef(repo, sha, "v2/Q4 chat.GGUF"), parseHubLink("$base/resolve/$sha/v2/Q4%20chat.GGUF"))
    }

    @Test fun linksAreParsedLocallyAndCannotPointToArbitraryHostsOrFiles() {
        listOf(
            "$base/resolve/main/../q4.gguf", "$base/blob/main/file%2fq4.gguf",
            "$base/blob/main/a.part", "$base/resolve/main/q4.gguf?token=sample",
            "https://huggingface.co.example.org/$repo", "http://huggingface.co/$repo",
            "https://name@huggingface.co/$repo", "https://huggingface.co/$repo?download=1&x=y",
            "$base/blob/main/chat-00001-of-00002.gguf"
        ).forEach { assertNull(it, parseHubLink(it)) }
    }

    @Test fun onlyHttpsHubAndOfficialDownloadHostsCanReceiveRequests() {
        listOf("huggingface.co", "us.aws.cdn.hf.co", "cas-bridge.xethub.hf.co", "cdn-lfs.huggingface.co")
            .forEach { assertTrue(hubDownloadAllowed(URL("https://$it/file?data=abc"))) }
        listOf(
            "http://us.aws.cdn.hf.co/file", "https://huggingface.co.example.org", "https://127.0.0.1/",
            "https://huggingface.co:8123/", "https://someone@huggingface.co/", "https://not-hf.co/"
        ).forEach { assertFalse(it, hubDownloadAllowed(URL(it))) }
    }

    @Test fun onlyPublicReposWithValidIdentifiersAreOffered() {
        val results = hubResults("""[
            {"id":"$repo","downloads":789}, {"id":"other/gated","gated":"manual"},
            {"id":"$repo"}, {"id":"some/team","private":true}, {"id":"../foo"}
        ]""")
        assertEquals(listOf(HubRepo(repo, 789)), results)
    }

    private fun metadata() = """{"id":"$repo","sha":"$sha","gated":false,"siblings":[
        {"rfilename":"normal.gguf","size":3000000000,"lfs":{"sha256":"$digest","size":3000000000}},
        {"rfilename":"small chat.gguf","size":250000000,"lfs":{"sha256":"$digest","size":250000000}},
        {"rfilename":"split-00001-of-00002.gguf","lfs":{"sha256":"$digest","size":5000000}},
        {"rfilename":"no-hash.gguf","size":12345},
        {"rfilename":"mmproj-1.gguf","lfs":{"sha256":"$digest","size":10000}},
        {"rfilename":"large.gguf","lfs":{"sha256":"$digest","size":72000000000}},
        {"rfilename":"broken.gguf","size":490,"lfs":{"sha256":"$digest","size":10000}}
    ]}"""

    @Test fun onlyCompleteGgufWithSizeAndDigestAreSortedAndPinned() {
        val results = hubFiles(HubRef(repo), metadata())
        assertEquals(listOf("small chat.gguf", "normal.gguf"), results.map { it.file })
        assertEquals("$base/resolve/$sha/small%20chat.gguf", results.first().url)
        assertEquals(digest, results.first().sha256)
        assertEquals(3000000000L, results.last().size)
        assertEquals(results.take(1), hubFiles(HubRef(repo, sha, "small chat.gguf"), metadata()))
    }

    @Test fun invalidMetadataAndMissingFilesNeverFallBackToAnotherModel() {
        val ref = HubRef(repo, sha)
        assertTrue(hubFiles(ref.copy(repo = "another/repo"), metadata()).isEmpty())
        assertTrue(hubFiles(ref.copy(file = "missing.gguf"), metadata()).isEmpty())
        assertTrue(hubFiles(ref.copy(revision = "b".repeat(40)), metadata()).isEmpty())
        assertTrue(hubFiles(ref, metadata().replace(digest, "wrong")).isEmpty())
        assertTrue(hubFiles(ref, metadata().replace("false", "true")).isEmpty())
    }
}
