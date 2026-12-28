package com.naira.assistant.domain

import com.naira.assistant.core.prompt.character.AssistantRegistry
import com.naira.assistant.domain.settings.AssistantCharacter
import com.naira.assistant.domain.settings.AssistantVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantVoiceTest {
    @Test
    fun `assistant characters have distinct presets and voice names`() {
        val characters = AssistantCharacter.entries

        assertEquals(
            listOf("Naira", "Venom", "Jervis"),
            characters.map { it.displayName },
        )
        assertEquals(3, characters.map { it.voice.geminiVoiceName }.distinct().size)
        assertEquals(2, characters.map { it.gender }.distinct().size)
        assertTrue(characters.all { it.preset.instructions.isNotBlank() })
        assertTrue(characters.all { it.preset.summary.isNotBlank() })
        assertTrue(characters.all { it.preset.knowledge.isNotEmpty() })
    }

    @Test
    fun `registry presets are unique and cover every character`() {
        val presets = AssistantRegistry.presets

        assertEquals(presets.size, presets.map { it.id }.distinct().size)
        assertEquals(AssistantCharacter.entries.size, presets.size)
        AssistantCharacter.entries.forEach { character ->
            assertEquals(character.presetId, character.preset.id)
        }
    }

    @Test
    fun `character presets are individual and include roleplay identity`() {
        val naira = AssistantCharacter.NAIRA.preset
        val venom = AssistantCharacter.VENOM.preset
        val jervis = AssistantCharacter.JERVIS.preset

        assertTrue(naira.instructions.contains("real human"))
        assertTrue(jervis.instructions.contains("real human"))
        assertTrue(venom.instructions.contains("real monster"))
        assertEquals(3, setOf(naira.instructions, venom.instructions, jervis.instructions).size)
        assertTrue(naira.instructions.contains("Naira Rahman"))
        assertTrue(jervis.instructions.contains("Jervis"))
        assertTrue(venom.instructions.contains("Venom"))
    }

    @Test
    fun `character instructions carry no engine or output contract rules`() {
        AssistantRegistry.presets.forEach { preset ->
            assertFalse(preset.instructions.contains("<instructions>"))
            assertFalse(preset.instructions.contains("Return exactly one JSON object"))
            assertFalse(preset.instructions.contains("Never invent a tool"))
            assertFalse(preset.instructions.contains("<output>"))
            assertFalse(preset.instructions.contains("show_notification"))
        }
    }

    @Test
    fun `assistant character is resolved by saved display name`() {
        assertEquals(AssistantCharacter.NAIRA, AssistantCharacter.fromName("naira"))
        assertEquals(AssistantCharacter.NAIRA, AssistantCharacter.fromName("Assistant"))
        assertEquals(AssistantCharacter.NAIRA, AssistantCharacter.fromName("Thrisa"))
        assertEquals(AssistantCharacter.JERVIS, AssistantCharacter.fromName("Hridoy"))
        assertEquals(AssistantCharacter.JERVIS, AssistantCharacter.fromName("Raihan"))
        assertEquals(AssistantCharacter.JERVIS, AssistantCharacter.fromName("Jurvis"))
    }

    @Test
    fun `stored character values resolve case-insensitively`() {
        assertEquals(AssistantCharacter.NAIRA, AssistantCharacter.fromStorageValue("NAIRA"))
        assertEquals(AssistantCharacter.VENOM, AssistantCharacter.fromStorageValue("venom"))
        assertEquals(AssistantCharacter.JERVIS, AssistantCharacter.fromStorageValue("Jervis"))
        assertEquals(AssistantCharacter.NAIRA, AssistantCharacter.fromStorageValue("unknown"))
        assertEquals(AssistantCharacter.NAIRA, AssistantCharacter.fromStorageValue(null))
    }

    @Test
    fun `maps selected voice to Gemini TTS voice names`() {
        assertEquals("Leda", AssistantVoice.FEMALE.geminiVoiceName)
        assertEquals("Puck", AssistantVoice.MALE.geminiVoiceName)
    }

    @Test
    fun `Gemini voice choices match assistant gender`() {
        assertTrue(AssistantVoice.FEMALE.geminiVoiceNames.contains("Leda"))
        assertTrue(AssistantVoice.FEMALE.geminiVoiceNames.none { it in AssistantVoice.MALE.geminiVoiceNames })
        assertTrue(AssistantVoice.MALE.geminiVoiceNames.contains("Puck"))
    }

    @Test
    fun `defaults missing saved voice to female`() {
        assertEquals(AssistantVoice.FEMALE, AssistantVoice.fromStorageValue(null))
    }
}
