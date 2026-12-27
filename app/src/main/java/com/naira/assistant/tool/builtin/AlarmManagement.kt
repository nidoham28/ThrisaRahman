package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.domain.callback.AlarmStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject

const val ALARM_MANAGEMENT_TOOL_NAME = "alarm_management"

@Suppress("EnumEntryName")
@Serializable
enum class AlarmManagementAction {
    @SerialName("create_alarms") create_alarms,
    @SerialName("read_alarms") read_alarms,
    @SerialName("list_alarms") list_alarms,
    @SerialName("update_alarms") update_alarms,
    @SerialName("delete_alarms") delete_alarms,
    @SerialName("set_timers") set_timers,
    @SerialName("show_alarms") show_alarms,
}

@Serializable
data class AlarmManagementArgs(
    @property:LLMDescription("Alarm capability to run.")
    val action: AlarmManagementAction,
    @property:LLMDescription("Local 24-hour clock hour.")
    val hour: Int? = null,
    @property:LLMDescription("Minute.")
    val minute: Int? = null,
    @property:LLMDescription("Optional alarm or timer label.")
    val label: String? = null,
    @property:LLMDescription("Optional repeat days, such as weekdays or mon,wed,fri.")
    val days: String? = null,
    @property:LLMDescription("Enable or disable vibration.")
    val vibrate: Boolean? = null,
    @property:LLMDescription("Avoid opening Clock UI; defaults to true.")
    val skip_ui: Boolean? = null,
    @property:LLMDescription("Existing alarm ID.")
    val id: Long? = null,
    @property:LLMDescription("Only return enabled alarms.")
    val enabled_only: Boolean? = null,
    @property:LLMDescription("Maximum results.")
    val limit: Int? = null,
    @property:LLMDescription("Enable or disable the alarm.")
    val enabled: Boolean? = null,
    @property:LLMDescription("Duration from 1 to 86400 seconds.")
    val length_seconds: Int? = null,
)

fun alarmManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = ALARM_MANAGEMENT_TOOL_NAME,
        description = """
            **Purpose:** Creates, reads, lists, updates, and deletes clock alarms, starts timers, and opens the Clock app.
            **Mandatory trigger:** Use when the user asks to manage a clock alarm, countdown timer, or open the Clock alarm screen.
            **No guessing:** Use exact IDs returned by alarm listings; keep the user's local clock time and repeat schedule.
            **Do not use (negative rule):** Do not disable or delete alarms unless requested; deleting a local alarm may not remove its Android Clock counterpart.
            **Prerequisites:** Use action `create_alarms`, `read_alarms`, `list_alarms`, `update_alarms`, `delete_alarms`, `set_timers`, or `show_alarms`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Alarm capability to run. One of: create_alarms, read_alarms, list_alarms, update_alarms, delete_alarms, set_timers, show_alarms."),
                "hour" to ToolProperty("integer", "Local 24-hour clock hour."),
                "minute" to ToolProperty("integer", "Minute."),
                "label" to ToolProperty("string", "Optional alarm or timer label."),
                "days" to ToolProperty("string", "Optional repeat days, such as weekdays or mon,wed,fri."),
                "vibrate" to ToolProperty("boolean", "Enable or disable vibration."),
                "skip_ui" to ToolProperty("boolean", "Avoid opening Clock UI; defaults to true."),
                "id" to ToolProperty("integer", "Existing alarm ID."),
                "enabled_only" to ToolProperty("boolean", "Only return enabled alarms."),
                "limit" to ToolProperty("integer", "Maximum results."),
                "enabled" to ToolProperty("boolean", "Enable or disable the alarm."),
                "length_seconds" to ToolProperty("integer", "Duration from 1 to 86400 seconds."),
            ),
            required = listOf("action"),
        ),
    ),
)

internal suspend fun executeAlarmManagement(
    args: AlarmManagementArgs,
    store: AlarmStore?,
): String {
    val storage = store ?: return "Error: Alarm storage is unavailable."
    val validationError = when (args.action) {
        AlarmManagementAction.create_alarms -> {
            val hour = args.hour
            val minute = args.minute
            when {
                hour == null || hour !in 0..23 -> "Error: 'hour' must be between 0 and 23."
                minute == null || minute !in 0..59 -> "Error: 'minute' must be between 0 and 59."
                else -> null
            }
        }

        AlarmManagementAction.read_alarms,
        AlarmManagementAction.delete_alarms,
            -> args.id?.takeIf { it > 0 }?.let { null }
                ?: "Error: 'id' must be a positive alarm ID."

        AlarmManagementAction.update_alarms -> {
            when {
                args.id == null || args.id <= 0 -> "Error: 'id' must be a positive alarm ID."
                args.hour != null && args.hour !in 0..23 -> "Error: 'hour' must be between 0 and 23."
                args.minute != null && args.minute !in 0..59 -> "Error: 'minute' must be between 0 and 59."
                else -> null
            }
        }

        AlarmManagementAction.list_alarms ->
            args.limit?.takeIf { it !in 1..100 }?.let { "Error: 'limit' must be between 1 and 100." }

        AlarmManagementAction.set_timers -> {
            val length = args.length_seconds
            when {
                length == null || length !in 1..86400 ->
                    "Error: 'length_seconds' must be between 1 and 86400."
                else -> null
            }
        }

        AlarmManagementAction.show_alarms -> null
    }
    if (validationError != null) return validationError
    val json = kotlinx.serialization.json.Json.encodeToJsonElement(
        AlarmManagementArgs.serializer(),
        args,
    ).jsonObject
    return storage.execute(args.action.name, json).toString()
}
