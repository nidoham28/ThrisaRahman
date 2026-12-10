package com.naira.assistant.core.service

import android.content.Context

internal data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
)

internal class SupabaseSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(): SupabaseSession? {
        val accessToken = prefs.getString(KEY_ACCESS, null)?.takeIf(String::isNotBlank) ?: return null
        val refreshToken = prefs.getString(KEY_REFRESH, null).orEmpty()
        val userId = prefs.getString(KEY_USER_ID, null)?.takeIf(String::isNotBlank) ?: return null
        val email = prefs.getString(KEY_EMAIL, null).orEmpty()
        return SupabaseSession(accessToken, refreshToken, userId, email)
    }

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val PREFS_NAME = "supabase_auth"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EMAIL = "email"
    }
}
