package dev.terra.code

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

internal data class HubRepo(val id: String, val downloads: Long)
internal data class HubRef(val repo: String, val revision: String = "main", val file: String? = null)
internal data class HubFile(val repo: String, val commit: String, val file: String, val size: Long, val sha256: String) {
    val url: String get() = "https://huggingface.co/$repo/resolve/$commit/" + file.replace(" ", "%20")
}

private val part = Regex("[A-Za-z0-9_][A-Za-z0-9_.-]{0,95}")
private val filePart = Regex("[A-Za-z0-9_][A-Za-z0-9_.() +\\-]{0,179}")
private val splitFile = Regex("-\\d{5}-of-\\d{5}\\.gguf$", RegexOption.IGNORE_CASE)
private val commitId = Regex("[a-f0-9]{40}")
private val digestId = Regex("[a-f0-9]{64}")
private const val metadataLimit = 2 * 1024 * 1024

private fun validRepo(value: String): Boolean =
    value.count { it == '/' } == 1 && value.split('/').all { part.matches(it) }

private fun singleGguf(file: String): Boolean =
    file.length <= 384 && file.endsWith(".gguf", true) &&
        file.split('/').all { filePart.matches(it) } && !splitFile.containsMatchIn(file) &&
        !file.substringAfterLast('/').startsWith("mmproj", true)

/** Accept only model pages and links from the public Hub. Never forward a pasted query, fragment or credentials. */
internal fun parseHubLink(value: String): HubRef? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != "huggingface.co" ||
        uri.rawQuery !in listOf(null, "download=true", "download=1") || uri.rawFragment != null) return null
    val paths = uri.rawPath.removePrefix("/").removeSuffix("/").split('/')
    if (paths.size < 2) return null
    val repo = paths.take(2).joinToString("/")
    if (!validRepo(repo)) return null
    if (paths.size == 2) return HubRef(repo)
    if (paths.size < 5 || paths[2] !in listOf("resolve", "blob") || !part.matches(paths[3])) return null
    val file = paths.drop(4).joinToString("/").replace("%20", " ")
    return if (singleGguf(file)) HubRef(repo, paths[3], file) else null
}

// Model blobs are usually served by the Hub's signed Xet/CDN redirects.
internal fun hubDownloadAllowed(url: URL): Boolean {
    val uri = runCatching { url.toURI() }.getOrNull() ?: return false
    val host = uri.host ?: return false
    return uri.scheme == "https" && uri.rawUserInfo == null && uri.port in listOf(-1, 443) &&
        (host == "huggingface.co" || host == "cdn-lfs.huggingface.co" || host.endsWith(".hf.co"))
}

private fun JSONObject.isPublic() =
    !optBoolean("private") && !optBoolean("disabled") && optString("gated", "false") == "false"

internal fun hubResults(body: String): List<HubRepo> = buildList {
    val entries = JSONArray(body)
    for (n in 0 until minOf(entries.length(), 30)) {
        val info = entries.optJSONObject(n) ?: continue
        val id = info.optString("id")
        if (info.isPublic() && validRepo(id))
            add(HubRepo(id, info.optLong("downloads", 0).coerceAtLeast(0)))
    }
}.distinctBy { it.id }

internal fun hubFiles(ref: HubRef, body: String): List<HubFile> {
    val response = JSONObject(body)
    val commit = response.optString("sha")
    if (!response.isPublic() || response.optString("id") != ref.repo || !validRepo(ref.repo) ||
        !commitId.matches(commit) || commitId.matches(ref.revision) && ref.revision != commit) return emptyList()
    val entries = response.optJSONArray("siblings") ?: return emptyList()
    return buildList {
        for (n in 0 until entries.length()) {
            val info = entries.optJSONObject(n) ?: continue
            val name = info.optString("rfilename")
            if (ref.file != null && name != ref.file || !singleGguf(name)) continue
            val lfs = info.optJSONObject("lfs") ?: continue
            val size = lfs.optLong("size")
            val hash = lfs.optString("sha256")
            if (size in 64L..(64L shl 30) && size == info.optLong("size", size) && digestId.matches(hash))
                add(HubFile(ref.repo, commit, name, size, hash))
        }
    }.distinctBy { it.file }.sortedBy { it.size }
}

internal object ModelHub {
    suspend fun find(text: String): List<HubRepo> = withContext(Dispatchers.IO) {
        require(text.length <= 96)
        val query = URLEncoder.encode(text, "UTF-8")
        hubResults(metadata("models?filter=gguf&sort=downloads&direction=-1&limit=24&search=$query"))
    }

    suspend fun files(ref: HubRef): List<HubFile> = withContext(Dispatchers.IO) {
        require(validRepo(ref.repo) && part.matches(ref.revision))
        hubFiles(ref, metadata("models/${ref.repo}/revision/${ref.revision}?blobs=true"))
    }

    private suspend fun metadata(path: String): String {
        val connection = URL("https://huggingface.co/api/$path").openConnection() as HttpsURLConnection
        val worker = kotlinx.coroutines.currentCoroutineContext()
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("Accept", "application/json")
            worker.ensureActive()
            if (connection.responseCode != 200 || connection.contentLengthLong > metadataLimit) throw IOException()
            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16384)
                while (true) {
                    worker.ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (bytes.size() + n > metadataLimit) throw IOException()
                    bytes.write(buffer, 0, n)
                }
            }
            return bytes.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }
}
