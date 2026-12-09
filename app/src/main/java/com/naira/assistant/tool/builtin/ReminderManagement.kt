package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.ReminderStore
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import com.naira.assistant.util.JsonObject

const val REMINDER_MANAGEMENT_TOOL_NAME = "reminder_management"

fun createReminderManagementTool(store: ReminderStore): Tool = buildReminderTool(store)

fun reminderManagementToolSpec(): ToolSpec = buildReminderTool(null).let { tool ->
    ToolSpec(tool.name, tool.description, tool.parametersSchema)
}

private fun buildReminderTool(store: ReminderStore?): Tool = actionTool(
    name = REMINDER_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Creates, reads, updates, searches, lists, snoozes, completes, and deletes reminders.
        **Mandatory trigger:** Use for reminders the user wants to save, find, inspect, change, snooze, complete, or remove.
        **No guessing:** Use exact IDs from reminder results; do not infer which reminder to change.
        **Do not use (negative rule):** Do not create, complete, or delete a reminder unless the user's intent explicitly asks for it.
        **Prerequisites:** Use action `create_reminders`, `read_reminders`, `update_reminders`, `delete_reminders`, `list_reminders`, `search_reminders`, `snooze_reminders`, or `mark_reminders_done`.
    """.trimIndent(),
) {
    action("create_reminders", "Creates a reminder at a future time.",
        "title" to ToolSchema.string("Short reminder title."),
        "description" to ToolSchema.string("Optional reminder details."),
        "trigger_at_ms" to ToolSchema.integer("Future Unix timestamp in milliseconds.", minimum = 1),
        "recurrence" to ToolSchema.string("Repeat pattern.", values = listOf("none", "daily", "weekly", "monthly", "yearly", "custom", "weekdays", "weekends")),
        "recurrence_interval" to ToolSchema.integer("Custom recurrence interval in minutes.", minimum = 1),
        "priority" to ToolSchema.string("Reminder priority.", values = listOf("low", "normal", "high", "urgent")),
        "tags" to ToolSchema.string("Optional comma-separated tags."),
        required = listOf("title", "trigger_at_ms"),
    ) { args -> execute(store, "create_reminders", args) }

    action("read_reminders", "Reads one reminder by numeric ID.",
        "id" to ToolSchema.integer("Existing reminder ID.", minimum = 1),
        required = listOf("id"),
    ) { args -> execute(store, "read_reminders", args) }

    action("update_reminders", "Updates specified fields of an existing reminder.",
        "id" to ToolSchema.integer("Existing reminder ID.", minimum = 1),
        "title" to ToolSchema.string("New reminder title."),
        "description" to ToolSchema.string("New description; an empty string clears it."),
        "trigger_at_ms" to ToolSchema.integer("New future Unix timestamp in milliseconds.", minimum = 1),
        "recurrence" to ToolSchema.string("New repeat pattern.", values = listOf("none", "daily", "weekly", "monthly", "yearly", "custom", "weekdays", "weekends")),
        "recurrence_interval" to ToolSchema.integer("New custom recurrence interval in minutes.", minimum = 1),
        "priority" to ToolSchema.string("New priority.", values = listOf("low", "normal", "high", "urgent")),
        "tags" to ToolSchema.string("New comma-separated tags; an empty string clears them."),
        required = listOf("id"),
    ) { args -> execute(store, "update_reminders", args) }

    action("delete_reminders", "Permanently deletes one reminder.",
        "id" to ToolSchema.integer("Existing reminder ID.", minimum = 1),
        required = listOf("id"),
    ) { args -> execute(store, "delete_reminders", args) }

    action("list_reminders", "Lists reminders with optional status and priority filters.",
        "status" to ToolSchema.string("Status filter; defaults to active.", values = listOf("active", "done", "snoozed", "cancelled", "all")),
        "priority" to ToolSchema.string("Optional priority filter.", values = listOf("low", "normal", "high", "urgent", "all")),
        "limit" to ToolSchema.integer("Maximum results.", minimum = 1, maximum = 100, default = 20),
    ) { args -> execute(store, "list_reminders", args) }

    action("search_reminders", "Searches reminder titles, descriptions, and tags.",
        "query" to ToolSchema.string("Search phrase."),
        "status" to ToolSchema.string("Optional status filter.", values = listOf("active", "done", "snoozed", "cancelled", "all")),
        "limit" to ToolSchema.integer("Maximum results.", minimum = 1, maximum = 50, default = 10),
        required = listOf("query"),
    ) { args -> execute(store, "search_reminders", args) }

    action("snooze_reminders", "Postpones a reminder until a future time.",
        "id" to ToolSchema.integer("Existing reminder ID.", minimum = 1),
        "snooze_until_ms" to ToolSchema.integer("Future Unix timestamp in milliseconds.", minimum = 1),
        required = listOf("id", "snooze_until_ms"),
    ) { args -> execute(store, "snooze_reminders", args) }

    action("mark_reminders_done", "Marks a reminder complete.",
        "id" to ToolSchema.integer("Existing reminder ID.", minimum = 1),
        required = listOf("id"),
    ) { args -> execute(store, "mark_reminders_done", args) }
}

private suspend fun execute(
    store: ReminderStore?,
    action: String,
    arguments: com.naira.assistant.util.JsonValue,
): String {
    val json = (arguments as? JsonObject)
        ?: return "Error: Arguments must be an object."
    val result = store?.execute(action, json.toKotlinxJsonObject())
        ?: return "Error: Reminder storage is unavailable."
    return result.toString()
}
