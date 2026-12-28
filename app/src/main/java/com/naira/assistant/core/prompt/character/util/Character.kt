package com.naira.assistant.core.prompt.character.util

/**
 * One selectable character preset.
 *
 * [instructions] is the character's own roleplay and personality prompt: who they are, how they
 * think, how they behave, how they speak and how they react. The universal engine guidelines in
 * [com.naira.assistant.core.prompt.Instructions] are combined with this text; character
 * instructions never contain engine, tool or output-contract rules.
 */
data class Character(
    val id: String = "custom",
    val name: String = "",
    val gender: CharacterGender = CharacterGender.CUSTOM,
    val summary: String = "",
    val instructions: String = "",
    val knowledge: List<String> = emptyList(),
)
