package com.naira.assistant.core.tools.executor

import com.naira.assistant.core.tools.executor.NotificationToolExecutor.MessageArguments
import com.naira.assistant.domain.tool.description
import com.naira.assistant.domain.tool.parameters
import com.naira.assistant.tool.ToolRegistry
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the device-independent half of the message tools: their registry schemas and the
 * argument rules. Delivery itself needs a real Context and is exercised on device.
 */
class NotificationToolExecutorTest {

    @Test
    fun `toast and notifications are independent phone tools`() {
        val toast = requireNotNull(ToolRegistry.find("show_toast"))
        val notification = requireNotNull(ToolRegistry.find("show_notification"))

        assertTrue("message" in toast.parameters.getValue("properties").jsonObject)
        assertTrue("message" in notification.parameters.getValue("properties").jsonObject)
        assertTrue("title" in notification.parameters.getValue("properties").jsonObject)
        assertNull("phone_control must no longer exist.", ToolRegistry.find("phone_control"))
    }

    @Test
    fun `notification title is optional and documents its default`() {
        val title = requireNotNull(ToolRegistry.find("show_notification"))
            .parameters.getValue("properties").jsonObject
            .getValue("title").jsonObject

        assertEquals("string", title.getValue("type").jsonPrimitive.content)
        assertTrue(title.getValue("description").jsonPrimitive.content.contains("Naira"))
    }

    @Test
    fun `message tools are permission gated like other phone tools`() {
        assertTrue("show_notification" in ToolRegistry.settingsPermissionRequiredNames)
        assertTrue("show_toast" in ToolRegistry.settingsPermissionRequiredNames)
    }

    @Test
    fun `notification and toast descriptions explain their delivery surface`() {
        val notification = requireNotNull(ToolRegistry.find("show_notification"))
        val toast = requireNotNull(ToolRegistry.find("show_toast"))

        assertTrue(notification.description.contains("notification", ignoreCase = true))
        assertTrue(toast.description.contains("toast", ignoreCase = true))
    }

    // ------------------------------------------------------------------
    // show_toast arguments
    // ------------------------------------------------------------------

    @Test
    fun `toast accepts and trims a short message`() {
        val parsed = NotificationToolExecutor.parseToastArguments(
            buildJsonObject { put("message", "  Saved to notes.  ") },
        )

        assertEquals(MessageArguments.Valid("Naira", "Saved to notes."), parsed)
    }

    @Test
    fun `toast rejects a missing, blank, or non-string message`() {
        val calls = listOf(
            buildJsonObject {},
            buildJsonObject { put("message", "   ") },
            buildJsonObject { put("message", JsonPrimitive(42)) },
            buildJsonObject { put("message", JsonPrimitive(true)) },
        )

        calls.forEach { args ->
            val parsed = NotificationToolExecutor.parseToastArguments(
                args,
            )
            assertTrue("$args must be rejected.", parsed is MessageArguments.Invalid)
            assertTrue(
                (parsed as MessageArguments.Invalid).error.contains("'message' is required"),
            )
        }
    }

    @Test
    fun `toast rejects text longer than android shows and points at notifications`() {
        val parsed = NotificationToolExecutor.parseToastArguments(
            buildJsonObject {
                    put("message", "x".repeat(NotificationToolExecutor.MAX_TOAST_CHARS + 1))
                },
        )

        val error = (parsed as MessageArguments.Invalid).error
        assertTrue(error.contains("limited to 120"))
        assertTrue(error.contains("show_notification"))
    }

    @Test
    fun `toast accepts exactly the platform limit`() {
        val message = "x".repeat(NotificationToolExecutor.MAX_TOAST_CHARS)

        val parsed = NotificationToolExecutor.parseToastArguments(
            buildJsonObject { put("message", message) },
        )

        assertEquals(MessageArguments.Valid("Naira", message), parsed)
    }

    // ------------------------------------------------------------------
    // show_notification arguments
    // ------------------------------------------------------------------

    @Test
    fun `notification defaults the title when it is absent, null, or blank`() {
        val calls = listOf(
            buildJsonObject { put("message", "Report ready.") },
            buildJsonObject {
                put("message", "Report ready.")
                put("title", JsonNull)
            },
            buildJsonObject {
                put("message", "Report ready.")
                put("title", "   ")
            },
        )

        calls.forEach { args ->
            val parsed = NotificationToolExecutor.parseNotificationArguments(
                args,
            )
            assertEquals(MessageArguments.Valid("Naira", "Report ready."), parsed)
        }
    }

    @Test
    fun `notification keeps a provided title`() {
        val parsed = NotificationToolExecutor.parseNotificationArguments(
            buildJsonObject {
                    put("message", "3 files archived.")
                    put("title", "  Backup done ")
                },
        )

        assertEquals(MessageArguments.Valid("Backup done", "3 files archived."), parsed)
    }

    @Test
    fun `notification rejects a non-string title`() {
        val parsed = NotificationToolExecutor.parseNotificationArguments(
            buildJsonObject {
                    put("message", "Done.")
                    put("title", JsonPrimitive(7))
                },
        )

        assertTrue((parsed as MessageArguments.Invalid).error.contains("'title' must be a string"))
    }

    @Test
    fun `notification rejects an over-long title or body`() {
        val longTitle = NotificationToolExecutor.parseNotificationArguments(
            buildJsonObject {
                    put("message", "Done.")
                    put(
                        "title",
                        "t".repeat(NotificationToolExecutor.MAX_NOTIFICATION_TITLE_CHARS + 1),
                    )
                },
        )
        val longBody = NotificationToolExecutor.parseNotificationArguments(
            buildJsonObject {
                    put(
                        "message",
                        "m".repeat(NotificationToolExecutor.MAX_NOTIFICATION_BODY_CHARS + 1),
                    )
                },
        )

        assertTrue((longTitle as MessageArguments.Invalid).error.contains("Title is limited"))
        assertTrue(
            (longBody as MessageArguments.Invalid).error.contains("Notification text is limited"),
        )
    }

    @Test
    fun `notification requires a message`() {
        val parsed = NotificationToolExecutor.parseNotificationArguments(
            buildJsonObject {},
        )

        assertTrue((parsed as MessageArguments.Invalid).error.contains("'message' is required"))
    }
}
