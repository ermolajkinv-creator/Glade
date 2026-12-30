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

    @Test fun naturalQuestionsKeepTheSubjectAndSwitchLanguage() {
        assertEquals(LookupTerms("Алан Тьюринг", "Алан Тьюринг", true, false),
            lookupTerms("Скажи, пожалуйста, кто такой Алан Тьюринг?", false))
        assertEquals(LookupTerms("Vulkan", "What is Vulkan", false, false),
            lookupTerms("Please, What is Vulkan?", true))
        assertEquals("C++", lookupTerms("Что такое C++?", true).topic)
        assertEquals("Android 16", lookupTerms("Когда вышел Android 16?", true).topic)
        assertEquals("Android 16", lookupTerms("When was Android 16 released?", false).topic)
        assertEquals("Android version", lookupTerms("What is the latest version of Android?", false).topic)
        assertTrue(lookupTerms("Какая последняя версия Android?", true).fresh)
        assertTrue(lookupTerms("сегодня новости Kotlin", true).fresh)
    }

    @Test fun unrelatedHeadlinesAndWrongVersionsAreDiscarded() {
        val pages = listOf(WebHit("Чемпионы мира по шахматам", "https://example.com/a", "Шахматы"))
        val soccer = WebHit("Чемпион мира по футболу", "https://example.com/b", "Футбол")
        assertEquals(pages, relevantHits(lookupTerms("Кто сейчас чемпион мира по шахматам?", true), pages, listOf(soccer)))
        val version = WebHit("Android 16", "https://example.com/16", "Release")
        val unrelated = WebHit("Android 13", "https://example.com/13", "Release")
        assertEquals(listOf(version), relevantHits(lookupTerms("When was Android 16 released?", false),
            listOf(unrelated, version), listOf(version)))
    }

    @Test fun latestVersionPrefersTheReleaseNamedInTheArticle() {
        val history = WebHit("История версий Android", "https://example.com/a", "Последняя версия системы — Android 17.")
        val current = WebHit("Android 17", "https://example.com/b", "Мобильная система")
        val previous = WebHit("Android 14", "https://example.com/c", "Мобильная система")
        val terms = lookupTerms("Какая последняя версия Android?", true)
        val hits = relevantHits(terms, listOf(history, previous, current), emptyList())
        assertEquals(listOf("История версий Android", "Android 17"), hits.map { it.title })
    }

    @Test fun timeoutOfOneProviderKeepsTheOtherAndOutageIsDistinctFromNoResults() {
        val terms = lookupTerms("What is Vulkan?", false)
        val wiki = """{"pages":[{"key":"Vulkan","title":"Vulkan","excerpt":"Graphics API"}]}"""
        val result = runBlocking {
            lookupWith(terms, 150) { url ->
                if ("wikipedia.org" in url) wiki else kotlinx.coroutines.awaitCancellation()
            }
        }
        assertEquals("Vulkan", result.single().title)
        assertThrows(java.io.IOException::class.java) {
            runBlocking { lookupWith(terms, 150) { throw java.io.IOException() } }
        }
        assertTrue(runBlocking {
            lookupWith(terms, 150) { url -> if ("wikipedia.org" in url) """{"pages":[]}""" else "invalid" }
        }.isEmpty())
    }
}
