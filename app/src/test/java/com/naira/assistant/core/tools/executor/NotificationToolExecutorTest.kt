package com.naira.assistant.core.tools.executor

import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.core.tools.executor.NotificationToolExecutor.MessageArguments
import com.naira.assistant.domain.FunctionCall
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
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
    fun `toast stays standalone while notifications are a phone control action`() {
        val toast = requireNotNull(ToolRegistry.find("show_toast"))
        val toastRequired = toast.parameters.getValue("required").jsonArray
            .map { it.jsonPrimitive.content }
        val phoneControl = requireNotNull(ToolRegistry.find("phone_control"))
        val properties = phoneControl.parameters.getValue("properties").jsonObject
        val actions = properties.getValue("action").jsonObject
            .getValue("enum").jsonArray.map { it.jsonPrimitive.content }

        assertEquals(listOf("message"), toastRequired)
        assertTrue(toast.parameters.getValue("properties").jsonObject.containsKey("message"))
        assertTrue("show_notification" in actions)
        assertTrue(properties.containsKey("message"))
        assertNull(ToolRegistry.find("show_notification"))
    }

    @Test
    fun `notification title is optional with a schema default`() {
        val title = requireNotNull(ToolRegistry.find("phone_control"))
            .parameters.getValue("properties").jsonObject
            .getValue("title").jsonObject

        assertEquals("string", title.getValue("type").jsonPrimitive.content)
        assertEquals("Naira", title.getValue("default").jsonPrimitive.content)
    }

    @Test
    fun `posting to the tray is permission gated but a toast is not`() {
        assertTrue("phone_control" in ToolRegistry.settingsPermissionRequiredNames)
        assertTrue("show_toast" !in ToolRegistry.settingsPermissionRequiredNames)
    }

    @Test
    fun `show_toast description sends background results to the notification tool`() {
        val toast = requireNotNull(ToolRegistry.find("show_toast"))

        // The assistant must not pick a toast for a background result, where it cannot be seen.
        assertTrue(toast.description.contains("phone_control"))
        assertTrue(toast.description.contains("show_notification"))
    }

    // ------------------------------------------------------------------
    // show_toast arguments
    // ------------------------------------------------------------------

    @Test
    fun `toast accepts and trims a short message`() {
        val parsed = NotificationToolExecutor.parseToastArguments(
            FunctionCall(
                name = "show_toast",
                args = buildJsonObject { put("message", "  Saved to notes.  ") },
            ),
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
                FunctionCall(name = "show_toast", args = args),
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
            FunctionCall(
                name = "show_toast",
                args = buildJsonObject {
                    put("message", "x".repeat(NotificationToolExecutor.MAX_TOAST_CHARS + 1))
                },
            ),
        )

        val error = (parsed as MessageArguments.Invalid).error
        assertTrue(error.contains("limited to 120"))
        assertTrue(error.contains("show_notification"))
    }

    @Test
    fun `toast accepts exactly the platform limit`() {
        val message = "x".repeat(NotificationToolExecutor.MAX_TOAST_CHARS)

        val parsed = NotificationToolExecutor.parseToastArguments(
            FunctionCall(name = "show_toast", args = buildJsonObject { put("message", message) }),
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
                FunctionCall(name = "show_notification", args = args),
            )
            assertEquals(MessageArguments.Valid("Naira", "Report ready."), parsed)
        }
    }

    @Test
    fun `notification keeps a provided title`() {
        val parsed = NotificationToolExecutor.parseNotificationArguments(
            FunctionCall(
                name = "show_notification",
                args = buildJsonObject {
                    put("message", "3 files archived.")
                    put("title", "  Backup done ")
                },
            ),
        )

        assertEquals(MessageArguments.Valid("Backup done", "3 files archived."), parsed)
    }

    @Test
    fun `notification rejects a non-string title`() {
        val parsed = NotificationToolExecutor.parseNotificationArguments(
            FunctionCall(
                name = "show_notification",
                args = buildJsonObject {
                    put("message", "Done.")
                    put("title", JsonPrimitive(7))
                },
            ),
        )

        assertTrue((parsed as MessageArguments.Invalid).error.contains("'title' must be a string"))
    }

    @Test
    fun `notification rejects an over-long title or body`() {
        val longTitle = NotificationToolExecutor.parseNotificationArguments(
            FunctionCall(
                name = "show_notification",
                args = buildJsonObject {
                    put("message", "Done.")
                    put(
                        "title",
                        "t".repeat(NotificationToolExecutor.MAX_NOTIFICATION_TITLE_CHARS + 1),
                    )
                },
            ),
        )
        val longBody = NotificationToolExecutor.parseNotificationArguments(
            FunctionCall(
                name = "show_notification",
                args = buildJsonObject {
                    put(
                        "message",
                        "m".repeat(NotificationToolExecutor.MAX_NOTIFICATION_BODY_CHARS + 1),
                    )
                },
            ),
        )

        assertTrue((longTitle as MessageArguments.Invalid).error.contains("Title is limited"))
        assertTrue(
            (longBody as MessageArguments.Invalid).error.contains("Notification text is limited"),
        )
    }

    @Test
    fun `notification requires a message`() {
        val parsed = NotificationToolExecutor.parseNotificationArguments(
            FunctionCall(name = "show_notification", args = buildJsonObject {}),
        )

        assertTrue((parsed as MessageArguments.Invalid).error.contains("'message' is required"))
    }
}
