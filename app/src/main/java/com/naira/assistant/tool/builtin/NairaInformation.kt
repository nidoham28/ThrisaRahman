package com.naira.assistant.tool.builtin

import com.naira.assistant.core.tools.executor.executeNairaDeveloperInfo
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty
import com.naira.assistant.tool.ManagedTool
import com.naira.assistant.tool.ToolManagement
import com.naira.assistant.tool.ToolResults
import com.naira.assistant.tool.managedTool

/** Public identity and developer information about Naira Assistant. */
object NairaInformation : ToolManagement() {

    override val tools: List<ManagedTool> = listOf(
        managedTool(
            name = "get_naira_info",
            description = "Returns public information about Naira Assistant's identity, purpose, capabilities, or developer. Use when the user asks who Naira is, what it is for or can do, or who developed it. Do not use for general technical support or disclose private internal details, source code, credentials, or secrets.",
            parameters = ToolParameters(
                properties = mapOf(
                    "topic" to ToolProperty(
                        type = "string",
                        description = "Public information topic.",
                        enum = listOf("about_naira", "developer", "purpose", "capabilities", "identity"),
                    ),
                ),
                required = listOf("topic"),
            ),
            execute = { args, _ ->
                ToolResults.fromJson(executeNairaDeveloperInfo(args))
            },
        ),
    )
}
