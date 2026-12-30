package dev.terra.code

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

internal data class WebHit(val title: String, val url: String, val snippet: String)

private const val MAX_LOOKUP_BYTES = 512 * 1024
internal const val WEB_QUERY_LIMIT = 256
private val tags = Regex("<[^<>]{1,256}>")
private val spaces = Regex("[\\s\\p{Z}\\p{Cc}\\p{Cf}]+")
private fun String.cleanText(limit: Int) = replace(tags, "")
    .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    .replace(spaces, " ").trim().take(limit).dropLastWhile { it.isHighSurrogate() }

private fun encodedSegment(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

// Only the explicit query is used in requests. Never fetch the individual
// search results, send chat history or append the device language by default.
internal fun lookupUrls(query: String, ru: Boolean): Pair<String, String> {
    val term = encodedSegment(query.trim().take(WEB_QUERY_LIMIT).dropLastWhile { it.isHighSurrogate() })
    val lang = if (ru) "ru" else "en"
    return "https://$lang.wikipedia.org/w/rest.php/v1/search/page?q=$term&limit=5" to
        "https://api.mwmbl.org/search/?s=$term"
}

internal fun safeResultUrl(raw: String): String? {
    if (raw.length !in 10..2048) return null
    val uri = runCatching { URI(raw.substringBefore('#')).normalize() }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in listOf(-1, 443) ||
        '.' !in host || host.none { it in 'a'..'z' } || host.endsWith(".local")) return null
    val suffix = uri.rawQuery?.let { "?$it" }.orEmpty()
    val normalized = "https://$host" + uri.rawPath.ifEmpty { "/" } + suffix
    return URI(normalized).toASCIIString()
}

internal fun wikiHits(json: String, ru: Boolean): List<WebHit> {
    val pages = JSONObject(json).getJSONArray("pages")
    val lang = if (ru) "ru" else "en"
    return (0 until minOf(pages.length(), 5)).mapNotNull { i ->
        val item = pages.optJSONObject(i) ?: return@mapNotNull null
        fun field(key: String) = (item.opt(key) as? String).orEmpty().trim()
        val key = field("key").takeIf { it.isNotBlank() && it !in listOf(".", "..") } ?: return@mapNotNull null
        val title = field("title").cleanText(96)
        val snippet = listOf(field("description"), field("excerpt"))
            .filter { it.isNotBlank() }.joinToString(" — ").cleanText(300)
        if (title.isBlank() || snippet.isBlank()) return@mapNotNull null
        val url = safeResultUrl("https://$lang.wikipedia.org/wiki/" + encodedSegment(key)) ?: return@mapNotNull null
        WebHit(title, url, snippet)
    }
}

internal fun mwmblHits(json: String): List<WebHit> {
    val results = JSONArray(json)
    return (0 until minOf(results.length(), 60)).mapNotNull { i ->
        val item = results.optJSONObject(i) ?: return@mapNotNull null
        val url = safeResultUrl(item.opt("url") as? String ?: return@mapNotNull null) ?: return@mapNotNull null
        fun text(field: String, limit: Int): String {
            val chunks = item.optJSONArray(field) ?: return ""
            return buildString {
                for (j in 0 until chunks.length()) {
                    append(chunks.optJSONObject(j)?.opt("value") as? String ?: continue)
                    if (length >= limit * 2) break
                }
            }.cleanText(limit)
        }
        val title = text("title", 96)
        val snippet = text("extract", 300)
        if (title.isBlank() || snippet.isBlank()) null else WebHit(title, url, snippet)
    }
}

internal fun mergeHits(wiki: List<WebHit>, web: List<WebHit>): List<WebHit> =
    (wiki.take(1) + web + wiki.drop(1)).distinctBy { it.url }.take(3)

private suspend fun fetchSearch(url: String): String = withContext(Dispatchers.IO) {
    val request = URL(url).openConnection() as HttpsURLConnection
    try {
        request.instanceFollowRedirects = false
        request.connectTimeout = 5_000
        request.readTimeout = 6_000
        request.setRequestProperty("Accept", "application/json")
        request.setRequestProperty("User-Agent", "TerraCode/1.2 (+https://github.com/ermolajkinv-creator/Glade/tree/terracode)")
        if (request.responseCode != 200 || request.contentLengthLong > MAX_LOOKUP_BYTES) throw IOException()
        request.inputStream.use { input ->
            val bytes = ByteArrayOutputStream()
            val block = ByteArray(8192)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(block)
                if (count < 0) break
                if (bytes.size() + count > MAX_LOOKUP_BYTES) throw IOException()
                bytes.write(block, 0, count)
            }
            bytes.toString("UTF-8")
        }
    } finally { request.disconnect() }
}

private suspend fun searchProvider(url: String, parse: (String) -> List<WebHit>): List<WebHit>? = try {
    parse(fetchSearch(url))
} catch (e: CancellationException) {
    throw e
} catch (_: IOException) {
    null
} catch (_: JSONException) {
    null
} catch (_: SecurityException) {
    null
}

/** At least one successful response is needed to distinguish no matches from unavailable search. */
internal suspend fun webLookup(query: String, ru: Boolean): List<WebHit> = coroutineScope {
    if (query.isBlank()) return@coroutineScope emptyList()
    val (wikiUrl, webUrl) = lookupUrls(query, ru)
    val wiki = async(Dispatchers.IO) { searchProvider(wikiUrl) { wikiHits(it, ru) } }
    val web = async(Dispatchers.IO) { searchProvider(webUrl, ::mwmblHits) }
    val pages = wiki.await()
    val hits = web.await()
    if (pages == null && hits == null) throw IOException("Search unavailable")
    mergeHits(pages.orEmpty(), hits.orEmpty())
}
