package com.naira.assistant.ai

import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.TextGenerationParams

/**
 * Internal sampling profile for every assistant request.
 *
 * These values are deliberately not user-facing: the assistant keeps one tuned profile so replies
 * stay focused and consistent without exposing knobs the user cannot meaningfully evaluate.
 *
 * Providers only receive the fields their API documents (see [TextGenerationParams]), so the same
 * profile is safe across Gemini, OpenRouter, Tokens BD, custom OpenAI-compatible endpoints, Claude
 * and the Responses API:
 *
 * - OpenRouter: temperature, top-p, top-k, frequency/presence/repetition penalties, seed
 * - Other OpenAI-compatible endpoints: temperature, top-p, frequency/presence penalties, seed
 * - Gemini (native): temperature, top-p, top-k, seed (penalties are rejected by thinking models)
 * - Claude: temperature, top-p, top-k while thinking is off
 * - Responses API providers: temperature, top-p
 * - Reasoning-only models (o-series, GPT-5, Kimi K2+) get none of the sampling fields
 */
internal object AssistantSampling {
    /** Answer randomness. 0.8 keeps wording natural without drifting off-topic. */
    const val TEMPERATURE = 0.80f

    /** Nucleus cutoff; paired with [TEMPERATURE] this trims the long tail of unlikely tokens. */
    const val TOP_P = 0.90f

    /** Top-k candidate window, sent only to providers that document top-k sampling. */
    const val TOP_K = 40

    /** Additive penalties that discourage repeating tokens already produced. */
    const val  FREQUENCY_PENALTY = 0.20f
    const val PRESENCE_PENALTY = 0.10f

    /** Multiplicative repetition penalty; a mild 1.05 avoids loops without flattening phrasing. */
    const val REPETITION_PENALTY = 1.05f

    /** Output budget for the visible answer, excluding chain-of-thought headroom. */
    const val ANSWER_MAX_TOKENS = 1_500

    /**
     * Headroom granted to models that reason on their own (reasoning level "auto"), whose thought
     * tokens are billed against the same output budget. Without it a thinking model can spend the
     * entire allowance on reasoning and return a truncated or empty answer.
     */
    const val AUTO_REASONING_HEADROOM_TOKENS = 8_000

    /** Hard ceiling so a deep reasoning budget can never produce an unbounded request. */
    const val MAX_OUTPUT_TOKENS = 16_000

    /**
     * Output budget for this request.
     *
     * A non-reasoning model gets exactly [answerTokens]. A reasoning model gets its documented
     * thinking budget on top, and the automatic mode gets a fixed headroom because its budget is
     * decided by the provider at request time.
     */
    fun maxOutputTokens(
        model: Model,
        reasoningLevel: ReasoningLevel,
        answerTokens: Int = ANSWER_MAX_TOKENS,
    ): Int {
        val reasons = ModelAbility.REASONING in model.abilities && reasoningLevel.isEnabled
        if (!reasons) return answerTokens
        val headroom = if (reasoningLevel.budgetTokens > 0) {
            reasoningLevel.budgetTokens
        } else {
            AUTO_REASONING_HEADROOM_TOKENS
        }
        return (answerTokens + headroom).coerceAtMost(MAX_OUTPUT_TOKENS)
    }

    /**
     * Builds the generation parameters for one assistant step.
     *
     * [seed] stays null ("auto") by default: a fixed seed would make the assistant repeat the same
     * wording for similar prompts, which reads as a broken reply.
     */
    fun params(
        model: Model,
        reasoningLevel: ReasoningLevel,
        answerTokens: Int = ANSWER_MAX_TOKENS,
        seed: Int? = null,
    ): TextGenerationParams = TextGenerationParams(
        model = model,
        temperature = TEMPERATURE,
        topP = TOP_P,
        topK = TOP_K,
        maxTokens = maxOutputTokens(model, reasoningLevel, answerTokens),
        frequencyPenalty = FREQUENCY_PENALTY,
        presencePenalty = PRESENCE_PENALTY,
        repetitionPenalty = REPETITION_PENALTY,
        seed = seed,
        reasoningLevel = reasoningLevel,
    )
}
