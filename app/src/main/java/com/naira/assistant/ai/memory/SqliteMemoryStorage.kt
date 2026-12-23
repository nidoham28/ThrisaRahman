package com.naira.assistant.ai.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ai.koog.agents.longtermmemory.model.MemoryRecord
import ai.koog.rag.base.TextDocument
import ai.koog.rag.base.storage.DeletionStorage
import ai.koog.rag.base.storage.LookupStorage
import ai.koog.rag.base.storage.SearchStorage
import ai.koog.rag.base.storage.WriteStorage
import ai.koog.rag.base.storage.search.HasTextQuery
import ai.koog.rag.base.storage.search.Score
import ai.koog.rag.base.storage.search.ScoreMetric
import ai.koog.rag.base.storage.search.SearchRequest
import ai.koog.rag.base.storage.search.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TABLE_MEMORY = "memory_records"
private const val COL_RECORD_ID = "record_id"
private const val COL_NAMESPACE = "namespace"
private const val COL_CONTENT = "content"
private const val COL_ROLE = "role"
private const val COL_CREATED_AT = "created_at_ms"
private const val COL_UPDATED_AT = "updated_at_ms"

/**
 * Device-local persistent store behind Koog's `LongTermMemory` feature.
 *
 * Implements Koog's RAG storage contracts ([SearchStorage], [WriteStorage],
 * [LookupStorage], [DeletionStorage]) over SQLite, plus the list/delete/clear surface the
 * Memories screen needs. Records are keyed by `(namespace, record_id)` where the id is a
 * content hash from [ConversationMemoryExtractor], so re-ingesting the same conversation
 * text is a no-op instead of a duplicate.
 *
 * Retrieval is keyword based: `KeywordSearchRequest`, `SimilaritySearchRequest` and
 * `HybridSearchRequest` are all answered with the shared BM25 ranking ([MemorySearchRanker])
 * because there are no on-device embeddings; `filterExpression` and the similarity
 * thresholds are ignored.
 */
class SqliteMemoryStorage private constructor(
    context: Context,
    dbName: String,
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DATABASE_VERSION),
    SearchStorage<TextDocument, SearchRequest>,
    WriteStorage<TextDocument>,
    LookupStorage<TextDocument>,
    DeletionStorage {

    private val dbMutex = Mutex()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_MEMORY (
                $COL_RECORD_ID  TEXT    NOT NULL,
                $COL_NAMESPACE  TEXT    NOT NULL,
                $COL_CONTENT    TEXT    NOT NULL,
                $COL_ROLE       TEXT    NOT NULL DEFAULT '',
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL,
                PRIMARY KEY ($COL_RECORD_ID, $COL_NAMESPACE)
            );
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_memory_namespace_updated ON $TABLE_MEMORY($COL_NAMESPACE, $COL_UPDATED_AT);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) cleanupLegacyDuplicates(db)
        if (oldVersion < 3) normalizeLegacyContent(db)
    }

    // ------------------------------------------------------------- Koog WriteStorage

    override suspend fun add(documents: List<TextDocument>, namespace: String?): List<String> =
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                val ns = namespaceOrDefault(namespace)
                val now = System.currentTimeMillis()
                val existing = listLocked(ns, MAX_SEARCH_CANDIDATES)
                val accepted = mutableListOf<String>()
                val ids = mutableListOf<String>()
                documents.forEach { doc ->
                    val content = doc.content.trim()
                    if (content.isEmpty()) return@forEach
                    if (existing.any { MemoryDuplicateDetector.isDuplicate(it.content, content) } ||
                        accepted.any { MemoryDuplicateDetector.isDuplicate(it, content) }
                    ) {
                        return@forEach
                    }
                    val recordId = doc.id ?: UUID.randomUUID().toString()
                    writableDatabase.insertWithOnConflict(
                        TABLE_MEMORY,
                        null,
                        valuesOf(recordId, ns, doc, now, now),
                        SQLiteDatabase.CONFLICT_IGNORE,
                    )
                    accepted += content
                    ids += recordId
                }
                pruneLocked(ns)
                ids
            }
        }

    override suspend fun update(documents: Map<String, TextDocument>, namespace: String?): List<String> =
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                val now = System.currentTimeMillis()
                val updated = mutableListOf<String>()
                documents.forEach { (recordId, doc) ->
                    val rows = writableDatabase.update(
                        TABLE_MEMORY,
                        ContentValues().apply {
                            put(COL_CONTENT, doc.content)
                            put(COL_UPDATED_AT, now)
                        },
                        "$COL_RECORD_ID = ? AND $COL_NAMESPACE = ?",
                        arrayOf(recordId, namespaceOrDefault(namespace)),
                    )
                    if (rows > 0) updated += recordId
                }
                updated
            }
        }

    // ------------------------------------------------------------- Koog SearchStorage

    override suspend fun search(request: SearchRequest, namespace: String?): List<SearchResult<TextDocument>> =
        withContext(Dispatchers.IO) {
            val query = (request as? HasTextQuery)?.queryText
                ?: throw UnsupportedOperationException("Search request ${request::class.simpleName} carries no text query.")
            val candidates = dbMutex.withLock { listLocked(namespaceOrDefault(namespace), MAX_SEARCH_CANDIDATES) }
            MemorySearchRanker.rankScored(query, candidates, request.limit).map { (memory, score) ->
                SearchResult(
                    document = memory.toRecord(),
                    score = Score(score, ScoreMetric.BM25),
                    id = memory.recordId,
                    namespace = memory.namespace,
                )
            }
        }

    // ------------------------------------------------- Koog LookupStorage/DeletionStorage

    override suspend fun get(ids: List<String>, namespace: String?): List<TextDocument> =
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                val ns = namespaceOrDefault(namespace)
                ids.mapNotNull { id -> getByRecordIdLocked(id, ns) }
            }
        }

    override suspend fun delete(ids: List<String>, namespace: String?): List<String> =
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                val ns = namespaceOrDefault(namespace)
                val deleted = mutableListOf<String>()
                ids.forEach { id ->
                    val rows = writableDatabase.delete(
                        TABLE_MEMORY,
                        "$COL_RECORD_ID = ? AND $COL_NAMESPACE = ?",
                        arrayOf(id, ns),
                    )
                    if (rows > 0) deleted += id
                }
                deleted
            }
        }

    // ------------------------------------------------------------- Memories screen API

    /** Memories for the Memories screen, newest first, optionally filtered by keywords. */
    suspend fun list(namespace: String, query: String = "", limit: Int = DEFAULT_LIST_LIMIT): List<StoredMemory> =
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                val candidates = listLocked(namespace, MAX_SEARCH_CANDIDATES)
                if (query.isBlank()) {
                    candidates.take(limit)
                } else {
                    MemorySearchRanker.rank(query, candidates, limit)
                }
            }
        }

    suspend fun count(namespace: String): Int = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            readableDatabase.query(
                TABLE_MEMORY,
                arrayOf("COUNT(*)"),
                "$COL_NAMESPACE = ?",
                arrayOf(namespace),
                null,
                null,
                null,
            ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) }
        }
    }

    suspend fun clear(namespace: String): Unit = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            writableDatabase.delete(TABLE_MEMORY, "$COL_NAMESPACE = ?", arrayOf(namespace))
        }
    }

    // ------------------------------------------------------------- internals

    private fun namespaceOrDefault(namespace: String?): String = namespace ?: DEFAULT_NAMESPACE

    private fun valuesOf(
        recordId: String,
        namespace: String,
        doc: TextDocument,
        createdAt: Long,
        updatedAt: Long,
    ): ContentValues = ContentValues().apply {
        put(COL_RECORD_ID, recordId)
        put(COL_NAMESPACE, namespace)
        put(COL_CONTENT, doc.content)
        put(COL_ROLE, doc.metadata[ConversationMemoryExtractor.METADATA_ROLE] as? String ?: "")
        put(COL_CREATED_AT, createdAt)
        put(COL_UPDATED_AT, updatedAt)
    }

    private fun listLocked(namespace: String, limit: Int): List<StoredMemory> =
        queryMemories(readableDatabase, namespace, limit)

    private fun queryMemories(db: SQLiteDatabase, namespace: String, limit: Int): List<StoredMemory> {
        val memories = mutableListOf<StoredMemory>()
        db.query(
            TABLE_MEMORY,
            arrayOf(COL_RECORD_ID, COL_NAMESPACE, COL_CONTENT, COL_ROLE, COL_CREATED_AT, COL_UPDATED_AT),
            "$COL_NAMESPACE = ?",
            arrayOf(namespace),
            null,
            null,
            "$COL_UPDATED_AT DESC",
            limit.toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                memories += StoredMemory(
                    recordId = cursor.getString(0),
                    namespace = cursor.getString(1),
                    content = cursor.getString(2),
                    role = cursor.getString(3),
                    createdAtMs = cursor.getLong(4),
                    updatedAtMs = cursor.getLong(5),
                )
            }
        }
        return memories
    }

    /**
     * Removes legacy duplicate rows created before extraction was user-only and the store
     * gained near-duplicate suppression: each fact was stored once from the user's message
     * and once from the assistant's acknowledgement. Keeps the user statement and drops any
     * other row that says the same thing.
     */
    private fun cleanupLegacyDuplicates(db: SQLiteDatabase) {
        val namespaces = mutableSetOf<String>()
        db.query(TABLE_MEMORY, arrayOf(COL_NAMESPACE), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) namespaces += cursor.getString(0)
        }
        namespaces.forEach { namespace ->
            val rows = queryMemories(db, namespace, MAX_SEARCH_CANDIDATES)
            val ordered = rows.sortedWith(
                compareBy<StoredMemory> { if (it.role == "user") 0 else 1 }
                    .thenByDescending { it.updatedAtMs },
            )
            val kept = mutableListOf<String>()
            ordered.forEach { row ->
                if (kept.any { MemoryDuplicateDetector.isDuplicate(it, row.content) }) {
                    db.delete(
                        TABLE_MEMORY,
                        "$COL_RECORD_ID = ? AND $COL_NAMESPACE = ?",
                        arrayOf(row.recordId, namespace),
                    )
                } else {
                    kept += row.content
                }
            }
        }
    }

    /**
     * Rewrites legacy notes saved before directive prefixes were stripped, so rows like
     * "Remember that I'm from Bogura" become "I'm from Bogura". Rows that collapse to the
     * same fact are removed and the surviving row's id is recomputed to match the
     * content-hash used by new ingestion.
     */
    private fun normalizeLegacyContent(db: SQLiteDatabase) {
        val namespaces = mutableSetOf<String>()
        db.query(TABLE_MEMORY, arrayOf(COL_NAMESPACE), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) namespaces += cursor.getString(0)
        }
        namespaces.forEach { namespace ->
            val rows = queryMemories(db, namespace, MAX_SEARCH_CANDIDATES)
            val kept = mutableListOf<String>()
            rows.forEach { row ->
                val normalized = ConversationMemoryExtractor.normalizeContent(row.content)
                val drop = normalized.length < ConversationMemoryExtractor.MIN_CONTENT_CHARS ||
                    kept.any { MemoryDuplicateDetector.isDuplicate(it, normalized) }
                if (drop) {
                    db.delete(
                        TABLE_MEMORY,
                        "$COL_RECORD_ID = ? AND $COL_NAMESPACE = ?",
                        arrayOf(row.recordId, namespace),
                    )
                } else {
                    kept += normalized
                    if (normalized != row.content) {
                        val newId = ConversationMemoryExtractor.recordId(row.role, normalized)
                        db.delete(
                            TABLE_MEMORY,
                            "$COL_RECORD_ID = ? AND $COL_NAMESPACE = ?",
                            arrayOf(row.recordId, namespace),
                        )
                        db.insertWithOnConflict(
                            TABLE_MEMORY,
                            null,
                            ContentValues().apply {
                                put(COL_RECORD_ID, newId)
                                put(COL_NAMESPACE, namespace)
                                put(COL_CONTENT, normalized)
                                put(COL_ROLE, row.role)
                                put(COL_CREATED_AT, row.createdAtMs)
                                put(COL_UPDATED_AT, row.updatedAtMs)
                            },
                            SQLiteDatabase.CONFLICT_IGNORE,
                        )
                    }
                }
            }
        }
    }

    private fun getByRecordIdLocked(recordId: String, namespace: String): TextDocument? {
        readableDatabase.query(
            TABLE_MEMORY,
            arrayOf(COL_CONTENT, COL_ROLE, COL_CREATED_AT, COL_UPDATED_AT),
            "$COL_RECORD_ID = ? AND $COL_NAMESPACE = ?",
            arrayOf(recordId, namespace),
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return MemoryRecord(
                content = cursor.getString(0),
                id = recordId,
                metadata = mapOf(
                    ConversationMemoryExtractor.METADATA_ROLE to cursor.getString(1),
                    ConversationMemoryExtractor.METADATA_TIMESTAMP to cursor.getLong(3),
                ),
            )
        }
    }

    /** Keeps the newest [MAX_RECORDS_PER_NAMESPACE] memories, dropping the stalest beyond it. */
    private fun pruneLocked(namespace: String) {
        writableDatabase.execSQL(
            """
            DELETE FROM $TABLE_MEMORY
            WHERE $COL_NAMESPACE = ? AND $COL_RECORD_ID NOT IN (
                SELECT $COL_RECORD_ID FROM $TABLE_MEMORY
                WHERE $COL_NAMESPACE = ?
                ORDER BY $COL_UPDATED_AT DESC
                LIMIT $MAX_RECORDS_PER_NAMESPACE
            );
            """.trimIndent(),
            arrayOf(namespace, namespace),
        )
    }

    private fun StoredMemory.toRecord(): TextDocument = MemoryRecord(
        content = content,
        id = recordId,
        metadata = mapOf(
            ConversationMemoryExtractor.METADATA_ROLE to role,
            ConversationMemoryExtractor.METADATA_TIMESTAMP to updatedAtMs,
        ),
    )

    companion object {
        const val DEFAULT_NAMESPACE = "device"
        const val MAX_RECORDS_PER_NAMESPACE = 500
        const val MAX_SEARCH_CANDIDATES = 4_000
        const val DEFAULT_LIST_LIMIT = 200
        private const val DATABASE_NAME = "naira_memory.db"
        private const val DATABASE_VERSION = 3

        @Volatile
        private var instance: SqliteMemoryStorage? = null

        /** One shared helper per process so the agent and Memories screen use one SQLite connection. */
        fun getInstance(context: Context): SqliteMemoryStorage =
            instance ?: synchronized(this) {
                instance ?: SqliteMemoryStorage(context.applicationContext, DATABASE_NAME).also { instance = it }
            }

        /** Namespace for a signed-in user, or the shared device scope when signed out. */
        fun namespaceFor(userId: String?): String =
            userId?.takeIf(String::isNotBlank)?.let { "user:$it" } ?: DEFAULT_NAMESPACE
    }
}
