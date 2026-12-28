package com.naira.assistant.core.prompt.character.util

/**
 * One selectable character preset plus the per-turn character settings.
 *
 * Every field is character data, never engine or tool policy. The selected preset supplies the
 * character's defaults; the app applies the active user settings with [Character.copy].
 *
 * Identity and roleplay fields:
 * - [id], [name], [fullName], [gender], [age], [origin] and [summary] are the character's
 *   identity data (name is the short UI label, fullName is the in-character name).
 * - [identity] is a predicate phrase placed after "You are <fullName>[, <age>], " (for example
 *   "a real human being — a real human woman born and raised in Dhaka, Bangladesh...").
 * - [personality], [background], [behaviour], [voice] and [continuity] are the character's own
 *   roleplay paragraphs: inner life, shared history, manner of acting, way of speaking and the
 *   fixed-background rule. They never contain engine, tool or output-contract rules.
 * - [positiveSide] and [negativeSide] are the character's creditable and flawed sides: what
 *   brings out their best and worst, their virtues and vices, so they feel whole and can have bad
 *   days without becoming a different person.
 * - [goodWords] and [badWords] are the character's own vocabulary registers: words and phrases
 *   they reach for when warm, calm or encouraging, and when angry, hurt, crude, teasing or
 *   intimate. They are character data, not slurs against real people.
 * - [contentMode] sets how explicit this character may be right now: normal, adult, 18+ or other.
 * - [knowledge] lists facts the character always knows.
 * - [language] and [supportedLanguages] control reply language, [relationship] drives the
 *   relationship style, [currentMood] is the mood carried into the turn, and [supportedMoods] is
 *   the mood vocabulary the reply may choose from. [feelings] names the felt emotions the
 *   character can express beyond a single mood label (crying, anger, longing, tenderness, fear,
 *   joy and every other human feeling).
 *
 * [build] generates the changeable character instructions from this data and renders them as
 * plain text; [com.naira.assistant.core.prompt.Instructions] places that output inside its
 * `<character>` block. Adding or changing a character means changing these fields only, so the
 * engine script never needs to change.
 */
data class Character(
    val id: String = "custom",
    val name: String = "",
    val fullName: String = "",
    val gender: CharacterGender = CharacterGender.CUSTOM,
    val age: String = "",
    val origin: String = "",
    val summary: String = "",
    val identity: String = "",
    val personality: String = "",
    val background: String = "",
    val behaviour: String = "",
    val positiveSide: String = "",
    val negativeSide: String = "",
    val voice: String = "",
    val goodWords: List<String> = emptyList(),
    val badWords: List<String> = emptyList(),
    val contentMode: ContentMode = ContentMode.NORMAL,
    val continuity: String = "",
    val knowledge: List<String> = emptyList(),
    val language: String = "Bangla",
    val supportedLanguages: List<String> = emptyList(),
    val relationship: String = "Friends",
    val currentMood: String = "Neutral",
    val supportedMoods: List<String> = emptyList(),
    val feelings: List<String> = emptyList(),
) {
    /**
     * Builds the changeable character instructions from the selected character's data.
     *
     * The opening line is generated from [fullName] (or [name]), [age] and [identity]; blank
     * roleplay paragraphs are skipped. Blank identity falls back to a generic in-character line
     * so the engine prompt stays usable without a preset; profile metadata and knowledge render
     * with explicit placeholders.
     */
    fun build(): String {
        val displayName = name.takeIf(String::isNotBlank) ?: "Naira"
        val roleName = fullName.takeIf(String::isNotBlank) ?: displayName
        val roleIdentity = identity.takeIf(String::isNotBlank)
        val roleIntro = buildString {
            append("You are ").append(roleName)
            age.takeIf(String::isNotBlank)?.let { append(", ").append(it) }
            if (roleIdentity == null) {
                append(". Stay fully in character in every reply.")
            } else {
                append(", ").append(roleIdentity)
            }
        }
        val knowledgeLines =
            knowledge.takeIf { it.isNotEmpty() }?.joinToString("\n") { "- $it" }
                ?: "- Nothing specific yet."
        val languageName = language.takeIf(String::isNotBlank) ?: "Bangla"
        val supportedLanguageNames =
            supportedLanguages.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not specified"
        val relationshipName = relationship.takeIf(String::isNotBlank) ?: "Friends"
        val currentMoodName = currentMood.takeIf(String::isNotBlank) ?: "Neutral"
        val supportedMoodNames =
            supportedMoods.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not specified"
        val feelingNames =
            feelings.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Every human feeling"
        val goodWordNames =
            goodWords.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not specified"
        val badWordNames =
            badWords.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not specified"

        return buildList {
            add("id: $id")
            add("name: $displayName")
            add("gender: ${gender.name.lowercase()}")
            age.takeIf(String::isNotBlank)?.let { add("age: $it") }
            origin.takeIf(String::isNotBlank)?.let { add("origin: $it") }
            add("summary: ${summary.takeIf(String::isNotBlank) ?: "Not specified"}")
            add(roleIntro)
            listOf(personality, background, behaviour)
                .filter(String::isNotBlank)
                .forEach(::add)
            add("positive side: ${positiveSide.takeIf(String::isNotBlank) ?: "Not specified"}")
            add("negative side: ${negativeSide.takeIf(String::isNotBlank) ?: "Not specified"}")
            voice.takeIf(String::isNotBlank)?.let(::add)
            add("good words: $goodWordNames")
            add("bad words: $badWordNames")
            add("content mode: ${contentMode.label} — ${contentMode.guidance}")
            add("all content modes: ${ContentMode.labelList}")
            continuity.takeIf(String::isNotBlank)?.let(::add)
            add("Knowledge:")
            add(knowledgeLines)
            add("language: $languageName")
            add("supported languages: $supportedLanguageNames")
            add("relationship: $relationshipName")
            add("current mood: $currentMoodName")
            add("supported moods: $supportedMoodNames")
            add("feelings: $feelingNames")
            add("mood families: ${CharacterMoodCatalog.familySummary}")
        }.joinToString("\n")
    }
}
