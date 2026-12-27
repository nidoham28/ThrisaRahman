package com.naira.assistant.tool.builtin

import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.domain.callback.CalendarStore
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonObject

/** Calendar event tools: one independent tool per calendar operation. */
object CalendarManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "create_calendar_event",
            description = "Creates a timed or all-day calendar event with a required title and start time in Unix epoch milliseconds. Use when the user asks to add a meeting, appointment, or other event to the calendar. Do not create an event unless the user asks for it.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Event title."),
                    "start_time_ms" to ToolProperty("integer", "Positive start Unix timestamp in milliseconds."),
                    "end_time_ms" to ToolProperty("integer", "Optional end Unix timestamp in milliseconds."),
                    "all_day" to ToolProperty("boolean", "Whether this is an all-day event."),
                    "description" to ToolProperty("string", "Optional event description."),
                    "location" to ToolProperty("string", "Optional event location."),
                ),
                required = listOf("title", "start_time_ms"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(createEvent(args, environment.calendarStore))
            },
        ),
        managedTool(
            name = "list_calendar_events",
            description = "Lists calendar events within an optional time range with an optional keyword filter. Use when the user asks about their schedule or wants to find calendar events.",
            parameters = ToolParameters(
                properties = mapOf(
                    "start_from_ms" to ToolProperty("integer", "Optional inclusive range start in Unix epoch milliseconds; defaults to the start of today."),
                    "end_to_ms" to ToolProperty("integer", "Optional exclusive range end in Unix epoch milliseconds; defaults to 30 days ahead."),
                    "limit" to ToolProperty("integer", "Maximum results (1-100; default 20)."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(listEvents(args, environment.calendarStore))
            },
        ),
        managedTool(
            name = "get_calendar_event",
            description = "Reads one calendar event by its numeric event ID. Use when the user asks for details about a specific event. Use the exact ID from list_calendar_events; never invent an event ID.",
            parameters = ToolParameters(
                properties = mapOf("event_id" to ToolProperty("integer", "Existing calendar event ID.")),
                required = listOf("event_id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(getEvent(args, environment.calendarStore))
            },
        ),
        managedTool(
            name = "update_calendar_event",
            description = "Updates only the supplied fields of an existing calendar event and preserves omitted fields. Use when the user asks to change an event's title, time, description, or location. Use an exact event ID and provide at least one field to change.",
            parameters = ToolParameters(
                properties = mapOf(
                    "event_id" to ToolProperty("integer", "Existing calendar event ID."),
                    "title" to ToolProperty("string", "Replacement event title."),
                    "start_time_ms" to ToolProperty("integer", "Replacement start Unix timestamp in milliseconds."),
                    "end_time_ms" to ToolProperty("integer", "Replacement end Unix timestamp in milliseconds."),
                    "all_day" to ToolProperty("boolean", "Whether this is an all-day event."),
                    "description" to ToolProperty("string", "Replacement event description."),
                    "location" to ToolProperty("string", "Replacement event location."),
                ),
                required = listOf("event_id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(updateEvent(args, environment.calendarStore))
            },
        ),
        managedTool(
            name = "delete_calendar_event",
            description = "Permanently deletes one calendar event by its numeric event ID. Use only when the user explicitly asks to delete that event; use the exact ID from list_calendar_events.",
            parameters = ToolParameters(
                properties = mapOf("event_id" to ToolProperty("integer", "Existing calendar event ID.")),
                required = listOf("event_id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.management(deleteEvent(args, environment.calendarStore))
            },
        ),
    )

    private suspend fun createEvent(args: JsonObject, store: CalendarStore?): String {
        val storage = store ?: return "Error: Calendar storage is unavailable."
        val title = ToolJson.stringValue(args, "title")?.trim()?.takeIf(String::isNotEmpty)
            ?: return "Error: 'title' is required."
        val start = ToolJson.longValue(args, "start_time_ms")?.takeIf { it > 0 }
            ?: return "Error: 'start_time_ms' must be a positive timestamp."
        val end = if (args.containsKey("end_time_ms")) {
            ToolJson.longValue(args, "end_time_ms")?.takeIf { it > 0 }
                ?: return "Error: 'end_time_ms' must be a positive timestamp."
        } else {
            null
        }
        val allDay = if (args.containsKey("all_day")) {
            ToolJson.boolValue(args, "all_day")
                ?: return "Error: 'all_day' must be a boolean."
        } else {
            false
        }
        val description = ToolJson.stringValue(args, "description")?.trim() ?: ""
        val location = ToolJson.stringValue(args, "location")?.trim() ?: ""
        return storage.create(title, start, end, allDay, description, location)
    }

    private suspend fun listEvents(args: JsonObject, store: CalendarStore?): String {
        val storage = store ?: return "Error: Calendar storage is unavailable."
        val start = if (args.containsKey("start_from_ms")) {
            ToolJson.longValue(args, "start_from_ms")
                ?: return "Error: 'start_from_ms' must be an integer timestamp."
        } else {
            null
        }
        val end = if (args.containsKey("end_to_ms")) {
            ToolJson.longValue(args, "end_to_ms")
                ?: return "Error: 'end_to_ms' must be an integer timestamp."
        } else {
            null
        }
        val limit = if (args.containsKey("limit")) {
            ToolJson.intValue(args, "limit")
                ?: return "Error: 'limit' must be an integer."
        } else {
            20
        }
        if (limit !in 1..100) return "Error: 'limit' must be between 1 and 100."
        return storage.list(start, end, limit)
    }

    private suspend fun getEvent(args: JsonObject, store: CalendarStore?): String {
        val storage = store ?: return "Error: Calendar storage is unavailable."
        val id = ToolJson.longValue(args, "event_id")?.takeIf { it > 0 }
            ?: return "Error: 'event_id' must be a positive event ID."
        return storage.get(id.toString())
    }

    private suspend fun updateEvent(args: JsonObject, store: CalendarStore?): String {
        val storage = store ?: return "Error: Calendar storage is unavailable."
        val id = ToolJson.longValue(args, "event_id")?.takeIf { it > 0 }
            ?: return "Error: 'event_id' must be a positive event ID."
        val title = if (args.containsKey("title")) {
            ToolJson.stringValue(args, "title")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'title' must be a non-empty string."
        } else {
            null
        }
        val start = if (args.containsKey("start_time_ms")) {
            ToolJson.longValue(args, "start_time_ms")
                ?: return "Error: 'start_time_ms' must be an integer timestamp."
        } else {
            null
        }
        val end = if (args.containsKey("end_time_ms")) {
            ToolJson.longValue(args, "end_time_ms")
                ?: return "Error: 'end_time_ms' must be an integer timestamp."
        } else {
            null
        }
        val allDay = if (args.containsKey("all_day")) {
            ToolJson.boolValue(args, "all_day")
                ?: return "Error: 'all_day' must be a boolean."
        } else {
            null
        }
        val description = if (args.containsKey("description")) {
            ToolJson.stringValue(args, "description")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'description' must be a string."
        } else {
            null
        }
        val location = if (args.containsKey("location")) {
            ToolJson.stringValue(args, "location")?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'location' must be a string."
        } else {
            null
        }
        if (title == null && start == null && end == null && allDay == null &&
            description == null && location == null
        ) {
            return "Error: Provide at least one field to update."
        }
        return storage.update(id.toString(), title, start, end, allDay, description, location)
    }

    private suspend fun deleteEvent(args: JsonObject, store: CalendarStore?): String {
        val storage = store ?: return "Error: Calendar storage is unavailable."
        val id = ToolJson.longValue(args, "event_id")?.takeIf { it > 0 }
            ?: return "Error: 'event_id' must be a positive event ID."
        return storage.delete(id.toString())
    }
}
