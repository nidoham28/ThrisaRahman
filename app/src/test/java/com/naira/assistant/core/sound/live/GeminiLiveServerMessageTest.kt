package com.naira.assistant.core.sound.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveServerMessageTest {

    private fun parse(raw: String) = GeminiLiveProtocol.parseServerMessage(raw)

    @Test
    fun `setup complete is recognised`() {
        assertEquals(
            listOf(GeminiLiveEvent.SetupComplete),
            parse("""{"setupComplete":{}}"""),
        )
    }

    @Test
    fun `audio and transcriptions in one frame are all decoded`() {
        val events = parse(
            """
            {"serverContent":{
              "modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"QUJD"}}]},
              "outputTranscription":{"text":"Hello"},
              "inputTranscription":{"text":"Hi"},
              "turnComplete":true
            }}
            """.trimIndent(),
        )

        assertTrue(events.contains(GeminiLiveEvent.Audio("QUJD")))
        assertTrue(events.contains(GeminiLiveEvent.OutputTranscript("Hello")))
        assertTrue(events.contains(GeminiLiveEvent.InputTranscript("Hi")))
        assertTrue(events.contains(GeminiLiveEvent.TurnComplete))
    }

    @Test
    fun `non audio inline data is not treated as speech`() {
        val events = parse(
            """{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"image/png","data":"QUJD"}}]}}}""",
        )

        assertTrue(events.none { it is GeminiLiveEvent.Audio })
    }

    @Test
    fun `interruption and generation complete are reported`() {
        val events = parse(
            """{"serverContent":{"interrupted":true,"generationComplete":true}}""",
        )

        assertTrue(events.contains(GeminiLiveEvent.Interrupted))
        assertTrue(events.contains(GeminiLiveEvent.GenerationComplete))
    }

    @Test
    fun `function calls are decoded with their arguments`() {
        val events = parse(
            """
            {"toolCall":{"functionCalls":[
              {"id":"c1","name":"create_alarm","args":{"hour":7}}
            ]}}
            """.trimIndent(),
        )
        val call = events.filterIsInstance<GeminiLiveEvent.ToolCall>().single().calls.single()

        assertEquals("c1", call.id)
        assertEquals("create_alarm", call.name)
        assertEquals("7", call.args["hour"]?.toString()?.trim('"'))
    }

    @Test
    fun `a function call without a name is dropped instead of crashing`() {
        val events = parse("""{"toolCall":{"functionCalls":[{"id":"c1","args":{}}]}}""")

        assertTrue(events.none { it is GeminiLiveEvent.ToolCall })
    }

    @Test
    fun `go away reports the remaining time`() {
        val event = parse("""{"goAway":{"timeLeft":"12.5s"}}""").
            filterIsInstance<GeminiLiveEvent.GoAway>().single()

        assertEquals(12L, event.timeLeftSeconds)
    }

    @Test
    fun `malformed frames surface a failure instead of throwing`() {
        val events = parse("not json at all")

        assertEquals(1, events.size)
        assertTrue(events.single() is GeminiLiveEvent.Failure)
    }

    @Test
    fun `unknown metadata frames are ignored`() {
        assertTrue(parse("""{"usageMetadata":{"totalTokenCount":12}}""").isEmpty())
    }

    @Test
    fun `server error messages are surfaced`() {
        val failure = parse("""{"error":{"message":"quota exceeded"}}""")
            .filterIsInstance<GeminiLiveEvent.Failure>().single()

        assertEquals("quota exceeded", failure.message)
    }
}
