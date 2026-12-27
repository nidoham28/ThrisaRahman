package com.naira.assistant.ai

import com.naira.assistant.core.tools.skill.SkillCatalog
import com.naira.assistant.core.tools.skill.SkillDefinition
import com.naira.assistant.core.tools.skill.SkillStep
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.domain.tool.ToolProvider
import com.naira.assistant.domain.tool.parseToolArguments
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The two tools for searching and reading written procedural guidance.
 *
 * These are the **skill finder**:
 *
 * - `find_skills` / `get_skill` search *guidance*: playbooks and text knowledge authored by the
 *   developer or the user. They return prose — rules, ordered steps, pitfalls, house knowledge.
 * - App capabilities are declared directly to the model with their JSON schemas.
 *
 * Neither skill tool acts. Each concrete app tool still passes through the normal dispatcher,
 * which owns argument validation and permission gating.
 */
internal object SkillTools {

    const val FIND_SKILLS = "find_skills"
    const val GET_SKILL = "get_skill"

    /** Tool definitions advertised alongside the app's directly callable tools. */
    fun definitions(
        availableNames: Set<String>,
        resolvedRequest: ResolvedRequest? = null,
        /** Tool name → what to tell a user who asks for it while it is switched off. */
        unavailableToolGuidance: Map<String, String> = emptyMap(),
    ): List<ToolDefinition> = listOf(
        ToolDefinition(
            function = ToolFunction(
                name = FIND_SKILLS,
                description = "SKILL SEARCH (guidance, not capabilities). Fallback when no " +
                    "skill listed in <skills> fits: pass the user's goal and optional tags to " +
                    "get matching skill ids. Read a chosen id fully with get_skill before " +
                    "following it. Skip for greetings and ordinary chat.",
                parameters = ToolParameters(
                    properties = mapOf(
                        "query" to ToolProperty(
                            "string",
                            "The user's goal or topic in plain words. Describe the outcome, not a tool name.",
                        ),
                        "limit" to ToolProperty(
                            "integer",
                            "Top number of matching skill files to return. Omit for the default.",
                        ),
                        "tags" to ToolProperty(
                            type = "array",
                            description = "Optional discovery tags inferred from the request, such as \"image create\", \"phone control\", \"calendar\", or \"weather\".",
                            items = ToolProperty("string", "One discovery tag."),
                        ),
                    ),
                    required = listOf("query"),
                ),
            ),
        ),
        ToolDefinition(
            function = ToolFunction(
                name = GET_SKILL,
                description = "Read the full playbook for one skill id from <skills> or " +
                    "find_skills: selection rules, ordered steps with tool arguments, knowledge " +
                    "and pitfalls. Guidance only; call each named registered tool directly.",
                parameters = ToolParameters(
                    properties = mapOf(
                        "skill_id" to ToolProperty(
                            "string",
                            "Exact `id` from a find_skills result. Never invent an id.",
                        ),
                    ),
                    required = listOf("skill_id"),
                ),
            ),
        ),
    )

    fun provider(
        availableNames: Set<String>,
        resolvedRequest: ResolvedRequest? = null,
        unavailableToolGuidance: Map<String, String> = emptyMap(),
    ): ToolProvider = SkillToolProvider(
        availableNames = availableNames,
        resolvedRequest = resolvedRequest,
        unavailableToolGuidance = unavailableToolGuidance,
    )

    /**
     * Builds the `find_skills` response: matching skills as compact summaries.
     */
    fun findSkillsResult(
        query: String,
        limit: Int,
        tags: List<String> = emptyList(),
        availableTools: Set<String> = emptySet(),
        unavailableToolGuidance: Map<String, String> = emptyMap(),
    ): JsonObject {
        val matches = SkillCatalog.search(query, limit, tags, availableTools)
        val blocked = if (availableTools.isEmpty()) {
            emptyList()
        } else {
            SkillCatalog.search(query, limit, tags).filterNot { SkillCatalog.isRunnable(it, availableTools) }
        }
        return buildJsonObject {
            put("skills", JsonArray(matches.map { it.toSummaryEntry() }))
            if (blocked.isNotEmpty()) {
                put(
                    "unavailable",
                    blocked.joinToString("; ") { skill ->
                        "${skill.id} needs ${skill.requiredTools.joinToString(", ")}, " +
                            "which is not offered in this session"
                    },
                )
                blocked.firstNotNullOfOrNull { skill ->
                    skill.requiredTools.firstNotNullOfOrNull { unavailableToolGuidance[it] }
                }?.let { put("unavailable_guidance", it) }
            }
            if (matches.isEmpty()) {
                put(
                    "note",
                    if (blocked.isEmpty()) {
                        "No skill matched that goal. Either the request is ordinary conversation, " +
                            "or it needs an action rather than guidance: choose and call the matching " +
                            "registered tool directly."
                    } else {
                        "The matching skill cannot be followed here. Do not read it with get_skill " +
                            "or retry; tell the user it is unavailable and pass on unavailable_guidance."
                    },
                )
            }
        }
    }

    /**
     * Builds the `get_skill` response: the complete playbook for one skill.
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

    private class SkillToolProvider(
        private val availableNames: Set<String>,
        private val resolvedRequest: ResolvedRequest?,
        private val unavailableToolGuidance: Map<String, String>,
    ) : ToolProvider {
        private val cache = ConcurrentHashMap<String, JsonObject>()

        override fun definitions(): List<ToolDefinition> =
            SkillTools.definitions(availableNames, resolvedRequest, unavailableToolGuidance)

        override fun handles(name: String): Boolean = name == FIND_SKILLS || name == GET_SKILL

        override suspend fun executeOneShotResult(name: String, arguments: String): ToolExecutionResult {
            val args = parseToolArguments(arguments)
            return when (name) {
                FIND_SKILLS -> {
                    val rawQuery = args["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val limit = (args["limit"]?.jsonPrimitive?.intOrNull ?: SkillCatalog.DEFAULT_SEARCH_LIMIT)
                        .coerceAtLeast(1)
                    val tags = args["tags"]?.jsonArray.orEmpty()
                        .mapNotNull { it.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) }
                    val query = if (rawQuery.isBlank() ||
                        resolvedRequest?.message?.contains(rawQuery, ignoreCase = true) == true
                    ) {
                        listOfNotNull(
                            resolvedRequest?.searchQuery?.takeIf(String::isNotBlank),
                            rawQuery,
                        ).joinToString(" ").trim()
                    } else {
                        rawQuery
                    }
                    val cacheKey = "skill|$limit|${tags.sorted().joinToString("|")}|" +
                        query.lowercase(Locale.ROOT)
                    val result = cache[cacheKey]
                        ?: findSkillsResult(query, limit, tags, availableNames, unavailableToolGuidance)
                            .also { cache[cacheKey] = it }
                    ToolExecutionResult(text = result.toString(), response = result)
                }

                GET_SKILL -> {
                    val skillId = args["skill_id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val result = getSkillResult(skillId, availableNames)
                    ToolExecutionResult(text = result.toString(), response = result)
                }

                else -> ToolExecutionResult(text = "Unknown tool: $name", isError = true)
            }
        }
    }
}
