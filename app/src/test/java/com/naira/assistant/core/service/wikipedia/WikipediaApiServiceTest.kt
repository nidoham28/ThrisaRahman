package com.naira.assistant.core.service.wikipedia

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WikipediaApiServiceTest {

    @Test
    fun `search parses results strips markup and returns bounded source links`() {
        val result = WikipediaApiService.parseSearchResponse(
            body = """
                {
                  "query": {
                    "searchinfo": {"totalhits": 42},
                    "search": [{
                      "title": "Café & Culture",
                      "pageid": 123,
                      "snippet": "<span class=\"searchmatch\">Café</span> &amp; culture",
                      "wordcount": 80
                    }]
                  }
                }
            """.trimIndent(),
            queryText = "cafe",
            language = "en",
            limit = 5,
        )
        val item = result.getValue("results").jsonArray.single().jsonObject

        assertEquals(42, result.getValue("total_hits").jsonPrimitive.content.toInt())
        assertEquals("Café & Culture", item.getValue("title").jsonPrimitive.content)
        assertEquals("Café & culture", item.getValue("snippet").jsonPrimitive.content)
        assertEquals(
            "https://en.wikipedia.org/wiki/Caf%C3%A9_%26_Culture",
            item.getValue("url").jsonPrimitive.content,
        )
    }

    @Test
    fun `article extract is capped and reports possible truncation`() {
        val result = WikipediaApiService.parseArticleResponse(
            body = """
                {
                  "query": {
                    "pages": [{
                      "pageid": 1,
                      "title": "Example article",
                      "extract": "123456789012345"
                    }]
                  }
                }
            """.trimIndent(),
            requestedTitle = "Example article",
            language = "en",
            maxCharacters = 10,
        )

        assertEquals("1234567890", result.getValue("content").jsonPrimitive.content)
        assertEquals(10, result.getValue("characters_returned").jsonPrimitive.content.toInt())
        assertTrue(result.getValue("may_be_truncated").jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `missing article returns an explicit not-found result`() {
        val result = WikipediaApiService.parseArticleResponse(
            body = """{"query":{"pages":[{"missing":true,"title":"Unknown page"}]}}""",
            requestedTitle = "Unknown page",
            language = "en",
            maxCharacters = 500,
        )

        assertFalse(result.getValue("success").jsonPrimitive.content.toBoolean())
        assertTrue(result.getValue("error").jsonPrimitive.content.contains("No Wikipedia article"))
    }
}
