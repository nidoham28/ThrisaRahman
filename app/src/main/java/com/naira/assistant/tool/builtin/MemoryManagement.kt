package com.naira.assistant.tool.builtin

import com.naira.assistant.tool.domain.Tool
import com.naira.assistant.tool.domain.ToolSchema
import com.naira.assistant.tool.domain.actionTool
import com.naira.assistant.tool.domain.callback.MemoryStore
import com.naira.assistant.util.asIntOrNull
import com.naira.assistant.util.asStringOrNull
import com.naira.assistant.util.field

fun createMemoryTool(store: MemoryStore): Tool = actionTool(
    name = "memory_management",
    description = "Manages persistent long-term user and assistant memories.",
) {
    action(
        name = "read",
        description = "Reads the full content of a memory by its ID.",
        "id" to ToolSchema.string("Unique memory ID (used by read, write, update, remove)."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'id' must be a non-empty string."
        store.read(id)
    }

    action(
        name = "write",
        description = "Creates or overwrites a memory entry.",
        "id" to ToolSchema.string("Unique memory ID (e.g. 'profile/name')."),
        "content" to ToolSchema.string("Memory text to store (used by write, update)."),
        "tags" to ToolSchema.string("Optional comma-separated tags, e.g. 'preference,ui'."),
        required = listOf("id", "content"),
    ) { args ->
        val id = args.field("id").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'id' must be a non-empty string."
        val content = args.field("content").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'content' must be a non-empty string."
        val tags = args.field("tags").asStringOrNull()
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

        store.write(id, content, tags)
    }

    action(
        name = "list",
        description = "Lists stored memory IDs and short summaries.",
        "prefix" to ToolSchema.string("Optional ID prefix filter (used by list), e.g. 'profile/'."),
        "limit" to ToolSchema.integer("Max items to return (used by list, search; default 20)."),
    ) { args ->
        val prefix = args.field("prefix").asStringOrNull()?.takeIf { it.isNotBlank() }
        val limit = (args.field("limit").asIntOrNull() ?: 20).coerceIn(1, 100)
        store.list(prefix, limit)
    }

    action(
        name = "search",
        description = "Searches memories by keyword or phrase.",
        "query" to ToolSchema.string("Search keywords (used by search)."),
        "limit" to ToolSchema.integer("Max results to return (default 10)."),
        required = listOf("query"),
    ) { args ->
        val query = args.field("query").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'query' must be a non-empty string."
        val limit = (args.field("limit").asIntOrNull() ?: 10).coerceIn(1, 50)
        store.search(query, limit)
    }

    action(
        name = "update",
        description = "Updates the content or tags of an existing memory.",
        "id" to ToolSchema.string("Existing memory ID to update."),
        "content" to ToolSchema.string("Updated memory text."),
        "tags" to ToolSchema.string("Optional comma-separated replacement tags."),
        required = listOf("id", "content"),
    ) { args ->
        val id = args.field("id").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'id' must be a non-empty string."
        val content = args.field("content").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'content' must be a non-empty string."
        val tags = args.field("tags").asStringOrNull()
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }

        store.update(id, content, tags)
    }

    action(
        name = "remove",
        description = "Deletes a memory permanently by its ID.",
        "id" to ToolSchema.string("Memory ID to delete."),
        required = listOf("id"),
    ) { args ->
        val id = args.field("id").asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: return@action "Error: 'id' must be a non-empty string."
        store.remove(id)
    }
}