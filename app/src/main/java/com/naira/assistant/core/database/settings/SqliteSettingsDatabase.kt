package com.naira.assistant.core.database.settings

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.concurrent.ConcurrentHashMap

/**
 * Local SQLite database that holds every stored setting.
 *
 * Settings used to live in a mix of SharedPreferences files and in-memory
 * singletons (some of which were only populated by the old Supabase sync).
 * They now all live in the `settings` table keyed by preference scope
 * (`prefs`) and key, which gives the app one durable local source of truth
 * and makes a full backup a single table snapshot.
 *
 * The legacy SharedPreferences values are copied once per scope under an
 * `INSERT OR IGNORE` strategy, so an existing install keeps its settings and
 * a value already written to the database is never overwritten by stale
 * preferences. The migration markers live in `settings_migrations`.
 */
internal class SqliteSettingsDatabase private constructor(
    context: Context,
) : SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SETTINGS (
                $COL_SCOPE TEXT NOT NULL,
                $COL_KEY   TEXT NOT NULL,
                $COL_VALUE TEXT NOT NULL,
                PRIMARY KEY ($COL_SCOPE, $COL_KEY)
            );
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_MIGRATIONS (
                $COL_SCOPE TEXT PRIMARY KEY,
                $COL_MIGRATED_AT INTEGER NOT NULL
            );
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations.
    }

    @Synchronized
    fun migratePreferences(context: Context, scope: String) {
        if (isMigrated(scope)) return
        val preferences = context.applicationContext
            .getSharedPreferences(scope, Context.MODE_PRIVATE)
        val values = preferences.all
        val db = writableDatabase
        db.beginTransaction()
        try {
            values.forEach { (key, value) ->
                val encoded = encodePreferenceValue(value) ?: return@forEach
                val row = ContentValues().apply {
                    put(COL_SCOPE, scope)
                    put(COL_KEY, key)
                    put(COL_VALUE, encoded)
                }
                // Existing database values win; only missing keys are imported.
                db.insertWithOnConflict(
                    TABLE_SETTINGS,
                    null,
                    row,
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
            }
            markMigrated(db, scope)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun getString(scope: String, key: String): String? {
        readableDatabase.query(
            TABLE_SETTINGS,
            arrayOf(COL_VALUE),
            "$COL_SCOPE = ? AND $COL_KEY = ?",
            arrayOf(scope, key),
            null,
            null,
            null,
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    @Synchronized
    fun putString(scope: String, key: String, value: String) {
        val row = ContentValues().apply {
            put(COL_SCOPE, scope)
            put(COL_KEY, key)
            put(COL_VALUE, value)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_SETTINGS,
            null,
            row,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    @Synchronized
    fun remove(scope: String, key: String) {
        writableDatabase.delete(
            TABLE_SETTINGS,
            "$COL_SCOPE = ? AND $COL_KEY = ?",
            arrayOf(scope, key),
        )
    }

    @Synchronized
    fun clear(scope: String) {
        writableDatabase.delete(TABLE_SETTINGS, "$COL_SCOPE = ?", arrayOf(scope))
    }

    @Synchronized
    fun getAll(scope: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        readableDatabase.query(
            TABLE_SETTINGS,
            arrayOf(COL_KEY, COL_VALUE),
            "$COL_SCOPE = ?",
            arrayOf(scope),
            null,
            null,
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result[cursor.getString(0)] = cursor.getString(1)
            }
        }
        return result
    }

    /** Full settings snapshot grouped by preference scope, for cloud backup. */
    @Synchronized
    fun exportSnapshot(): Map<String, Map<String, String>> {
        val snapshot = LinkedHashMap<String, LinkedHashMap<String, String>>()
        readableDatabase.query(
            TABLE_SETTINGS,
            arrayOf(COL_SCOPE, COL_KEY, COL_VALUE),
            null,
            null,
            null,
            null,
            "$COL_SCOPE ASC, $COL_KEY ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val scope = cursor.getString(0)
                if (scope in DEVICE_LOCAL_SCOPES) continue
                val key = cursor.getString(1)
                val value = cursor.getString(2)
                snapshot.getOrPut(scope) { LinkedHashMap() }[key] = value
            }
        }
        return snapshot
    }

    /**
     * Replaces every portable local setting with [snapshot] in one transaction.
     *
     * A failed restore leaves the existing database untouched. Device-bound
     * scopes (values encrypted with this device's Keystore key) are never
     * deleted or overwritten, and migration markers are kept because they
     * describe the prefs files, not settings.
     */
    @Synchronized
    fun importSnapshot(snapshot: Map<String, Map<String, String>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val deviceScopes = DEVICE_LOCAL_SCOPES.toTypedArray()
            val placeholders = deviceScopes.joinToString(",") { "?" }
            db.delete(TABLE_SETTINGS, "$COL_SCOPE NOT IN ($placeholders)", deviceScopes)
            snapshot.forEach { (scope, entries) ->
                if (scope in DEVICE_LOCAL_SCOPES) return@forEach
                entries.forEach { (key, value) ->
                    val row = ContentValues().apply {
                        put(COL_SCOPE, scope)
                        put(COL_KEY, key)
                        put(COL_VALUE, value)
                    }
                    db.insertWithOnConflict(
                        TABLE_SETTINGS,
                        null,
                        row,
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun isMigrated(scope: String): Boolean = readableDatabase.query(
        TABLE_MIGRATIONS,
        arrayOf(COL_SCOPE),
        "$COL_SCOPE = ?",
        arrayOf(scope),
        null,
        null,
        null,
    ).use { it.moveToFirst() }

    private fun markMigrated(db: SQLiteDatabase, scope: String) {
        db.insertWithOnConflict(
            TABLE_MIGRATIONS,
            null,
            ContentValues().apply {
                put(COL_SCOPE, scope)
                put(COL_MIGRATED_AT, System.currentTimeMillis())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun encodePreferenceValue(value: Any?): String? = when (value) {
        null -> null
        is String -> value
        is Boolean -> value.toString()
        is Int -> value.toString()
        is Long -> value.toString()
        is Float -> value.toString()
        is Set<*> -> value.joinToString(",")
        else -> value.toString()
    }

    companion object {
        private const val DATABASE_NAME = "naira_settings.db"
        private const val DATABASE_VERSION = 1

        const val TABLE_SETTINGS = "settings"
        const val COL_SCOPE = "scope"
        const val COL_KEY = "key"
        const val COL_VALUE = "value"

        const val TABLE_MIGRATIONS = "settings_migrations"
        const val COL_MIGRATED_AT = "migrated_at"

        /** Scopes encrypted with this device's Keystore key; never exported or restored. */
        val DEVICE_LOCAL_SCOPES = setOf("encrypted_provider_credentials")

        /** Every SharedPreferences file whose values move into the local settings database. */
        val LEGACY_PREFERENCE_SCOPES = setOf(
            "account_settings",
            "speech_settings",
            "api_key_prefs",
            "assistant_settings",
            "user_settings",
            "background_wake_word",
            "interface_settings",
            "long_term_memory",
            "network_settings",
            "skills_settings",
            "assistant_mode_access",
            "encrypted_provider_credentials",
            "saved_email_contacts",
            "sandbox_settings",
        )

        @Volatile
        private var instance: SqliteSettingsDatabase? = null

        fun getInstance(context: Context): SqliteSettingsDatabase {
            val appContext = context.applicationContext
            return instance ?: synchronized(this) {
                instance ?: SqliteSettingsDatabase(appContext).also { instance = it }
            }
        }

        /** Migrates every known legacy preference file before old cleanup can clear it. */
        fun migrateAllKnownPreferences(context: Context) {
            val database = getInstance(context)
            LEGACY_PREFERENCE_SCOPES.forEach { scope ->
                database.migratePreferences(context.applicationContext, scope)
            }
        }
    }
}
