package com.naira.assistant.core.tools.executor

import com.naira.assistant.core.database.reminder.RecurrenceType
import com.naira.assistant.core.database.reminder.ReminderItem
import com.naira.assistant.core.database.reminder.ReminderPriority
import com.naira.assistant.core.database.reminder.ReminderRepository
import com.naira.assistant.core.database.reminder.ReminderStatus
import com.naira.assistant.tool.CommandExecution.jsonStringArg
import kotlinx.serialization.json.*

/**
 * Executes AI reminder tools.
 */
object ReminderToolExecutor {

    private val validStatuses = setOf(
        "active", "done", "snoozed", "cancelled"
    )

    private val validPriorities = setOf(
        "low", "normal", "high", "urgent"
    )
    private val validRecurrences = RecurrenceType.entries.mapTo(mutableSetOf()) { it.id }

    private const val CLOCK_SKEW_TOLERANCE_MS = 5_000L

    // ----------------------------------------------------------------
    // Create
    // ----------------------------------------------------------------

    suspend fun executeCreateReminder(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val title = jsonStringArg(args, "title")
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: return error("'title' is required.")

        val triggerAtMs = extractLongArg(args, "trigger_at_ms")
            ?: return error("'trigger_at_ms' must be a valid Unix timestamp in milliseconds.")

        // Tolerate a few seconds of device clock skew instead of failing a
        // "remind me in a minute" request that was rounded down.
        if (triggerAtMs <= System.currentTimeMillis() - CLOCK_SKEW_TOLERANCE_MS) {
            return error("The reminder time must be in the future.")
        }

        val recurrenceValue = if (args.containsKey("recurrence")) {
            rawStringArg(args, "recurrence")
                ?: return error("'recurrence' must be a non-empty string.")
        } else {
            null
        }
        if (recurrenceValue != null && recurrenceValue !in validRecurrences) {
            return error("Invalid recurrence. Allowed values: ${validRecurrences.joinToString()}.")
        }
        val recurrence = RecurrenceType.fromId(recurrenceValue)

        val recurrenceInterval = if (args.containsKey("recurrence_interval")) {
            extractIntArg(args, "recurrence_interval")
                ?: return error("'recurrence_interval' must be an integer.")
        } else {
            0
        }

        if (recurrence == RecurrenceType.CUSTOM && recurrenceInterval <= 0) {
            return error("A positive 'recurrence_interval' is required for custom recurrence.")
        }

        if (recurrenceInterval < 0) {
            return error("'recurrence_interval' cannot be negative.")
        }

        val priorityValue = if (args.containsKey("priority")) {
            jsonStringArg(args, "priority")
                ?: return error("'priority' must be a non-empty string.")
        } else {
            "normal"
        }

        if (priorityValue !in validPriorities) {
            return error("Invalid priority. Allowed values: ${validPriorities.joinToString()}.")
        }

        val description = if (args.containsKey("description")) {
            rawStringArg(args, "description")
                ?: return error("'description' must be a string.")
        } else {
            ""
        }
        val tags = if (args.containsKey("tags")) {
            parseToolTags(args.getValue("tags"))
                ?: return error("'tags' must be a string or an array of strings.")
        } else {
            emptyList()
        }

        val inserted = repo.insert(
            title = title,
            description = description.trim(),
            triggerAtMs = triggerAtMs,
            recurrence = recurrence,
            recurrenceInterval = recurrenceInterval,
            priority = ReminderPriority.fromId(priorityValue),
            tags = tags,
        )

        return success(
            action = "created",
            message = "Reminder #${inserted.id} created successfully.",
            reminder = inserted,
        )
    }

    // ----------------------------------------------------------------
    // Update
    // ----------------------------------------------------------------

    suspend fun executeUpdateReminder(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val id = extractLongArg(args, "id")
            ?.takeIf { it > 0 }
            ?: return error("A valid positive reminder 'id' is required.")

        val triggerAtMs = extractLongArg(args, "trigger_at_ms")

        if (args.containsKey("trigger_at_ms")) {
            if (triggerAtMs == null || triggerAtMs <= System.currentTimeMillis()) {
                return error("'trigger_at_ms' must be a valid future timestamp.")
            }
        }

        val recurrence = if (args.containsKey("recurrence")) {
            val value = rawStringArg(args, "recurrence")
                ?: return error("'recurrence' must be a non-empty string.")
            if (value !in validRecurrences) {
                return error("Invalid recurrence. Allowed values: ${validRecurrences.joinToString()}.")
            }
            RecurrenceType.fromId(value)
        } else {
            null
        }

        val recurrenceInterval = if (args.containsKey("recurrence_interval")) {
            extractIntArg(args, "recurrence_interval")
                ?: return error("'recurrence_interval' must be an integer.")
        } else {
            null
        }

        if (recurrenceInterval != null && recurrenceInterval <= 0) {
            return error("'recurrence_interval' must be positive.")
        }

        if (recurrence == RecurrenceType.CUSTOM && recurrenceInterval == null) {
            return error("'recurrence_interval' is required when setting custom recurrence.")
        }

        val priority = if (args.containsKey("priority")) {
            val value = jsonStringArg(args, "priority")
                ?: return error("'priority' cannot be empty.")

            if (value !in validPriorities) {
                return error("Invalid priority. Allowed values: ${validPriorities.joinToString()}.")
            }

            ReminderPriority.fromId(value)
        } else {
            null
        }

        val title = if (args.containsKey("title")) {
            jsonStringArg(args, "title")
                ?.trim()
                ?.takeIf(String::isNotBlank)
                ?: return error("'title' must be a non-empty string.")
        } else {
            null
        }
        val description = if (args.containsKey("description")) {
            rawStringArg(args, "description")
                ?: return error("'description' must be a string.")
        } else {
            null
        }
        val tags = if (args.containsKey("tags")) {
            parseToolTags(args.getValue("tags"))
                ?: return error("'tags' must be a string or an array of strings.")
        } else {
            null
        }

        val updated = repo.update(
            id = id,
            title = title,
            description = description?.trim(),
            triggerAtMs = triggerAtMs,
            recurrence = recurrence,
            recurrenceInterval = recurrenceInterval,
            priority = priority,
            tags = tags,
        ) ?: return error("Reminder #$id was not found.")

        return success(
            action = "updated",
            message = "Reminder #$id updated successfully.",
            reminder = updated,
        )
    }

    // ----------------------------------------------------------------
    // Delete
    // ----------------------------------------------------------------

    suspend fun executeDeleteReminder(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val id = extractLongArg(args, "id")
            ?.takeIf { it > 0 }
            ?: return error("A valid positive reminder 'id' is required.")

        if (!repo.delete(id)) {
            return error("Reminder #$id was not found.")
        }

        return buildJsonObject {
            put("success", true)
            put("action", "deleted")
            put("id", id)
            put("message", "Reminder #$id deleted successfully.")
        }
    }

    // ----------------------------------------------------------------
    // List
    // ----------------------------------------------------------------

    suspend fun executeListReminders(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val status = if (args.containsKey("status")) {
            jsonStringArg(args, "status")
                ?: return error("'status' must be a non-empty string.")
        } else {
            "active"
        }
        val priority = if (args.containsKey("priority")) {
            jsonStringArg(args, "priority")
                ?: return error("'priority' must be a non-empty string.")
        } else {
            null
        }
        val limit = if (args.containsKey("limit")) {
            extractIntArg(args, "limit") ?: return error("'limit' must be an integer.")
        } else {
            20
        }

        if (status != "all" && status !in validStatuses) {
            return error("Invalid status. Allowed values: all, ${validStatuses.joinToString()}.")
        }

        if (priority != null &&
            priority != "all" &&
            priority !in validPriorities
        ) {
            return error(
                "Invalid priority. Allowed values: ${validPriorities.joinToString()}, all."
            )
        }

        if (limit !in 1..100) {
            return error("'limit' must be between 1 and 100.")
        }

        val results = repo.getAll(
            status = status.takeUnless { it == "all" },
            priority = priority?.takeUnless { it == "all" },
            limit = limit,
        )

        return buildJsonObject {
            put("success", true)
            put("action", "list")
            put("status_filter", status)
            put("total_stored", repo.count())
            put("returned_count", results.size)
            put("reminders", results.toJsonArray())
        }
    }

    // ----------------------------------------------------------------
    // Search
    // ----------------------------------------------------------------

    suspend fun executeSearchReminders(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val query = jsonStringArg(args, "query")
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: return error("'query' is required and cannot be blank.")

        val status = if (args.containsKey("status")) {
            jsonStringArg(args, "status")
                ?: return error("'status' must be a non-empty string.")
        } else {
            null
        }
        val limit = if (args.containsKey("limit")) {
            extractIntArg(args, "limit") ?: return error("'limit' must be an integer.")
        } else {
            10
        }

        if (status != null && status != "all" && status !in validStatuses) {
            return error(
                "Invalid status. Allowed values: ${validStatuses.joinToString()}, all."
            )
        }

        if (limit !in 1..50) {
            return error("'limit' must be between 1 and 50.")
        }

        val results = repo.search(
            query = query,
            status = status?.takeUnless { it == "all" },
            limit = limit,
        )

        return buildJsonObject {
            put("success", true)
            put("action", "search")
            put("query", query)
            put("count", results.size)
            put("reminders", results.toJsonArray())
        }
    }

    // ----------------------------------------------------------------
    // Snooze
    // ----------------------------------------------------------------

    suspend fun executeSnoozeReminder(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val id = extractLongArg(args, "id")
            ?.takeIf { it > 0 }
            ?: return error("A valid positive reminder 'id' is required.")

        val until = extractLongArg(args, "snooze_until_ms")
            ?: return error("'snooze_until_ms' must be a valid Unix timestamp.")

        if (until <= System.currentTimeMillis()) {
            return error("'snooze_until_ms' must be in the future.")
        }

        val updated = repo.snooze(id, until)
            ?: return error("Reminder #$id was not found.")

        return success(
            action = "snoozed",
            message = "Reminder #$id snoozed successfully.",
            reminder = updated,
        )
    }

    // ----------------------------------------------------------------
    // Mark done
    // ----------------------------------------------------------------

    suspend fun executeMarkReminderDone(
        args: JsonObject,
        repo: ReminderRepository,
    ): JsonObject {
        val id = extractLongArg(args, "id")
            ?.takeIf { it > 0 }
            ?: return error("A valid positive reminder 'id' is required.")

        val updated = repo.markDone(id)
            ?: return error("Reminder #$id was not found.")

        val message = if (updated.status == ReminderStatus.DONE) {
            "Reminder #$id marked as done."
        } else {
            "Reminder #$id completed. Next occurrence: ${updated.nextTriggerMs}."
        }

        return success(
            action = "done",
            message = message,
            reminder = updated,
        )
    }

    // ----------------------------------------------------------------
    // Helpers
    // ----------------------------------------------------------------

    private fun error(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", message)
    }

    private fun success(
        action: String,
        message: String,
        reminder: ReminderItem,
    ): JsonObject = buildJsonObject {
        put("success", true)
        put("action", action)
        put("message", message)
        put("reminder", reminder.toJsonObject())
    }

    private fun extractLongArg(
        args: JsonObject,
        key: String,
    ): Long? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (primitive.isString && primitive.content.isBlank()) return null

        return primitive.longOrNull
            ?: primitive.content.trim().toLongOrNull()
    }

    private fun extractIntArg(
        args: JsonObject,
        key: String,
    ): Int? {
        val primitive = args[key] as? JsonPrimitive ?: return null
        if (primitive.isString && primitive.content.isBlank()) return null

        return primitive.intOrNull
            ?: primitive.content.trim().toIntOrNull()
    }

    private fun rawStringArg(args: JsonObject, key: String): String? {
        val value = args[key] as? JsonPrimitive ?: return null
        return value.content.takeIf { value.isString }
    }

    private fun List<ReminderItem>.toJsonArray(): JsonArray =
        buildJsonArray {
            forEach { add(it.toJsonObject()) }
        }

    private fun ReminderItem.toJsonObject(): JsonObject = buildJsonObject {
        put("id", id)
        put("uuid", uuid)
        put("title", title)
        put("description", description)
        put("trigger_at_ms", triggerAtMs)
        put("next_trigger_ms", nextTriggerMs)
        put("recurrence", recurrence.id)

        if (recurrence == RecurrenceType.CUSTOM) {
            put("recurrence_interval_minutes", recurrenceInterval)
        }

        put("status", status.id)
        put("priority", priority.id)

        put("tags", buildJsonArray {
            tags.forEach { add(JsonPrimitive(it)) }
        })

        if (snoozedUntilMs > 0) {
            put("snoozed_until_ms", snoozedUntilMs)
        }

        put("created_at_ms", createdAt)
        put("updated_at_ms", updatedAt)
    }
}