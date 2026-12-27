package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeEmail
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeComposeMessage
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeFindEmailContact
import com.naira.assistant.core.tools.executor.CommunicationToolExecutor.executeShareText
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool

/** Communication tools: email/text drafts, contact lookup, and the Android share sheet. */
object CommunicateManagement : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "compose_email",
            description = "Prepares an email draft in the device's mail app for the user to review and send. Use when the user asks to write or prepare an email. This never sends email automatically. Provide the message body; omit recipients when unknown so the user can choose.",
            parameters = ToolParameters(
                properties = mapOf(
                    "to" to ToolProperty("string", "Optional comma-separated contact names or email addresses. Omit for manual recipient selection."),
                    "subject" to ToolProperty("string", "Optional email subject."),
                    "body" to ToolProperty("string", "Complete email draft body."),
                ),
                required = listOf("body"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(
                    executeComposeEmail(
                        args,
                        environment.appContext,
                        environment.emailContacts.getContacts(environment.currentUserId),
                    ),
                )
            },
        ),
        managedTool(
            name = "compose_text_message",
            description = "Prepares an SMS/text message draft in the device's messaging app for the user to review and send. Use when the user asks to write or prepare a text message. This never sends the message automatically. Provide the body; omit an unknown phone number so the user can choose.",
            parameters = ToolParameters(
                properties = mapOf(
                    "phone_number" to ToolProperty("string", "Optional recipient number. Omit when unknown so the user can choose."),
                    "body" to ToolProperty("string", "Complete text message draft."),
                ),
                required = listOf("body"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(executeComposeMessage(args, environment.appContext))
            },
        ),
        managedTool(
            name = "share_text",
            description = "Opens Android's share sheet with the supplied text so the user can choose an app and recipient. Use when the user asks to share specific text. Nothing is sent automatically.",
            parameters = ToolParameters(
                properties = mapOf(
                    "title" to ToolProperty("string", "Optional share-sheet title."),
                    "text" to ToolProperty("string", "Text to share."),
                ),
                required = listOf("text"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(executeShareText(args, environment.appContext))
            },
        ),
        managedTool(
            name = "find_email_contact",
            description = "Searches saved email contacts by name or address and returns matching contact details. Use when the user wants an email contact's address or wants an email drafted to someone identified by name. Never guess an email address.",
            parameters = ToolParameters(
                properties = mapOf("query" to ToolProperty("string", "Contact name or email address to search for.")),
                required = listOf("query"),
            ),
            settingsPermissionRequired = true,
            execute = { args, environment ->
                ToolResults.fromJson(
                    executeFindEmailContact(
                        args,
                        environment.emailContacts,
                        environment.currentUserId,
                    ),
                )
            },
        ),
    )
}
