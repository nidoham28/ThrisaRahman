package com.naira.assistant.ai.koog

import ai.koog.agents.core.agent.AIAgent
import ai.koog.prompt.Prompt
import com.naira.assistant.ai.AssistantSampling
import com.naira.assistant.ai.RetryPolicy
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.withRetry
import kotlinx.serialization.json.JsonPrimitive

internal suspend fun runKoogSpecialist(
    setting: KoogChatSettings,
    model: Model,
    systemPrompt: String,
    taskPrompt: String,
    maxOutputTokens: Int,
): String {
    require(setting.apiKey.isNotBlank()) {
        "${setting.provider.displayName} API key must not be blank"
    }
    require(model.modelId.isNotBlank()) { "Model id must not be blank" }
    require(maxOutputTokens > 0) { "Maximum output tokens must be positive." }

    val client = createKoogClient(setting)
    val executor = KoogClientPromptExecutor(client, maxOutputTokens)
    val agent = AIAgent(
        promptExecutor = executor,
        systemPrompt = systemPrompt,
        llmModel = model.toKoogModel(setting),
    )
    return try {
        withRetry(RetryPolicy.NETWORK) {
            agent.run(taskPrompt)
        }
    } finally {
        agent.close()
        executor.close()
    }
}

internal fun Prompt.withOptionalOutputBudget(maxOutputTokens: Int?): Prompt =
    if (maxOutputTokens == null) this else withOutputBudget(maxOutputTokens)

internal fun Prompt.withOutputBudget(maxOutputTokens: Int): Prompt =
    copy(
        params = params.copy(
            temperature = AssistantSampling.TEMPERATURE.toDouble(),
            maxTokens = maxOutputTokens,
            additionalProperties = mapOf(
                "top_p" to JsonPrimitive(AssistantSampling.TOP_P),
            ),
        ),
    )
