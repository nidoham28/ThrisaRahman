package com.naira.assistant.ai

import com.naira.assistant.core.tools.ToolDefinition
import com.naira.assistant.domain.FunctionCall
import com.naira.assistant.tool.domain.toToolSpec

internal fun ToolDefinition.toAgentTool(
    executeTool: suspend (FunctionCall) -> AssistantToolResult,
): me.rerere.ai.core.Tool =
    toToolSpec().toAgentTool(parallelizable, executeTool)
