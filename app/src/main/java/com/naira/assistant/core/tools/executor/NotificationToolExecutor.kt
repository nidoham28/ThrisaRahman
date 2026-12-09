package com.naira.assistant.core.tools.executor

import android.content.Context
import android.util.Log
import com.naira.assistant.core.notify.AssistantNotifier
import com.naira.assistant.core.tools.CommandExecution.jsonStringArg
import com.naira.assistant.domain.FunctionCall
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Executes `show_toast` and the `phone_control` notification action.
 *
 * Both delegate to [AssistantNotifier], so the tool path and any other in-app feature share
 * one delivery implementation instead of duplicating toast and channel setup.
 *
 * The tool result reports whether the message was really shown. The model is told the plain
 * truth, because a capability the user has not granted is an obstacle to report, not a
 * success to claim.
 */
object NotificationToolExecutor {

    private const val TAG = "NotificationTool"

    /** Notifications default to the app's own name when the model gives no title. */
    private const val DEFAULT_TITLE = "Naira"

    /** Android 12+ drops a toast's third line, so this is the platform-visible limit. */
    internal const val MAX_TOAST_CHARS = 120
    internal const val MAX_NOTIFICATION_TITLE_CHARS = 60
    internal const val MAX_NOTIFICATION_BODY_CHARS = 700

    /** Validated arguments of a message tool, or the reason they cannot be used. */
    internal sealed interface MessageArguments {
        data class Valid(val title: String, val message: String) : MessageArguments
        data class Invalid(val error: String) : MessageArguments
    }

    /**
     * Validates `show_toast` arguments.
     *
     * Pure on purpose: the rules are identical on every device, so they are asserted by unit
     * tests without a Context, and delivery stays the only device-dependent step.
     */
    internal fun parseToastArguments(call: FunctionCall): MessageArguments {
        val message = jsonStringArg(call, "message")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return MessageArguments.Invalid("'message' is required and must be a non-empty string.")

        if (message.length > MAX_TOAST_CHARS) {
            return MessageArguments.Invalid(
                "Toast messages are limited to $MAX_TOAST_CHARS characters on Android 12 and later. " +
                    "Shorten the message, or use phone_control with action show_notification for the full text.",
            )
        }
        return MessageArguments.Valid(title = DEFAULT_TITLE, message = message)
    }

    /** Validates `show_notification` arguments; a missing, null or blank title means the default. */
    internal fun parseNotificationArguments(call: FunctionCall): MessageArguments {
        val message = jsonStringArg(call, "message")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return MessageArguments.Invalid("'message' is required and must be a non-empty string.")

        // A missing, explicit null, or blank title all mean "use the default"; only a
        // non-string value is an actual argument error.
        val titleArg = call.args["title"]
        val title = when {
            titleArg == null || titleArg is JsonNull -> DEFAULT_TITLE
            titleArg is JsonPrimitive && titleArg.isString ->
                titleArg.content.trim().ifBlank { DEFAULT_TITLE }

            else -> return MessageArguments.Invalid("'title' must be a string when provided.")
        }

        if (title.length > MAX_NOTIFICATION_TITLE_CHARS) {
            return MessageArguments.Invalid(
                "Title is limited to $MAX_NOTIFICATION_TITLE_CHARS characters.",
            )
        }
        if (message.length > MAX_NOTIFICATION_BODY_CHARS) {
            return MessageArguments.Invalid(
                "Notification text is limited to $MAX_NOTIFICATION_BODY_CHARS characters. " +
                    "Summarize the result instead of pasting it in full.",
            )
        }
        return MessageArguments.Valid(title = title, message = message)
    }

    suspend fun executeShowToast(call: FunctionCall, context: Context): JsonObject =
        when (val arguments = parseToastArguments(call)) {
            is MessageArguments.Invalid -> error(arguments.error)
            is MessageArguments.Valid -> finish(
                call = call,
                // AUTO, not a pinned toast: a toast cannot be seen while Naira has no visible
                // screen, so the same request must reach the user as a notification instead.
                delivery = AssistantNotifier.Delivery.AUTO,
                title = arguments.title,
                message = arguments.message,
                context = context,
            )
        }

    suspend fun executeShowNotification(call: FunctionCall, context: Context): JsonObject =
        when (val arguments = parseNotificationArguments(call)) {
            is MessageArguments.Invalid -> error(arguments.error)
            is MessageArguments.Valid -> finish(
                call = call,
                delivery = AssistantNotifier.Delivery.NOTIFICATION,
                title = arguments.title,
                message = arguments.message,
                context = context,
            )
        }

    private suspend fun finish(
        call: FunctionCall,
        delivery: AssistantNotifier.Delivery,
        title: String,
        message: String,
        context: Context,
    ): JsonObject {
        val outcome = try {
            AssistantNotifier.notify(
                context = context.applicationContext,
                message = message,
                delivery = delivery,
                title = title,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            Log.w(TAG, "Tool '${call.name}' could not deliver its message.", exception)
            return error(
                "The message could not be shown: " +
                    (exception.message?.takeIf(String::isNotBlank)
                        ?: exception::class.simpleName.orEmpty().ifBlank { "unknown error" }),
            )
        }

        if (!outcome.shown) {
            return buildJsonObject {
                put("success", false)
                put("permission_required", true)
                put("surface", outcome.surface.name.lowercase())
                put("error", outcome.reason ?: "The message could not be shown on this device.")
            }
        }

        return buildJsonObject {
            put("success", true)
            put("surface", outcome.surface.name.lowercase())
            put("title", title)
            put("message", message)
            put(
                "message_for_model",
                when (outcome.surface) {
                    AssistantNotifier.Surface.TOAST ->
                        "The toast is showing on screen now. It disappears on its own, so do not tell the user it will stay."

                    AssistantNotifier.Surface.NOTIFICATION ->
                        "The notification is in the tray. It stays until the user dismisses it, so it is still there if Naira is not on screen."
                },
            )
        }
    }

    private fun error(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }
}
