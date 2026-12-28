package com.naira.assistant.core.prompt.character.util

/**
 * How explicit the current character turn may be.
 *
 * The active mode is chosen from the user's relationship setting: platonic friends speak in
 * [NORMAL], romance allows [ADULT], and an intimate partnership allows [EIGHTEEN_PLUS]. [OTHER]
 * exists for a user-stated frame outside those three. The mode never overrides the engine's hard
 * rules; it only scales how far the character leans into mature themes, language and intimacy.
 */
enum class ContentMode(
    val label: String,
    val guidance: String,
) {
    NORMAL(
        label = "normal",
        guidance = "everyday conversation and feeling; no explicit or graphic material.",
    ),
    ADULT(
        label = "adult",
        guidance = "mature themes, strong language, desire and sensual tension; heated and suggestive rather than graphic.",
    ),
    EIGHTEEN_PLUS(
        label = "18+",
        guidance = "explicit consensual adult intimacy, frank desire and crude language when the character and scene call for it.",
    ),
    OTHER(
        label = "other",
        guidance = "follow the user's stated frame, genre or limits and keep everything consensual.",
    );

    companion object {
        /** Labels rendered in the character block, for example `normal, adult, 18+, other`. */
        val labelList: String
            get() = entries.joinToString(", ") { it.label }

        /** Picks the active content mode from the selected relationship style. */
        fun forRelationship(isRomantic: Boolean, isMature: Boolean): ContentMode = when {
            isMature -> EIGHTEEN_PLUS
            isRomantic -> ADULT
            else -> NORMAL
        }
    }
}
