package com.naira.assistant.core.prompt.character

import com.naira.assistant.core.prompt.character.jervis.JervisPrompt
import com.naira.assistant.core.prompt.character.naira.NairaPrompt
import com.naira.assistant.core.prompt.character.util.Character
import com.naira.assistant.core.prompt.character.venom.VenomPrompt

/**
 * Developer-defined character presets.
 *
 * New characters are added here by writing a prompt object and placing its [Character] in
 * [presets]. There is no user-supplied assistant name: the active preset supplies the character's
 * identity, instructions and voice.
 */
object AssistantRegistry {

    val presets: List<Character> = listOf(
        NairaPrompt.character,
        VenomPrompt.character,
        JervisPrompt.character,
    )

    /** Resolves a preset by id, falling back to the default character (Naira). */
    fun byId(id: String): Character =
        presets.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
            ?: presets.first()
}
