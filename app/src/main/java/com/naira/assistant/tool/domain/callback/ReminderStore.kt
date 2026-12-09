package com.naira.assistant.tool.domain.callback

import kotlinx.serialization.json.JsonObject

interface ReminderStore {
    suspend fun execute(action: String, arguments: JsonObject): JsonObject
}
