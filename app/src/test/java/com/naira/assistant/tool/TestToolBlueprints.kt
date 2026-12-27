package com.naira.assistant.tool

import com.naira.assistant.domain.tool.ToolDefinition
import com.naira.assistant.domain.tool.ToolFunction
import com.naira.assistant.domain.tool.ToolParameters
import com.naira.assistant.domain.tool.ToolProperty

data class LookupArgs(
    val query: String,
)

fun lookupDefinition(
    name: String = "lookup",
    description: String = "Look up a value",
): ToolDefinition = ToolDefinition(
    function = ToolFunction(
        name = name,
        description = description,
        parameters = ToolParameters(
            properties = mapOf("query" to ToolProperty("string", "Query string")),
            required = listOf("query"),
        ),
    ),
)
