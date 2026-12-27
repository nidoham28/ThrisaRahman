package com.naira.assistant.domain.tool

import kotlinx.serialization.Serializable

@Serializable
data class ToolProperty(
    val type: String,
    val description: String,
    val items: ToolProperty? = null,
    val properties: Map<String, ToolProperty> = emptyMap(),
    val required: List<String> = emptyList(),
    val enum: List<String>? = null,
)
