package com.naira.assistant.core.tools.memory

/**
 * The limits every memory category file obeys.
 *
 * Memory as a whole is unlimited: the library accepts any number of `.md` category files
 * (`profile.md`, `guidelines.md`, `preferences.md`, `schedule.md`, a project name, ...) and
 * creates new ones on demand. Each individual file is bounded so one category can never grow
 * into an unreadable wall of text: at most [MAX_FILE_CHARACTERS] characters and
 * [MAX_ENTRIES_PER_FILE] entries, with each entry at most [MAX_ENTRY_CHARACTERS] characters.
 *
 * A category that reaches its limit spills into related numbered files (`preferences_2.md`,
 * `preferences_3.md`, ...), which is how the limits are bypassed without losing a fact.
 */
object MemoryLimits {
    const val MAX_FILE_CHARACTERS = 4_000
    const val MAX_ENTRIES_PER_FILE = 60
    const val MAX_ENTRY_CHARACTERS = 400

    private const val EXTENSION = ".md"
    private const val MIN_RELATED_INDEX = 2
    private const val MAX_RELATED_INDEX = 99

    /** True for a line that carries an entry: not blank and not a Markdown heading. */
    fun isEntryLine(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.isNotEmpty() && !trimmed.startsWith("#")
    }

    /** Number of entries in one memory file's [content]. */
    fun entryCount(content: String): Int = content.lines().count(::isEntryLine)

    /** True when [characters] and [entries] both fit one memory file. */
    fun fits(characters: Int, entries: Int): Boolean =
        characters <= MAX_FILE_CHARACTERS && entries <= MAX_ENTRIES_PER_FILE

    /** True when [content] fits one memory file as it is. */
    fun fits(content: String): Boolean = fits(content.length, entryCount(content))

    /**
     * True when [after] fits, or when it only shrinks a [before] that is already over a limit.
     * Shrinking stays allowed so a file saved before the limits existed can always be trimmed
     * back under them.
     */
    fun accepts(before: String, after: String): Boolean =
        fits(after) || (after.length <= before.length && entryCount(after) <= entryCount(before))

    /** A model- and user-readable explanation of the per-file limits for [name]. */
    fun violation(name: String, content: String): String {
        val base = baseName(name)
        return "$name would be ${content.length} characters and ${entryCount(content)} entries; " +
            "a memory file holds at most $MAX_FILE_CHARACTERS characters and $MAX_ENTRIES_PER_FILE entries. " +
            "Split the content across related files, for example ${relatedName(base, 2)} and " +
            "${relatedName(base, 3)}."
    }

    /** [name] without its `.md` suffix. */
    fun stem(name: String): String =
        if (name.endsWith(EXTENSION, ignoreCase = true)) name.dropLast(EXTENSION.length) else name

    /**
     * The base category every related file of [name] shares: `preferences_2.md` and
     * `preferences_10.md` belong to `preferences`, while `project_naira.md` and `notes_2024.md`
     * are bases of their own.
     */
    fun baseName(name: String): String {
        val stem = stem(name)
        val (prefix, index) = splitRelated(stem) ?: return stem
        return if (index in MIN_RELATED_INDEX..MAX_RELATED_INDEX) prefix else stem
    }

    /**
     * Index of [name] in [base]'s related-file chain, or `null` when it is not part of it.
     * The category file itself is 1, `base_2.md` is 2, `base_3.md` is 3, and so on.
     */
    fun relatedIndex(base: String, name: String): Int? {
        val stem = stem(name)
        if (stem == base) return 1
        val (prefix, index) = splitRelated(stem) ?: return null
        if (prefix != base || index !in MIN_RELATED_INDEX..MAX_RELATED_INDEX) return null
        return index
    }

    /** File name of [category]'s [index]-th chain file: 1 is the category file itself. */
    fun relatedName(category: String, index: Int): String {
        val base = baseName(category)
        return if (index <= 1) "$base$EXTENSION" else "${base}_$index$EXTENSION"
    }

    /** Splits a trailing `_<digits>` suffix off [stem], or returns `null` when there is none. */
    private fun splitRelated(stem: String): Pair<String, Int>? {
        val separator = stem.lastIndexOf('_')
        if (separator <= 0 || separator == stem.lastIndex) return null
        val digits = stem.substring(separator + 1)
        if (!digits.all { it.isDigit() }) return null
        val index = digits.toIntOrNull() ?: return null
        return stem.substring(0, separator) to index
    }
}
