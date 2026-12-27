package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.CalendarStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

const val CALENDAR_MANAGEMENT_TOOL_NAME = "calendar_management"

@Suppress("EnumEntryName")
@Serializable
enum class CalendarManagementAction {
    @SerialName("create_calendar_events") create_calendar_events,
    @SerialName("read_calendar_events") read_calendar_events,
    @SerialName("list_calendar_events") list_calendar_events,
    @SerialName("update_calendar_events") update_calendar_events,
    @SerialName("delete_calendar_events") delete_calendar_events,
}

@Serializable
data class CalendarManagementArgs(
    val action: CalendarManagementAction,
    val title: String? = null,
    val start_time_ms: Long? = null,
    val end_time_ms: Long? = null,
    val all_day: Boolean? = null,
    val description: String? = null,
    val location: String? = null,
    val event_id: Long? = null,
    val limit: Int? = null,
)

/** Calendar tool: name, description, schema and event CRUD execution all live here. */
object CalendarManagement : ToolManagement() {

    override val name: String = CALENDAR_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Creates, reads, lists, updates, and deletes calendar events. Use for calendar events the user wants to add, find, inspect, change, or remove. Set action to create_calendar_events, read_calendar_events, list_calendar_events, update_calendar_events, or delete_calendar_events; use exact event IDs from calendar results and validated timestamps. Do not create, update, or delete events unless the user's request explicitly matches that action."

    override val parameters: ToolParameters = ToolParameters(
        properties = mapOf(
            "action" to ToolProperty("string", "Calendar capability to run. One of: create_calendar_events, read_calendar_events, list_calendar_events, update_calendar_events, delete_calendar_events."),
            "title" to ToolProperty("string", "Event title."),
            "start_time_ms" to ToolProperty("integer", "Positive start Unix timestamp in milliseconds."),
            "end_time_ms" to ToolProperty("integer", "Optional end Unix timestamp in milliseconds."),
            "all_day" to ToolProperty("boolean", "Whether this is an all-day event."),
            "description" to ToolProperty("string", "Optional event description."),
            "location" to ToolProperty("string", "Optional event location."),
            "event_id" to ToolProperty("integer", "Existing calendar event ID."),
            "limit" to ToolProperty("integer", "Maximum results."),
        ),
        required = listOf("action"),
    )

    override val settingsPermissionRequired: Boolean = true

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult =
        ToolResults.managementCall(name, args, CalendarManagementArgs.serializer()) { decoded ->
            executeCalendarManagement(decoded, environment.calendarStore)
        }

    private suspend fun executeCalendarManagement(
        args: CalendarManagementArgs,
        store: CalendarStore?,
    ): String {
        val storage = store ?: return "Error: Calendar storage is unavailable."
        return when (args.action) {
            CalendarManagementAction.create_calendar_events -> {
                val title = args.title?.trim()?.takeIf(String::isNotEmpty)
                    ?: return "Error: 'title' is required."
                val start = args.start_time_ms?.takeIf { it > 0 }
                    ?: return "Error: 'start_time_ms' must be a positive timestamp."
                val end = args.end_time_ms?.takeIf { it > 0 }
                storage.create(
                    title,
                    start,
                    end,
                    args.all_day ?: false,
                    args.description?.trim() ?: "",
                    args.location?.trim() ?: "",
                )
            }

            CalendarManagementAction.read_calendar_events -> {
                val id = args.event_id?.takeIf { it > 0 }
                    ?: return "Error: 'event_id' must be a positive event ID."
                storage.get(id.toString())
            }

            CalendarManagementAction.list_calendar_events -> {
                val limit = args.limit ?: 20
                if (limit !in 1..100) return "Error: 'limit' must be between 1 and 100."
                storage.list(args.start_time_ms, args.end_time_ms, limit)
            }

            CalendarManagementAction.update_calendar_events -> {
                val id = args.event_id?.takeIf { it > 0 }
                    ?: return "Error: 'event_id' must be a positive event ID."
                val title = args.title?.trim()?.takeIf(String::isNotEmpty)
                val start = args.start_time_ms
                val end = args.end_time_ms
                val allDay = args.all_day
                val description = args.description?.trim()?.takeIf(String::isNotEmpty)
                val location = args.location?.trim()?.takeIf(String::isNotEmpty)
                if (title == null && start == null && end == null && allDay == null &&
                    description == null && location == null
                ) {
                    return "Error: Provide at least one field to update."
                }
                storage.update(id.toString(), title, start, end, allDay, description, location)
            }

            CalendarManagementAction.delete_calendar_events -> {
                val id = args.event_id?.takeIf { it > 0 }
                    ?: return "Error: 'event_id' must be a positive event ID."
                storage.delete(id.toString())
            }
        }
    }
}
