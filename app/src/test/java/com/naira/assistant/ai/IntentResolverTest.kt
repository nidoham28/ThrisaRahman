package com.naira.assistant.ai

import com.naira.assistant.tool.ToolRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentResolverTest {

    private fun resolve(message: String, previous: String? = null) =
        IntentResolver.resolve(current = message, previousUserTurn = previous)

    @Test
    fun `a bare noun reaches the tool that handles it`() {
        val resolved = resolve("torch")

        assertEquals("device_management", resolved.inferredTools.first())
        assertTrue(resolved.isInterpreted)
        assertTrue(resolved.interpretation.orEmpty().contains("flashlight"))
    }

    @Test
    fun `a bangla request reaches the same tool as its english form`() {
        val bangla = resolve("টর্চ জ্বালাও")
        val english = resolve("turn on the torch")

        assertEquals(bangla.inferredTools.first(), english.inferredTools.first())
        assertEquals("device_management", bangla.inferredTools.first())
    }

    @Test
    fun `bangla request without a verb is still inferred`() {
        val resolved = resolve("ব্যাটারি কত")

        assertEquals("device_management", resolved.inferredTools.first())
        assertTrue(resolved.isInterpreted)
    }

    @Test
    fun `the search query carries the reading not just the typed words`() {
        val resolved = resolve("torch")

        assertTrue(resolved.searchQuery.contains("flashlight"))
        assertTrue(resolved.searchQuery.contains("device management"))
    }

    @Test
    fun `a clear command needs no interpretation note`() {
        assertNull(resolve("turn on the torch").interpretation)
        assertNull(resolve("set an alarm for six").interpretation)
    }

    @Test
    fun `phone interaction requests resolve to the consolidated tool`() {
        listOf(
            "read the screen",
            "tap the screen",
            "scroll down",
            "open youtube",
            "list apps",
            "show a notification",
            "find my phone",
            "open quick settings",
        ).forEach { request ->
            assertEquals(
                request,
                "phone_control",
                resolve(request).inferredTools.firstOrNull(),
            )
        }
    }

    @Test
    fun `media cricket and random requests resolve to grouped tools`() {
        val requests = mapOf(
            "play music" to "multimedia_management",
            "change the volume" to "multimedia_management",
            "what is playing" to "multimedia_management",
            "live cricket score" to "live_cricket_report",
            "flip a coin" to "random_management",
            "random photo" to "random_management",
        )

        requests.forEach { (request, expectedTool) ->
            assertEquals(expectedTool, resolve(request).inferredTools.firstOrNull())
        }
    }

    @Test
    fun `communication requests resolve to the communication manager`() {
        val requests = listOf(
            "write an email",
            "send a text message",
            "share this text",
            "find email contact",
        )

        requests.forEach { request ->
            assertEquals(
                request,
                "communicate_management",
                resolve(request).inferredTools.firstOrNull(),
            )
        }
    }

    @Test
    fun `a follow up inherits the previous capability`() {
        val resolved = resolve("and tomorrow?", previous = "set an alarm for six")

        assertEquals("alarm_management", resolved.inferredTools.first())
        assertTrue(resolved.interpretation.orEmpty().contains("continues"))
    }

    @Test
    fun `a follow up carrying a bangla marker inherits too`() {
        val resolved = resolve("আবার", previous = "টর্চ জ্বালাও")

        assertEquals("device_management", resolved.inferredTools.first())
        assertTrue(resolved.isInterpreted)
    }

    @Test
    fun `a pronoun inside a full sentence is not a follow up`() {
        val resolved = resolve("is it going to rain", previous = "set an alarm for six")

        assertEquals("live_weather_report", resolved.inferredTools.first())
        assertFalse(resolved.interpretation.orEmpty().contains("continues"))
    }

    @Test
    fun `the note never decides on or off for the user`() {
        // Direction is the model's call from the raw wording ("lights off" must not become
        // "turn the flashlight on"), so the note names the capability only.
        val bare = resolve("torch")
        val off = resolve("lights off")
        val banglaOff = resolve("লাইট নেভাও")

        listOf(bare, off, banglaOff).forEach { resolved ->
            assertEquals("device_management", resolved.inferredTools.first())
            assertFalse(resolved.interpretation.orEmpty().contains(" on", ignoreCase = true))
        }
        assertEquals("device_management", banglaOff.inferredTools.first())
    }

    @Test
    fun `every inferred tool is a registered tool`() {
        val sampleMessages = listOf(
            "torch", "battery", "টর্চ", "water the plants", "alarm", "screenshot",
            "how much is 20 percent of 340", "cricket score", "where is my phone",
            "play music", "remind me to call dad", "weather in dhaka",
            "open youtube", "bluetooth off", "what time is it", "email boss",
            "tap the screen", "quick settings", "show a notification", "list apps",
        )

        sampleMessages.forEach { message ->
            IntentResolver.resolve(message, null).inferredTools.forEach { tool ->
                assertTrue(
                    "\"$message\" inferred unregistered tool '$tool'",
                    ToolRegistry.find(tool) != null,
                )
            }
        }
    }

    @Test
    fun `an unknown message is left alone`() {
        val resolved = resolve("tell me a story about the sea")

        assertTrue(resolved.inferredTools.isEmpty())
        assertNull(resolved.interpretation)
        assertEquals("tell me a story about the sea", resolved.searchQuery)
    }

    @Test
    fun `hints stay few and ordered`() {
        val resolved = resolve("show my alarms")

        assertTrue(resolved.inferredTools.size <= IntentResolver.MAX_HINTS)
        assertEquals("alarm_management", resolved.inferredTools.first())
    }

    @Test
    fun `blank input resolves to nothing`() {
        val resolved = resolve("   ")

        assertTrue(resolved.inferredTools.isEmpty())
        assertNull(resolved.interpretation)
    }
}
