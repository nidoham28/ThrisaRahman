package com.naira.assistant.core.tools

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.description
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.core.service.cricket.CricApiService
import com.naira.assistant.domain.tool.parameters
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class CricketToolsTest {

    @Test
    fun `live cricket report groups score actions and declares a scorecard match id`() {
        val tool = ToolRegistry.find("live_cricket_report")
            ?: error("The live cricket report must be registered.")
        val properties = tool.parameters["properties"]?.jsonObject
            ?: error("The live cricket tool must declare properties.")

        assertEquals(
            setOf("get_live_cricket_scores", "get_cricket_matches", "get_cricket_scorecard"),
            properties.getValue("action").jsonObject.getValue("enum").jsonArray
                .map { it.jsonPrimitive.content }.toSet(),
        )
        assertEquals(
            "string",
            properties.getValue("match_id").jsonObject.getValue("type").jsonPrimitive.content,
        )
        assertFalse(ToolRegistry.definitions.any { it.name == "live_cricket_news" })
        assertFalse(ToolRegistry.definitions.any { it.name.startsWith("get_") && it.name.contains("cricket") })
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
