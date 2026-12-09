package com.naira.assistant.tool.domain.callback

interface CalendarStore {
    suspend fun create(title: String, startTimeMs: Long, endTimeMs: Long?, allDay: Boolean, description: String, location: String): String
    suspend fun list(startTimeMs: Long?, endTimeMs: Long?, limit: Int): String
    suspend fun get(eventId: String): String
    suspend fun update(eventId: String, title: String?, startTimeMs: Long?, endTimeMs: Long?, allDay: Boolean?, description: String?, location: String?): String
    suspend fun delete(eventId: String): String
}
