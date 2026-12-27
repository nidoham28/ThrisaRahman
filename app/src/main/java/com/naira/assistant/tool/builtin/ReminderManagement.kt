package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.domain.callback.ReminderStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

const val REMINDER_MANAGEMENT_TOOL_NAME = "reminder_management"

@Suppress("EnumEntryName")
@Serializable
enum class ReminderManagementAction {
    @SerialName("create_reminders") create_reminders,
    @SerialName("read_reminders") read_reminders,
    @SerialName("update_reminders") update_reminders,
    @SerialName("delete_reminders") delete_reminders,
    @SerialName("list_reminders") list_reminders,
    @SerialName("search_reminders") search_reminders,
    @SerialName("snooze_reminders") snooze_reminders,
    @SerialName("mark_reminders_done") mark_reminders_done,
}

@Suppress("EnumEntryName")
@Serializable
enum class ReminderRecurrence {
    @SerialName("none") none,
    @SerialName("daily") daily,
    @SerialName("weekly") weekly,
    @SerialName("monthly") monthly,
    @SerialName("yearly") yearly,
    @SerialName("custom") custom,
    @SerialName("weekdays") weekdays,
    @SerialName("weekends") weekends,
}

@Suppress("EnumEntryName")
@Serializable
enum class ReminderPriority {
    @SerialName("low") low,
    @SerialName("normal") normal,
    @SerialName("high") high,
    @SerialName("urgent") urgent,
}

@Suppress("EnumEntryName")
@Serializable
enum class ReminderStatusFilter {
    @SerialName("active") active,
    @SerialName("done") done,
    @SerialName("snoozed") snoozed,
    @SerialName("cancelled") cancelled,
    @SerialName("all") all,
}

@Serializable
data class ReminderManagementArgs(
    @property:LLMDescription("Reminder capability to run.")
    val action: ReminderManagementAction,
    @property:LLMDescription("Short reminder title.")
    val title: String? = null,
    @property:LLMDescription("Optional reminder details.")
    val description: String? = null,
    @property:LLMDescription("Future Unix timestamp in milliseconds.")
    val trigger_at_ms: Long? = null,
    @property:LLMDescription("Repeat pattern.")
    val recurrence: ReminderRecurrence? = null,
    @property:LLMDescription("Custom recurrence interval in minutes.")
    val recurrence_interval: Int? = null,
    @property:LLMDescription("Reminder priority.")
    val priority: ReminderPriority? = null,
    @property:LLMDescription("Optional comma-separated tags.")
    val tags: String? = null,
    @property:LLMDescription("Existing reminder ID.")
    val id: Long? = null,
    @property:LLMDescription("Status filter; defaults to active.")
    val status: ReminderStatusFilter? = null,
    @property:LLMDescription("Maximum results.")
    val limit: Int? = null,
    @property:LLMDescription("Search phrase.")
    val query: String? = null,
    @property:LLMDescription("Future Unix timestamp in milliseconds to snooze until.")
    val snooze_until_ms: Long? = null,
)

fun reminderManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = REMINDER_MANAGEMENT_TOOL_NAME,
        description = """
            **Purpose:** Creates, reads, updates, searches, lists, snoozes, completes, and deletes reminders.
            **Mandatory trigger:** Use for reminders the user wants to save, find, inspect, change, snooze, complete, or remove.
            **No guessing:** Use exact IDs from reminder results; do not infer which reminder to change.
            **Do not use (negative rule):** Do not create, complete, or delete a reminder unless the user's intent explicitly asks for it.
            **Prerequisites:** Use action `create_reminders`, `read_reminders`, `update_reminders`, `delete_reminders`, `list_reminders`, `search_reminders`, `snooze_reminders`, or `mark_reminders_done`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Reminder capability to run. One of: create_reminders, read_reminders, update_reminders, delete_reminders, list_reminders, search_reminders, snooze_reminders, mark_reminders_done."),
                "title" to ToolProperty("string", "Short reminder title."),
                "description" to ToolProperty("string", "Optional reminder details."),
                "trigger_at_ms" to ToolProperty("integer", "Future Unix timestamp in milliseconds."),
                "recurrence" to ToolProperty("string", "Repeat pattern. One of: none, daily, weekly, monthly, yearly, custom, weekdays, weekends."),
                "recurrence_interval" to ToolProperty("integer", "Custom recurrence interval in minutes."),
                "priority" to ToolProperty("string", "Reminder priority. One of: low, normal, high, urgent."),
                "tags" to ToolProperty("string", "Optional comma-separated tags."),
                "id" to ToolProperty("integer", "Existing reminder ID."),
                "status" to ToolProperty("string", "Status filter; defaults to active. One of: active, done, snoozed, cancelled, all."),
                "limit" to ToolProperty("integer", "Maximum results."),
                "query" to ToolProperty("string", "Search phrase."),
                "snooze_until_ms" to ToolProperty("integer", "Future Unix timestamp in milliseconds to snooze until."),
            ),
            required = listOf("action"),
        ),
    ),
)

internal suspend fun executeReminderManagement(
    args: ReminderManagementArgs,
    store: ReminderStore?,
): String {
    val storage = store ?: return "Error: Reminder storage is unavailable."
    val validationError = when (args.action) {
        ReminderManagementAction.create_reminders -> {
            when {
                args.title.isNullOrBlank() -> "Error: 'title' is required."
                args.trigger_at_ms == null || args.trigger_at_ms <= 0 ->
                    "Error: 'trigger_at_ms' must be a positive future timestamp."
                args.recurrence_interval != null && args.recurrence_interval < 1 ->
                    "Error: 'recurrence_interval' must be at least 1 minute."
                else -> null
            }
        }

        ReminderManagementAction.read_reminders,
        ReminderManagementAction.delete_reminders,
        ReminderManagementAction.mark_reminders_done,
            -> args.id?.takeIf { it > 0 }?.let { null }
                ?: "Error: 'id' must be a positive reminder ID."

        ReminderManagementAction.update_reminders -> {
            when {
                args.id == null || args.id <= 0 -> "Error: 'id' must be a positive reminder ID."
                args.trigger_at_ms != null && args.trigger_at_ms < 1 ->
                    "Error: 'trigger_at_ms' must be a positive timestamp."
                args.recurrence_interval != null && args.recurrence_interval < 1 ->
                    "Error: 'recurrence_interval' must be at least 1 minute."
                else -> null
            }
        }

        ReminderManagementAction.list_reminders ->
            args.limit?.takeIf { it !in 1..100 }?.let { "Error: 'limit' must be between 1 and 100." }

        ReminderManagementAction.search_reminders -> {
            when {
                args.query.isNullOrBlank() -> "Error: 'query' is required."
                args.limit != null && args.limit !in 1..50 ->
                    "Error: 'limit' must be between 1 and 50."
                else -> null
            }
        }

        ReminderManagementAction.snooze_reminders -> {
            when {
                args.id == null || args.id <= 0 -> "Error: 'id' must be a positive reminder ID."
                args.snooze_until_ms == null || args.snooze_until_ms <= 0 ->
                    "Error: 'snooze_until_ms' must be a positive timestamp."
                else -> null
            }
        }
    }
    if (validationError != null) return validationError
    val json = Json.encodeToJsonElement(ReminderManagementArgs.serializer(), args).jsonObject
    return storage.execute(args.action.name, json).toString()
}
