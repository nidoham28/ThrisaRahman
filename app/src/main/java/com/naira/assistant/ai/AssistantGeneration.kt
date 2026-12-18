package com.naira.assistant.ai

import com.naira.assistant.ai.core.ReasoningLevel
import com.naira.assistant.ai.core.TokenUsage
import com.naira.assistant.ai.core.Tool
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.chat.UIMessage
import java.util.UUID

internal data class AssistantGenerationParams(
    val model: Model,
    val temperature: Float? = null,
    val topP: Float? = null,
    val topK: Int? = null,
    val maxTokens: Int? = null,
    val frequencyPenalty: Float? = null,
    val presencePenalty: Float? = null,
    val repetitionPenalty: Float? = null,
    val seed: Int? = null,
    val tools: List<Tool> = emptyList(),
    val reasoningLevel: ReasoningLevel = ReasoningLevel.OFF,
    val sessionId: String? = UUID.randomUUID().toString(),
)

internal data class AssistantGenerationResult(
    val id: String,
    val model: String,
    val message: UIMessage,
    val finishReason: String? = null,
    val usage: TokenUsage? = null,
)
