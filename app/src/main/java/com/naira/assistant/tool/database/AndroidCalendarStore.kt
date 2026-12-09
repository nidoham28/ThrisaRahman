package com.naira.assistant.tool.database

import android.content.Context
import com.naira.assistant.core.tools.executor.CalendarToolExecutor
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.domain.callback.CalendarStore
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AndroidCalendarStore(private val context: Context) : CalendarStore {
    override suspend fun create(title: String, startTimeMs: Long, endTimeMs: Long?, allDay: Boolean, description: String, location: String): String {
        val args = buildJsonObject {
            put("title", title)
            put("start_time_ms", JsonPrimitive(startTimeMs))
            put("all_day", allDay)
            endTimeMs?.let { put("end_time_ms", JsonPrimitive(it)) }
            put("description", description)
            put("location", location)
        }
        return CalendarToolExecutor.executeCreateCalendarEvent(FunctionCall(name = "create_calendar_events", args = args), context).toString()
    }

    override suspend fun list(startTimeMs: Long?, endTimeMs: Long?, limit: Int): String {
        val args = buildJsonObject {
            startTimeMs?.let { put("start_time_ms", JsonPrimitive(it)) }
            endTimeMs?.let { put("end_time_ms", JsonPrimitive(it)) }
            put("limit", limit)
        }
        return CalendarToolExecutor.executeListCalendarEvents(FunctionCall(name = "list_calendar_events", args = args), context).toString()
    }

    override suspend fun get(eventId: String): String {
        val args = buildJsonObject { put("event_id", JsonPrimitive(eventId.toLongOrNull() ?: 0L)) }
        return CalendarToolExecutor.executeGetCalendarEvent(FunctionCall(name = "get_calendar_events", args = args), context).toString()
    }

    override suspend fun update(eventId: String, title: String?, startTimeMs: Long?, endTimeMs: Long?, allDay: Boolean?, description: String?, location: String?): String {
        val args = buildJsonObject {
            put("event_id", JsonPrimitive(eventId.toLongOrNull() ?: 0L))
            title?.let { put("title", it) }
            startTimeMs?.let { put("start_time_ms", JsonPrimitive(it)) }
            endTimeMs?.let { put("end_time_ms", JsonPrimitive(it)) }
            allDay?.let { put("all_day", it) }
            description?.let { put("description", it) }
            location?.let { put("location", it) }
        }
        return CalendarToolExecutor.executeUpdateCalendarEvent(FunctionCall(name = "update_calendar_events", args = args), context).toString()
    }

    override suspend fun delete(eventId: String): String {
        val args = buildJsonObject { put("event_id", JsonPrimitive(eventId.toLongOrNull() ?: 0L)) }
        return CalendarToolExecutor.executeDeleteCalendarEvent(FunctionCall(name = "delete_calendar_events", args = args), context).toString()
    }
}
