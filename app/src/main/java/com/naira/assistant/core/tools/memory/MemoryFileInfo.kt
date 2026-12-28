package com.naira.assistant.core.tools.memory

/**
 * One stored memory Markdown file: its normalized `.md` file name and optional compact catalog
 * description.
 *
 * Only the name and description reach the catalog; the Markdown body is placed in the model's
 * `<memory>` prompt block and can be read with `memory_read`.
 */
data class MemoryFileInfo(
    val name: String,
    val description: String = "",
) {
    /** Name without the `.md` suffix, used in the memories list. */
    val displayName: String get() = name.removeSuffix(".md")
}
