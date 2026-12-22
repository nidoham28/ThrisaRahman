package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.callback.MemoryStore
import com.naira.assistant.tool.domain.toolBlueprint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val MEMORY_MANAGEMENT_TOOL_NAME = "memory_management"

@Suppress("EnumEntryName")
@Serializable
enum class MemoryManagementAction {
    @SerialName("read_memories") read_memories,
    @SerialName("insert_memories") insert_memories,
    @SerialName("list_memories") list_memories,
    @SerialName("search_memories") search_memories,
    @SerialName("update_memories") update_memories,
    @SerialName("remove_memories") remove_memories,
    @SerialName("merge_memories") merge_memories,
}

@Suppress("EnumEntryName")
@Serializable
enum class MemoryCategoryValue {
    @SerialName("profile") profile,
    @SerialName("preference") preference,
    @SerialName("fact") fact,
    @SerialName("work") work,
    @SerialName("relationship") relationship,
    @SerialName("goal") goal,
    @SerialName("health") health,
    @SerialName("general") general,
}

@Serializable
data class MemoryManagementArgs(
    @property:LLMDescription("Memory capability to run.")
    val action: MemoryManagementAction,
    @property:LLMDescription("Existing memory ID.")
    val id: Long? = null,
    @property:LLMDescription("A concise, self-contained fact or complete replacement memory text.")
    val content: String? = null,
    @property:LLMDescription("Memory category; defaults to general.")
    val category: MemoryCategoryValue? = null,
    @property:LLMDescription("Importance from 1 to 5; defaults to 3.")
    val importance: Int? = null,
    @property:LLMDescription("A concise retrieval tag.")
    val tags: List<String>? = null,
    @property:LLMDescription("Optional short search phrase.")
    val query: String? = null,
    @property:LLMDescription("Optional deletion reason.")
    val reason: String? = null,
    @property:LLMDescription("Existing memory IDs to consolidate.")
    val memory_ids: List<Long>? = null,
    @property:LLMDescription("Complete consolidated memory text.")
    val merged_content: String? = null,
    @property:LLMDescription("Maximum results (1-100; default 20).")
    val limit: Int? = null,
)

fun memoryManagementToolBlueprint(): ToolBlueprint = toolBlueprint<MemoryManagementArgs>(
    name = MEMORY_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Reads and manages persistent long-term user memories.
        **Mandatory trigger:** Use for explicit memory requests or when personal history is relevant.
        **No guessing:** Use exact IDs from memory results; do not infer which memory to change.
        **Do not use (negative rule):** Do not store sensitive or temporary information without explicit consent.
        **Prerequisites:** Use action `insert_memories`, `update_memories`, `remove_memories`, `merge_memories`, `read_memories`, `search_memories`, or `list_memories`; confirm destructive actions are explicitly requested.
    """.trimIndent(),
)

internal suspend fun executeMemoryManagement(
    args: MemoryManagementArgs,
    store: MemoryStore?,
): String {
    val storage = store ?: return "Error: Memory storage is unavailable."
    return when (args.action) {
        MemoryManagementAction.read_memories -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive memory ID."
            storage.read(id.toString())
        }

        MemoryManagementAction.insert_memories -> {
            val content = args.content?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'content' is required."
            if (content.length > 2000) return "Error: 'content' cannot exceed 2000 characters."
            val category = args.category?.name ?: "general"
            val importance = args.importance ?: 3
            if (importance !in 1..5) return "Error: 'importance' must be between 1 and 5."
            val tags = validateTags(args.tags, max = 24, allowNull = false)
                ?: return "Error: 'tags' must be an array of up to 24 non-empty strings."
            storage.insert(content, category, importance, tags)
        }

        MemoryManagementAction.list_memories -> {
            val limit = args.limit ?: 20
            if (limit !in 1..100) return "Error: 'limit' must be between 1 and 100."
            storage.list(args.category?.name, limit)
        }

        MemoryManagementAction.search_memories -> {
            val limit = args.limit ?: 10
            if (limit !in 1..50) return "Error: 'limit' must be between 1 and 50."
            val tags = validateTags(args.tags, max = 24, allowNull = true)
                ?: return "Error: 'tags' must be an array of up to 24 non-empty strings."
            storage.search(
                query = args.query?.trim()?.takeIf(String::isNotEmpty),
                category = args.category?.name,
                tags = tags,
                limit = limit,
            )
        }

        MemoryManagementAction.update_memories -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive memory ID."
            val content = args.content?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'content' is required."
            if (content.length > 2000) return "Error: 'content' cannot exceed 2000 characters."
            val importance = args.importance
            if (importance != null && importance !in 1..5) {
                return "Error: 'importance' must be between 1 and 5."
            }
            val tags = validateTags(args.tags, max = 24, allowNull = true)
                ?: return "Error: 'tags' must be an array of up to 24 non-empty strings."
            storage.update(id.toString(), content, args.category?.name, importance, tags)
        }

        MemoryManagementAction.remove_memories -> {
            val id = args.id?.takeIf { it > 0 }
                ?: return "Error: 'id' must be a positive memory ID."
            val reason = args.reason
            if (reason != null && reason.length > 300) {
                return "Error: 'reason' cannot exceed 300 characters."
            }
            storage.remove(id.toString(), reason)
        }

        MemoryManagementAction.merge_memories -> {
            val ids = args.memory_ids
                ?: return "Error: 'memory_ids' must be an array."
            if (ids.any { it <= 0 }) {
                return "Error: 'memory_ids' must contain positive IDs."
            }
            if (ids.size !in 2..20 || ids.distinct().size != ids.size) {
                return "Error: 'memory_ids' must contain 2-20 distinct IDs."
            }
            val content = args.merged_content?.trim()?.takeIf(String::isNotEmpty)
                ?: return "Error: 'merged_content' is required."
            if (content.length > 3000) {
                return "Error: 'merged_content' cannot exceed 3000 characters."
            }
            val importance = args.importance
            if (importance != null && importance !in 1..5) {
                return "Error: 'importance' must be between 1 and 5."
            }
            val tags = validateTags(args.tags, max = 24, allowNull = true)
                ?: return "Error: 'tags' must be an array of up to 24 non-empty strings."
            storage.merge(
                ids = ids.map(Long::toString),
                mergedContent = content,
                category = args.category?.name,
                importance = importance,
                tags = tags,
            )
        }
    }
}

private fun validateTags(
    tags: List<String>?,
    max: Int,
    allowNull: Boolean,
): List<String>? {
    if (tags == null) return if (allowNull) null else emptyList()
    if (tags.size > max) return null
    if (tags.any { it.isBlank() || it.length > 50 }) return null
    if (tags.distinct().size != tags.size) return null
    return tags
}
