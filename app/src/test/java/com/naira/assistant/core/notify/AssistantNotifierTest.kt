package com.naira.assistant.core.notify

import com.naira.assistant.core.notify.AssistantNotifier.Delivery
import com.naira.assistant.core.notify.AssistantNotifier.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantNotifierTest {

    @Test
    fun `automatic delivery follows app visibility`() {
        assertEquals(Surface.TOAST, AssistantNotifier.resolveSurface(Delivery.AUTO, isAppForeground = true))
        assertEquals(
            Surface.NOTIFICATION,
            AssistantNotifier.resolveSurface(Delivery.AUTO, isAppForeground = false),
        )
    }

    @Test
    fun `pinned delivery ignores visibility`() {
        listOf(true, false).forEach { foreground ->
            assertEquals(
                Surface.TOAST,
                AssistantNotifier.resolveSurface(Delivery.TOAST, isAppForeground = foreground),
            )
            assertEquals(
                Surface.NOTIFICATION,
                AssistantNotifier.resolveSurface(Delivery.NOTIFICATION, isAppForeground = foreground),
            )
        }
    }

    @Test
    fun `message is flattened before it is shown`() {
        val message = AssistantNotifier.sanitizeMessage(
            message = "  Downloaded\n\n  the report\t and\u0007saved it.  ",
            surface = Surface.NOTIFICATION,
        )

        assertEquals("Downloaded the report and saved it.", message)
    }

    @Test
    fun `short message is kept intact`() {
        val message = "Reminder saved for 18:30."

        assertEquals(message, AssistantNotifier.sanitizeMessage(message, Surface.TOAST))
        assertEquals(message, AssistantNotifier.sanitizeMessage(message, Surface.NOTIFICATION))
    }

    @Test
    fun `long toast text is shortened to the android twelve line limit`() {
        val long = List(80) { "word$it" }.joinToString(" ")

        val toast = AssistantNotifier.sanitizeMessage(long, Surface.TOAST)
        val notification = AssistantNotifier.sanitizeMessage(long, Surface.NOTIFICATION)

        assertTrue("A toast must stay short.", toast.length <= 121)
        assertTrue("A shortened toast ends with an ellipsis.", toast.endsWith("…"))

        // A clean word cut: the kept text is a real prefix, and the next source char is the
        // space the cut happened on, so no half word is ever shown.
        val kept = toast.removeSuffix("…")
        assertTrue(long.startsWith(kept))
        assertEquals(' ', long[kept.length])

        // The same text still fits the wider notification limit unchanged.
        assertEquals(long.length, notification.length)
    }

    @Test
    fun `long notification text is shortened instead of rejected`() {
        val long = List(400) { "word$it" }.joinToString(" ")

        val notification = AssistantNotifier.sanitizeMessage(long, Surface.NOTIFICATION)

        assertTrue(notification.length <= 701)
        assertTrue(notification.endsWith("…"))
    }

    @Test
    fun `shortened text never splits an emoji`() {
        // 119 characters fills the limit up to, but not including, the emoji.
        val message = "a".repeat(119) + "👍👍"

        val toast = AssistantNotifier.sanitizeMessage(message, Surface.TOAST)

        assertTrue(toast.length <= 121)
        val withoutEllipsis = toast.removeSuffix("…")
        // Every emoji code unit that survived must still belong to a complete pair.
        assertTrue(
            "A lone surrogate would render as a broken glyph.",
            withoutEllipsis.none { it.isSurrogate() },
        )
    }

    @Test
    fun `unbroken text is still shortened instead of dropped`() {
        val long = "a".repeat(400)

        val toast = AssistantNotifier.sanitizeMessage(long, Surface.TOAST)

        assertTrue(toast.isNotEmpty())
        assertTrue(toast.length <= 121)
        assertTrue(toast.endsWith("…"))
    }

    @Test
    fun `sanitized message never keeps trailing punctuation before the ellipsis`() {
        val message = "x".repeat(119) + ", and then something else"

        val toast = AssistantNotifier.sanitizeMessage(message, Surface.TOAST)

        assertTrue(toast.endsWith("…"))
        assertFalse("Dangling punctuation must be trimmed.", toast.contains(",…"))
    }
}
