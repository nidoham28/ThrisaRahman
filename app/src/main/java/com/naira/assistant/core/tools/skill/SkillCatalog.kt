package com.naira.assistant.core.tools.skill

import com.naira.assistant.util.Bm25Index
import com.naira.assistant.tool.ToolRegistry

/**
 * The searchable index over the built-in skills plus whatever the user or a developer authored.
 *
 * Two guarantees hold here, and both matter more than speed:
 *
 * 1. **A built-in skill only names tools that exist.** [Skills.all] is validated against the live
 *    registry, so a playbook can never describe a call the model is unable to make. Authored
 *    skills carry no steps at all, so they cannot introduce an unknown tool either.
 * 2. **A search never hides a skill.** Requesting at least as many results as there are skills
 *    returns all of them, exactly like [ToolRegistry.search], so no guidance is unreachable.
 *
 * The catalog is a process-wide singleton, but authored skills are per user. [refreshAuthored]
 * installs the set that belongs to the signed-in user; until it runs, only built-in skills are
 * visible, which is the safe default (no user's guidance is ever served to another user).
 */
object SkillCatalog {

    /** Default page size for `find_skills`. */
    const val DEFAULT_SEARCH_LIMIT = 5

    /**
     * Built-in playbooks. These are fixed for the life of the process, so they are also the
     * fallback whenever no authored set has been installed.
     */
    private val builtInSkills: List<SkillDefinition> = Skills.all

    /** Skills with no tools at all; the only kind an authored skill can be. */
    private val authoredSkills = java.util.concurrent.atomic.AtomicReference<List<SkillDefinition>>(
        emptyList(),
    )

    /**
     * Everything currently searchable: built-ins first (stable order) then authored skills.
     *
     * Rebuilt on each read instead of cached, because authored skills change while the app runs
     * and a stale list would make a just-saved skill unreachable until restart. The lists are
     * small and this is a reference read plus one list copy.
     */
    val all: List<SkillDefinition>
        get() = builtInSkills + authoredSkills.get()

    /** Skills by their wire id, recomputed so a newly authored id is found immediately. */
    private val byId: Map<String, SkillDefinition>
        get() = all.associateBy(SkillDefinition::id)

    /**
     * Additions the model should be told about without a search round trip.
     *
     * Built-ins are already described by their plays and are discoverable through `find_skills`,
     * but authored guidance is short, personal, and usually conditional ("when the user asks
     * about my invoices, ..."). Inlining it means the model applies it even on a turn where it
     * never searches, which is the whole point of letting a user write it.
     */
    val authored: List<SkillDefinition> get() = authoredSkills.get()

    init {
        val duplicates = builtInSkills.groupingBy(SkillDefinition::id)
            .eachCount()
            .filterValues { it > 1 }
            .keys
        require(duplicates.isEmpty()) { "Skill ids must be unique: ${duplicates.joinToString()}" }
        require(builtInSkills.all {
            it.id.isNotBlank() && it.title.isNotBlank() && it.summary.isNotBlank()
        }) {
            "Every skill needs an id, a title, and a summary."
        }
        require(builtInSkills.all { it.steps.isNotEmpty() }) {
            "Every built-in skill needs at least one step."
        }
        // A step pointing at an unregistered tool would send the model after a call that can
        // never succeed. Failing loudly here beats a silent, unusable playbook.
        val unknownTools = builtInSkills.flatMap { skill ->
            skill.requiredTools.filter { ToolRegistry.find(it) == null }.map { skill.id to it }
        }
        require(unknownTools.isEmpty()) {
            "Skills reference unregistered tools: " +
                unknownTools.joinToString { (skillId, tool) -> "$skillId -> $tool" }
        }
    }

    /**
     * Installs the authored skills that belong to the signed-in user.
     *
     * Records that would shadow a built-in id are dropped rather than merged: a hand-written file
     * must never be able to redefine a playbook whose tool contract the app itself guarantees.
     * Pass an empty list to fall back to built-ins only (sign-out, storage disabled, read error).
     */
    fun refreshAuthored(skills: List<SkillDefinition>) {
        val accepted = skills
            .asSequence()
            .filter { it.id.isNotBlank() && it.title.isNotBlank() }
            .filter { skill -> builtInSkills.none { it.id == skill.id } }
            .distinctBy(SkillDefinition::id)
            .toList()
        authoredSkills.set(accepted)
    }

    fun find(id: String): SkillDefinition? {
        val key = id.trim()
        // Built-ins are checked first so a stale authored id can never shadow one after a refresh
        // races with an in-flight tool call.
        return builtInSkills.firstOrNull { it.id == key } ?: byId[key]
    }

    /**
     * Words too common to say anything about which skill a goal needs.
     *
     * A goal is written as a phrase ("remind me to call mom"), so the same content-bearing
     * words are searched together with their parts. Filler words are dropped so they cannot
     * dominate the ranking and pull every skill toward the one that happens to repeat them.
     */
    private val fillerWords = setOf(
        "a", "an", "the", "me", "my", "i", "you", "your", "to", "for", "of", "in", "on", "at",
        "is", "it", "and", "or", "please", "can", "could", "would", "will", "should", "want",
        "need", "let", "do", "does", "with", "from", "that", "this", "some", "up", "out",
        // Interrogatives name the shape of a question, not its topic, so counting them would let
        // any skill that happens to say "who" win every question that starts with it.
        "who", "what", "when", "where", "which", "how", "why",
    )

    /**
     * Cached ranking index, tagged with the authored set it was built from.
     *
     * Authored skills can change while the app runs, so the cache is invalidated by identity
     * rather than by time: a stale index would silently hide a skill the user just saved.
     */
    private val activeIndex = java.util.concurrent.atomic.AtomicReference<SkillSearchIndex?>(null)
    private val indexedAuthored = java.util.concurrent.atomic.AtomicReference<List<SkillDefinition>>(emptyList())

    /**
     * Returns the skills whose wording best matches [query], highest score first.
     *
     * A request for [limit] at or above the catalog size means "show me everything", so an
     * unmatched query still surfaces every skill rather than returning nothing. Tags narrow the
     * candidates when any skill carries them; a guessed tag that matches nothing falls back to
     * the whole catalog instead of returning an empty result.
     */
    fun search(
        query: String,
        limit: Int = DEFAULT_SEARCH_LIMIT,
        tags: List<String> = emptyList(),
        availableTools: Set<String> = emptySet(),
    ): List<SkillDefinition> {
        if (limit <= 0) return emptyList()
        val skills = all
        if (skills.isEmpty()) return emptyList()
        // Only the model passes availableTools. The skills browser lists everything, so a user can
        // still read a playbook for a tool that is switched off.
        val runnable = skills.filter { isRunnable(it, availableTools) }
        if (runnable.isEmpty()) return emptyList()
        val normalizedTags = normalizeTags(tags)
        val tagged = if (normalizedTags.isEmpty()) {
            runnable
        } else {
            runnable.filter { skill -> normalizedTags.any { tag -> skill.matchesTag(tag) } }
                .ifEmpty { runnable }
        }
        if (limit >= tagged.size) return tagged
        val combinedQuery = buildList {
            add(query)
            addAll(normalizedTags)
        }.joinToString(" ").trim()
        val candidateIds = tagged.mapTo(HashSet(tagged.size)) { it.id }
        val scores = activeIndex().scores(combinedQuery.ifBlank { query })
        return skills.mapIndexed { position, skill -> Triple(skill, scores[position], position) }
            .asSequence()
            .filter { it.first.id in candidateIds && it.second > 0.0 }
            .sortedWith(
                compareByDescending<Triple<SkillDefinition, Double, Int>> { it.second }
                    .thenBy { it.third },
            )
            .take(limit)
            .map { it.first }
            .toList()
    }

    /**
     * Ranks the best skills for one user turn using both free-text wording and hints.
     *
     * Unlike [search], tags do not exclude candidates: they boost skills whose tags overlap the
     * hinted tool or topic, while keyword relevance still decides the rest. This is the retrieval
     * behind the per-turn shortlist, so a guessed hint can never hide a relevant skill and a
     * loosely worded request can still surface guidance by tag.
     *
     * Skills the model cannot run with [availableTools] are left out before ranking, so an
     * unusable playbook neither takes a shortlist slot nor earns a tag boost.
     */
    fun retrieve(
        query: String,
        tags: List<String> = emptyList(),
        limit: Int = DEFAULT_SEARCH_LIMIT,
        availableTools: Set<String> = emptySet(),
    ): List<SkillDefinition> {
        if (limit <= 0) return emptyList()
        val skills = all
        if (skills.isEmpty()) return emptyList()
        val candidates = skills.withIndex().filter { (_, skill) -> isRunnable(skill, availableTools) }
        if (candidates.isEmpty()) return emptyList()
        if (limit >= candidates.size) return candidates.map { it.value }
        val normalizedTags = normalizeTags(tags)
        val terms = buildList {
            addAll(searchTerms(query))
            normalizedTags.forEach { tag -> addAll(tagTerms(tag)) }
        }.distinct()
        if (terms.isEmpty()) return emptyList()
        // Scores are indexed by position in the whole catalog, so each candidate keeps its own.
        val scores = activeIndex().scores(terms.joinToString(" "))
        return candidates
            .map { (position, skill) ->
                val tagBoost = normalizedTags.count { tag -> skill.matchesTag(tag) } * TAG_BOOST
                Triple(skill, scores[position] + tagBoost, position)
            }.asSequence()
            .filter { it.second > 0.0 }
            .sortedWith(
                compareByDescending<Triple<SkillDefinition, Double, Int>> { it.second }
                    .thenBy { it.third },
            )
            .take(limit)
            .map { it.first }
            .toList()
    }

    private fun normalizeTags(tags: List<String>): List<String> =
        tags.mapNotNull { it.trim().lowercase().takeIf(String::isNotEmpty) }.distinct()

    /**
     * True when every tool step of [skill] is in [availableTools]. Authored skills carry no steps,
     * so they always are. An empty set means the caller does not know what is offered and
     * filters nothing.
     */
    fun isRunnable(skill: SkillDefinition, availableTools: Set<String>): Boolean =
        availableTools.isEmpty() || skill.requiredTools.all { it in availableTools }

    /** Tool names arrive with underscores; skill tags are written with spaces. */
    private fun tagTerms(tag: String): List<String> =
        Bm25Index.tokenize(tag.replace('_', ' '))

    /** True when a requested tag names this skill's tags, by phrase or by shared content word. */
    private fun SkillDefinition.matchesTag(requested: String): Boolean {
        val phrase = requested.replace('_', ' ').trim()
        val requestedTokens = tagTerms(phrase).filter { it.length > 2 }
        return tags.any { rawTag ->
            val tag = rawTag.trim().lowercase()
            if (tag.isEmpty()) return@any false
            if (tag == phrase || tag.contains(phrase) || phrase.contains(tag)) return@any true
            val tagTokens = tagTerms(tag).filter { it.length > 2 }
            requestedTokens.any { token -> token in tagTokens }
        }
    }

    /**
     * Expands a goal phrase into the terms that actually describe it.
     *
     * Goals arrive as sentences ("remind me to call mom tomorrow"), while skills are described
     * by keywords, so a whole-phrase query scores on almost nothing. Searching the content words
     * as separate terms lets "remind" and "tomorrow" both count, which is what makes a natural
     * request reach the playbook that handles it.
     */
    internal fun searchTerms(query: String): List<String> {
        val tokens = Bm25Index.tokenize(query)
        if (tokens.isEmpty()) return emptyList()
        val content = tokens.filterNot { it in fillerWords }
        return if (content.isEmpty()) tokens else (tokens + content).distinct()
    }

    /** Every skill that would need [toolName], so a tool can point back at its playbooks. */
    fun skillsUsing(toolName: String): List<SkillDefinition> =
        all.filter { toolName in it.requiredTools }

    /** Reuses the cached index until the authored skill set is replaced. */
    private fun activeIndex(): SkillSearchIndex {
        val authored = authoredSkills.get()
        val cached = activeIndex.get()
        if (cached != null && indexedAuthored.get() === authored) return cached
        return SkillSearchIndex(builtInSkills + authored).also {
            indexedAuthored.set(authored)
            activeIndex.set(it)
        }
    }

    /**
     * Marks a step's tool with its availability and permission state.
     *
     * A skill is guidance, not authorization: the model still calls the registered tool directly,
     * which enforces permissions. Reporting the state here lets the model tell the user what is
     * missing before it tries, instead of failing mid-playbook.
     */
    fun stepState(toolName: String?, availableTools: Set<String>): SkillStepState {
        if (toolName == null) return SkillStepState(tool = null, permissionRequired = false, available = true)
        return SkillStepState(
            tool = toolName,
            permissionRequired = toolName in ToolRegistry.settingsPermissionRequiredNames,
            available = toolName in availableTools,
        )
    }

    /** Weight added per matching tag in [retrieve]; keyword relevance still decides close calls. */
    private const val TAG_BOOST = 1.5
}

/** Availability of one skill step's tool at the moment the skill is read. */
data class SkillStepState(
    val tool: String?,
    val permissionRequired: Boolean,
    val available: Boolean,
)

/**
 * BM25 ranking over [SkillDefinition.searchableText].
 *
 * Kept separate from the catalog so the catalogue stays a plain, testable collection and the
 * index can be built lazily once.
 */
internal class SkillSearchIndex(private val skills: List<SkillDefinition>) {

    private val index = Bm25Index(skills.map { skill ->
        Bm25Index.tokenize(
            buildString {
                append(skill.searchableText)
                // Tool names are part of a skill's meaning: "flashlight" must reach the toggle
                // skill even if the summary says "torch".
                append(' ')
                append(skill.requiredTools.joinToString(" ") { it.replace('_', ' ') })
            },
        )
    })

    fun search(query: String, limit: Int): List<SkillDefinition> {
        if (limit <= 0 || index.isEmpty) return emptyList()
        if (limit >= skills.size) return skills
        val scores = scores(query)
        return skills.mapIndexed { position, skill -> Triple(skill, scores[position], position) }
            .asSequence()
            .filter { it.second > 0.0 }
            .sortedWith(
                compareByDescending<Triple<SkillDefinition, Double, Int>> { it.second }
                    .thenBy { it.third },
            )
            .take(limit)
            .map { it.first }
            .toList()
    }

    /** Exposes one BM25 score per skill, in the index order of the catalog. */
    fun scores(query: String): List<Double> = index.scores(SkillCatalog.searchTerms(query))
}
