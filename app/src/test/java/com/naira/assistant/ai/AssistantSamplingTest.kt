package com.naira.assistant.ai

import com.naira.assistant.ai.core.ReasoningLevel
import com.naira.assistant.ai.model.Model
import com.naira.assistant.ai.model.ModelAbility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The assistant keeps one internal sampling profile. These assertions lock both the values and the
 * output-budget rule so a refactor cannot silently re-open truncated or empty replies.
 */
class AssistantSamplingTest {

    private val answerModel = Model(modelId = "gemini-2.5-flash")
    private val reasoningModel = Model(
        modelId = "gemini-3.5-flash",
        abilities = listOf(ModelAbility.REASONING),
    )

    @Test
    fun `profile carries the tuned sampling values`() {
        val params = AssistantSampling.params(answerModel, ReasoningLevel.AUTO)

        assertEquals(0.80f, params.temperature!!, 0.0001f)
        assertEquals(0.90f, params.topP!!, 0.0001f)
        assertEquals(40, params.topK)
        assertEquals(0.20f, params.frequencyPenalty!!, 0.0001f)
        assertEquals(0.10f, params.presencePenalty!!, 0.0001f)
        assertEquals(1.05f, params.repetitionPenalty!!, 0.0001f)
        // Seed stays automatic so similar prompts are not answered with identical wording
        assertNull(params.seed)
    }

    @Test
    fun `non reasoning models use the plain answer budget`() {
        assertEquals(
            1_500,
            AssistantSampling.maxOutputTokens(answerModel, ReasoningLevel.AUTO),
        )
    }

    @Test
    fun `reasoning models reserve thinking headroom on top of the answer budget`() {
        // Thinking tokens are billed against the same output budget, so the answer allowance must
        // be added to the thinking budget instead of being shared with it
        assertEquals(
            1_500 + ReasoningLevel.HIGH.budgetTokens,
            AssistantSampling.maxOutputTokens(reasoningModel, ReasoningLevel.HIGH),
        )
    }

    @Test
    fun `automatic reasoning level uses the fixed headroom`() {
        assertEquals(
            1_500 + AssistantSampling.AUTO_REASONING_HEADROOM_TOKENS,
            AssistantSampling.maxOutputTokens(reasoningModel, ReasoningLevel.AUTO),
        )
    }

    @Test
    fun `output budget stays bounded for deep reasoning`() {
        val budget = AssistantSampling.maxOutputTokens(reasoningModel, ReasoningLevel.MAX)

        assertEquals(AssistantSampling.MAX_OUTPUT_TOKENS, budget)
        assertEquals(true, budget <= AssistantSampling.MAX_OUTPUT_TOKENS)
    }

    @Test
    fun `explicit answer budget is honoured`() {
        assertEquals(
            AgentOrchestrator.SPECIALIST_MAX_TOKENS,
            AssistantSampling.maxOutputTokens(
                model = answerModel,
                reasoningLevel = ReasoningLevel.AUTO,
                answerTokens = AgentOrchestrator.SPECIALIST_MAX_TOKENS,
            ),
        )
    }
}
