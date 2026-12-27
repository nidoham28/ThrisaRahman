package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val NAIRA_INFORMATION_TOOL_NAME = "naira_information"

@Suppress("EnumEntryName")
@Serializable
enum class NairaInformationAction {
    @SerialName("get_naira_info") get_naira_info,
}

@Suppress("EnumEntryName")
@Serializable
enum class NairaInformationTopic {
    @SerialName("about_naira") about_naira,
    @SerialName("developer") developer,
    @SerialName("purpose") purpose,
    @SerialName("capabilities") capabilities,
    @SerialName("identity") identity,
}

@Serializable
data class NairaInformationArgs(
    @property:LLMDescription("Naira information capability to run.")
    val action: NairaInformationAction,
    @property:LLMDescription("Public information topic.")
    val topic: NairaInformationTopic? = null,
)

fun nairaInformationToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = NAIRA_INFORMATION_TOOL_NAME,
        description = """
            - **Purpose:** Returns public information about Naira Assistant's identity, purpose, capabilities, or developer.
            - **Mandatory trigger:** The user asks who Naira is, what it is for or can do, or who developed it.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** Do not use for general technical support or disclose private/internal details, source code, credentials, or secrets.
            - **Prerequisites:** Set `action` to `get_naira_info` and select the matching `topic`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Naira information capability to run. One of: get_naira_info."),
                "topic" to ToolProperty("string", "Public information topic. One of: about_naira, developer, purpose, capabilities, identity."),
            ),
            required = listOf("action"),
        ),
    ),
)
