package me.rerere.ai.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MessageRole {
    @SerialName("system")
    SYSTEM,

    @SerialName("user")
    USER,

    @SerialName("assistant")
    ASSISTANT,

    @SerialName("tool")
    TOOL,
    ;

    companion object {
        // Lenient role string matching: some proxies return empty strings or non-standard values, so return
        // null when nothing matches
        fun fromValueOrNull(value: String?): MessageRole? = entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}
