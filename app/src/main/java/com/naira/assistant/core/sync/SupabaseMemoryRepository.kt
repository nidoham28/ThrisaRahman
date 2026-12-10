package com.naira.assistant.core.sync

import android.content.Context
import com.naira.assistant.core.database.memory.MemoryItem
import com.naira.assistant.core.database.memory.MemoryRepository
import com.naira.assistant.core.database.memory.MemoryTagging
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseRestClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import java.util.UUID

class SupabaseMemoryRepository private constructor(
    private val context: Context,
) : MemoryRepository {
    private val rest = SupabaseRestClient()
    private val auth = SupabaseAuthService(context)
    private val json = Json { ignoreUnknownKeys = true }
    private val _memories = MutableStateFlow<List<MemoryItem>>(emptyList())

    override fun observeAll(): StateFlow<List<MemoryItem>> = _memories.asStateFlow()

    suspend fun refresh(): Boolean = try {
        val uid = requireUserId()
        val rows = fetchRows(uid)
        _memories.value = rows.sortedByDescending(MemoryItem::updatedAt)
        true
    } catch (cancellation: kotlinx.coroutines.CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        false
    }

    override suspend fun insert(
        content: String,
        category: String,
        importance: Int,
        tags: List<String>,
        source: String,
    ): MemoryItem {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val uuid = UUID.randomUUID().toString()
        val item = MemoryItem(
            id = uuid.toSupabaseId(),
            uuid = uuid,
            content = content.trim(),
            category = category.trim().lowercase().ifBlank { "general" },
            importance = importance.coerceIn(1, 5),
            tags = MemoryTagging.enrich(category, content, tags),
            createdAt = now,
            updatedAt = now,
            source = source,
        )
        rest.upsert("memories", item.toRow(uid))
        _memories.value = listOf(item) + _memories.value
        return item
    }

    override suspend fun update(
        id: Long,
        content: String,
        category: String?,
        importance: Int?,
        tags: List<String>?,
    ): MemoryItem? {
        val uid = requireUserId()
        val existing = getById(id) ?: return null
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            content = content.trim(),
            category = category?.trim()?.lowercase()?.ifBlank { existing.category } ?: existing.category,
            importance = importance?.coerceIn(1, 5) ?: existing.importance,
            tags = MemoryTagging.enrich(existing.category, content, tags ?: existing.tags),
            updatedAt = now,
        )
        rest.patch("memories", "user_id=eq.$uid&uuid=eq.${existing.uuid}", mapOf(
            "content" to updated.content,
            "category" to updated.category,
            "importance" to updated.importance,
            "tags" to updated.tags,
            "updated_at" to now,
        ))
        refresh()
        return updated
    }

    override suspend fun remove(id: Long): Boolean {
        val uid = requireUserId()
        val item = getById(id) ?: return false
        rest.delete("memories", "user_id=eq.$uid&uuid=eq.${item.uuid}")
        refresh()
        return true
    }

    override suspend fun merge(
        ids: List<Long>,
        mergedContent: String,
        category: String?,
        importance: Int?,
        tags: List<String>?,
    ): MemoryItem {
        val uid = requireUserId()
        val sources = ids.mapNotNull { getById(it) }.distinctBy { it.uuid }
        require(sources.isNotEmpty()) { "None of the specified memories found to merge: $ids" }
        val now = System.currentTimeMillis()
        val uuid = UUID.randomUUID().toString()
        val mergedCategory = category?.trim()?.lowercase()?.ifBlank { null }
            ?: sources.firstOrNull { it.category != "general" }?.category
            ?: "general"
        val merged = MemoryItem(
            id = uuid.toSupabaseId(),
            uuid = uuid,
            content = mergedContent.trim(),
            category = mergedCategory,
            importance = importance?.coerceIn(1, 5) ?: sources.maxOf { it.importance },
            tags = MemoryTagging.enrich(
                mergedCategory,
                mergedContent,
                tags ?: sources.flatMap { it.tags },
            ),
            createdAt = now,
            updatedAt = now,
            source = "ai_merge",
        )
        rest.upsert("memories", merged.toRow(uid))
        sources.forEach { rest.delete("memories", "user_id=eq.$uid&uuid=eq.${it.uuid}") }
        refresh()
        return merged
    }

    override suspend fun search(query: String?, category: String?, limit: Int, tags: List<String>?): List<MemoryItem> {
        ensureLoaded()
        val keyword = query?.trim()?.lowercase()?.takeIf(String::isNotBlank)
        val cleanCategory = category?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "all" }
        val cleanTags = tags.orEmpty().map(MemoryTagging::normalizeTag).filter(String::isNotBlank).distinct()
        val candidates = _memories.value.filter { cleanCategory == null || it.category == cleanCategory }
        if (keyword == null && cleanTags.isEmpty()) return candidates.take(limit.coerceIn(1, 100))
        return candidates.mapNotNull { memory ->
            val score = MemoryTagging.relevance(memory, keyword, cleanTags)
            if (score > 0) memory to score else null
        }.sortedWith(
            compareByDescending<Pair<MemoryItem, Int>> { it.second }
                .thenByDescending { it.first.importance }
                .thenByDescending { it.first.updatedAt },
        ).take(limit.coerceIn(1, 100)).map { it.first }
    }

    override suspend fun getById(id: Long): MemoryItem? {
        _memories.value.firstOrNull { it.id == id }?.let { return it }
        val uid = auth.currentUser()?.uid ?: return null
        return fetchRows(uid).firstOrNull { it.id == id }
    }

    override suspend fun getByUuid(uuid: String): MemoryItem? {
        _memories.value.firstOrNull { it.uuid == uuid }?.let { return it }
        val uid = auth.currentUser()?.uid ?: return null
        return fetchRows(uid).firstOrNull { it.uuid == uuid }
    }

    override suspend fun getAll(category: String?, limit: Int): List<MemoryItem> {
        ensureLoaded()
        return _memories.value
            .filter { category.isNullOrBlank() || category == "all" || it.category == category.lowercase() }
            .take(limit.coerceIn(1, 500))
    }

    override suspend fun count(): Long {
        ensureLoaded()
        return _memories.value.size.toLong()
    }

    override suspend fun clearAll(): Int {
        val uid = auth.currentUser()?.uid ?: return 0
        val previous = _memories.value.size
        rest.delete("memories", "user_id=eq.$uid")
        _memories.value = emptyList()
        return previous
    }

    private suspend fun ensureLoaded() {
        if (_memories.value.isEmpty()) refresh()
    }

    private suspend fun fetchRows(uid: String): List<MemoryItem> {
        val text = rest.getJson("memories?user_id=eq.$uid&select=*")
        return json.parseToJsonElement(text).jsonArray.mapNotNull {
            (it as? JsonObject)?.toMemoryItem()
        }
    }

    private fun JsonObject.toMemoryItem(): MemoryItem? {
        val uuid = string("uuid") ?: return null
        val content = string("content") ?: return null
        val numericId = long("compatibility_id") ?: uuid.toSupabaseId()
        return MemoryItem(
            id = numericId,
            uuid = uuid,
            content = content,
            category = string("category") ?: "general",
            importance = int("importance") ?: 3,
            tags = (this["tags"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            }.orEmpty(),
            createdAt = long("created_at") ?: 0,
            updatedAt = long("updated_at") ?: 0,
            source = string("source") ?: "ai_tool",
        )
    }

    private fun MemoryItem.toRow(uid: String): Map<String, Any?> = mapOf(
        "user_id" to uid,
        "uuid" to uuid,
        "compatibility_id" to id,
        "content" to content,
        "category" to category,
        "importance" to importance,
        "tags" to tags,
        "created_at" to createdAt,
        "updated_at" to updatedAt,
        "source" to source,
    )

    private fun requireUserId(): String =
        auth.currentUser()?.uid ?: error("Sign in to use your memories.")

    companion object {
        @Volatile private var instance: SupabaseMemoryRepository? = null

        fun getInstance(): SupabaseMemoryRepository =
            instance ?: synchronized(this) {
                instance ?: SupabaseMemoryRepository(
                    SupabaseAuthService.applicationContext
                        ?: throw IllegalStateException("Initialize Supabase before using memories."),
                ).also { instance = it }
            }
    }
}

private fun String.toSupabaseId(): Long {
    val hash = this.hashCode().toLong()
    return hash and 0x7fff_ffff_ffff_ffffL
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
