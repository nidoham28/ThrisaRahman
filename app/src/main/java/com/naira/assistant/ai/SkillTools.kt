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
 * The two tools for searching and reading written procedural guidance.
 *
 * These are the **skill finder**:
 *
 * - `find_skills` / `get_skill` search *guidance*: playbooks and text knowledge authored by the
 *   developer or the user. They return prose — rules, ordered steps, pitfalls, house knowledge.
 * - App capabilities are declared directly to the model with their JSON schemas.
 *
 * The skill finder cannot provide app capabilities or tool schemas; those are declared directly
 * to the model. It only supplies written procedures and domain-specific guidance.
 *
 * Neither skill tool acts. Each concrete app tool still passes through the normal dispatcher,
 * which owns argument validation and permission gating.
 */
internal object SkillTools {

    const val FIND_SKILLS = "find_skills"
    const val GET_SKILL = "get_skill"

    /** Tool definitions advertised alongside the app's directly callable tools. */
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
                        "Top number of matching skill files to return. Omit for the default.",
                    )
                    put("default", SkillCatalog.DEFAULT_SEARCH_LIMIT)
                    put("minimum", 1)
                }
                putJsonObject("tags") {
                    put("type", "array")
                    put(
                        "description",
                        "Optional discovery tags inferred from the request, such as " +
                            "\"image create\", \"phone control\", \"calendar\", or \"weather\".",
                    )
                    putJsonObject("items") { put("type", "string") }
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
                description = "SKILL DISCOVERY (guidance, not capabilities). For every actionable " +
                    "user request, infer useful tags and return the top matching skill files. " +
                    "Then read the chosen skill fully with get_skill before calling any other tool. " +
                    "If no skill matches, continue directly with the required registered tools. " +
                    "Do not use for greetings or ordinary chat.",
                parameters = findSchema.toCustomJsonObject(),
            ),
            ToolSpec(
                name = GET_SKILL,
                description = "Read one skill in full by its exact id from find_skills: the " +
                    "selection rules, ordered steps with their tool arguments, free-form " +
                    "knowledge, pitfalls, and success criteria. Returns guidance only; call " +
                    "each named registered tool directly with the step's arguments.",
                parameters = getSchema.toCustomJsonObject(),
            ),
        )
    }

    /** Builds the `find_skills` response: matching skills as compact summaries. */
    fun findSkillsResult(query: String, limit: Int, tags: List<String> = emptyList()): JsonObject {
        val matches = SkillCatalog.search(query, limit, tags)
        return buildJsonObject {
            put("skills", JsonArray(matches.map { it.toSummaryEntry() }))
            if (matches.isEmpty()) {
                put(
                    "note",
                    "No skill matched that goal. Either the request is ordinary conversation, " +
                        "or it needs an action rather than guidance: choose and call the matching " +
                            "registered tool directly.",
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
        if (tags.isNotEmpty()) {
            put("tags", JsonArray(tags.map(::JsonPrimitive)))
        }
        if (tags.isNotEmpty()) {
            put("tags", JsonArray(tags.map(::JsonPrimitive)))
        }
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
