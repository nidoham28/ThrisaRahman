package com.naira.assistant.domain.tool

import kotlinx.serialization.Serializable

@Serializable
data class ToolParameters(
    val properties: Map<String, ToolProperty> = emptyMap(),
    val required: List<String> = emptyList()
)
