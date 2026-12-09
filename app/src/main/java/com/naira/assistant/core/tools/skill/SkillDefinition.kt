package com.naira.assistant.core.tools.skill

/**
 * Who authored a skill.
 *
 * This decides one thing only: whether the user may edit or delete it. A built-in skill ships
 * with the app and describes a capability the app itself implements, so editing it would let a
 * local note silently contradict the real tool contract. A developer or user skill is plain text
 * knowledge, so it belongs entirely to its author.
 */
enum class SkillOrigin {
    /** Shipped with the app. Read-only. */
    BUILT_IN,

    /** Added by a developer through the extensions screen. Editable, treated as app knowledge. */
    DEVELOPER,

    /** Added by the user through the extensions screen. Editable, treated as user knowledge. */
    USER,
    ;

    /** True when the author may change or delete this skill. */
    val isEditable: Boolean get() = this != BUILT_IN

    /** Label shown in the extensions screen and in `find_skills` results. */
    val label: String
        get() = when (this) {
            BUILT_IN -> "Built-in"
            DEVELOPER -> "Developer"
            USER -> "Yours"
        }

    companion object {
        /** Parses a stored name, falling back to [BUILT_IN] for unknown or missing data. */
        fun fromName(value: String?): SkillOrigin =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: BUILT_IN
    }
}

/**
 * One step of a [SkillDefinition]: an instruction plus the exact registered tool it needs.
 *
 * A step is advice, not an action. Nothing here executes anything — the model still calls
 * [tool] directly, which keeps every permission gate and argument validator in the existing
 * execution path.
 *
 * @param tool exact registered tool name, or `null` for a reasoning-only step (for example
 *        "decide which saved event the user means") where no tool is the right answer.
 * @param instruction what this step achieves, written as an action the model takes.
 * @param arguments concrete guidance on the arguments this step needs, including how to get
 *        an ID or timestamp the user did not supply. Empty for reasoning-only steps.
 * @param optional true when the skill still succeeds if this step is skipped or fails.
 */
data class SkillStep(
    val tool: String?,
    val instruction: String,
    val arguments: String = "",
    val optional: Boolean = false,
)

/**
 * A reusable knowledge document that tells the model how to carry out a class of request.
 *
 * A skill is text, not a capability: it never executes anything and never widens what the model
 * is allowed to do. It only answers "how should this job be done", where a tool definition
 * answers "what does this one call do, and with which arguments". Keeping that split explicit is
 * the whole point of this type:
 *
 * - **Tools deliver features.** A tool is executable, carries a JSON schema, and returns a real
 *   result. Only tools can act.
 * - **Skills carry guidance.** A skill is prose — selection rules, ordered steps, pitfalls,
 *   success criteria, and free-form [knowledge] — contributed by the developer or the user.
 *
 * A skill is therefore either a playbook over app tools (built-in skills, which use [steps]) or
 * pure text knowledge with no tool references at all (usually user or developer skills, which use
 * [knowledge] and leave [steps] empty).
 *
 * @param id stable snake_case identifier the model uses with `get_skill`.
 * @param title short human-readable name shown in `find_skills` results.
 * @param summary one line naming the outcome the skill produces.
 * @param whenToUse situations that select this skill, phrased as the user's goal.
 * @param whenNotToUse near-miss situations that must route elsewhere.
 * @param steps the ordered playbook; every [SkillStep.tool] must be a registered tool name.
 * @param knowledge free-form guidance lines — house rules, tone, constraints, or domain facts.
 *        This is the text-only half of a skill and needs no tool at all.
 * @param pitfalls mistakes that make the skill fail even when every tool call succeeds.
 * @param successCriteria what must be true before the skill counts as done.
 * @param origin who authored the skill, which decides whether the user may edit it.
 */
data class SkillDefinition(
    val id: String,
    val title: String,
    val summary: String,
    val tags: List<String> = emptyList(),
    val whenToUse: List<String>,
    val whenNotToUse: List<String>,
    val steps: List<SkillStep> = emptyList(),
    val knowledge: List<String> = emptyList(),
    val pitfalls: List<String> = emptyList(),
    val successCriteria: List<String> = emptyList(),
    val origin: SkillOrigin = SkillOrigin.BUILT_IN,
) {
    /** Every registered tool this skill can need, in step order, without duplicates. */
    val requiredTools: List<String>
        get() = steps.mapNotNull(SkillStep::tool).distinct()

    /** True when the skill is guidance only and never touches a tool. */
    val isTextOnly: Boolean get() = steps.isEmpty()

    /** Matches a UI or discovery query against all searchable skill text. */
    fun matches(query: String): Boolean {
        val needle = query.trim().lowercase()
        return needle.isEmpty() || searchableText.lowercase().contains(needle)
    }

    /**
     * Text indexed for search: the id, title, summary, selection rules, step instructions and
     * knowledge lines. Tool names are added by the catalog so "delete note" also reaches the
     * skill that explains how to delete one.
     */
    val searchableText: String
        get() = buildString {
            append(id.replace('_', ' '))
            append(' ')
            append(title)
            append(' ')
            append(summary)
            append(' ')
            append(tags.joinToString(" "))
            append(' ')
            append(whenToUse.joinToString(" "))
            append(' ')
            append(whenNotToUse.joinToString(" "))
            append(' ')
            append(steps.joinToString(" ") { it.instruction })
            append(' ')
            append(knowledge.joinToString(" "))
        }
}
