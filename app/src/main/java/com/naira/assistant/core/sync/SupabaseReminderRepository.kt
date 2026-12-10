package com.naira.assistant.core.sync

import android.content.Context
import com.naira.assistant.core.database.reminder.*
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseRestClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import java.util.UUID

class SupabaseReminderRepository private constructor(context: Context) : ReminderRepository {
    private val rest = SupabaseRestClient()
    private val auth = SupabaseAuthService(context)
    private val json = Json { ignoreUnknownKeys = true }
    private val _reminders = MutableStateFlow<List<ReminderItem>>(emptyList())

    override fun observeAll(): StateFlow<List<ReminderItem>> = _reminders.asStateFlow()

    suspend fun refresh(): Boolean = try {
        val uid = requireUserId()
        _reminders.value = fetchRows(uid).sortedBy(ReminderItem::nextTriggerMs)
        true
    } catch (cancellation: kotlinx.coroutines.CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        false
    }

    override suspend fun insert(
        title: String,
        description: String,
        triggerAtMs: Long,
        recurrence: RecurrenceType,
        recurrenceInterval: Int,
        priority: ReminderPriority,
        tags: List<String>,
        source: String,
    ): ReminderItem {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val uuid = UUID.randomUUID().toString()
        val item = ReminderItem(
            id = uuid.toReminderSupabaseId(),
            uuid = uuid,
            title = title.trim(),
            description = description.trim(),
            triggerAtMs = triggerAtMs,
            recurrence = recurrence,
            recurrenceInterval = recurrenceInterval.coerceAtLeast(0),
            status = ReminderStatus.ACTIVE,
            priority = priority,
            tags = tags.map(String::trim).filter(String::isNotBlank),
            snoozedUntilMs = 0,
            nextTriggerMs = triggerAtMs,
            createdAt = now,
            updatedAt = now,
            source = source,
        )
        rest.upsert("reminders", item.toRow(uid))
        refresh()
        return item
    }

    override suspend fun update(
        id: Long,
        title: String?,
        description: String?,
        triggerAtMs: Long?,
        recurrence: RecurrenceType?,
        recurrenceInterval: Int?,
        status: ReminderStatus?,
        priority: ReminderPriority?,
        tags: List<String>?,
        snoozedUntilMs: Long?,
    ): ReminderItem? {
        val uid = requireUserId()
        val existing = getById(id) ?: return null
        val updated = existing.copy(
            title = title?.trim() ?: existing.title,
            description = description ?: existing.description,
            triggerAtMs = triggerAtMs ?: existing.triggerAtMs,
            recurrence = recurrence ?: existing.recurrence,
            recurrenceInterval = recurrenceInterval?.coerceAtLeast(0) ?: existing.recurrenceInterval,
            status = status ?: existing.status,
            priority = priority ?: existing.priority,
            tags = tags?.map(String::trim)?.filter(String::isNotBlank) ?: existing.tags,
            snoozedUntilMs = snoozedUntilMs ?: existing.snoozedUntilMs,
            nextTriggerMs = triggerAtMs ?: existing.nextTriggerMs,
            updatedAt = System.currentTimeMillis(),
        )
        rest.patch("reminders", "user_id=eq.$uid&uuid=eq.${existing.uuid}", mapOf(
            "title" to updated.title,
            "description" to updated.description,
            "trigger_at_ms" to updated.triggerAtMs,
            "recurrence" to updated.recurrence.id,
            "recurrence_interval" to updated.recurrenceInterval,
            "status" to updated.status.id,
            "priority" to updated.priority.id,
            "tags" to updated.tags,
            "snoozed_until_ms" to updated.snoozedUntilMs,
            "next_trigger_ms" to updated.nextTriggerMs,
            "updated_at" to updated.updatedAt,
        ))
        refresh()
        return updated
    }

    override suspend fun delete(id: Long): Boolean {
        val uid = requireUserId()
        val item = getById(id) ?: return false
        rest.delete("reminders", "user_id=eq.$uid&uuid=eq.${item.uuid}")
        refresh()
        return true
    }

    override suspend fun markDone(id: Long): ReminderItem? =
        update(id, status = ReminderStatus.DONE)

    override suspend fun snooze(id: Long, until: Long): ReminderItem? =
        update(id, status = ReminderStatus.SNOOZED, snoozedUntilMs = until)

    override suspend fun cancel(id: Long): ReminderItem? =
        update(id, status = ReminderStatus.CANCELLED)

    override suspend fun getById(id: Long): ReminderItem? {
        ensureLoaded()
        return _reminders.value.firstOrNull { it.id == id }
            ?: auth.currentUser()?.uid?.let { fetchRows(it).firstOrNull { item -> item.id == id } }
    }

    override suspend fun getByUuid(uuid: String): ReminderItem? {
        ensureLoaded()
        return _reminders.value.firstOrNull { it.uuid == uuid }
    }

    override suspend fun getAll(status: String?, priority: String?, limit: Int): List<ReminderItem> {
        ensureLoaded()
        return _reminders.value.filter {
            (status.isNullOrBlank() || status == "all" || it.status.id == status) &&
                (priority.isNullOrBlank() || priority == "all" || it.priority.id == priority)
        }.take(limit.coerceIn(1, 200))
    }

    override suspend fun getUpcoming(fromMs: Long, toMs: Long, limit: Int): List<ReminderItem> {
        ensureLoaded()
        return _reminders.value.filter {
            it.status == ReminderStatus.ACTIVE &&
                it.nextTriggerMs >= fromMs && it.nextTriggerMs < toMs
        }.take(limit.coerceIn(1, 100))
    }

    override suspend fun search(query: String?, status: String?, limit: Int): List<ReminderItem> {
        ensureLoaded()
        val keyword = query?.trim()?.lowercase()?.takeIf(String::isNotBlank)
        val cleanStatus = status?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "all" }
        return _reminders.value
            .filter { cleanStatus == null || it.status.id == cleanStatus }
            .filter {
                keyword == null || it.title.lowercase().contains(keyword) ||
                    it.description.lowercase().contains(keyword) ||
                    it.tags.any { tag -> tag.lowercase().contains(keyword) }
            }.take(limit.coerceIn(1, 100))
    }

    override suspend fun count(): Long {
        ensureLoaded()
        return _reminders.value.size.toLong()
    }

    override suspend fun clearAll(): Int {
        val uid = auth.currentUser()?.uid ?: return 0
        val previous = _reminders.value.size
        rest.delete("reminders", "user_id=eq.$uid")
        _reminders.value = emptyList()
        return previous
    }

    private suspend fun ensureLoaded() {
        if (_reminders.value.isEmpty()) refresh()
    }

    private suspend fun fetchRows(uid: String): List<ReminderItem> {
        val text = rest.getJson("reminders?user_id=eq.$uid&select=*")
        return json.parseToJsonElement(text).jsonArray.mapNotNull {
            (it as? JsonObject)?.toReminderItem()
        }
    }

    private fun JsonObject.toReminderItem(): ReminderItem? {
        val uuid = string("uuid") ?: return null
        val title = string("title") ?: return null
        val triggerAt = long("trigger_at_ms") ?: return null
        val createdAt = long("created_at") ?: 0
        val updatedAt = long("updated_at") ?: createdAt
        return ReminderItem(
            id = long("compatibility_id") ?: uuid.toReminderSupabaseId(),
            uuid = uuid,
            title = title,
            description = string("description").orEmpty(),
            triggerAtMs = triggerAt,
            recurrence = RecurrenceType.fromId(string("recurrence")),
            recurrenceInterval = int("recurrence_interval") ?: 0,
            status = ReminderStatus.fromId(string("status")),
            priority = ReminderPriority.fromId(string("priority")),
            tags = (this["tags"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            }.orEmpty(),
            snoozedUntilMs = long("snoozed_until_ms") ?: 0,
            nextTriggerMs = long("next_trigger_ms") ?: triggerAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            source = string("source") ?: "ai_tool",
        )
    }

    private fun ReminderItem.toRow(uid: String): Map<String, Any?> = mapOf(
        "user_id" to uid,
        "uuid" to uuid,
        "compatibility_id" to id,
        "title" to title,
        "description" to description,
        "trigger_at_ms" to triggerAtMs,
        "recurrence" to recurrence.id,
        "recurrence_interval" to recurrenceInterval,
        "status" to status.id,
        "priority" to priority.id,
        "tags" to tags,
        "snoozed_until_ms" to snoozedUntilMs,
        "next_trigger_ms" to nextTriggerMs,
        "created_at" to createdAt,
        "updated_at" to updatedAt,
        "source" to source,
    )

    private fun requireUserId(): String =
        auth.currentUser()?.uid ?: error("Sign in to use your schedule.")

    companion object {
        @Volatile private var instance: SupabaseReminderRepository? = null
        fun getInstance(): SupabaseReminderRepository =
            instance ?: synchronized(this) {
                instance ?: SupabaseReminderRepository(
                    SupabaseAuthService.applicationContext
                        ?: throw IllegalStateException("Initialize Supabase before using reminders."),
                ).also { instance = it }
            }
    }
}

private fun String.toReminderSupabaseId(): Long =
    hashCode().toLong() and 0x7fff_ffff_ffff_ffffL

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
