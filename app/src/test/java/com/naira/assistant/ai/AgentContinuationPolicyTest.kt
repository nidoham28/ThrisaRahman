package com.naira.assistant.ai

import com.naira.assistant.domain.tool.name
import com.naira.assistant.domain.tool.description
import com.naira.assistant.tool.ToolRegistry
import com.naira.assistant.ai.AgentFinishReason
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
                continuationsUsed = MAX_AGENT_CONTINUATIONS,
                previousPartCount = 0,
                nextPartCount = 4,
            ),
        )
    }

    @Test
    fun `the continuation budget cannot starve a real task`() {
        // A runaway guard, not a tool limit: the budget must be far beyond any real request.
        assertTrue(MAX_AGENT_CONTINUATIONS >= 32)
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
    fun `tool descriptions do not use labeled guidance sections`() {
        val removedSections = listOf(
            "Purpose:",
            "Mandatory trigger:",
            "No guessing:",
            "Do not use (negative rule):",
            "Prerequisites:",
        )

        ToolRegistry.definitions.forEach { tool ->
            removedSections.forEach { section ->
                assertFalse(
                    "${tool.name} still uses the '$section' section.",
                    tool.description.contains(section),
                )
            }
        }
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
