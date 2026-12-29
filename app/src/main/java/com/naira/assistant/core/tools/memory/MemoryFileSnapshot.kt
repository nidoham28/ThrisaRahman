package com.naira.assistant.core.tools.memory

/** One saved memory file in a backup snapshot: its catalog description and Markdown body. */
data class MemoryFileSnapshot(
    val description: String,
    val content: String,
)
