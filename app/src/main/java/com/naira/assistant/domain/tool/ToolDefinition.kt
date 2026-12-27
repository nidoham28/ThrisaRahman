package com.naira.assistant.domain.tool

import kotlinx.serialization.Serializable

@Serializable
data class ToolDefinition(
    val function: ToolFunction
)
