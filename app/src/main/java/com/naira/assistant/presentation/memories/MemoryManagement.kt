package com.naira.assistant.presentation.memories

import com.naira.assistant.core.tools.memory.MemoryManager
import com.naira.assistant.core.tools.memory.MemoryOffer
import com.naira.assistant.core.tools.memory.MemoryOperation
import com.naira.assistant.core.tools.memory.MemoryTools
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The independent tools for Naira's category-based Markdown memory library.
 *
 * - `memory_remember` extracts one or more categories and applies insert/update/remove/merge
 *   operations; the library starts empty, categories are created on demand, and a category that
 *   reaches its per-file limit spills into related numbered files (`preferences_2.md`, ...).
 * - `memory_list` returns every saved category file's name, compact description and usage
 *   against the per-file limits.
 * - `memory_read` reads one or more category bodies.
 * - `memory_write` creates a new file or replaces an existing file's body; `memory_edit`
 *   performs append, patch, rename or describe; `memory_delete` removes one saved file.
 *
 * Memory files are data, not capabilities: the model still calls the registered app tools
 * directly, and every call for path-based work happens behind the normal tool policy. All tools
 * are offered only while the Memories screen has "Remember conversations" switched on.
 */
object MemoryManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = MemoryTools.REMEMBER,
            description = "Remembers one or more facts by extracting the best-fit categories and applying insert, update, remove or merge to each. Use whenever the user asks to remember, correct or forget something. Categories start empty and are unlimited: reuse an existing category when it fits, otherwise name a new one (for example preferences, responses, profile, guidelines, schedule, projects, or a project name). Each file holds at most 4000 characters and 60 entries (400 per entry); when a category is full, insert into it anyway and the fact spills into a related numbered file (preferences_2.md, preferences_3.md, ...) created on demand. One fact may touch several categories, for example 'always reply in Bangla' fits preferences and responses. Never store secrets, passwords or one-off details.",
            parameters = ToolParameters(
                properties = mapOf(
                    "operations" to ToolProperty(
                        type = "array",
                        description = "One or more category changes to apply in order.",
                        items = ToolProperty(
                            type = "object",
                            description = "One change: the category, the action and the entry text.",
                            properties = mapOf(
                                "category" to ToolProperty(
                                    type = "string",
                                    description = "Category name such as preferences, responses, profile, schedule, projects or a project name; .md is added automatically.",
                                ),
                                "action" to ToolProperty(
                                    type = "string",
                                    description = "Change to apply to the category.",
                                    enum = listOf("insert", "update", "remove", "merge"),
                                ),
                                "content" to ToolProperty(
                                    type = "string",
                                    description = "Concise entry text to store (required for insert/update/merge).",
                                ),
                                "match" to ToolProperty(
                                    type = "string",
                                    description = "Existing entry text or fragment to locate for update, remove or merge; defaults to content.",
                                ),
                            ),
                            required = listOf("category", "action"),
                        ),
                    ),
                ),
                required = listOf("operations"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> MemoryOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> MemoryOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                MemoryOffer.unavailableGuidance(environment.appContext)
                    ?: "Memory is unavailable."
            },
            execute = { args, environment ->
                val rawOperations = args["operations"] as? JsonArray
                    ?: return@managedTool ToolResults.error("'operations' must be a non-empty array.")
                if (rawOperations.isEmpty()) {
                    return@managedTool ToolResults.error("'operations' must not be empty.")
                }
                val operations = mutableListOf<MemoryOperation>()
                for ((index, element) in rawOperations.withIndex()) {
                    val operation = element as? JsonObject
                        ?: return@managedTool ToolResults.error("operations[$index] must be an object.")
                    val category = ToolJson.stringValue(operation, "category")?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: return@managedTool ToolResults.error(
                            "operations[$index].category is required.",
                        )
                    val action = MemoryOperation.Action.fromWire(
                        ToolJson.stringValue(operation, "action"),
                    ) ?: return@managedTool ToolResults.error(
                        "operations[$index].action must be insert, update, remove, or merge.",
                    )
                    operations += MemoryOperation(
                        category = category,
                        action = action,
                        content = ToolJson.stringValue(operation, "content").orEmpty(),
                        match = ToolJson.stringValue(operation, "match").orEmpty(),
                    )
                }
                try {
                    val results = environment.memoryManager().remember(operations)
                    ToolResults.fromJson(
                        buildJsonObject {
                            put("type", MemoryTools.REMEMBER)
                            put("success", true)
                            put(
                                "results",
                                JsonArray(
                                    results.map { result ->
                                        buildJsonObject {
                                            put("category", result.category)
                                            put("file", result.fileName)
                                            put("action", result.action)
                                            put("outcome", result.outcome)
                                            put("changed", result.changed)
                                        }
                                    },
                                ),
                            )
                        },
                    )
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to remember memory.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to remember memory.")
                }
            },
        ),
        managedTool(
            name = MemoryTools.LIST,
            description = "Lists saved memory categories with their names, compact descriptions and usage against the per-file limits. Use when the prompt's memory block does not show a needed category or the user asks what you remember.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> MemoryOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> MemoryOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                MemoryOffer.unavailableGuidance(environment.appContext)
                    ?: "Memory is unavailable."
            },
            execute = { _, environment ->
                val files = environment.memoryManager().listFiles()
                ToolResults.fromJson(
                    buildJsonObject {
                        put("type", MemoryTools.LIST)
                        put(
                            "files",
                            JsonArray(
                                files.map { file ->
                                    buildJsonObject {
                                        put("name", file.name)
                                        put("description", file.description)
                                        put("characters", file.characters)
                                        put("entries", file.entries)
                                        put("full", file.full)
                                        put("usage", file.usage)
                                    }
                                },
                            ),
                        )
                    },
                )
            },
        ),
        managedTool(
            name = MemoryTools.READ,
            description = "Reads one or more saved memory category files by name. Use when the user asks what is saved in a category or you need the exact current text before editing it.",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "One memory category file name, for example preferences.md."),
                    "names" to ToolProperty(
                        type = "array",
                        description = "Multiple memory category file names to read together.",
                        items = ToolProperty("string", "A memory category file name."),
                    ),
                ),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> MemoryOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> MemoryOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                MemoryOffer.unavailableGuidance(environment.appContext)
                    ?: "Memory is unavailable."
            },
            execute = { args, environment ->
                val manager = environment.memoryManager()
                val names = (args["names"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf(String::isNotBlank) }
                    .orEmpty()
                try {
                    val text = when {
                        names.isNotEmpty() -> names.joinToString("\n\n") { fileName ->
                            "--- $fileName ---\n${manager.readFile(fileName)}"
                        }
                        !ToolJson.stringValue(args, "name").isNullOrBlank() ->
                            manager.readFile(ToolJson.stringValue(args, "name").orEmpty())
                        else -> return@managedTool ToolResults.error("Provide name or names.")
                    }
                    ToolResults.fromJson(
                        buildJsonObject {
                            put("type", MemoryTools.READ)
                            put("content", text)
                        },
                    )
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to read memory file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to read memory file.")
                }
            },
        ),
        managedTool(
            name = MemoryTools.WRITE,
            description = "Creates a new memory category file or replaces the body of an existing one. Use only for wholesale rewrites; prefer memory_remember for adding, updating, removing or merging entries. Category files start empty and are created on demand; name adds .md automatically. One file holds at most 4000 characters and 60 entries, so longer content belongs in several related files.",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "Memory category file name, for example preferences.md or project_naira.md."),
                    "content" to ToolProperty("string", "Complete Markdown body of the memory file."),
                    "description" to ToolProperty("string", "Optional compact catalog description; omit to keep the existing one."),
                ),
                required = listOf("name", "content"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> MemoryOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> MemoryOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                MemoryOffer.unavailableGuidance(environment.appContext)
                    ?: "Memory is unavailable."
            },
            execute = { args, environment ->
                val name = ToolJson.stringValue(args, "name")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'name' is required.")
                val content = ToolJson.stringValue(args, "content")
                    ?: return@managedTool ToolResults.error("'content' is required.")
                val description = ToolJson.stringValue(args, "description")
                try {
                    val result = environment.memoryManager().writeFile(name, content, description)
                    ToolResults.management(result)
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to write memory file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to write memory file.")
                }
            },
        ),
        managedTool(
            name = MemoryTools.EDIT,
            description = "Edits one saved memory category file in place. operation must be append, patch, rename, or describe: append adds text at the end, patch replaces one unique exact old_string with new_string, rename changes the file name, and describe changes or clears the catalog description. Read the file first.",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "The current memory category file name."),
                    "operation" to ToolProperty(
                        type = "string",
                        description = "Edit operation to perform.",
                        enum = listOf("append", "patch", "rename", "describe"),
                    ),
                    "text" to ToolProperty("string", "Text to add at the end for append."),
                    "old_string" to ToolProperty("string", "Exact non-empty unique text to replace for patch."),
                    "new_string" to ToolProperty("string", "Replacement text for patch. May be empty to delete the match."),
                    "new_name" to ToolProperty("string", "The target file name for rename."),
                    "description" to ToolProperty("string", "The new compact description for describe. May be empty to remove it."),
                ),
                required = listOf("name", "operation"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> MemoryOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> MemoryOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                MemoryOffer.unavailableGuidance(environment.appContext)
                    ?: "Memory is unavailable."
            },
            execute = { args, environment ->
                val fileName = ToolJson.stringValue(args, "name")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'name' is required.")
                val manager = environment.memoryManager()
                try {
                    when (ToolJson.stringValue(args, "operation").orEmpty().trim().lowercase()) {
                        "append" -> {
                            val text = ToolJson.stringValue(args, "text")
                                ?: return@managedTool ToolResults.error("append requires non-empty text.")
                            if (text.isEmpty()) {
                                return@managedTool ToolResults.error("append requires non-empty text.")
                            }
                            ToolResults.management(manager.appendFile(fileName, text))
                        }
                        "patch" -> {
                            val oldString = ToolJson.stringValue(args, "old_string").orEmpty()
                            if (oldString.isEmpty()) {
                                return@managedTool ToolResults.error("patch requires a non-empty old_string.")
                            }
                            val newString = ToolJson.stringValue(args, "new_string")
                            if (newString == null) {
                                return@managedTool ToolResults.error("patch requires new_string.")
                            }
                            ToolResults.management(
                                manager.editFile(
                                    name = fileName,
                                    oldString = oldString,
                                    newString = newString,
                                ),
                            )
                        }
                        "rename" -> {
                            val newName = ToolJson.stringValue(args, "new_name")?.trim()
                                ?.takeIf(String::isNotEmpty)
                                ?: return@managedTool ToolResults.error("rename requires a non-blank new_name.")
                            ToolResults.management(manager.editFile(name = fileName, newName = newName))
                        }
                        "describe" -> {
                            val description = ToolJson.stringValue(args, "description")
                                ?: return@managedTool ToolResults.error(
                                    "describe requires description. Retry with the new description; " +
                                        "an explicit empty string removes it.",
                                )
                            ToolResults.management(
                                manager.editFile(name = fileName, description = description),
                            )
                        }
                        else -> ToolResults.error(
                            "operation must be append, patch, rename, or describe.",
                        )
                    }
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to edit memory file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to edit memory file.")
                }
            },
        ),
        managedTool(
            name = MemoryTools.DELETE,
            description = "Deletes one saved memory category file by name. Use only when the user explicitly asks to forget that category.",
            parameters = ToolParameters(
                properties = mapOf("name" to ToolProperty("string", "The memory category file name to delete.")),
                required = listOf("name"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> MemoryOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> MemoryOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                MemoryOffer.unavailableGuidance(environment.appContext)
                    ?: "Memory is unavailable."
            },
            execute = { args, environment ->
                val name = ToolJson.stringValue(args, "name")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'name' is required.")
                try {
                    ToolResults.management(environment.memoryManager().deleteFile(name))
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to delete memory file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to delete memory file.")
                }
            },
        ),
    )

    /** The manager for the signed-in user's library, or the device scope while signed out. */
    private fun ToolEnvironment.memoryManager(): MemoryManager =
        MemoryManager(appContext, currentUserId)
}
