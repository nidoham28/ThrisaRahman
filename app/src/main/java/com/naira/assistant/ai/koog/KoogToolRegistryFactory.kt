package com.naira.assistant.ai.koog

import ai.koog.agents.core.tools.ToolRegistry as KoogToolRegistry
import com.naira.assistant.ai.AssistantToolResult
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.domain.ToolBlueprint

internal fun createKoogToolRegistry(
    blueprints: List<ToolBlueprint>,
    executeTool: suspend (FunctionCall) -> AssistantToolResult,
    allowSensitiveCommands: Boolean = false,
): KoogToolRegistry {
    val duplicateNames = blueprints.groupingBy(ToolBlueprint::name)
        .eachCount()
        .filterValues { it > 1 }
        .keys
    require(duplicateNames.isEmpty()) {
        "Koog tool names must be unique: ${duplicateNames.joinToString()}."
    }
    return KoogToolRegistry {
        tools(blueprints.map { blueprint -> blueprint.create(executeTool, allowSensitiveCommands) })
    }
}
