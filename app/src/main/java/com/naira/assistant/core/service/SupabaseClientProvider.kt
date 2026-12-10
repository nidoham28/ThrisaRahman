package com.naira.assistant.core.service

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal object SupabaseClientProvider {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableSessionStatus =
        MutableStateFlow<SupabaseSessionStatus>(SupabaseSessionStatus.NotAuthenticated)

    @Volatile
    private var instance: SupabaseClient? = null

    @Volatile
    private var sessionObserverStarted = false

    val sessionStatus: StateFlow<SupabaseSessionStatus> = mutableSessionStatus.asStateFlow()

    val client: SupabaseClient
        get() = instance ?: synchronized(this) {
            instance ?: createClient().also { created ->
                instance = created
                observeSession(created)
            }
        }

    fun initialize() {
        if (SupabaseConfig.isConfigured) client
    }

    fun syncSessionStatus() {
        val auth = client.auth
        mutableSessionStatus.value = if (auth.currentSessionOrNull() != null) {
            SupabaseSessionStatus.Authenticated
        } else {
            SupabaseSessionStatus.NotAuthenticated
        }
    }

    fun setNotAuthenticated() {
        mutableSessionStatus.value = SupabaseSessionStatus.NotAuthenticated
    }

    private fun createClient(): SupabaseClient {
        SupabaseConfig.requireConfigured()
        return createSupabaseClient(SupabaseConfig.url, SupabaseConfig.anonKey) {
            httpEngine = CIO.create()
            install(Auth) {
                scheme = SupabaseConfig.AUTH_CALLBACK_SCHEME
                host = SupabaseConfig.AUTH_CALLBACK_HOST
            }
            install(Postgrest)
            install(Realtime)
            install(Storage)
            install(Functions)
        }
    }

    private fun observeSession(client: SupabaseClient) {
        if (sessionObserverStarted) return
        sessionObserverStarted = true
        appScope.launch {
            client.auth.sessionStatus.collect { status ->
                mutableSessionStatus.value = when (status) {
                    is SessionStatus.Authenticated -> SupabaseSessionStatus.Authenticated
                    is SessionStatus.NotAuthenticated -> SupabaseSessionStatus.NotAuthenticated
                    else -> if (client.auth.currentSessionOrNull() != null) {
                        SupabaseSessionStatus.Authenticated
                    } else {
                        SupabaseSessionStatus.NotAuthenticated
                    }
                }
            }
        }
    }
}
