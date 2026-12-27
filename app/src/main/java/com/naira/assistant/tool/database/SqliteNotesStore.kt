package com.naira.assistant.tool.database

import com.naira.assistant.core.database.note.NoteItem
import com.naira.assistant.core.database.note.NoteRepository
import com.naira.assistant.tool.domain.callback.NotesStore
import kotlinx.serialization.json.Json

class SqliteNotesStore(
    private val repository: NoteRepository,
) : NotesStore {
    override suspend fun read(id: String): String {
        val noteId = id.toLongOrNull() ?: return invalidId()
        val note = repository.getById(noteId)
            ?: return "Error: Note #$noteId was not found."
        return Json.encodeToString(note)
    }

    override suspend fun create(
        title: String,
        content: String,
        tags: List<String>,
        pinned: Boolean,
        color: String,
    ): String {
        val note = repository.insert(
            title = title,
            content = content,
            tags = tags,
            pinned = pinned,
            color = color,
            source = "ai_tool",
        )
        return "Note #${note.id} successfully saved.\n${Json.encodeToString(note)}"
    }

    override suspend fun update(
        id: String,
        title: String?,
        content: String?,
        tags: List<String>?,
        pinned: Boolean?,
        color: String?,
    ): String {
        val noteId = id.toLongOrNull() ?: return invalidId()
        val note = repository.update(
            id = noteId,
            title = title,
            content = content,
            tags = tags,
            pinned = pinned,
            color = color,
        ) ?: return "Error: Note #$noteId was not found."
        return "Note #$noteId successfully updated.\n${Json.encodeToString(note)}"
    }

    override suspend fun delete(id: String): String {
        val noteId = id.toLongOrNull() ?: return invalidId()
        if (!repository.delete(noteId)) return "Error: Note #$noteId was not found."
        return "Note #$noteId was successfully deleted."
    }

    override suspend fun list(pinned: Boolean?, limit: Int): String {
        val fetchLimit = if (pinned == null) limit.coerceIn(1, 200) else 200
        val notes = repository.getAll(limit = fetchLimit)
            .let { all -> if (pinned == null) all else all.filter { it.pinned == pinned } }
            .take(limit)
        return if (notes.isEmpty()) "No notes found." else Json.encodeToString(notes)
    }

    override suspend fun search(query: String, tags: String?, limit: Int): String {
        val notes = repository.search(query = query, tags = tags, limit = limit)
        return if (notes.isEmpty()) "No notes found." else Json.encodeToString(notes)
    }

    private fun invalidId(): String = "Error: Note ID must be a positive number."
}
