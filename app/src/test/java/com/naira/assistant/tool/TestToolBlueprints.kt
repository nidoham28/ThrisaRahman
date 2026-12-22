package com.naira.assistant.tool

import com.naira.assistant.tool.domain.ToolBlueprint
import com.naira.assistant.tool.domain.toolBlueprint
import kotlinx.serialization.Serializable

@Serializable
data class LookupArgs(
    val query: String,
)

fun lookupBlueprint(
    name: String = "lookup",
    description: String = "Look up a value",
): ToolBlueprint = toolBlueprint<LookupArgs>(
    name = name,
    description = description,
)
