package com.naira.assistant.domain.tool

import kotlinx.serialization.Serializable

@Serializable
data class ToolFunction(
    val name: String,
    val description: String,
    val parameters: ToolParameters
)
