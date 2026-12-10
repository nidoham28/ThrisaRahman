package com.naira.assistant.core.service

import com.naira.assistant.BuildConfig

internal object SupabaseConfig {
    const val AUTH_CALLBACK_SCHEME = "naira"
    const val AUTH_CALLBACK_HOST = "auth-callback"

    val url: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() = url.isNotEmpty() && anonKey.isNotEmpty()

    fun requireConfigured() {
        require(isConfigured) {
            "Supabase isn't configured. Set SUPABASE_URL and SUPABASE_ANON_KEY in local.properties, Gradle properties, or environment variables, then sync Gradle."
        }
    }
}
