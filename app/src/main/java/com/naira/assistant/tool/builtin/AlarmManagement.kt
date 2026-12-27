package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.AlarmStore
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Clock alarm and timer tools: each capability is its own independent tool. */
object AlarmManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "create_alarm",
            description = "Creates a clock alarm at a local 24-hour time with an optional label, repeat days, and vibration. Use when the user asks to set or schedule an alarm. Provide hour and minute; use days such as weekdays, weekends, or mon,wed,fri for repeating alarms.",
            parameters = ToolParameters(
                properties = mapOf(
                    "hour" to ToolProperty("integer", "Local 24-hour clock hour (0-23)."),
                    "minute" to ToolProperty("integer", "Minute (0-59)."),
                    "label" to ToolProperty("string", "Optional alarm label."),
                    "days" to ToolProperty("string", "Optional repeat days, such as weekdays or mon,wed,fri."),
                    "vibrate" to ToolProperty("boolean", "Enable or disable vibration."),
                    "skip_ui" to ToolProperty("boolean", "Avoid opening Clock UI; defaults to true."),
                ),
                required = listOf("hour", "minute"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("create_alarms", args, validateCreate(args), environment.alarmStore))
            },
        ),
        managedTool(
            name = "read_alarm",
            description = "Reads one saved clock alarm by its numeric ID. Use when the user asks for details about a specific alarm. Use an exact ID returned by list_alarms.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing alarm ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("read_alarms", args, validateId(args), environment.alarmStore))
            },
        ),
        managedTool(
            name = "list_alarms",
            description = "Lists saved clock alarms with their IDs, optionally filtering to enabled alarms. Use when the user asks to see their alarms.",
            parameters = ToolParameters(
                properties = mapOf(
                    "enabled_only" to ToolProperty("boolean", "Only return enabled alarms."),
                    "limit" to ToolProperty("integer", "Maximum results (1-100; default 20)."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("list_alarms", args, validateList(args), environment.alarmStore))
            },
        ),
        managedTool(
            name = "update_alarm",
            description = "Updates only the supplied fields of an existing alarm and preserves the rest. Use when the user asks to change an alarm's time, label, repeat days, enabled state, or vibration. Use an exact alarm ID.",
            parameters = ToolParameters(
                properties = mapOf(
                    "id" to ToolProperty("integer", "Existing alarm ID."),
                    "hour" to ToolProperty("integer", "New local 24-hour clock hour (0-23)."),
                    "minute" to ToolProperty("integer", "New minute (0-59)."),
                    "label" to ToolProperty("string", "New alarm label."),
                    "days" to ToolProperty("string", "New repeat days, such as weekdays or mon,wed,fri."),
                    "enabled" to ToolProperty("boolean", "Enable or disable the alarm."),
                    "vibrate" to ToolProperty("boolean", "Enable or disable vibration."),
                ),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("update_alarms", args, validateUpdate(args), environment.alarmStore))
            },
        ),
        managedTool(
            name = "delete_alarm",
            description = "Permanently deletes one saved clock alarm by its numeric ID. Use only when the user explicitly asks to delete that alarm; use the exact ID from list_alarms.",
            parameters = ToolParameters(
                properties = mapOf("id" to ToolProperty("integer", "Existing alarm ID.")),
                required = listOf("id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("delete_alarms", args, validateId(args), environment.alarmStore))
            },
        ),
        managedTool(
            name = "set_timer",
            description = "Starts a countdown timer for the requested duration. Use when the user asks to set a timer or countdown. Provide the total duration in seconds.",
            parameters = ToolParameters(
                properties = mapOf(
                    "length_seconds" to ToolProperty("integer", "Duration from 1 to 86400 seconds."),
                    "label" to ToolProperty("string", "Optional timer label."),
                    "skip_ui" to ToolProperty("boolean", "Start without opening Clock; defaults to true."),
                ),
                required = listOf("length_seconds"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("set_timers", args, validateTimer(args), environment.alarmStore))
            },
        ),
        managedTool(
            name = "show_alarms",
            description = "Opens the device Clock app to display alarms and timers. Use when the user explicitly asks to open the Clock alarm screen.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(alarmCall("show_alarms", args, null, environment.alarmStore))
            },
        ),
    )

    private suspend fun alarmCall(
        action: String,
        args: JsonObject,
        validationError: String?,
        store: AlarmStore?,
    ): JsonObject {
        val storage = store
        if (storage == null) return errorJson("Alarm storage is unavailable.")
        if (validationError != null) return errorJson(validationError)
        return storage.execute(action, args)
    }

    private fun validateCreate(args: JsonObject): String? {
        val hour = ToolJson.intValue(args, "hour")
        val minute = ToolJson.intValue(args, "minute")
        return when {
            hour == null || hour !in 0..23 -> "'hour' must be between 0 and 23."
            minute == null || minute !in 0..59 -> "'minute' must be between 0 and 59."
            else -> validateOptionalAlarmFields(args)
        }
    }

    private fun validateUpdate(args: JsonObject): String? {
        val id = ToolJson.longValue(args, "id")
        if (id == null || id <= 0) return "'id' must be a positive alarm ID."
        if (args.containsKey("hour")) {
            val hour = ToolJson.intValue(args, "hour")
            if (hour == null || hour !in 0..23) return "'hour' must be between 0 and 23."
        }
        if (args.containsKey("minute")) {
            val minute = ToolJson.intValue(args, "minute")
            if (minute == null || minute !in 0..59) return "'minute' must be between 0 and 59."
        }
        return validateOptionalAlarmFields(args)
    }

    private fun validateOptionalAlarmFields(args: JsonObject): String? {
        if (args.containsKey("vibrate") && ToolJson.boolValue(args, "vibrate") == null) {
            return "'vibrate' must be a boolean."
        }
        if (args.containsKey("enabled") && ToolJson.boolValue(args, "enabled") == null) {
            return "'enabled' must be a boolean."
        }
        if (args.containsKey("skip_ui") && ToolJson.boolValue(args, "skip_ui") == null) {
            return "'skip_ui' must be a boolean."
        }
        if (args.containsKey("label") && ToolJson.stringValue(args, "label") == null) {
            return "'label' must be a string."
        }
        if (args.containsKey("days") && ToolJson.stringValue(args, "days") == null) {
            return "'days' must be a string."
        }
        return null
    }

    private fun validateId(args: JsonObject): String? {
        val id = ToolJson.longValue(args, "id")
        return if (id == null || id <= 0) "'id' must be a positive alarm ID." else null
    }

    private fun validateList(args: JsonObject): String? {
        if (args.containsKey("enabled_only") && ToolJson.boolValue(args, "enabled_only") == null) {
            return "'enabled_only' must be a boolean."
        }
        if (args.containsKey("limit")) {
            val limit = ToolJson.intValue(args, "limit")
            if (limit == null || limit !in 1..100) return "'limit' must be between 1 and 100."
        }
        return null
    }

    private fun validateTimer(args: JsonObject): String? {
        val length = ToolJson.intValue(args, "length_seconds")
        if (length == null || length !in 1..86400) return "'length_seconds' must be between 1 and 86400."
        if (args.containsKey("label") && ToolJson.stringValue(args, "label") == null) {
            return "'label' must be a string."
        }
        if (args.containsKey("skip_ui") && ToolJson.boolValue(args, "skip_ui") == null) {
            return "'skip_ui' must be a boolean."
        }
        return null
    }

    private fun errorJson(message: String): JsonObject = buildJsonObject {
        put("success", JsonPrimitive(false))
        put("error", JsonPrimitive(message.removePrefix("Error: ").trim()))
    }
}
