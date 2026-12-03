package com.naira.assistant.core.database.chat

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.naira.assistant.core.database.LegacyDatabaseFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Local SQLite store for chat history.
 *
 * Follows the same shape as [com.naira.assistant.core.database.note.SqliteNoteDatabase]:
 * a WAL-enabled [SQLiteOpenHelper] wrapped by a per-instance [Mutex], with a
 * cached [StateFlow] so Compose can observe without re-querying per frame.
 */
class SqliteChatDatabase private constructor(
    context: Context,
    dbName: String = DATABASE_NAME,
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DATABASE_VERSION), ChatRepository {

    private val dbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbMutex = Mutex()
    private val _sessionsFlow = MutableStateFlow<List<ChatSession>>(emptyList())

    init {
        dbScope.launch { refreshCache() }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_MESSAGES (
                $COL_ID         INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_UUID       TEXT    NOT NULL UNIQUE,
                $COL_SESSION_ID TEXT    NOT NULL,
                $COL_AUTHOR     TEXT    NOT NULL,
                $COL_TEXT       TEXT    NOT NULL DEFAULT '',
                $COL_CREATED_AT INTEGER NOT NULL
            );
            """.trimIndent()
        )
        // Covers both "all messages of a session" and the Recent list's ordering.
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_chat_session ON $TABLE_MESSAGES($COL_SESSION_ID, $COL_CREATED_AT);"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_chat_created ON $TABLE_MESSAGES($COL_CREATED_AT);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations
    }

    override suspend fun append(sessionId: String, messages: List<ChatMessage>) {
        if (sessionId.isBlank() || messages.isEmpty()) return
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                // One transaction for the whole turn: a reader must never see
                // the user's message without the assistant's reply.
                val db = writableDatabase
                db.beginTransaction()
                try {
                    messages.forEach { message ->
                        val values = ContentValues().apply {
                            put(COL_UUID, message.uuid.ifBlank { UUID.randomUUID().toString() })
                            put(COL_SESSION_ID, sessionId)
                            put(COL_AUTHOR, message.author.name)
                            put(COL_TEXT, message.text)
                            put(COL_CREATED_AT, message.createdAt)
                        }
                        // CONFLICT_IGNORE: a retry of the same turn must not duplicate rows.
                        db.insertWithOnConflict(TABLE_MESSAGES, null, values, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                trimToLimit(db, sessionId)
            }
            refreshCache()
        }
    }

    override suspend fun getSession(sessionId: String): List<ChatMessage> = withContext(Dispatchers.IO) {
        readableDatabase.query(
            TABLE_MESSAGES,
            null,
            "$COL_SESSION_ID = ?",
            arrayOf(sessionId),
            null,
            null,
            "$COL_CREATED_AT ASC, $COL_ID ASC",
        ).use { cursor ->
            val result = ArrayList<ChatMessage>(cursor.count)
            while (cursor.moveToNext()) result.add(cursor.toChatMessage())
            result
        }
    }

    override suspend fun deleteSession(sessionId: String): Int = withContext(Dispatchers.IO) {
        val removed = dbMutex.withLock {
            writableDatabase.delete(TABLE_MESSAGES, "$COL_SESSION_ID = ?", arrayOf(sessionId))
        }
        refreshCache()
        removed
    }

    override suspend fun clearAll(): Int = withContext(Dispatchers.IO) {
        val removed = dbMutex.withLock {
            writableDatabase.delete(TABLE_MESSAGES, null, null)
        }
        refreshCache()
        removed
    }

    override fun observeSessions(): StateFlow<List<ChatSession>> = _sessionsFlow.asStateFlow()

    /**
     * Keeps [MAX_MESSAGES_PER_SESSION] newest rows per conversation.
     *
     * Unbounded growth is the real risk for a table that receives every chat
     * bubble; the cap is per session so an old conversation cannot be evicted
     * just because a newer one is long.
     */
    private fun trimToLimit(db: SQLiteDatabase, sessionId: String) {
        db.execSQL(
            """
            DELETE FROM $TABLE_MESSAGES
            WHERE $COL_SESSION_ID = ?
              AND $COL_ID NOT IN (
                SELECT $COL_ID FROM $TABLE_MESSAGES
                WHERE $COL_SESSION_ID = ?
                ORDER BY $COL_CREATED_AT DESC, $COL_ID DESC
                LIMIT ?
              );
            """.trimIndent(),
            arrayOf<Any>(sessionId, sessionId, MAX_MESSAGES_PER_SESSION),
        )
    }

    private fun refreshCache() {
        val sessions = readableDatabase.query(
            TABLE_MESSAGES,
            arrayOf(COL_SESSION_ID, COL_AUTHOR, COL_TEXT, COL_CREATED_AT),
            null,
            null,
            null,
            null,
            "$COL_CREATED_AT ASC, $COL_ID ASC",
        ).use { cursor -> cursor.toChatSessions() }
        _sessionsFlow.value = sessions
    }

    /**
     * Folds message rows into one summary per conversation.
     *
     * Reads oldest-first so the first user turn becomes the title, while the
     * last non-blank text becomes the preview.
     */
    private fun Cursor.toChatSessions(): List<ChatSession> {
        val firstUserText = LinkedHashMap<String, String>()
        val latestText = LinkedHashMap<String, String>()
        val counts = LinkedHashMap<String, Int>()
        val updatedAt = LinkedHashMap<String, Long>()

        while (moveToNext()) {
            val sessionId = getString(getColumnIndexOrThrow(COL_SESSION_ID)) ?: continue
            val author = ChatAuthor.fromRaw(getString(getColumnIndexOrThrow(COL_AUTHOR)))
            val text = getString(getColumnIndexOrThrow(COL_TEXT)).orEmpty()
            val createdAt = getLong(getColumnIndexOrThrow(COL_CREATED_AT))

            counts[sessionId] = (counts[sessionId] ?: 0) + 1
            updatedAt[sessionId] = maxOf(updatedAt[sessionId] ?: 0L, createdAt)
            if (text.isNotBlank()) {
                latestText[sessionId] = text
                if (author == ChatAuthor.USER && !firstUserText.containsKey(sessionId)) {
                    firstUserText[sessionId] = text
                }
            }
        }

        return counts.keys.mapNotNull { sessionId ->
            val title = firstUserText[sessionId] ?: latestText[sessionId] ?: return@mapNotNull null
            ChatSession(
                id = sessionId,
                title = title.toSingleLineLabel(),
                preview = (latestText[sessionId] ?: title).toSingleLineLabel(),
                messageCount = counts[sessionId] ?: 0,
                updatedAt = updatedAt[sessionId] ?: 0L,
            )
        }.sortedByDescending(ChatSession::updatedAt)
    }

    private fun Cursor.toChatMessage(): ChatMessage = ChatMessage(
        id = getLong(getColumnIndexOrThrow(COL_ID)),
        uuid = getString(getColumnIndexOrThrow(COL_UUID)),
        sessionId = getString(getColumnIndexOrThrow(COL_SESSION_ID)),
        author = ChatAuthor.fromRaw(getString(getColumnIndexOrThrow(COL_AUTHOR))),
        text = getString(getColumnIndexOrThrow(COL_TEXT)).orEmpty(),
        createdAt = getLong(getColumnIndexOrThrow(COL_CREATED_AT)),
    )

    companion object {
        const val DATABASE_NAME = "naira_chats.db"
        const val LEGACY_DATABASE_NAME = "thrisa_chats.db"
        const val DATABASE_VERSION = 1

        const val TABLE_MESSAGES = "chat_messages"
        const val COL_ID = "id"
        const val COL_UUID = "uuid"
        const val COL_SESSION_ID = "session_id"
        const val COL_AUTHOR = "author"
        const val COL_TEXT = "text"
        const val COL_CREATED_AT = "created_at"

        /** Upper bound per conversation, so the history file cannot grow without limit. */
        const val MAX_MESSAGES_PER_SESSION = 400

        @Volatile private var instance: SqliteChatDatabase? = null

        fun getInstance(context: Context): SqliteChatDatabase =
            instance ?: synchronized(this) {
                LegacyDatabaseFiles.renameLegacyDatabase(context, LEGACY_DATABASE_NAME, DATABASE_NAME)
                instance ?: SqliteChatDatabase(context.applicationContext).also { instance = it }
            }

        fun createInMemory(context: Context, name: String? = null): SqliteChatDatabase =
            SqliteChatDatabase(context, name ?: "test_chats_${System.nanoTime()}.db")
    }
}

/**
 * Collapses whitespace/newlines so a multi-line bubble renders as one-line list
 * text instead of being cut mid-sentence by a line break.
 */
internal fun String.toSingleLineLabel(maxLength: Int = 90): String {
    val collapsed = trim().replace(Regex("\\s+"), " ")
    return if (collapsed.length <= maxLength) collapsed else collapsed.take(maxLength).trimEnd() + "…"
}
