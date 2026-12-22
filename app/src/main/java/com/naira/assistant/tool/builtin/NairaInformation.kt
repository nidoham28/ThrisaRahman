package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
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

fun nairaInformationToolBlueprint(): ToolBlueprint = toolBlueprint<NairaInformationArgs>(
    name = NAIRA_INFORMATION_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Returns public information about Naira Assistant's identity, purpose, capabilities, or developer.",
        trigger = "The user asks who Naira is, what it is for or can do, or who developed it.",
        notFor = "Do not use for general technical support or disclose private/internal details, source code, credentials, or secrets.",
        prerequisite = "Set `action` to `get_naira_info` and select the matching `topic`.",
    ),
)
