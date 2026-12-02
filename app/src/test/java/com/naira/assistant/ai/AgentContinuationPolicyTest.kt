package com.naira.assistant.ai

import com.naira.assistant.core.tools.ToolRegistry
import com.naira.assistant.core.tools.definition.universalToolDescription
import me.rerere.ai.agent.AgentFinishReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentContinuationPolicyTest {

    @Test
    fun `continues a round that only ran out of steps`() {
        assertTrue(
            shouldContinueAgentRun(
                reason = AgentFinishReason.StepLimitReached,
                continuationsUsed = 0,
                previousPartCount = 3,
                nextPartCount = 5,
            ),
        )
    }

    @Test
    fun `never continues a completed or paused round`() {
        val reasons = listOf(
            AgentFinishReason.Completed,
            AgentFinishReason.Paused,
            AgentFinishReason.AwaitingApproval(setOf("tool-call")),
        )

        reasons.forEach { reason ->
            assertFalse(
                "$reason must not be resumed automatically",
                shouldContinueAgentRun(
                    reason = reason,
                    continuationsUsed = 0,
                    previousPartCount = 0,
                    nextPartCount = 4,
                ),
            )
        }
    }

    @Test
    fun `stops resuming after the continuation budget`() {
        assertFalse(
            shouldContinueAgentRun(
                reason = AgentFinishReason.StepLimitReached,
                continuationsUsed = MAX_TEST_CONTINUATIONS,
                previousPartCount = 0,
                nextPartCount = 4,
            ),
        )
    }

    @Test
    fun `stops resuming when a round produced nothing new`() {
        assertFalse(
            shouldContinueAgentRun(
                reason = AgentFinishReason.StepLimitReached,
                continuationsUsed = 0,
                previousPartCount = 4,
                nextPartCount = 4,
            ),
        )
    }

    private companion object {
        /**
         * Mirrors the service's private bound. The exact number is an operational choice; the
         * contract under test is that resuming is finite.
         */
        const val MAX_TEST_CONTINUATIONS = 6
    }
}

class AgentHandoffWordingTest {

    @Test
    fun `tool guidance never hands remaining work to the user`() {
        val handOffPhrases = listOf(
            "ask the user to choose",
            "ask the user to finish",
            "ask the user to confirm",
            "ask the user to identify",
            "or ask the user to narrow",
        )

        ToolRegistry.definitions.forEach { tool ->
            handOffPhrases.forEach { phrase ->
                assertFalse(
                    "${tool.name} hands work back with '$phrase'",
                    tool.description.contains(phrase, ignoreCase = true),
                )
            }
        }
    }

    @Test
    fun `universal description keeps the no-guessing rule`() {
        val description = universalToolDescription(
            purpose = "Test purpose.",
            trigger = "Test trigger.",
            notFor = "Test negative rule.",
        )

        assertTrue(description.contains("**Purpose:**"))
        assertTrue(description.contains("**Mandatory trigger:**"))
        assertTrue(description.contains("**No guessing:**"))
        assertTrue(description.contains("**Do not use (negative rule):**"))
        assertTrue(description.contains("**Prerequisites:**"))
    }

    @Test
    fun `tool capability notice stays silent for capable models`() {
        assertEquals(
            "Base instructions",
            "Base instructions".withToolCapabilityNotice(supportsTools = true),
        )
    }

    @Test
    fun `request interpretation is appended and tells the model to act`() {
        val prompt = "Base instructions".withRequestInterpretation("turn the flashlight on")

        assertTrue(prompt.startsWith("Base instructions"))
        assertTrue(prompt.contains("<request_reading>"))
        assertTrue(prompt.contains("turn the flashlight on"))
        assertTrue(prompt.contains("Act on that reading"))
        assertTrue(prompt.contains("</request_reading>"))
    }

    @Test
    fun `blank interpretation leaves the prompt untouched`() {
        assertEquals(
            "Base instructions",
            "Base instructions".withRequestInterpretation("   "),
        )
    }
}
