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

        assertEquals("control_flashlight", resolved.inferredTools.first())
        assertTrue(resolved.isInterpreted)
        assertTrue(resolved.interpretation.orEmpty().contains("flashlight"))
    }

    @Test
    fun `a bangla request reaches the same tool as its english form`() {
        val bangla = resolve("টর্চ জ্বালাও")
        val english = resolve("turn on the torch")

        assertEquals(bangla.inferredTools.first(), english.inferredTools.first())
        assertEquals("control_flashlight", bangla.inferredTools.first())
    }

    @Test
    fun `bangla request without a verb is still inferred`() {
        val resolved = resolve("ব্যাটারি কত")

        assertEquals("get_device_info", resolved.inferredTools.first())
        assertTrue(resolved.isInterpreted)
    }

    @Test
    fun `the search query carries the reading not just the typed words`() {
        val resolved = resolve("torch")

        assertTrue(resolved.searchQuery.contains("flashlight"))
        assertTrue(resolved.searchQuery.contains("control flashlight"))
    }

    @Test
    fun `a clear command needs no interpretation note`() {
        assertNull(resolve("turn on the torch").interpretation)
        assertNull(resolve("set an alarm for six").interpretation)
    }

    @Test
    fun `phone interaction requests resolve to their independent phone tools`() {
        val requests = mapOf(
            "read the screen" to "read_screen",
            "tap the screen" to "tap_screen",
            "scroll down" to "scroll_screen",
            "open youtube" to "open_app",
            "list apps" to "list_installed_apps",
            "show a notification" to "show_notification",
            "find my phone" to "control_phone_alert",
            "open quick settings" to "open_quick_settings",
            "screenshot" to "capture_screen",
        )

        requests.forEach { (request, expectedTool) ->
            assertEquals(request, expectedTool, resolve(request).inferredTools.firstOrNull())
        }
    }

    @Test
    fun `media cricket and random requests resolve to their independent tools`() {
        val requests = mapOf(
            "play music" to "media_playback_control",
            "change the volume" to "media_volume_control",
            "what is playing" to "get_media_status",
            "live cricket score" to "get_live_cricket_scores",
            "flip a coin" to "random_boolean",
            "random photo" to "random_picture",
            "random number" to "random_number",
        )

        requests.forEach { (request, expectedTool) ->
            assertEquals(expectedTool, resolve(request).inferredTools.firstOrNull())
        }
    }

    @Test
    fun `communication requests resolve to their independent tools`() {
        val requests = mapOf(
            "write an email" to "compose_email",
            "send a text message" to "compose_text_message",
            "share this text" to "share_text",
            "find email contact" to "find_email_contact",
        )

        requests.forEach { (request, expectedTool) ->
            assertEquals(
                request,
                expectedTool,
                resolve(request).inferredTools.firstOrNull(),
            )
        }
    }

    @Test
    fun `a follow up inherits the previous capability`() {
        val resolved = resolve("and tomorrow?", previous = "set an alarm for six")

        assertEquals("create_alarm", resolved.inferredTools.first())
        assertTrue(resolved.interpretation.orEmpty().contains("continues"))
    }

    @Test
    fun `a follow up carrying a bangla marker inherits too`() {
        val resolved = resolve("আবার", previous = "টর্চ জ্বালাও")

        assertEquals("control_flashlight", resolved.inferredTools.first())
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
            assertEquals("control_flashlight", resolved.inferredTools.first())
            assertFalse(resolved.interpretation.orEmpty().contains(" on", ignoreCase = true))
        }
        assertEquals("control_flashlight", banglaOff.inferredTools.first())
    }

    @Test
    fun `every inferred tool is a registered tool`() {
        val sampleMessages = listOf(
            "torch", "battery", "টর্চ", "water the plants", "alarm", "screenshot",
            "how much is 20 percent of 340", "cricket score", "where is my phone",
            "play music", "remind me to call dad", "weather in dhaka",
            "open youtube", "bluetooth off", "what time is it", "email boss",
            "tap the screen", "quick settings", "show a notification", "list apps",
            "terminal ls",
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
        assertEquals("list_alarms", resolved.inferredTools.first())
    }
    @Test
    fun `blank input resolves to nothing`() {
        val resolved = resolve("   ")

        assertTrue(resolved.inferredTools.isEmpty())
        assertNull(resolved.interpretation)
    }
}
