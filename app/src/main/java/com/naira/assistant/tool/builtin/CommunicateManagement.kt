package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeEmail
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeMessage
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeFindEmailContact
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeShareText
import com.naira.assistant.domain.tool.ToolExecutionResult
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ToolEnvironment
import com.naira.assistant.tool.ToolJson
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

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
    val action: CommunicateAction,
    val to: String? = null,
    val subject: String? = null,
    val body: String? = null,
    val phone_number: String? = null,
    val title: String? = null,
    val text: String? = null,
    val query: String? = null,
)

/** Email/text draft composer, contact lookup and share sheet. */
object CommunicateManagement : ToolManagement() {

    override val name: String = COMMUNICATE_MANAGEMENT_TOOL_NAME

    override val description: String =
        "Finds saved email contacts, prepares email or text-message drafts, and opens Android's text share sheet. Use when the user asks to look up an email contact, draft an email or text message, or share specific text. Set action to find_email_contact, compose_email, compose_message, or share_text; contact lookup requires query, drafts require body, and sharing requires text. These actions do not send messages automatically. Never invent an email address or phone number; use phone_control to interact with a messaging app."

    override val parameters: ToolParameters = ToolParameters(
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
    )

    override val settingsPermissionRequired: Boolean = true

    override suspend fun execute(args: JsonObject, environment: ToolEnvironment): ToolExecutionResult {
        val action = (args["action"] as? JsonPrimitive)?.contentOrNull
            ?: return ToolResults.fromJson(
                buildJsonObject {
                    put("success", false)
                    put("error", "A valid communication action is required.")
                },
            )
        val actionArgs = ToolJson.actionArgs(args)
        val context = environment.appContext
        val response = when (action) {
            "find_email_contact" -> executeFindEmailContact(
                actionArgs,
                environment.emailContacts,
                environment.currentUserId,
            )
            "compose_email" -> executeComposeEmail(
                actionArgs,
                context,
                environment.emailContacts.getContacts(environment.currentUserId),
            )
            "compose_message" -> executeComposeMessage(actionArgs, context)
            "share_text" -> executeShareText(actionArgs, context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown communication action '$action'.")
            }
        }
        return ToolResults.fromJson(response)
    }
}
