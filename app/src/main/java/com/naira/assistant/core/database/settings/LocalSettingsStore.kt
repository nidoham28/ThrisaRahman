package com.naira.assistant.core.database.settings

import android.content.Context

/**
 * Small SharedPreferences-shaped facade over [SqliteSettingsDatabase] for one
 * preference scope. Existing storage classes use the same calls they used
 * with SharedPreferences (`getString`, `getBoolean`, `edit { putX(...) }`)
 * while every read and write hits the local SQLite database.
 */
class LocalSettingsStore(context: Context, private val scope: String) {
    private val appContext = context.applicationContext
    private val database: SqliteSettingsDatabase by lazy {
        SqliteSettingsDatabase.getInstance(appContext).also {
            it.migratePreferences(appContext, scope)
        }
    }

    fun getString(key: String, defaultValue: String? = null): String? =
        database.getString(scope, key) ?: defaultValue

    fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        database.getString(scope, key)?.let { raw ->
            when (raw.lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
        } ?: defaultValue

    fun getInt(key: String, defaultValue: Int): Int =
        database.getString(scope, key)?.toIntOrNull() ?: defaultValue

    fun getLong(key: String, defaultValue: Long): Long =
        database.getString(scope, key)?.toLongOrNull() ?: defaultValue

    fun contains(key: String): Boolean = database.getString(scope, key) != null

    fun putString(key: String, value: String) = database.putString(scope, key, value)
    fun putBoolean(key: String, value: Boolean) = database.putString(scope, key, value.toString())
    fun putInt(key: String, value: Int) = database.putString(scope, key, value.toString())
    fun putLong(key: String, value: Long) = database.putString(scope, key, value.toString())

    fun remove(key: String) = database.remove(scope, key)
    fun clear() = database.clear(scope)
    fun all(): Map<String, String> = database.getAll(scope)

    /** Executes [block] immediately; mirrors `SharedPreferences.edit {}` call sites. */
    inline fun edit(block: LocalSettingsStore.() -> Unit) {
        block()
    }
}
