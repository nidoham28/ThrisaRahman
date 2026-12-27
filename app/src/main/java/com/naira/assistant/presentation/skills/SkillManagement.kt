package com.naira.assistant.presentation.skills

import com.naira.assistant.core.tools.skill.SkillOffer
import com.naira.assistant.core.tools.skill.SkillTools
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The independent tools for Naira's Markdown skill library, matching Agora's skill contract.
 *
 * - `skill_list` returns every saved skill's file name and compact description.
 * - `skill_read` reads one or more saved skill bodies on demand.
 * - `skill_create`, `skill_edit`, and `skill_delete` manage the saved files.
 *
 * Skill files are guidance, never executable capabilities: the model still calls the registered
 * app tools directly, so permissions and approval gates are unchanged. All five tools are offered
 * only while Settings → Skills has the library switched on and hide themselves otherwise.
 */
object SkillManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = SkillTools.LIST,
            description = "Lists saved skill Markdown files with their names and compact descriptions. Use when the catalog in the prompt does not show a needed skill or the user asks what skills are saved.",
            parameters = ToolParameters(),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> SkillOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> SkillOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                SkillOffer.unavailableGuidance(environment.appContext)
                    ?: "The skill library is unavailable."
            },
            execute = { _, environment ->
                val files = environment.skillManager().listFiles(environment.availableToolNames())
                ToolResults.fromJson(
                    buildJsonObject {
                        put("type", SkillTools.LIST)
                        put(
                            "files",
                            JsonArray(
                                files.map { file ->
                                    buildJsonObject {
                                        put("name", file.name)
                                        put("description", file.description)
                                    }
                                },
                            ),
                        )
                    },
                )
            },
        ),
        managedTool(
            name = SkillTools.READ,
            description = "Reads one or more saved skill Markdown files by name. Read a relevant skill before following its instructions.",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "One skill file name, for example use_local_terminal.md."),
                    "names" to ToolProperty(
                        type = "array",
                        description = "Multiple skill file names to read together.",
                        items = ToolProperty("string", "A skill file name."),
                    ),
                ),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> SkillOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> SkillOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                SkillOffer.unavailableGuidance(environment.appContext)
                    ?: "The skill library is unavailable."
            },
            execute = { args, environment ->
                val manager = environment.skillManager()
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
                            put("type", SkillTools.READ)
                            put("content", text)
                        },
                    ).copy(text = text)
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to read skill file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to read skill file.")
                }
            },
        ),
        managedTool(
            name = SkillTools.CREATE,
            description = "Creates a new saved Markdown skill file. Use when the user asks to save a reusable procedure, rule, or piece of guidance for future turns. The body is free-form Markdown instructions; the description is one short line shown in the skill catalog.",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "The skill file name; the .md suffix is added automatically."),
                    "content" to ToolProperty("string", "The complete Markdown instructions."),
                    "description" to ToolProperty("string", "A compact catalog description shown in the prompt."),
                ),
                required = listOf("name", "content"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> SkillOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> SkillOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                SkillOffer.unavailableGuidance(environment.appContext)
                    ?: "The skill library is unavailable."
            },
            execute = { args, environment ->
                val name = ToolJson.stringValue(args, "name")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'name' is required.")
                val content = ToolJson.stringValue(args, "content")
                    ?: return@managedTool ToolResults.error("'content' is required.")
                val description = ToolJson.stringValue(args, "description").orEmpty()
                try {
                    val result = environment.skillManager().createFile(name, content, description)
                    ToolResults.management(result)
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to create skill file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to create skill file.")
                }
            },
        ),
        managedTool(
            name = SkillTools.EDIT,
            description = "Edits one saved skill file. operation must be replace, patch, rename, or describe: replace swaps the whole Markdown body, patch replaces one unique exact old_string with new_string, rename changes the file name, and describe changes or clears the catalog description. Read the skill first.",
            parameters = ToolParameters(
                properties = mapOf(
                    "name" to ToolProperty("string", "The current skill file name."),
                    "operation" to ToolProperty(
                        type = "string",
                        description = "Edit operation to perform.",
                        enum = listOf("replace", "patch", "rename", "describe"),
                    ),
                    "content" to ToolProperty("string", "Complete replacement content for replace. May be empty to clear the file."),
                    "old_string" to ToolProperty("string", "Exact non-empty unique text to replace for patch."),
                    "new_string" to ToolProperty("string", "Replacement text for patch. May be empty to delete the match."),
                    "new_name" to ToolProperty("string", "The target file name for rename."),
                    "description" to ToolProperty("string", "The new compact description for describe. May be empty to remove it."),
                ),
                required = listOf("name", "operation"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> SkillOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> SkillOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                SkillOffer.unavailableGuidance(environment.appContext)
                    ?: "The skill library is unavailable."
            },
            execute = { args, environment ->
                val fileName = ToolJson.stringValue(args, "name")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'name' is required.")
                val manager = environment.skillManager()
                try {
                    when (ToolJson.stringValue(args, "operation").orEmpty().trim().lowercase()) {
                        "replace" -> {
                            val content = ToolJson.stringValue(args, "content")
                                ?: return@managedTool ToolResults.error(
                                    "replace requires content. Retry with the complete replacement " +
                                        "text; an explicit empty string clears the file.",
                                )
                            ToolResults.management(manager.editFile(name = fileName, content = content))
                        }
                        "patch" -> {
                            val oldString = ToolJson.stringValue(args, "old_string").orEmpty()
                            if (oldString.isEmpty()) {
                                return@managedTool ToolResults.error("patch requires a non-empty old_string.")
                            }
                            val newString = ToolJson.stringValue(args, "new_string")
                                ?: return@managedTool ToolResults.error(missingNewStringError(args.containsKey("content")))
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
                            "operation must be replace, patch, rename, or describe.",
                        )
                    }
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to edit skill file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to edit skill file.")
                }
            },
        ),
        managedTool(
            name = SkillTools.DELETE,
            description = "Deletes one saved skill Markdown file by name. Use only when the user explicitly asks to remove that skill.",
            parameters = ToolParameters(
                properties = mapOf("name" to ToolProperty("string", "The skill file name to delete.")),
                required = listOf("name"),
            ),
            settingsPermissionRequired = true,
            ioBound = true,
            isAvailable = { environment -> SkillOffer.isEnabled(environment.appContext) },
            unavailableGuidance = { environment -> SkillOffer.unavailableGuidance(environment.appContext) },
            unavailableExecutionMessage = { environment ->
                SkillOffer.unavailableGuidance(environment.appContext)
                    ?: "The skill library is unavailable."
            },
            execute = { args, environment ->
                val name = ToolJson.stringValue(args, "name")?.trim()?.takeIf(String::isNotEmpty)
                    ?: return@managedTool ToolResults.error("'name' is required.")
                try {
                    ToolResults.management(environment.skillManager().deleteFile(name))
                } catch (exception: IllegalArgumentException) {
                    ToolResults.error(exception.message ?: "Unable to delete skill file.")
                } catch (exception: IllegalStateException) {
                    ToolResults.error(exception.message ?: "Unable to delete skill file.")
                }
            },
        ),
    )

    private fun missingNewStringError(contentProvided: Boolean): String =
        "patch requires new_string" +
            if (contentProvided) "; content is only used by replace" else ""

    /** The manager for the signed-in user's library, or the device scope while signed out. */
    private fun ToolEnvironment.skillManager(): com.naira.assistant.core.tools.skill.SkillManager =
        com.naira.assistant.core.tools.skill.SkillManager(appContext, currentUserId)

    private fun ToolEnvironment.availableToolNames(): Set<String> =
        com.naira.assistant.tool.ToolManager.definitionsFor(appContext)
            .map { it.function.name }
            .toSet()
}
