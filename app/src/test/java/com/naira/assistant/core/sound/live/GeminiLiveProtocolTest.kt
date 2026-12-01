package com.naira.assistant.core.sound.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class GeminiLiveProtocolTest {

    private fun setup(config: GeminiLiveSessionConfig = defaultConfig()) =
        GeminiLiveProtocol.setupMessage(config).getValue("setup").jsonObject

    private fun defaultConfig(
        model: String = GeminiLiveSpec.DEFAULT_MODEL,
        voice: String? = "Aoede",
        instruction: String = "You are Naira.",
        functions: List<GeminiLiveFunctionDeclaration> = emptyList(),
    ) = GeminiLiveSessionConfig(
        model = model,
        voiceName = voice,
        systemInstruction = instruction,
        functions = functions,
    )

    @Test
    fun `endpoint authenticates with the api key as a query parameter`() {
        val endpoint = GeminiLiveProtocol.endpoint(" AIza-test_123 ")

        assertTrue(endpoint.startsWith(GeminiLiveSpec.WEBSOCKET_ENDPOINT))
        assertTrue(endpoint.endsWith("?key=AIza-test_123"))
    }

    @Test
    fun `endpoint rejects a blank api key instead of connecting unauthenticated`() {
        val failure = runCatching { GeminiLiveProtocol.endpoint("   ") }.exceptionOrNull()

        assertNotNull(failure)
    }

    @Test
    fun `setup requests audio responses and a prebuilt voice`() {
        val setup = setup()
        val generationConfig = setup.getValue("generationConfig").jsonObject

        assertEquals(
            listOf("AUDIO"),
            generationConfig.getValue("responseModalities").jsonArray
                .map { it.jsonPrimitive.content },
        )
        assertEquals(
            "Aoede",
            generationConfig.getValue("speechConfig").jsonObject
                .getValue("voiceConfig").jsonObject
                .getValue("prebuiltVoiceConfig").jsonObject
                .getValue("voiceName").jsonPrimitive.content,
        )
    }

    @Test
    fun `setup prefixes the model with models and falls back when blank`() {
        assertEquals("models/gemini-3.8-live", setup().getValue("model").jsonPrimitive.content)
        assertEquals(
            "models/${GeminiLiveSpec.DEFAULT_MODEL}",
            setup(defaultConfig(model = "  ")).getValue("model").jsonPrimitive.content,
        )
    }

    @Test
    fun `setup omits the voice block when no voice is configured`() {
        val generationConfig = setup(defaultConfig(voice = null))
            .getValue("generationConfig").jsonObject

        assertTrue(!generationConfig.containsKey("speechConfig"))
    }

    @Test
    fun `setup enables both transcriptions so the chat can follow the conversation`() {
        val setup = setup()

        assertTrue(setup.containsKey("inputAudioTranscription"))
        assertTrue(setup.containsKey("outputAudioTranscription"))
    }

    @Test
    fun `setup declares functions only when the model is given tools`() {
        assertTrue(!setup().containsKey("tools"))

        val function = GeminiLiveFunctionDeclaration(
            name = "create_alarm",
            description = "Create an alarm.",
            parameters = kotlinx.serialization.json.buildJsonObject {
                put("type", "object")
            },
        )
        val declarations = setup(defaultConfig(functions = listOf(function)))
            .getValue("tools").jsonArray[0].jsonObject
            .getValue("functionDeclarations").jsonArray

        assertEquals(1, declarations.size)
        assertEquals("create_alarm", declarations[0].jsonObject["name"]?.jsonPrimitive?.content)
    }

    @Test
    fun `audio input declares the 16 kHz pcm mime type`() {
        val realtimeInput = GeminiLiveProtocol.audioInputMessage("AAAA")
            .getValue("realtimeInput").jsonObject
        val audio = realtimeInput.getValue("audio").jsonObject

        assertEquals("audio/pcm;rate=16000", audio.getValue("mimeType").jsonPrimitive.content)
        assertEquals("AAAA", audio.getValue("data").jsonPrimitive.content)
    }

    @Test
    fun `tool response carries one entry per call with its payload`() {
        val message = GeminiLiveProtocol.toolResponseMessage(
            listOf(
                GeminiLiveFunctionResponse(
                    id = "call-1",
                    name = "create_alarm",
                    response = kotlinx.serialization.json.buildJsonObject { put("success", true) },
                ),
            ),
        )
        val responses = message.getValue("toolResponse").jsonObject
            .getValue("functionResponses").jsonArray

        assertEquals(1, responses.size)
        assertEquals("call-1", responses[0].jsonObject["id"]?.jsonPrimitive?.content)
        assertTrue(responses[0].jsonObject.containsKey("response"))
    }
}
