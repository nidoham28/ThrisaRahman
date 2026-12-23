package com.naira.assistant.ai.memory

/**
 * A persisted long-term memory row as shown in the Memories screen.
 *
 * [recordId] is a stable content hash so re-ingesting the same conversation text is
 * idempotent; [namespace] scopes records per signed-in user (or the local device).
 */
data class StoredMemory(
    val recordId: String,
    val namespace: String,
    val content: String,
    val role: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)
