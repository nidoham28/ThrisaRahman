package com.naira.assistant.ai

import com.naira.assistant.core.tools.skill.SkillCatalog
import com.naira.assistant.core.tools.skill.SkillDefinition
import com.naira.assistant.core.tools.skill.SkillStep
import com.naira.assistant.tool.domain.ToolSpec
import com.naira.assistant.tool.domain.toCustomJsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The two skill tools: the "how" layer above `discover_tools` / `execute_tool`.
 *
 * These are the **skill finder**. They are deliberately separate from the tool finder:
 *
 * - `find_skills` / `get_skill` search *guidance*: playbooks and text knowledge authored by the
 *   developer or the user. They return prose — rules, ordered steps, pitfalls, house knowledge.
 * - `discover_tools` searches *capabilities*: executable calls with JSON schemas.
 *
 * Neither finder can answer the other's question, which is why the model is never told one is a
 * substitute for the other: asking the tool finder "how should a refund be handled" returns
 * nothing useful, and asking the skill finder "what arguments does create_note take" does too.
 *
 * Neither tool acts. Every step still runs through `execute_tool`, which keeps argument
 * validation and permission gating in the one place that already enforces them.
 */
internal object SkillTools {

    const val FIND_SKILLS = "find_skills"
    const val GET_SKILL = "get_skill"

    /** Tool definitions advertised to the model alongside `discover_tools` / `execute_tool`. */
    fun definitions(): List<ToolSpec> {
        val findSchema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("query") {
                    put("type", "string")
                    put(
                        "description",
                        "The user's goal or topic in plain words, such as \"set an alarm for " +
                            "6am\", \"how should I word a refund email\", or \"my invoice " +
                            "rules\". Describe the outcome, not a tool name.",
                    )
                }
                putJsonObject("limit") {
                    put("type", "integer")
                    put(
                        "description",
                        "How many skills to return. Omit for the default; any value at or above " +
                            "the catalog size returns every skill. There is no upper limit.",
                    )
                    put("default", SkillCatalog.DEFAULT_SEARCH_LIMIT)
                    put("minimum", 1)
                }
            }
            putJsonArray("required") { add(JsonPrimitive("query")) }
        }
        val getSchema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("skill_id") {
                    put("type", "string")
                    put("description", "Exact `id` from a find_skills result. Never invent an id.")
                }
            }
            putJsonArray("required") { add(JsonPrimitive("skill_id")) }
        }
        return listOf(
            ToolSpec(
                name = FIND_SKILLS,
                description = "FIND SKILLS ONLY (guidance, not capabilities). Searches the " +
                    "playbooks and text knowledge written by the developer and the user, and " +
                    "returns a shortlist of skills. Call it when the request needs a procedure, " +
                    "a house rule, a tone, or a multi-step device task, then call get_skill for " +
                    "the chosen id. It does not return tools, schemas, or arguments: for those " +
                    "use discover_tools. Do not use for greetings or ordinary chat.",
                parameters = findSchema.toCustomJsonObject(),
            ),
            ToolSpec(
                name = GET_SKILL,
                description = "Read one skill in full by its exact id from find_skills: the " +
                    "selection rules, ordered steps with their tool arguments, free-form " +
                    "knowledge, pitfalls, and success criteria. Returns guidance only; run any " +
                    "step's tool through discover_tools and execute_tool.",
                parameters = getSchema.toCustomJsonObject(),
            ),
        )
    }

    /** Builds the `find_skills` response: matching skills as compact summaries. */
    fun findSkillsResult(query: String, limit: Int): JsonObject {
        val matches = SkillCatalog.search(query, limit)
        return buildJsonObject {
            put("skills", JsonArray(matches.map { it.toSummaryEntry() }))
            if (matches.isEmpty()) {
                put(
                    "note",
                    "No skill matched that goal. Either the request is ordinary conversation, " +
                        "or it needs a capability rather than guidance: use discover_tools for " +
                        "a tool and its schema.",
                )
            }
        }
    }

    /**
     * Builds the `get_skill` response: the complete playbook for one skill.
     *
     * Unknown ids return `found: false` plus the catalog ids, so a hallucinated id self-corrects
     * in one round instead of dead-ending the turn.
     */
    fun getSkillResult(skillId: String, availableTools: Set<String>): JsonObject {
        val skill = SkillCatalog.find(skillId)
            ?: return buildJsonObject {
                put("found", false)
                put("skill_id", skillId)
                put(
                    "error",
                    "Unknown skill id. Use an exact id from find_skills, or call find_skills " +
                        "again with the user's goal.",
                )
                put("available_skill_ids", JsonArray(SkillCatalog.all.map { JsonPrimitive(it.id) }))
            }
        return buildJsonObject {
            put("found", true)
            skill.toPlaybook(availableTools).forEach { (key, value) -> put(key, value) }
        }
    }

    /** Compact summary so a discovery round stays cheap even when many skills match. */
    private fun SkillDefinition.toSummaryEntry(): JsonObject = buildJsonObject {
        put("id", id)
        put("title", title)
        put("summary", summary)
        put("origin", origin.name.lowercase())
        put("steps", steps.size)
        if (requiredTools.isNotEmpty()) {
            put("tools", JsonArray(requiredTools.map(::JsonPrimitive)))
        }
    }

    /** Full knowledge document, with each step annotated by its tool's availability. */
    private fun SkillDefinition.toPlaybook(availableTools: Set<String>): JsonObject = buildJsonObject {
        put("id", id)
        put("title", title)
        put("summary", summary)
        put("origin", origin.name.lowercase())
        put("when_to_use", JsonArray(whenToUse.map(::JsonPrimitive)))
        put("when_not_to_use", JsonArray(whenNotToUse.map(::JsonPrimitive)))
        if (knowledge.isNotEmpty()) {
            put("knowledge", JsonArray(knowledge.map(::JsonPrimitive)))
        }
        put("pitfalls", JsonArray(pitfalls.map(::JsonPrimitive)))
        put("success_criteria", JsonArray(successCriteria.map(::JsonPrimitive)))
        if (steps.isNotEmpty()) {
            put(
                "steps",
                JsonArray(
                    steps.mapIndexed { position, step -> step.toStepEntry(position, availableTools) },
                ),
            )
        }
    }

    private fun SkillStep.toStepEntry(position: Int, availableTools: Set<String>): JsonObject {
        val state = SkillCatalog.stepState(tool, availableTools)
        return buildJsonObject {
            put("step", position + 1)
            put("tool", tool ?: "")
            put("instruction", instruction)
            if (arguments.isNotBlank()) put("arguments", arguments)
            put("optional", optional)
            put("available", state.available)
            put("permission_required", state.permissionRequired)
        }
    }
}
