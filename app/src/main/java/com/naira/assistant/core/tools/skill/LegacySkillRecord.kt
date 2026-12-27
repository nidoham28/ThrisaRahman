package com.naira.assistant.core.tools.skill

import kotlinx.serialization.Serializable

/**
 * One record from the previous structured JSON skill list (`filesDir/skills/<user>.json`).
 *
 * Read once during migration so an existing author's guidance becomes Markdown instead of being
 * silently lost when the store moves to the per-user `skill_db` Markdown directory.
 */
@Serializable
internal data class LegacySkillRecord(
    val id: String = "",
    val title: String = "",
    val summary: String = "",
    val tags: List<String> = emptyList(),
    val whenToUse: List<String> = emptyList(),
    val whenNotToUse: List<String> = emptyList(),
    val knowledge: List<String> = emptyList(),
    val pitfalls: List<String> = emptyList(),
    val successCriteria: List<String> = emptyList(),
    val origin: String = "USER",
) {
    /** Renders the old structured fields as one readable Markdown skill file. */
    fun toMarkdown(): String = buildString {
        appendLine("# $title")
        appendLine()
        if (summary.isNotBlank()) {
            appendLine(summary.trim())
            appendLine()
        }
        if (tags.isNotEmpty()) {
            appendLine("Tags: ${tags.joinToString(", ")}")
            appendLine()
        }
        appendSection("When to use", whenToUse)
        appendSection("When not to use", whenNotToUse)
        appendSection("Guidance", knowledge)
        appendSection("Pitfalls", pitfalls)
        appendSection("Success criteria", successCriteria)
    }.trimEnd() + "\n"

    private fun StringBuilder.appendSection(heading: String, lines: List<String>) {
        val cleaned = lines.map(String::trim).filter(String::isNotEmpty)
        if (cleaned.isEmpty()) return
        appendLine("## $heading")
        cleaned.forEach { appendLine("- $it") }
        appendLine()
    }
}
