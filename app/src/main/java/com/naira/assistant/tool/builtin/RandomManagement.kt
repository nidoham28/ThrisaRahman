package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val RANDOM_MANAGEMENT_TOOL_NAME = "random_management"

@Suppress("EnumEntryName")
@Serializable
enum class RandomManagementAction {
    @SerialName("random_number") random_number,
    @SerialName("random_boolean") random_boolean,
    @SerialName("random_picture") random_picture,
}

@Serializable
data class RandomManagementArgs(
    @property:LLMDescription("Random capability to run.")
    val action: RandomManagementAction,
    @property:LLMDescription("Inclusive random-number lower bound; defaults to 1.")
    val min: Int? = null,
    @property:LLMDescription("Inclusive random-number upper bound; defaults to 100.")
    val max: Int? = null,
    @property:LLMDescription("The user's explicit true/false guess, if one was made.")
    val guess: Boolean? = null,
)

fun randomManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = RANDOM_MANAGEMENT_TOOL_NAME,
        description = """
            - **Purpose:** Generates a device-side random number or boolean, or selects a random photo from the device.
            - **Mandatory trigger:** The user requests a random number, coin flip or yes/no outcome, or a random photo from their library.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** Never invent a random outcome or describe a photo before the tool returns it. This does not generate or edit images.
            - **Prerequisites:** Set `action` to `random_number`, `random_boolean`, or `random_picture`. Photo/media permission is required only for `random_picture`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Random capability to run. One of: random_number, random_boolean, random_picture."),
                "min" to ToolProperty("integer", "Inclusive random-number lower bound; defaults to 1."),
                "max" to ToolProperty("integer", "Inclusive random-number upper bound; defaults to 100."),
                "guess" to ToolProperty("boolean", "The user's explicit true/false guess, if one was made."),
            ),
            required = listOf("action"),
        ),
    ),
)
