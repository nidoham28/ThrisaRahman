package com.naira.assistant.tool.builtin

import ai.koog.agents.longtermmemory.model.MemoryRecord
import com.naira.assistant.ai.memory.ConversationMemoryExtractor
import com.naira.assistant.ai.memory.StoredMemory
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Long-term memory tools: each memory capability is its own independent tool over the
 * device-local SQLite memory store, scoped to the signed-in user's namespace.
 */
object MemoryManagement : ToolManagement() {

    private val allowedRoles = setOf("user", "assistant")
    private const val MAX_CONTENT_CHARS = 300
    private const val DEFAULT_LIST_LIMIT = 20
    private const val DEFAULT_SEARCH_LIMIT = 10

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "create_memory",
            description = "Saves a concise, factual long-term memory about the user that should be recalled in future conversations. Use when the user explicitly asks to remember something. Duplicate memories are skipped automatically. Never store secrets, passwords, or temporary details.",
            parameters = ToolParameters(
                properties = mapOf(
                    "content" to ToolProperty("string", "Concise, self-contained fact to remember (up to 300 characters)."),
                ),
                required = listOf("content"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val content = ToolJson.stringValue(args, "content")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'content' is required.")
                if (content.length > MAX_CONTENT_CHARS) {
                    return@managedTool ToolResults.error("'content' cannot exceed $MAX_CONTENT_CHARS characters.")
                }
                val normalized = ConversationMemoryExtractor.normalizeContent(content)
                if (normalized.length < ConversationMemoryExtractor.MIN_CONTENT_CHARS) {
                    return@managedTool ToolResults.error("'content' is too short to remember.")
                }
                val recordId = ConversationMemoryExtractor.recordId("user", normalized)
                val record = MemoryRecord(
                    content = normalized,
                    id = recordId,
                    metadata = mapOf(
                        ConversationMemoryExtractor.METADATA_ROLE to "user",
                        ConversationMemoryExtractor.METADATA_TIMESTAMP to System.currentTimeMillis(),
                    ),
                )
                val ids = environment.memoryStorage.add(listOf(record), environment.memoryNamespace)
                ToolResults.fromJson(
                    buildJsonObject {
                        put("success", true)
                        put("created", ids.isNotEmpty())
                        if (ids.isNotEmpty()) {
                            put("record_id", ids.single())
                        } else {
                            put("note", "A matching memory already exists; nothing new was saved.")
                        }
                        put("content", normalized)
                    },
                )
            },
        ),
        managedTool(
            name = "read_memory",
            description = "Reads one saved long-term memory by its exact record_id. Use when the user asks to inspect a specific memory. Use an exact record_id returned by list_memories or search_memories.",
            parameters = ToolParameters(
                properties = mapOf("record_id" to ToolProperty("string", "Exact saved memory record id.")),
                required = listOf("record_id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val id = ToolJson.stringValue(args, "record_id")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'record_id' is required.")
                val record = environment.memoryStorage.get(listOf(id), environment.memoryNamespace)
                    .firstOrNull()
                    ?: return@managedTool ToolResults.error("Memory '$id' was not found.")
                ToolResults.fromJson(
                    buildJsonObject {
                        put("success", true)
                        put("record_id", id)
                        put("content", record.content)
                    },
                )
            },
        ),
        managedTool(
            name = "update_memory",
            description = "Replaces the content of one saved long-term memory by its exact record_id. Use when the user asks to correct or change a remembered detail. Provide the record_id and replacement content.",
            parameters = ToolParameters(
                properties = mapOf(
                    "record_id" to ToolProperty("string", "Exact saved memory record id."),
                    "content" to ToolProperty("string", "Replacement memory text (up to 300 characters)."),
                ),
                required = listOf("record_id", "content"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val id = ToolJson.stringValue(args, "record_id")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'record_id' is required.")
                val content = ToolJson.stringValue(args, "content")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'content' is required.")
                if (content.length > MAX_CONTENT_CHARS) {
                    return@managedTool ToolResults.error("'content' cannot exceed $MAX_CONTENT_CHARS characters.")
                }
                val normalized = ConversationMemoryExtractor.normalizeContent(content)
                if (normalized.length < ConversationMemoryExtractor.MIN_CONTENT_CHARS) {
                    return@managedTool ToolResults.error("'content' is too short to remember.")
                }
                val existing = environment.memoryStorage.get(listOf(id), environment.memoryNamespace)
                    .firstOrNull()
                    ?: return@managedTool ToolResults.error("Memory '$id' was not found.")
                val role = (existing.metadata[ConversationMemoryExtractor.METADATA_ROLE] as? String)
                    ?.takeIf { it in allowedRoles } ?: "user"
                val record = MemoryRecord(
                    content = normalized,
                    id = id,
                    metadata = mapOf(
                        ConversationMemoryExtractor.METADATA_ROLE to role,
                        ConversationMemoryExtractor.METADATA_TIMESTAMP to System.currentTimeMillis(),
                    ),
                )
                val updated = environment.memoryStorage.update(mapOf(id to record), environment.memoryNamespace)
                ToolResults.fromJson(
                    buildJsonObject {
                        put("success", updated.isNotEmpty())
                        put("record_id", id)
                        put("content", normalized)
                        if (updated.isEmpty()) {
                            put("error", "Memory '$id' could not be updated.")
                        }
                    },
                )
            },
        ),
        managedTool(
            name = "delete_memory",
            description = "Permanently deletes one saved long-term memory by its exact record_id. Use only when the user explicitly asks to forget that memory; use the exact record_id from memory results.",
            parameters = ToolParameters(
                properties = mapOf("record_id" to ToolProperty("string", "Exact saved memory record id.")),
                required = listOf("record_id"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val id = ToolJson.stringValue(args, "record_id")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'record_id' is required.")
                val deleted = environment.memoryStorage.delete(listOf(id), environment.memoryNamespace)
                if (deleted.isEmpty()) {
                    return@managedTool ToolResults.error("Memory '$id' was not found.")
                }
                ToolResults.fromJson(
                    buildJsonObject {
                        put("success", true)
                        put("record_id", id)
                        put("message", "Memory deleted.")
                    },
                )
            },
        ),
        managedTool(
            name = "list_memories",
            description = "Lists saved long-term memories with their record_ids, newest first. Use when the user wants to review what you remember about them.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Optional keyword filter."),
                    "limit" to ToolProperty("integer", "Maximum results (1-200; default 20)."),
                ),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val query = ToolJson.stringValue(args, "query")?.trim().orEmpty()
                val limit = if (args.containsKey("limit")) {
                    ToolJson.intValue(args, "limit")
                        ?: return@managedTool ToolResults.error("'limit' must be an integer.")
                } else {
                    DEFAULT_LIST_LIMIT
                }
                if (limit !in 1..200) return@managedTool ToolResults.error("'limit' must be between 1 and 200.")
                val memories = environment.memoryStorage.list(environment.memoryNamespace, query, limit)
                ToolResults.fromJson(memoriesJson(memories))
            },
        ),
        managedTool(
            name = "search_memories",
            description = "Searches saved long-term memories by keyword or phrase and returns the best matches. Use when the user asks what you remember about a topic.",
            parameters = ToolParameters(
                properties = mapOf(
                    "query" to ToolProperty("string", "Non-empty search phrase."),
                    "limit" to ToolProperty("integer", "Maximum results (1-50; default 10)."),
                ),
                required = listOf("query"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                val query = ToolJson.stringValue(args, "query")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'query' is required.")
                val limit = if (args.containsKey("limit")) {
                    ToolJson.intValue(args, "limit")
                        ?: return@managedTool ToolResults.error("'limit' must be an integer.")
                } else {
                    DEFAULT_SEARCH_LIMIT
                }
                if (limit !in 1..50) return@managedTool ToolResults.error("'limit' must be between 1 and 50.")
                val memories = environment.memoryStorage.list(environment.memoryNamespace, query, limit)
                ToolResults.fromJson(memoriesJson(memories))
            },
        ),
    )

    private fun memoriesJson(memories: List<StoredMemory>): JsonObject = buildJsonObject {
        put("success", true)
        put("count", memories.size)
        put(
            "memories",
            JsonArray(
                memories.map { memory ->
                    buildJsonObject {
                        put("record_id", memory.recordId)
                        put("content", memory.content)
                        put("role", memory.role)
                        put("updated_at_ms", memory.updatedAtMs)
                    }
                },
            ),
        )
    }
}
