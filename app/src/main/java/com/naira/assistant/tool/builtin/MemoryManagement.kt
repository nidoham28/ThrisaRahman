package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.MemoryStore
import com.naira.assistant.util.asArrayOrNull
import com.naira.assistant.util.asNumberOrNull
import com.naira.assistant.util.asStringList
import com.naira.assistant.util.asStringOrNull
import com.naira.assistant.util.field

const val MEMORY_MANAGEMENT_TOOL_NAME = "memory_management"

private val memoryCategories = listOf(
    "profile",
    "preference",
    "fact",
    "work",
    "relationship",
    "goal",
    "health",
    "general",
)

fun createMemoryTool(store: MemoryStore): Tool = buildMemoryTool(store)

fun memoryManagementToolSpec(): ToolSpec = buildMemoryTool(null).let { tool ->
    ToolSpec(
        name = tool.name,
        description = tool.description,
        parameters = tool.parametersSchema,
    )
}

private fun buildMemoryTool(store: MemoryStore?): Tool = actionTool(
    name = MEMORY_MANAGEMENT_TOOL_NAME,
    description = """
        **Purpose:** Reads and manages persistent long-term user memories.
        **Mandatory trigger:** Use for explicit memory requests or when personal history is relevant.
        **No guessing:** Use exact IDs from memory results; do not infer which memory to change.
        **Do not use (negative rule):** Do not store sensitive or temporary information without explicit consent.
        **Prerequisites:** Use action `insert_memories`, `update_memories`, `remove_memories`, `merge_memories`, `read_memories`, `search_memories`, or `list_memories`; confirm destructive actions are explicitly requested.
    """.trimIndent(),
) {
    action(
        name = "read_memories",
        description = "Reads one saved memory by its numeric ID.",
        "id" to ToolSchema.integer("Existing memory ID."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asPositiveId()
            ?: return@action "Error: 'id' must be a positive memory ID."
        store?.read(id) ?: "Error: Memory storage is unavailable."
    }

    action(
        name = "insert_memories",
        description = "Saves a concise, factual memory with the user's authorization.",
        "content" to ToolSchema.string("A concise, self-contained fact.", values = emptyList()),
        "category" to ToolSchema.string(
            "Memory category; defaults to general.",
            values = memoryCategories,
        ),
        "importance" to ToolSchema.integer(
            "Importance from 1 to 5; defaults to 3.",
            minimum = 1,
            maximum = 5,
            default = 3,
        ),
        "tags" to ToolSchema.array(ToolSchema.string("A concise retrieval tag.")),
        required = listOf("content"),
    ) { args ->
        val content = args.field("content").asStringOrNull()?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'content' is required."
        val category = args.field("category").asStringOrNull() ?: "general"
        if (category !in memoryCategories) return@action "Error: Invalid memory category."
        val importance = args.field("importance").asIntegerOrNull() ?: 3
        if (importance !in 1..5) return@action "Error: 'importance' must be between 1 and 5."
        if (content.length > 2000) return@action "Error: 'content' cannot exceed 2000 characters."
        val tags = args.field("tags").asValidatedTags()
            ?: return@action "Error: 'tags' must be an array of up to 24 non-empty strings."
        store?.insert(content, category, importance, tags)
            ?: "Error: Memory storage is unavailable."
    }

    action(
        name = "list_memories",
        description = "Lists saved memories, optionally filtered by category.",
        "category" to ToolSchema.string("Optional category filter.", values = memoryCategories),
        "limit" to ToolSchema.integer(
            "Maximum results (1-100; default 20).",
            minimum = 1,
            maximum = 100,
            default = 20,
        ),
    ) { args ->
        val category = args.field("category").asStringOrNull()
        if (category != null && category !in memoryCategories) {
            return@action "Error: Invalid memory category."
        }
        val limit = args.field("limit").boundedLimit(default = 20, maximum = 100)
            ?: return@action "Error: 'limit' must be between 1 and 100."
        store?.list(category, limit) ?: "Error: Memory storage is unavailable."
    }

    action(
        name = "search_memories",
        description = "Searches saved memories by text, category, or tags.",
        "query" to ToolSchema.string("Optional short search phrase."),
        "category" to ToolSchema.string("Optional category filter.", values = memoryCategories),
        "tags" to ToolSchema.array(ToolSchema.string("A concise retrieval tag.")),
        "limit" to ToolSchema.integer(
            "Maximum results (1-50; default 10).",
            minimum = 1,
            maximum = 50,
            default = 10,
        ),
    ) { args ->
        val query = args.field("query").asStringOrNull()?.trim()?.takeIf(String::isNotEmpty)
        val category = args.field("category").asStringOrNull()
        if (category != null && category !in memoryCategories) {
            return@action "Error: Invalid memory category."
        }
        val rawTags = args.field("tags")
        val tags = rawTags.asOptionalValidatedTags()
        if (rawTags != null && tags == null) {
            return@action "Error: 'tags' must be an array of up to 24 non-empty strings."
        }
        val limit = args.field("limit").boundedLimit(default = 10, maximum = 50)
            ?: return@action "Error: 'limit' must be between 1 and 50."
        store?.search(query, category, tags, limit)
            ?: "Error: Memory storage is unavailable."
    }

    action(
        name = "update_memories",
        description = "Replaces the content of one saved memory by ID; optional metadata can also be updated.",
        "id" to ToolSchema.integer("Existing memory ID."),
        "content" to ToolSchema.string("Complete replacement memory text."),
        "category" to ToolSchema.string("Optional replacement category.", values = memoryCategories),
        "importance" to ToolSchema.integer(
            "Optional importance from 1 to 5.",
            minimum = 1,
            maximum = 5,
        ),
        "tags" to ToolSchema.array(ToolSchema.string("Replacement retrieval tag.")),
        required = listOf("id", "content"),
    ) { args ->
        val id = args.field("id").asPositiveId()
            ?: return@action "Error: 'id' must be a positive memory ID."
        val content = args.field("content").asStringOrNull()?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'content' is required."
        val category = args.field("category").asStringOrNull()
        if (category != null && category !in memoryCategories) {
            return@action "Error: Invalid memory category."
        }
        val importance = args.field("importance").asIntegerOrNull()
        if (importance != null && importance !in 1..5) {
            return@action "Error: 'importance' must be between 1 and 5."
        }
        if (content.length > 2000) return@action "Error: 'content' cannot exceed 2000 characters."
        val rawTags = args.field("tags")
        val tags = rawTags.asOptionalValidatedTags()
        if (rawTags != null && tags == null) {
            return@action "Error: 'tags' must be an array of up to 24 non-empty strings."
        }
        store?.update(id, content, category, importance, tags)
            ?: "Error: Memory storage is unavailable."
    }

    action(
        name = "remove_memories",
        description = "Permanently deletes one saved memory by ID; requires explicit user intent.",
        "id" to ToolSchema.integer("Existing memory ID."),
        "reason" to ToolSchema.string("Optional deletion reason."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asPositiveId()
            ?: return@action "Error: 'id' must be a positive memory ID."
        val reason = args.field("reason").asStringOrNull()
        if (reason != null && reason.length > 300) {
            return@action "Error: 'reason' cannot exceed 300 characters."
        }
        store?.remove(id, reason) ?: "Error: Memory storage is unavailable."
    }

    action(
        name = "merge_memories",
        description = "Atomically consolidates related memories into one record.",
        "memory_ids" to ToolSchema.array(ToolSchema.integer("Existing memory ID.")),
        "merged_content" to ToolSchema.string("Complete consolidated memory text."),
        "category" to ToolSchema.string("Optional consolidated category.", values = memoryCategories),
        "importance" to ToolSchema.integer(
            "Optional importance from 1 to 5.",
            minimum = 1,
            maximum = 5,
        ),
        "tags" to ToolSchema.array(ToolSchema.string("Consolidated retrieval tag.")),
        required = listOf("memory_ids", "merged_content"),
    ) { args ->
        val ids = args.field("memory_ids").asArrayOrNull()
            ?.map { it.asPositiveId() ?: return@action "Error: 'memory_ids' must contain positive IDs." }
            ?: return@action "Error: 'memory_ids' must be an array."
        if (ids.size !in 2..20 || ids.distinct().size != ids.size) {
            return@action "Error: 'memory_ids' must contain 2-20 distinct IDs."
        }
        val content = args.field("merged_content").asStringOrNull()?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return@action "Error: 'merged_content' is required."
        val category = args.field("category").asStringOrNull()
        if (category != null && category !in memoryCategories) {
            return@action "Error: Invalid memory category."
        }
        val importance = args.field("importance").asIntegerOrNull()
        if (importance != null && importance !in 1..5) {
            return@action "Error: 'importance' must be between 1 and 5."
        }
        if (content.length > 3000) {
            return@action "Error: 'merged_content' cannot exceed 3000 characters."
        }
        val rawTags = args.field("tags")
        val tags = rawTags.asOptionalValidatedTags()
        if (rawTags != null && tags == null) {
            return@action "Error: 'tags' must be an array of up to 24 non-empty strings."
        }
        store?.merge(ids, content, category, importance, tags)
            ?: "Error: Memory storage is unavailable."
    }
}

private fun com.naira.assistant.util.JsonValue?.asPositiveId(): String? =
    asIntegerLongOrNull()?.takeIf { it > 0 }?.toString()

private fun com.naira.assistant.util.JsonValue?.boundedLimit(default: Int, maximum: Int): Int? {
    if (this == null) return default
    return asIntegerOrNull()?.takeIf { it in 1..maximum }
}

private fun com.naira.assistant.util.JsonValue?.asOptionalValidatedTags(): List<String>? =
    this?.asValidatedTags()

private fun com.naira.assistant.util.JsonValue?.asIntegerOrNull(): Int? =
    asIntegerLongOrNull()
        ?.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }
        ?.toInt()

private fun com.naira.assistant.util.JsonValue?.asIntegerLongOrNull(): Long? =
    asNumberOrNull()
        ?.takeIf {
            it.isFinite() &&
                it % 1.0 == 0.0 &&
                it >= Long.MIN_VALUE.toDouble() &&
                it < Long.MAX_VALUE.toDouble()
        }
        ?.toLong()

private fun com.naira.assistant.util.JsonValue?.asValidatedTags(): List<String>? {
    if (this == null) return emptyList()
    val values = asArrayOrNull() ?: return null
    if (values.size > 24) return null
    val tags = asStringList()
    if (tags.size != values.size || tags.any { it.isBlank() || it.length > 50 }) return null
    if (tags.distinct().size != tags.size) return null
    return tags
}
