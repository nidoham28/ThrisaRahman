package com.naira.assistant.tool.database

import com.naira.assistant.core.database.reminder.ReminderItem
import com.naira.assistant.core.database.reminder.ReminderRepository
import com.naira.assistant.core.tools.executor.ReminderToolExecutor
import com.naira.assistant.tool.domain.callback.ReminderStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

class RepositoryReminderStore(
    private val repository: ReminderRepository,
) : ReminderStore {

    override suspend fun execute(action: String, arguments: JsonObject): JsonObject {
        return when (action) {
            "read_reminders" -> {
                val id = (arguments["id"] as? JsonPrimitive)
                    ?.longOrNull
                    ?.takeIf { it > 0 }
                    ?: return error("A valid positive reminder 'id' is required.")
                val reminder = repository.getById(id)
                    ?: return error("Reminder #$id was not found.")
                buildJsonObject {
                    put("success", true)
                    put("reminder", Json.encodeToJsonElement(ReminderItem.serializer(), reminder))
                }
            }
            "create_reminders" -> ReminderToolExecutor.executeCreateReminder(arguments, repository)
            "update_reminders" -> ReminderToolExecutor.executeUpdateReminder(arguments, repository)
            "delete_reminders" -> ReminderToolExecutor.executeDeleteReminder(arguments, repository)
            "list_reminders" -> ReminderToolExecutor.executeListReminders(arguments, repository)
            "search_reminders" -> ReminderToolExecutor.executeSearchReminders(arguments, repository)
            "snooze_reminders" -> ReminderToolExecutor.executeSnoozeReminder(arguments, repository)
            "mark_reminders_done" -> ReminderToolExecutor.executeMarkReminderDone(arguments, repository)
            else -> error("Unknown reminder action.")
        }
    }

    private fun error(message: String) = buildJsonObject {
        put("success", false)
        put("error", message)
    }
}
