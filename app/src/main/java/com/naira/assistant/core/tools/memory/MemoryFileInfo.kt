package com.naira.assistant.core.tools.memory

/**
 * One stored memory Markdown file: its normalized `.md` file name, optional compact catalog
 * description and its measured usage against the per-file limits.
 *
 * Only the name and description reach the catalog; the Markdown body is placed in the model's
 * `<memory>` prompt block and can be read with `memory_read`. [characters], [entries] and [full]
 * let the model and the Memories screen see when a file is at its limit and needs a related file.
 */
data class MemoryFileInfo(
    val name: String,
    val description: String = "",
    val characters: Int = 0,
    val entries: Int = 0,
) {
    /** Name without the `.md` suffix, used in the memories list. */
    val displayName: String get() = name.removeSuffix(".md")

    /** True when this file can no longer accept another entry. */
    val full: Boolean
        get() = entries >= MemoryLimits.MAX_ENTRIES_PER_FILE ||
            characters >= MemoryLimits.MAX_FILE_CHARACTERS

    /** Compact usage label for the model-facing catalog, for example `812/4000 chars, 9/60 entries`. */
    val usage: String
        get() = "$characters/${MemoryLimits.MAX_FILE_CHARACTERS} chars, " +
            "$entries/${MemoryLimits.MAX_ENTRIES_PER_FILE} entries"
}
