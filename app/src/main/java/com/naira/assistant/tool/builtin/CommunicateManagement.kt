package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import com.naira.assistant.tool.domain.universalToolDescription
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val COMMUNICATE_MANAGEMENT_TOOL_NAME = "communicate_management"

@Suppress("EnumEntryName")
@Serializable
enum class CommunicateAction {
    @SerialName("compose_email") compose_email,
    @SerialName("compose_message") compose_message,
    @SerialName("share_text") share_text,
    @SerialName("find_email_contact") find_email_contact,
}

@Serializable
data class CommunicateManagementArgs(
    @property:LLMDescription("Communication capability to run.")
    val action: CommunicateAction,
    @property:LLMDescription("Optional comma-separated contact names or email addresses for compose_email. Omit for manual recipient selection.")
    val to: String? = null,
    @property:LLMDescription("Optional email subject.")
    val subject: String? = null,
    @property:LLMDescription("Required message body for compose_email or compose_message.")
    val body: String? = null,
    @property:LLMDescription("Optional recipient number for compose_message. Omit when unknown so the user can choose.")
    val phone_number: String? = null,
    @property:LLMDescription("Optional Android Sharesheet title for share_text.")
    val title: String? = null,
    @property:LLMDescription("Text to pass to Android's Sharesheet for share_text.")
    val text: String? = null,
    @property:LLMDescription("Contact name or email address to search for with find_email_contact.")
    val query: String? = null,
)

fun communicateManagementToolBlueprint(): ToolBlueprint = toolBlueprint<CommunicateManagementArgs>(
    name = COMMUNICATE_MANAGEMENT_TOOL_NAME,
    description = universalToolDescription(
        purpose = "Finds saved email contacts, prepares email or text-message drafts, and opens Android's text share sheet.",
        trigger = "The user asks to look up an email contact, draft an email or text message, or share specific text.",
        notFor = "These actions do not send messages automatically. Never invent an email address or phone number; use `phone_control` to interact with a messaging app.",
        prerequisite = "Set `action` to `find_email_contact`, `compose_email`, `compose_message`, or `share_text`. Contact lookup requires `query`; drafts require `body`; sharing requires `text`.",
    ),
)
