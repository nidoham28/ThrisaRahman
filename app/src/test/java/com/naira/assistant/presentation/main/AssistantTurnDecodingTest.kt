package com.naira.assistant.presentation.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTurnDecodingTest {

    @Test
    fun `keeps a single round payload unchanged`() {
        assertEquals(
            AssistantResponse("Done already.", "Happy"),
            decodeAssistantTurn("""{"response":"Done already.","mood":"happy"}""", isFinal = true),
        )
    }

    @Test
    fun `answers with the newest round when a turn spans several rounds`() {
        val raw = """{"response":"Looking that up.","mood":"Focused"}""" +
                """{"response":"I created the note.","mood":"Happy"}"""

        assertEquals(
            AssistantResponse("I created the note.", "Happy"),
            decodeAssistantTurn(raw, isFinal = true),
        )
    }

    @Test
    fun `ignores braces inside reply text while splitting rounds`() {
        val raw = """{"response":"Plan {a} is ready.","mood":"Calm"}""" +
                """{"response":"Both are finished.","mood":"Proud"}"""

        assertEquals(
            AssistantResponse("Both are finished.", "Proud"),
            decodeAssistantTurn(raw, isFinal = true),
        )
    }

    @Test
    fun `shows the streaming tail of the newest round`() {
        val raw = """{"response":"Looking that up.","mood":"Focused"}""" +
                """{"response":"I created the no"""

        val decoded = decodeAssistantTurn(raw, isFinal = false)

        assertEquals("I created the no", decoded?.response)
    }

    @Test
    fun `falls back to the last complete round when the newest is unreadable`() {
        val raw = """{"response":"I created the note.","mood":"Happy"}""" +
                """{"mood":"Happy"}"""

        assertEquals(
            AssistantResponse("I created the note.", "Happy"),
            decodeAssistantTurn(raw, isFinal = true),
        )
    }

    @Test
    fun `keeps plain text replies working`() {
        assertEquals(
            AssistantResponse("Just talking.", null),
            decodeAssistantTurn("Just talking.", isFinal = true),
        )
    }

    @Test
    fun `still rejects a final payload with no readable reply`() {
        val failure = runCatching { decodeAssistantTurn("""{"mood":"Happy"}""", isFinal = true) }

        assertTrue(failure.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `empty output decodes to nothing`() {
        assertNull(decodeAssistantTurn("", isFinal = false))
    }
}
