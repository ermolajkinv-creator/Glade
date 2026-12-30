package dev.terra.code

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WebLookupTest {
    @Test fun onlySearchTextIsEncodedAndTheEndpointsStayFixed() {
        val (wiki, web) = lookupUrls(" A+B &луна? ", true)
        val encoded = "A%2BB%20%26%D0%BB%D1%83%D0%BD%D0%B0%3F"
        assertEquals("https://ru.wikipedia.org/w/rest.php/v1/search/page?q=$encoded&limit=5", wiki)
        assertEquals("https://api.mwmbl.org/search/?s=$encoded", web)
        assertTrue(lookupUrls("chess", false).first.startsWith("https://en.wikipedia.org/"))
        assertEquals("x".repeat(WEB_QUERY_LIMIT), lookupUrls("x".repeat(900), true).second.substringAfter("?s="))
        assertTrue(runBlocking { webLookup("  ", true) }.isEmpty())
    }

    @Test fun wikiPreservesNonEnglishArticleNamesAndCleansExcerptMarkup() {
        val json = """{"pages":[null,{},{"key":"Кот","title":"Кот","description":"кот","excerpt":"<span>Дом</span>&nbsp;&amp; двор"},{"key":"Chess","title":"Chess","description":"Board game","excerpt":null}]}"""
        val hits = wikiHits(json, true)
        assertEquals(WebHit("Кот", "https://ru.wikipedia.org/wiki/%D0%9A%D0%BE%D1%82", "кот — Дом & двор"), hits.first())
        assertEquals("Board game", hits.last().snippet)
        assertEquals(2, hits.size)
    }

    private fun row(url: String) = JSONObject().put("url", url)
        .put("title", JSONArray("""[{"value":"New ","is_bold":true},{"value":"York"}]"""))
        .put("extract", JSONArray("""[{"value":"A city."}]"""))

    @Test fun onlyUsableHttpsResultsAreShownAndFragmentsDoNotDuplicateLinks() {
        val input = JSONArray().put(row("https://EXAMPLE.org:443/a#test")).put(row("https://example.org/a"))
        for (invalid in listOf("javascript:alert(1)", "https://bad@foo.org/", "http://foo.org", "file:///test",
            "https://example.org:9000", "https://localhost/", "https://127.0.0.1/", "https://", "https://a.com/\n")) {
            input.put(row(invalid))
        }
        input.put(row("https://no-snippet.org/").put("extract", JSONArray()))
        val hits = mergeHits(emptyList(), mwmblHits(input.toString()))
        assertEquals(listOf(WebHit("New York", "https://example.org/a", "A city.")), hits)
    }

    @Test fun mergesProvidersInOrderWithAThreeHitLimitAndSingleProviderFallback() {
        val pages = List(4) { WebHit("p$it", "https://example.com/$it", "page") }
        val web = WebHit("web", "https://example.net/", "web")
        assertEquals(listOf(pages[0], web, pages[1]), mergeHits(pages, listOf(pages[0], web)))
        assertEquals(pages.take(3), mergeHits(pages, emptyList()))
        assertEquals(pages.take(3), mergeHits(emptyList(), pages))
    }
}
