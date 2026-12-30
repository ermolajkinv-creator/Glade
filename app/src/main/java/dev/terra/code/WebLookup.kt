package dev.terra.code

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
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

private val courtesy = Regex(
    """^(?:привет|пожалуйста|можешь|подскажи(?:те)?|скажи(?:те)?|расскажи(?:те)?(?: про| об?)?|(?:найди|поищи|посмотри)(?: в (?:сети|интернете))?|please|(?:could|can) you|tell me(?: about)?|look up|search(?: the web)?(?: for)?)[,:! ]+""",
    RegexOption.IGNORE_CASE
)
private val question = Regex(
    """^(?:кто так(?:ой|ая|ие)|что такое|кто|како[йе]|какая|какие|когда (?:вышел|вышла|вышло|вышли)|(?:what|who)(?: is| are|['’]s)(?: the)?|when was(?: the)?)\s+""",
    RegexOption.IGNORE_CASE
)
private val latestVersion = Regex("""^(?:latest|current|newest) version of (.+)$""", RegexOption.IGNORE_CASE)
private val freshWords = Regex(
    """(?:сейчас|сегодня|новости|последн[а-я]+|текущ[а-я]+|действующ[а-я]+|latest|newest|current|incumbent|today|news)""",
    RegexOption.IGNORE_CASE
)

internal data class LookupTerms(val topic: String, val web: String, val russian: Boolean, val fresh: Boolean)

/** Bound the original message before removing conversational wrappers. Keep punctuation in names such as C++. */
internal fun lookupTerms(query: String, ru: Boolean): LookupTerms {
    val raw = query.take(WEB_QUERY_LIMIT).dropLastWhile { it.isHighSurrogate() }
        .replace(spaces, " ").trim().trimEnd('?', '!', ' ')
    var prompt = raw
    repeat(4) { prompt = prompt.replaceFirst(courtesy, "").ifBlank { prompt } }
    val prefix = question.find(prompt)?.value.orEmpty()
    val russian = when {
        prompt.any { it in 'А'..'я' || it == 'ё' || it == 'Ё' } -> true
        prefix.isNotEmpty() -> false
        else -> ru
    }
    var topic = prompt.removePrefix(prefix)
    if (prefix.startsWith("when was", true)) topic = topic.removeSuffix(" released")
    val fresh = topic.split(separators).any(freshWords::matches)
    // The full English question often finds the project's own FAQ. Wiki works better with just the name.
    val web = if (!fresh && prefix.startsWith("what", true)) prompt else topic
    topic = latestVersion.replace(topic, "$1 version")
        .replace(Regex("""^(?:latest|newest) (.+ version)$""", RegexOption.IGNORE_CASE), "$1")
        .replace(Regex("""^сейчас (?=президент |чемпион )""", RegexOption.IGNORE_CASE), "действующий ")
    return LookupTerms(topic.ifBlank { raw }, web.ifBlank { raw }, russian, fresh)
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

private val separators = Regex("""[^\p{L}\p{N}+#]+""")
private val common = setOf("the", "of", "a", "an", "and", "in", "for", "on", "is", "в", "на", "и", "с",
    "по", "для", "из", "о", "у", "как", "version", "версия", "релиз", "release")

// Full-text search can match only filler words. Keep the provider's ranking for equally close matches.
internal fun relevantHits(terms: LookupTerms, wiki: List<WebHit>, web: List<WebHit>): List<WebHit> {
    fun String.tokens() = lowercase(Locale.ROOT).replace("\u0301", "").replace('ё', 'е')
        .split(separators).filter { it.isNotBlank() }
    val keys = terms.topic.tokens().distinct().filterNot { it in common || freshWords.matches(it) }.take(8)
    if (keys.isEmpty()) return mergeHits(wiki, web)
    val year = if (terms.fresh) java.time.Year.now().toString() else ""
    fun ranked(items: List<WebHit>, sites: Boolean) = items.mapNotNull { item ->
        val title = item.title.tokens()
        val words = (title + item.snippet.tokens()).toSet()
        fun contains(key: String) = key in words ||
            (key.length >= 6 && key.first() in 'а'..'я' && words.any { it.startsWith(key.dropLast(2)) })
        val matches = keys.count(::contains)
        if (matches * 4 < keys.size * 3 || keys.any { it.all(Char::isDigit) && it !in words }) return@mapNotNull null
        val inTitle = keys.count { it in title }
        if (sites && inTitle == 0) return@mapNotNull null
        val direct = item.title.startsWith(terms.web, true) &&
            item.title.getOrNull(terms.web.length)?.isWhitespace() != true
        // The lead article often names the current release explicitly. Prefer that
        // companion page over older releases which happen to have the same keywords.
        val referenced = terms.fresh && !sites && wiki.firstOrNull()?.snippet?.contains(item.title, true) == true
        val score = inTitle * 3 + matches + (if (direct) 2 else 0) +
            (if (year in words || referenced || terms.fresh && words.any(freshWords::matches)) 1 else 0)
        score to item
    }.sortedByDescending { it.first }.map { it.second }
    val pages = ranked(wiki, false)
    val sites = ranked(web, true)
    // Old news articles often mention former office holders and superseded releases.
    return if (terms.fresh && pages.isNotEmpty())
        (pages.take(2) + sites.filter { year in it.snippet || year in it.title }).distinctBy { it.url }.take(3)
    else mergeHits(pages, sites)
}

private suspend fun fetchSearch(url: String): String {
    val request = URI(url).toURL().openConnection() as HttpsURLConnection
    try {
        request.instanceFollowRedirects = false
        request.connectTimeout = 2_500
        request.readTimeout = 3_000
        request.setRequestProperty("Accept", "application/json")
        request.setRequestProperty("User-Agent", "TerraCode/1.5 (+https://github.com/ermolajkinv-creator/Glade/tree/terracode)")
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
            return bytes.toString("UTF-8")
        }
    } finally { request.disconnect() }
}

/** Both providers run independently. A timed-out provider cannot discard results from its peer. */
internal suspend fun webLookup(query: String, ru: Boolean): List<WebHit> =
    lookupWith(lookupTerms(query, ru), 5_500L, ::fetchSearch)

internal suspend fun lookupWith(
    terms: LookupTerms, timeoutMillis: Long, fetch: suspend (String) -> String
): List<WebHit> = coroutineScope {
    if (terms.topic.isBlank()) return@coroutineScope emptyList()
    suspend fun provider(url: String, parse: (String) -> List<WebHit>): List<WebHit>? = try {
        withTimeoutOrNull(timeoutMillis) { parse(fetch(url)) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    } catch (_: SecurityException) {
        null
    }

    val wiki = async(Dispatchers.IO) {
        provider(lookupUrls(terms.topic, terms.russian).first) { wikiHits(it, terms.russian) }
    }
    val web = async(Dispatchers.IO) { provider(lookupUrls(terms.web, terms.russian).second, ::mwmblHits) }
    val pages = wiki.await()
    val hits = web.await()
    if (pages == null && hits == null) throw IOException("Search unavailable")
    relevantHits(terms, pages.orEmpty(), hits.orEmpty())
}
