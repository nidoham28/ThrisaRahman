package com.naira.assistant.tool.domain

import com.naira.assistant.core.tools.ToolDefinition
import kotlinx.serialization.json.JsonObject as KtJsonObject

fun ToolDefinition.toToolSpec(): ToolSpec = ToolSpec(
    name = name,
    description = description,
    parameters = parameters.toCustomJsonObject(),
)

fun ToolSpec.toLegacyToolDefinition(): ToolDefinition = ToolDefinition(
    name = name,
    description = description,
    parameters = parameters.toKotlinxJsonObject(),
)
