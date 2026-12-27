package com.naira.assistant.tool.builtin

import ai.koog.agents.core.tools.annotations.LLMDescription
import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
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

fun communicateManagementToolDefinition(): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = COMMUNICATE_MANAGEMENT_TOOL_NAME,
        description = """
            - **Purpose:** Finds saved email contacts, prepares email or text-message drafts, and opens Android's text share sheet.
            - **Mandatory trigger:** The user asks to look up an email contact, draft an email or text message, or share specific text.
            - **No guessing:** When this tool applies, answer only from its result; never infer missing data or claim success without confirmation.
            - **Do not use (negative rule):** These actions do not send messages automatically. Never invent an email address or phone number; use `phone_control` to interact with a messaging app.
            - **Prerequisites:** Set `action` to `find_email_contact`, `compose_email`, `compose_message`, or `share_text`. Contact lookup requires `query`; drafts require `body`; sharing requires `text`.
        """.trimIndent(),
        parameters = ToolParameters(
            properties = mapOf(
                "action" to ToolProperty("string", "Communication capability to run. One of: compose_email, compose_message, share_text, find_email_contact."),
                "to" to ToolProperty("string", "Optional comma-separated contact names or email addresses for compose_email. Omit for manual recipient selection."),
                "subject" to ToolProperty("string", "Optional email subject."),
                "body" to ToolProperty("string", "Required message body for compose_email or compose_message."),
                "phone_number" to ToolProperty("string", "Optional recipient number for compose_message. Omit when unknown so the user can choose."),
                "title" to ToolProperty("string", "Optional Android Sharesheet title for share_text."),
                "text" to ToolProperty("string", "Text to pass to Android's Sharesheet for share_text."),
                "query" to ToolProperty("string", "Contact name or email address to search for with find_email_contact."),
            ),
            required = listOf("action"),
        ),
    ),
)
