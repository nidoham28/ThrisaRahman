package com.naira.assistant.core.tools

import com.naira.assistant.core.service.cricket.CricApiService
import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CricketToolsTest {

    @Test
    fun `cricket capabilities are independent plugin tools`() {
        val scores = ToolRegistry.find("get_live_cricket_scores")
            ?: error("get_live_cricket_scores must be registered.")
        val matches = ToolRegistry.find("get_cricket_matches")
            ?: error("get_cricket_matches must be registered.")
        val scorecard = ToolRegistry.find("get_cricket_scorecard")
            ?: error("get_cricket_scorecard must be registered.")

        listOf(scores, matches, scorecard).forEach { tool ->
            val properties = tool.parameters.getValue("properties").jsonObject
            assertFalse("${tool.function.name} must not expose an action enum.", "action" in properties)
            assertEquals("cricket", ToolRegistry.customPluginForTool(tool.function.name))
        }
        assertEquals(
            "string",
            scorecard.parameters.getValue("properties").jsonObject
                .getValue("match_id").jsonObject.getValue("type").jsonPrimitive.content,
        )
        assertEquals(
            listOf("match_id"),
            scorecard.parameters.getValue("required").jsonArray.map { it.jsonPrimitive.content },
        )
        assertFalse(ToolRegistry.definitions.any { it.name == "live_cricket_news" })
        assertNull("live_cricket_report must no longer exist.", ToolRegistry.find("live_cricket_report"))
        assertTrue(ToolRegistry.isParallelizable("get_live_cricket_scores"))
    }

    @Test
    fun `parses successful CricAPI response data and metadata`() {
        val result = CricApiService.parseResponse(
            """{"status":"success","data":[{"id":"match-1"}],"info":{"hitsToday":2}}""",
            200,
        )

        assertEquals("success", result["status"]?.jsonPrimitive?.content)
        assertEquals("match-1", result["data"]?.jsonArray?.single()
            ?.jsonObject?.get("id")?.jsonPrimitive?.content)
        assertEquals(2, result["info"]?.jsonObject?.get("hitsToday")?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun `reports CricAPI errors and malformed successful responses`() {
        val apiFailure = assertThrows(IllegalStateException::class.java) {
            CricApiService.parseResponse(
                """{"status":"failure","reason":"Invalid API key"}""",
                200,
            )
        }
        assertEquals("CricAPI request failed: Invalid API key", apiFailure.message)

        val httpFailure = assertThrows(IllegalStateException::class.java) {
            CricApiService.parseResponse(
                """{"status":"failure","message":"Rate limit"}""",
                429,
            )
        }
        assertEquals("CricAPI request failed (HTTP 429). Rate limit", httpFailure.message)

        val keyFailure = assertThrows(IllegalStateException::class.java) {
            CricApiService.parseResponse(
                """{"status":"failure","reason":"Rejected API-SECRET"}""",
                401,
                "API-SECRET",
            )
        }
        assertTrue(keyFailure.message.orEmpty().contains("[redacted]"))
        assertFalse(keyFailure.message.orEmpty().contains("API-SECRET"))

        assertThrows(IllegalStateException::class.java) {
            CricApiService.parseResponse("""{"status":"success"}""", 200)
        }
        assertThrows(IllegalStateException::class.java) {
            CricApiService.parseResponse("not-json", 200)
        }
    }
}
