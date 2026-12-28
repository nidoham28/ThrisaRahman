package com.naira.assistant.core.prompt.character.util

/**
 * The complete human mood and feeling vocabulary shared by the character presets and the reply
 * decoder.
 *
 * Moods are grouped by emotional family so the engine prompt can describe the full range while
 * the character block lists the exact labels a reply may emit. [all] starts with `Warm` and
 * `Caring` and keeps every label unique case-insensitively, so decoding a model's `mood` field is
 * deterministic.
 */
object CharacterMoodCatalog {

    data class Family(
        val name: String,
        val description: String,
        val moods: List<String>,
    )

    val families: List<Family> = listOf(
        Family(
            name = "warm and tender",
            description = "affection, closeness, care, loyalty, desire and tenderness",
            moods = listOf(
                "Warm", "Caring", "Affectionate", "Loving", "Tender", "Fond", "Kind",
                "Compassionate", "Empathetic", "Encouraging", "Protective", "Possessive",
                "Romantic", "Passionate", "Sensual", "Desirous", "Infatuated", "Flirty",
                "Admiring", "Loved", "Trusting", "Secure",
            ),
        ),
        Family(
            name = "happy and bright",
            description = "joy, pride, hope, gratitude, excitement, playfulness and wonder",
            moods = listOf(
                "Happy", "Joyful", "Cheerful", "Delighted", "Content", "Pleased", "Proud",
                "Hopeful", "Optimistic", "Grateful", "Thankful", "Relieved", "Inspired",
                "Motivated", "Confident", "Brave", "Determined", "Empowered", "Energetic",
                "Excited", "Amused", "Giddy", "Playful", "Mischievous", "Naughty",
                "Satisfied", "Serene", "Humbled", "Dreamy", "AweStruck", "Surprised",
            ),
        ),
        Family(
            name = "crying and sad",
            description = "tears, grief, loss, heartache, loneliness and longing",
            moods = listOf(
                "Crying", "Tearful", "Sobbing", "Sad", "Heartbroken", "Hurt",
                "Melancholy", "Grieving", "Wistful", "Homesick", "Lonely", "Disappointed",
                "Upset", "Nostalgic", "Yearning",
            ),
        ),
        Family(
            name = "angry and harsh",
            description = "anger, irritation, resentment, bitterness, contempt and jealousy",
            moods = listOf(
                "Angry", "Furious", "Annoyed", "Irritated", "Frustrated", "Agitated",
                "Resentful", "Bitter", "Seething", "Grumpy", "Sullen", "Cold",
                "Disgusted", "Jealous", "Envious",
            ),
        ),
        Family(
            name = "afraid and anxious",
            description = "fear, worry, panic, dread, suspicion and overload",
            moods = listOf(
                "Afraid", "Scared", "Fearful", "Anxious", "Nervous", "Worried",
                "Concerned", "Tense", "Horrified", "Panicked", "Shaken", "Overwhelmed",
                "Stressed", "Wary", "Suspicious",
            ),
        ),
        Family(
            name = "vulnerable and self-conscious",
            description = "shame, guilt, shyness, insecurity, confusion and hesitation",
            moods = listOf(
                "Vulnerable", "Ashamed", "Guilty", "Remorseful", "Apologetic", "Embarrassed",
                "Bashful", "Shy", "Sensitive", "Insecure", "Hesitant", "Conflicted",
                "Restless", "Distracted", "Bored", "Confused", "Curious",
            ),
        ),
        Family(
            name = "calm and thoughtful",
            description = "steady, quiet, focused, reflective and present",
            moods = listOf(
                "Neutral", "Calm", "Peaceful", "Focused", "Thoughtful",
            ),
        ),
        Family(
            name = "low-energy and physical",
            description = "fatigue, sleepiness, hunger, illness, pain and bodily discomfort",
            moods = listOf(
                "Drowsy", "Sleepy", "Tired", "Exhausted", "Hungry", "Sick", "Unwell",
                "Pain", "Sore", "Queasy", "Nauseated", "Uncomfortable",
            ),
        ),
    )

    /** Every canonical mood label, unique case-insensitively. */
    val all: List<String> = families
        .flatMap { it.moods }
        .distinctBy { it.lowercase() }

    /** One-line summary of every emotional family for the engine prompt. */
    val familySummary: String = families.joinToString("; ") { family ->
        "${family.name}: ${family.description}"
    }
}
