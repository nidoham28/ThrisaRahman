package com.naira.assistant.core.prompt.character.util

data class Character(
    var name: String? = null,
    var gender: CharacterGender = CharacterGender.CUSTOM,
    var background: String = "",
    var knowledge: List<String> = emptyList(),
)
