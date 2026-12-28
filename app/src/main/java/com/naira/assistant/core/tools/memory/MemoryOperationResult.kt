package com.naira.assistant.core.tools.memory

/** What one applied [MemoryOperation] did, returned to the model and the caller. */
data class MemoryOperationResult(
    val category: String,
    val fileName: String,
    val action: String,
    val outcome: String,
    val changed: Boolean,
)
