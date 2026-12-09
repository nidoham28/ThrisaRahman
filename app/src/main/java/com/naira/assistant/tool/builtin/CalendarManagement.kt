package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.CalendarStore
import com.naira.assistant.util.asBoolOrNull
import com.naira.assistant.util.asNumberOrNull
import com.naira.assistant.util.asStringOrNull
import com.naira.assistant.util.field

const val CALENDAR_MANAGEMENT_TOOL_NAME = "calendar_management"

fun createCalendarTool(store: CalendarStore): Tool = buildCalendarTool(store)

fun calendarManagementToolSpec(): ToolSpec = buildCalendarTool(null).let { tool ->
    ToolSpec(tool.name, tool.description, tool.parametersSchema)
}

private fun buildCalendarTool(store: CalendarStore?): Tool = actionTool(
    name = CALENDAR_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Creates, reads, lists, updates, and deletes calendar events.
        **Mandatory trigger:** Use for calendar events the user wants to add, find, inspect, change, or remove.
        **No guessing:** Use exact event IDs from calendar results and validated timestamps.
        **Do not use (negative rule):** Do not create, update, or delete events unless the user's request explicitly matches that action.
        **Prerequisites:** Use action `create_calendar_events`, `read_calendar_events`, `list_calendar_events`, `update_calendar_events`, or `delete_calendar_events`.
    """.trimIndent(),
) {
    action("create_calendar_events", "Creates a calendar event.",
        "title" to ToolSchema.string("Event title."),
        "start_time_ms" to ToolSchema.integer("Positive start Unix timestamp in milliseconds."),
        "end_time_ms" to ToolSchema.integer("Optional end Unix timestamp in milliseconds."),
        "all_day" to ToolSchema.boolean("Whether this is an all-day event."),
        "description" to ToolSchema.string("Optional event description."),
        "location" to ToolSchema.string("Optional event location."),
        required = listOf("title", "start_time_ms"),
    ) { args ->
        val title = args.field("title").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'title' is required."
        val start = args.field("start_time_ms").asLongOrNull()?.takeIf { it > 0 }
            ?: return@action "Error: 'start_time_ms' must be a positive timestamp."
        val end = args.field("end_time_ms").asLongOrNull()?.takeIf { it > 0 }
        val allDay = args.field("all_day").asBoolOrNull() ?: false
        val description = args.field("description").asStringOrNull()?.trim() ?: ""
        val location = args.field("location").asStringOrNull()?.trim() ?: ""
        store?.create(title, start, end, allDay, description, location)
            ?: "Error: Calendar storage is unavailable."
    }

    action("read_calendar_events", "Reads one calendar event by ID.",
        "event_id" to ToolSchema.integer("Existing calendar event ID."),
        required = listOf("event_id"),
    ) { args -> store?.get(args.field("event_id").asPositiveId() ?: return@action "Error: 'event_id' must be a positive event ID.")
        ?: "Error: Calendar storage is unavailable." }

    action("list_calendar_events", "Lists calendar events in an optional time range.",
        "start_time_ms" to ToolSchema.integer("Optional range start timestamp."),
        "end_time_ms" to ToolSchema.integer("Optional range end timestamp."),
        "limit" to ToolSchema.integer("Maximum results.", minimum = 1, maximum = 100, default = 20),
    ) { args ->
        val start = args.field("start_time_ms").asOptionalLong()
        val end = args.field("end_time_ms").asOptionalLong()
        val limit = args.field("limit").boundedLimit(20, 100) ?: return@action "Error: 'limit' must be between 1 and 100."
        store?.list(start, end, limit) ?: "Error: Calendar storage is unavailable."
    }

    action("update_calendar_events", "Updates an existing calendar event.",
        "event_id" to ToolSchema.integer("Existing calendar event ID."),
        "title" to ToolSchema.string("Replacement title."),
        "start_time_ms" to ToolSchema.integer("Replacement start timestamp."),
        "end_time_ms" to ToolSchema.integer("Replacement end timestamp."),
        "all_day" to ToolSchema.boolean("Replacement all-day state."),
        "description" to ToolSchema.string("Replacement description."),
        "location" to ToolSchema.string("Replacement location."),
        required = listOf("event_id"),
    ) { args ->
        val id = args.field("event_id").asPositiveId() ?: return@action "Error: 'event_id' must be a positive event ID."
        val title = args.field("title").asOptionalString()
        val start = args.field("start_time_ms").asOptionalLong()
        val end = args.field("end_time_ms").asOptionalLong()
        val allDay = args.field("all_day").asOptionalBool()
        val description = args.field("description").asOptionalString()
        val location = args.field("location").asOptionalString()
        if (title == null && start == null && end == null && allDay == null && description == null && location == null) {
            return@action "Error: Provide at least one field to update."
        }
        store?.update(id, title, start, end, allDay, description, location)
            ?: "Error: Calendar storage is unavailable."
    }

    action("delete_calendar_events", "Permanently deletes one calendar event.",
        "event_id" to ToolSchema.integer("Existing calendar event ID."),
        required = listOf("event_id"),
    ) { args -> store?.delete(args.field("event_id").asPositiveId() ?: return@action "Error: 'event_id' must be a positive event ID.")
        ?: "Error: Calendar storage is unavailable." }
}

private fun com.naira.assistant.util.JsonValue?.asPositiveId(): String? = asLongOrNull()?.takeIf { it > 0 }?.toString()
private fun com.naira.assistant.util.JsonValue?.asLongOrNull(): Long? = asNumberOrNull()?.takeIf { it.isFinite() && it % 1.0 == 0.0 }?.toLong()
private fun com.naira.assistant.util.JsonValue?.asOptionalString(): String? = this?.asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
private fun com.naira.assistant.util.JsonValue?.asOptionalBool(): Boolean? = this?.asBoolOrNull()
private fun com.naira.assistant.util.JsonValue?.asOptionalLong(): Long? = this?.asLongOrNull()
private fun com.naira.assistant.util.JsonValue?.boundedLimit(default: Int, maximum: Int): Int? {
    if (this == null) return default
    return asLongOrNull()?.takeIf { it in 1..maximum.toLong() }?.toInt()
}
