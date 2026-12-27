package com.naira.assistant.ai

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import com.naira.assistant.ai.core.MessageRole
import com.naira.assistant.ai.chat.UIMessage
import com.naira.assistant.ai.chat.UIMessagePart

const val DELEGATE_TOOL_NAME = "delegate_to_specialists"

enum class SpecialistRole(val displayName: String, val instruction: String) {
    PLANNER(
        "Planner",
        "Break the task into a small, ordered plan. Identify dependencies and important constraints."
    ),
    ANALYST(
        "Analyst",
        "Analyze the supplied context carefully. Separate supported facts from uncertainty."
    ),
    REVIEWER(
        "Reviewer",
        "Critically review the proposed approach. Find missing edge cases and safer alternatives."
    );

    companion object {
        fun fromWireName(value: String): SpecialistRole? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

enum class DelegationMode {
    PARALLEL,
    SEQUENTIAL;

    companion object {
        fun fromWireName(value: String): DelegationMode? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

data class SpecialistTask(
    val role: SpecialistRole,
    val task: String,
)

data class DelegationRequest(
    val mode: DelegationMode,
    val tasks: List<SpecialistTask>,
)

data class SpecialistOutcome(
    val role: SpecialistRole,
    val task: String,
    val result: String,
    val error: Boolean = false,
)

data class DelegationProgress(
    val role: SpecialistRole,
    val completed: Boolean,
    val error: Boolean = false,
)

@Suppress("EnumEntryName")
@Serializable
enum class DelegationModeWire {
    @SerialName("parallel") parallel,
    @SerialName("sequential") sequential,
}

@Suppress("EnumEntryName")
@Serializable
enum class SpecialistRoleWire {
    @SerialName("planner") planner,
    @SerialName("analyst") analyst,
    @SerialName("reviewer") reviewer,
}

@Serializable
data class SpecialistTaskArgs(
    @property:LLMDescription("Specialist role: planner, analyst, or reviewer.")
    val role: SpecialistRoleWire,
    @property:LLMDescription("Clear self-contained task for the specialist.")
    val task: String,
)

@Serializable
data class DelegateToSpecialistsArgs(
    @property:LLMDescription("parallel for independent tasks or sequential for dependent tasks.")
    val mode: DelegationModeWire,
    @property:LLMDescription("One to three specialist tasks.")
    val tasks: List<SpecialistTaskArgs>,
)

object AgentOrchestrator {
    const val MAX_SPECIALISTS = 3
    const val MAX_SPECIALISTS_PER_RUN = 3
    const val MAX_TASK_LENGTH = 1_000
    const val MAX_CONTEXT_LENGTH = 6_000
    const val MAX_RESULT_LENGTH = 3_000
    const val SPECIALIST_TIMEOUT_MILLIS = 45_000L
    const val SPECIALIST_MAX_STEPS = 2
    const val SPECIALIST_MAX_TOKENS = 800

    fun canReserveSpecialists(alreadyUsed: Int, requested: Int): Boolean =
        alreadyUsed >= 0 &&
            requested in 1..MAX_SPECIALISTS &&
            alreadyUsed + requested <= MAX_SPECIALISTS_PER_RUN

    fun toolDefinition(): ToolDefinition = ToolDefinition(
        function = ToolFunction(
            name = DELEGATE_TOOL_NAME,
            description = """
                - **Purpose:** Delegates bounded analysis tasks to specialists and combines their results.
                - **Mandatory trigger:** A complex request benefits from independent planner/analyst/reviewer input enough to justify extra model calls.
                - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
                - **Do not use (negative rule):** Do not use for simple questions or routine tool execution; specialists cannot use tools or delegate.
                - **Prerequisites:** Provide 1-3 clear tasks with supported roles; choose `parallel` for independent tasks and `sequential` for dependent tasks. Specialists receive only each task and recent text context.
            """.trimIndent(),
            parameters = ToolParameters(
                properties = mapOf(
                    "mode" to ToolProperty(
                        "string",
                        "parallel for independent tasks or sequential for dependent tasks. One of: parallel, sequential.",
                    ),
                    "tasks" to ToolProperty(
                        type = "array",
                        description = "One to three specialist tasks.",
                        items = ToolProperty(
                            type = "object",
                            description = "One specialist task.",
                            properties = mapOf(
                                "role" to ToolProperty(
                                    "string",
                                    "Specialist role. One of: planner, analyst, reviewer.",
                                ),
                                "task" to ToolProperty(
                                    "string",
                                    "Clear self-contained task for the specialist.",
                                ),
                            ),
                            required = listOf("role", "task"),
                        ),
                    ),
                ),
                required = listOf("mode", "tasks"),
            ),
        ),
    )

    fun parseRequest(args: JsonObject): DelegationRequest {
        val modeName = args["mode"]?.jsonPrimitive?.contentOrNull
            ?: error("Delegation mode is required.")
        val mode = DelegationMode.fromWireName(modeName)
            ?: error("Delegation mode must be 'parallel' or 'sequential'.")
        val taskValues = args["tasks"]?.jsonArray
            ?: error("Delegation tasks must be an array.")
        require(taskValues.isNotEmpty()) { "At least one specialist task is required." }
        require(taskValues.size <= MAX_SPECIALISTS) {
            "At most $MAX_SPECIALISTS specialist tasks are allowed per delegation."
        }

        val tasks = taskValues.mapIndexed { index, value ->
            val taskObject = value as? JsonObject
                ?: error("Specialist task ${index + 1} must be an object.")
            val roleName = taskObject["role"]?.jsonPrimitive?.contentOrNull
                ?: error("Specialist task ${index + 1} is missing its role.")
            val role = SpecialistRole.fromWireName(roleName)
                ?: error("Specialist task ${index + 1} has an unsupported role.")
            val task = taskObject["task"]?.jsonPrimitive?.contentOrNull?.trim()
                .orEmpty()
            require(task.isNotEmpty()) { "Specialist task ${index + 1} must not be blank." }
            require(task.length <= MAX_TASK_LENGTH) {
                "Specialist task ${index + 1} exceeds $MAX_TASK_LENGTH characters."
            }
            SpecialistTask(role, task)
        }
        return DelegationRequest(mode, tasks)
    }

    fun outcomesJson(outcomes: List<SpecialistOutcome>): JsonObject = buildJsonObject {
        putJsonArray("specialists") {
            outcomes.forEach { outcome ->
                add(
                    buildJsonObject {
                        put("role", outcome.role.displayName)
                        put("task", outcome.task)
                        put("result", outcome.result)
                        put("error", outcome.error)
                    }
                )
            }
        }
    }
}

fun specialistContext(messages: List<UIMessage>): String {
    val recentText = messages.asReversed()
        .filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
        .flatMap { message ->
            message.parts.filterIsInstance<UIMessagePart.Text>().map { it.text }
        }
        .joinToString("\n")
    return recentText.takeLast(MAX_CONTEXT_CHARS)
}

private const val MAX_CONTEXT_CHARS = 6_000
