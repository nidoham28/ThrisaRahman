package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.AlarmStore
import com.naira.assistant.tool.domain.toKotlinxJsonObject
import com.naira.assistant.util.JsonObject

const val ALARM_MANAGEMENT_TOOL_NAME = "alarm_management"

fun createAlarmManagementTool(store: AlarmStore): Tool = buildAlarmTool(store)

fun alarmManagementToolSpec(): ToolSpec = buildAlarmTool(null).let { tool ->
    ToolSpec(tool.name, tool.description, tool.parametersSchema)
}

private fun buildAlarmTool(store: AlarmStore?): Tool = actionTool(
    name = ALARM_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Creates, reads, lists, updates, and deletes clock alarms, starts timers, and opens the Clock app.
        **Mandatory trigger:** Use when the user asks to manage a clock alarm, countdown timer, or open the Clock alarm screen.
        **No guessing:** Use exact IDs returned by alarm listings; keep the user's local clock time and repeat schedule.
        **Do not use (negative rule):** Do not disable or delete alarms unless requested; deleting a local alarm may not remove its Android Clock counterpart.
        **Prerequisites:** Use action `create_alarms`, `read_alarms`, `list_alarms`, `update_alarms`, `delete_alarms`, `set_timers`, or `show_alarms`.
    """.trimIndent(),
) {
    action("create_alarms", "Creates a clock-time alarm.",
        "hour" to ToolSchema.integer("Local 24-hour clock hour.", minimum = 0, maximum = 23),
        "minute" to ToolSchema.integer("Minute.", minimum = 0, maximum = 59),
        "label" to ToolSchema.string("Optional alarm label."),
        "days" to ToolSchema.string("Optional repeat days, such as weekdays or mon,wed,fri."),
        "vibrate" to ToolSchema.boolean("Enable vibration; defaults to true."),
        "skip_ui" to ToolSchema.boolean("Avoid opening Clock UI; defaults to true."),
        required = listOf("hour", "minute"),
    ) { args -> execute(store, "create_alarms", args) }

    action("read_alarms", "Reads one saved alarm by ID.",
        "id" to ToolSchema.integer("Existing alarm ID.", minimum = 1),
        required = listOf("id"),
    ) { args -> execute(store, "read_alarms", args) }

    action("list_alarms", "Lists saved alarms.",
        "enabled_only" to ToolSchema.boolean("Only return enabled alarms."),
        "limit" to ToolSchema.integer("Maximum results.", minimum = 1, maximum = 100, default = 20),
    ) { args -> execute(store, "list_alarms", args) }

    action("update_alarms", "Updates an existing alarm.",
        "id" to ToolSchema.integer("Existing alarm ID.", minimum = 1),
        "hour" to ToolSchema.integer("New local 24-hour clock hour.", minimum = 0, maximum = 23),
        "minute" to ToolSchema.integer("New minute.", minimum = 0, maximum = 59),
        "label" to ToolSchema.string("New alarm label."),
        "days" to ToolSchema.string("New repeat schedule."),
        "enabled" to ToolSchema.boolean("Enable or disable the alarm."),
        "vibrate" to ToolSchema.boolean("Enable or disable vibration."),
        required = listOf("id"),
    ) { args -> execute(store, "update_alarms", args) }

    action("delete_alarms", "Deletes an identified alarm from local storage.",
        "id" to ToolSchema.integer("Existing alarm ID.", minimum = 1),
        required = listOf("id"),
    ) { args -> execute(store, "delete_alarms", args) }

    action("set_timers", "Starts a countdown timer.",
        "length_seconds" to ToolSchema.integer("Duration from 1 to 86400 seconds.", minimum = 1, maximum = 86400),
        "label" to ToolSchema.string("Optional timer label."),
        "skip_ui" to ToolSchema.boolean("Avoid opening Clock UI; defaults to true."),
        required = listOf("length_seconds"),
    ) { args -> execute(store, "set_timers", args) }

    action("show_alarms", "Opens the device Clock app to show alarms and timers.") { args ->
        execute(store, "show_alarms", args)
    }
}

private suspend fun execute(
    store: AlarmStore?,
    action: String,
    arguments: com.naira.assistant.util.JsonValue,
): String {
    val json = (arguments as? JsonObject)
        ?: return "Error: Arguments must be an object."
    val result = store?.execute(action, json.toKotlinxJsonObject())
        ?: return "Error: Alarm storage is unavailable."
    return result.toString()
}
