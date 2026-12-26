package com.naira.assistant.ai

import com.naira.assistant.core.tools.skill.SkillCatalog
import com.naira.assistant.core.tools.skill.SkillDefinition

/** Number of skills offered to the model in one turn. */
internal const val SKILL_SHORTLIST_LIMIT = 3

private const val MAX_SKILL_SUMMARY_CHARS = 140
private val SKILL_WHITESPACE = Regex("\\s+")

/**
 * Picks the few skills worth showing the model for one request.
 *
 * Rather than inlining every skill document or forcing a discovery round trip on every turn, the
 * turn's wording and inferred capability tags are matched against the cached skill index. The
 * model still decides which listed skill actually applies and reads only that one with
 * `get_skill`.
 *
 * Skills that need a tool missing from [availableTools] are never listed: advertising a playbook
 * the model cannot execute only sends it after a call it cannot make.
 */
internal fun skillShortlist(
    query: String,
    tags: List<String> = emptyList(),
    limit: Int = SKILL_SHORTLIST_LIMIT,
    availableTools: Set<String> = emptySet(),
): List<SkillDefinition> {
    val text = query.trim()
    if (text.isEmpty()) return emptyList()
    return SkillCatalog.retrieve(text, tags, limit, availableTools)
}

/**
 * Appends a compact `<skills>` shortlist to the system prompt.
 *
 * Each line carries only what is needed to choose: the exact id, a short title, a trimmed summary,
 * and the skill's tools when they are currently available. Full playbooks stay behind `get_skill`
 * so a turn pays only for the skill it actually reads.
 */
internal fun String.withSkillShortlist(
    skills: List<SkillDefinition>,
    availableTools: Set<String> = emptySet(),
): String {
    if (skills.isEmpty()) return this
    val lines = skills.joinToString("\n") { skill ->
        val summary = skill.summary
            .trim()
            .replace(SKILL_WHITESPACE, " ")
            .let { text ->
                if (text.length > MAX_SKILL_SUMMARY_CHARS) {
                    text.take(MAX_SKILL_SUMMARY_CHARS - 1).trimEnd() + "…"
                } else {
                    text
                }
            }
            .escapeSkillText()
        val tools = skill.requiredTools
            .filter { availableTools.isEmpty() || it in availableTools }
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ", prefix = " [tools: ", postfix = "]")
            .orEmpty()
        "- ${skill.id}: ${skill.title.trim().replace(SKILL_WHITESPACE, " ").escapeSkillText()} — $summary$tools"
    }
    return buildString {
        append(this@withSkillShortlist)
        append("\n\n<skills>\n")
        append(
            "Guidance only, never capabilities or actions. If one fits, call get_skill with " +
                "its id and follow it; otherwise use the declared tools directly. Call " +
                "find_skills only when none fits.\n",
        )
        append(lines)
        append("\n</skills>")
    }
}

/** Keeps skill text from becoming markup inside the prompt. */
internal fun String.escapeSkillText(): String = replace("<", "&lt;").replace(">", "&gt;")
