package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.ReminderStore
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Reminder tools: each capability is its own independent tool over the reminder store. */
object ReminderManagement : ToolManagement() {

    private val recurrenceProperty = ToolProperty(
        type = "string",
        description = "Repeat pattern.",
        enum = listOf("none", "daily", "weekly", "monthly", "yearly", "custom", "weekdays", "weekends"),
    )
    private val priorityProperty = ToolProperty(
        type = "string",
        description = "Reminder priority.",
        enum = listOf("low", "normal", "high", "urgent"),
    )
    private val statusProperty = ToolProperty(
        type = "string",
        description = "Status filter.",
        enum = listOf("active", "done", "snoozed", "cancelled", "all"),
    )

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "create_reminder",
            description = "Creates a reminder for a future time with an optional description, recurrence, priority, and tags. Use when the user asks to be reminded about something. Provide title and trigger_at_ms; the time must be in the future.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Short reminder title."),
                    "description" to ToolProperty("string", "Optional reminder details."),
                    "trigger_at_ms" to ToolProperty("integer", "Future Unix timestamp in milliseconds."),
                    "recurrence" to recurrenceProperty,
                    "recurrence_interval" to ToolProperty("integer", "Custom recurrence interval in minutes."),
                    "priority" to priorityProperty,
                    "tags" to ToolProperty("string", "Optional comma-separated tags."),
                ),
                required = listOf("title", "trigger_at_ms"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("create_reminders", args, validateCreate(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "read_reminder",
            description = "Reads one saved reminder by its numeric ID. Use when the user asks for details about a specific reminder. Use an exact ID from reminder results.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing reminder ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("read_reminders", args, validateId(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "update_reminder",
            description = "Updates only the supplied fields of an existing reminder and preserves omitted fields. Use when the user asks to change a reminder's title, time, description, recurrence, priority, or tags. Use an exact reminder ID.",
            parameters = ToolParameters(
                properties = mapOf(
                    "id" to ToolProperty("integer", "Existing reminder ID."),
                    "title" to ToolProperty("string", "Replacement reminder title."),
                    "description" to ToolProperty("string", "Replacement reminder details."),
                    "trigger_at_ms" to ToolProperty("integer", "Future Unix timestamp in milliseconds."),
                    "recurrence" to recurrenceProperty,
                    "recurrence_interval" to ToolProperty("integer", "Custom recurrence interval in minutes."),
                    "priority" to priorityProperty,
                    "tags" to ToolProperty("string", "Optional comma-separated tags."),
                ),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("update_reminders", args, validateUpdate(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "delete_reminder",
            description = "Permanently deletes one reminder by its numeric ID. Use only when the user explicitly asks to delete that reminder; use the exact ID from reminder results.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing reminder ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("delete_reminders", args, validateId(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "list_reminders",
            description = "Lists reminders with optional status, priority, and result-limit filters. Use when the user asks for an overview or a filtered list of reminders.",
            parameters = ToolParameters(
                properties = mapOf(
                    "status" to statusProperty,
                    "priority" to priorityProperty,
                    "limit" to ToolProperty("integer", "Maximum results (1-100; default 20)."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("list_reminders", args, validateList(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "search_reminders",
            description = "Searches reminder titles, descriptions, and tags for matching terms. Use when the user wants to find a reminder about a topic.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Non-empty search phrase."),
                    "status" to statusProperty,
                    "limit" to ToolProperty("integer", "Maximum results (1-50; default 10)."),
                ),
                required = listOf("query"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("search_reminders", args, validateSearch(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "snooze_reminder",
            description = "Postpones a reminder until a future time without deleting or completing it. Use when the user asks to snooze a specific reminder. Provide the reminder ID and snooze_until_ms.",
            parameters = ToolParameters(
                properties = mapOf(
                    "id" to ToolProperty("integer", "Existing reminder ID."),
                    "snooze_until_ms" to ToolProperty("integer", "Future Unix timestamp in milliseconds to snooze until."),
                ),
                required = listOf("id", "snooze_until_ms"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("snooze_reminders", args, validateSnooze(args), environment.reminderStore))
            },
        ),
        managedTool(
            name = "mark_reminder_done",
            description = "Marks a reminder complete; recurring reminders advance to their next occurrence. Use when the user asks to complete or mark a specific reminder done.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing reminder ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(reminderCall("mark_reminders_done", args, validateId(args), environment.reminderStore))
            },
        ),
    )

    private suspend fun reminderCall(
        action: String,
        args: JsonObject,
        validationError: String?,
        store: ReminderStore?,
    ): JsonObject {
        val storage = store
        if (storage == null) return errorJson("Reminder storage is unavailable.")
        if (validationError != null) return errorJson(validationError)
        return storage.execute(action, args)
    }

    private fun validateCreate(args: JsonObject): String? {
        if (ToolJson.stringValue(args, "title").isNullOrBlank()) return "'title' is required."
        val trigger = ToolJson.longValue(args, "trigger_at_ms")
        if (trigger == null || trigger <= 0) return "'trigger_at_ms' must be a positive future timestamp."
        if (args.containsKey("recurrence_interval")) {
            val interval = ToolJson.intValue(args, "recurrence_interval")
            if (interval == null || interval < 1) return "'recurrence_interval' must be at least 1 minute."
        }
        return validateOptionalFields(args)
    }

    private fun validateUpdate(args: JsonObject): String? {
        val id = ToolJson.longValue(args, "id")
        if (id == null || id <= 0) return "'id' must be a positive reminder ID."
        if (args.containsKey("trigger_at_ms")) {
            val trigger = ToolJson.longValue(args, "trigger_at_ms")
            if (trigger == null || trigger < 1) return "'trigger_at_ms' must be a positive timestamp."
        }
        if (args.containsKey("recurrence_interval")) {
            val interval = ToolJson.intValue(args, "recurrence_interval")
            if (interval == null || interval < 1) return "'recurrence_interval' must be at least 1 minute."
        }
        return validateOptionalFields(args)
    }

    private fun validateOptionalFields(args: JsonObject): String? {
        if (args.containsKey("recurrence") && ToolJson.stringValue(args, "recurrence") == null) {
            return "'recurrence' must be a string."
        }
        if (args.containsKey("priority") && ToolJson.stringValue(args, "priority") == null) {
            return "'priority' must be a string."
        }
        if (args.containsKey("tags") && ToolJson.stringValue(args, "tags") == null) {
            return "'tags' must be a string."
        }
        if (args.containsKey("description") && ToolJson.stringValue(args, "description") == null) {
            return "'description' must be a string."
        }
        if (args.containsKey("title") && ToolJson.stringValue(args, "title") == null) {
            return "'title' must be a string."
        }
        return null
    }

    private fun validateId(args: JsonObject): String? {
        val id = ToolJson.longValue(args, "id")
        return if (id == null || id <= 0) "'id' must be a positive reminder ID." else null
    }

    private fun validateList(args: JsonObject): String? {
        if (args.containsKey("status") && ToolJson.stringValue(args, "status") == null) {
            return "'status' must be a string."
        }
        if (args.containsKey("priority") && ToolJson.stringValue(args, "priority") == null) {
            return "'priority' must be a string."
        }
        if (args.containsKey("limit")) {
            val limit = ToolJson.intValue(args, "limit")
            if (limit == null || limit !in 1..100) return "'limit' must be between 1 and 100."
        }
        return null
    }

    private fun validateSearch(args: JsonObject): String? {
        if (ToolJson.stringValue(args, "query").isNullOrBlank()) return "'query' is required."
        if (args.containsKey("status") && ToolJson.stringValue(args, "status") == null) {
            return "'status' must be a string."
        }
        if (args.containsKey("limit")) {
            val limit = ToolJson.intValue(args, "limit")
            if (limit == null || limit !in 1..50) return "'limit' must be between 1 and 50."
        }
        return null
    }

    private fun validateSnooze(args: JsonObject): String? {
        val id = ToolJson.longValue(args, "id")
        if (id == null || id <= 0) return "'id' must be a positive reminder ID."
        val until = ToolJson.longValue(args, "snooze_until_ms")
        if (until == null || until <= 0) return "'snooze_until_ms' must be a positive timestamp."
        return null
    }

    private fun errorJson(message: String): JsonObject = buildJsonObject {
        put("success", JsonPrimitive(false))
        put("error", JsonPrimitive(message.removePrefix("Error: ").trim()))
    }
}
