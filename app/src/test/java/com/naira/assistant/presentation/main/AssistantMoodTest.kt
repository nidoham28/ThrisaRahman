package com.naira.assistant.presentation.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantMoodTest {

    @Test
    fun `decodes the two-field response and normalizes mood casing`() {
        assertEquals(
            AssistantResponse("Hello, friend!", "Happy"),
            decodeAssistantResponse(
                """{"response":"Hello, friend!","mood":"happy"}""",
                isFinal = true,
            ),
        )
    }

    @Test
    fun `extracts partial response text for chat and voice while streaming`() {
        assertEquals(
            AssistantResponse("She said \"hi", null),
            decodeAssistantResponse(
                "{\"response\":\"She said \\\"hi",
                isFinal = false,
            ),
        )
        assertNull(decodeAssistantResponse("""{"res""", isFinal = false))
    }

    @Test
    fun `accepts plain text model output during and after streaming`() {
        assertEquals(
            AssistantResponse("Hello, friend!", null),
            decodeAssistantResponse("Hello, friend!", isFinal = false),
        )
        assertEquals(
            AssistantResponse("Hello, friend!", null),
            decodeAssistantResponse("Hello, friend!", isFinal = true),
        )
    }

    @Test
    fun `uses neutral when the mood is missing or unrecognized`() {
        listOf(
            """{"response":"Hi","mood":"NotARealMood"}""",
            """{"response":"Hi"}""",
        ).forEach { raw ->
            assertEquals(
                AssistantResponse("Hi", "Neutral"),
                decodeAssistantResponse(raw, isFinal = true),
            )
        }
    }

    @Test
    fun `decodes fenced json and ignores unrelated fields`() {
        assertEquals(
            AssistantResponse("Hello!", "Happy"),
            decodeAssistantResponse(
                "```json\n{\"response\":\"Hello!\",\"mood\":\"Happy\",\"extra\":\"ignored\"}\n```",
                isFinal = true,
            ),
        )
    }

    @Test
    fun `recovers a truncated final response payload`() {
        assertEquals(
            AssistantResponse("I created the website and opened it.", null),
            decodeAssistantResponse(
                """{"response":"I created the website and opened it.""",
                isFinal = true,
            ),
        )
    }

    @Test
    fun `recovers a final response with unescaped quotes or raw newlines`() {
        assertEquals(
            AssistantResponse(
                "Use <div class=\"hero\">\nthen open it",
                null,
            ),
            decodeAssistantResponse(
                "{\"response\":\"Use <div class=\"hero\">\nthen open it\",\"mood\":\"Happy\"}",
                isFinal = true,
            ),
        )
    }

    @Test
    fun `falls back to plain text for missing responses and non-string response values`() {
        listOf(
            """{"response":42,"mood":"Happy"}""",
            """{"mood":"Happy"}""",
        ).forEach { raw ->
            assertEquals(
                AssistantResponse(raw, null),
                decodeAssistantResponse(raw, isFinal = true),
            )
        }
    }

    @Test
    fun `session mood uses the most frequent label and latest mood breaks ties`() {
        assertEquals(
            "Sad",
            mostFrequentAssistantMood(listOf("Happy", "Sad", "Happy", "Sad")),
        )
        assertEquals("Calm", mostFrequentAssistantMood(listOf("Happy", "Calm")))
        assertNull(mostFrequentAssistantMood(emptyList()))
    }

    @Test
    fun `home mood captions contain two or three words`() {
        (assistantMoods + null).forEach { mood ->
            val words = assistantMoodCaption(mood).split(' ')
            assertTrue(words.size in 2..3)
        }
    }

    @Test
    fun `accepts the full companion emotion vocabulary`() {
        assistantMoods.forEach { mood ->
            assertEquals(
                AssistantResponse("A natural reply.", mood),
                decodeAssistantResponse(
                    """{"response":"A natural reply.","mood":"$mood"}""",
                    isFinal = true,
                ),
            )
        }
    }

    @Test
    fun `includes requested emotional and roleplay states`() {
        assertTrue(
            assistantMoods.containsAll(
                listOf("Jealous", "Unwell", "Naughty", "Pain", "Hungry", "Horrified"),
            ),
        )
    }

    @Test
    fun `mood catalog covers crying anger and every human feeling family`() {
        assertTrue(
            assistantMoods.containsAll(
                listOf(
                    "Crying", "Tearful", "Sobbing", "Sad", "Grieving", "Angry",
                    "Furious", "Resentful", "Seething", "Grumpy", "Sullen",
                ),
            ),
        )
        assertEquals(
            assistantMoods.size,
            assistantMoods.map(String::lowercase).distinct().size,
        )
    }

    @Test
    fun `every mood label has a short home caption`() {
        assistantMoods.forEach { mood ->
            val caption = assistantMoodCaption(mood)
            assertTrue("Missing caption for $mood", caption != "Feeling something")
            assertTrue("Caption too long for $mood", caption.split(' ').size <= 4)
        }
    }
}
