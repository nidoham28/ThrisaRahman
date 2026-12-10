package com.naira.assistant.core.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.naira.assistant.BuildConfig
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import androidx.core.net.toUri

enum class UpdateResult { Updated, ReauthenticationRequired }
enum class RegisterResult { SignedIn, ConfirmationRequired }

sealed interface SupabaseSessionStatus {
    data object Authenticated : SupabaseSessionStatus
    data object NotAuthenticated : SupabaseSessionStatus
}

data class SupabaseUser(val uid: String, val email: String)

class SupabaseAuthService(
    context: Context = applicationContext
        ?: throw IllegalStateException("Initialize SupabaseAuthService from Application.onCreate."),
) {
    private val legacySessionStore = SupabaseSessionStore(context)
    private val supabase
        get() = SupabaseClientProvider.client

    val sessionStatus: StateFlow<SupabaseSessionStatus> = SupabaseClientProvider.sessionStatus

    suspend fun awaitInitialization() {
        if (!SupabaseConfig.isConfigured) {
            SupabaseClientProvider.setNotAuthenticated()
            return
        }
        val auth = supabase.auth
        auth.awaitInitialization()
        if (auth.currentSessionOrNull() == null) {
            legacySessionStore.get()?.let { legacy ->
                if (legacy.refreshToken.isNotBlank()) {
                    auth.importSession(auth.refreshSession(legacy.refreshToken))
                } else {
                    auth.importAuthToken(legacy.accessToken, retrieveUser = true)
                }
                legacySessionStore.clear()
            }
        } else {
            legacySessionStore.clear()
        }
        SupabaseClientProvider.syncSessionStatus()
    }

    fun isLoggedIn(): Boolean {
        if (!SupabaseConfig.isConfigured) return legacySessionStore.get() != null
        return supabase.auth.currentSessionOrNull() != null || legacySessionStore.get() != null
    }

    fun currentUser(): SupabaseUser? {
        if (SupabaseConfig.isConfigured) {
            supabase.auth.currentUserOrNull()?.let { user ->
                return SupabaseUser(user.id, user.email.orEmpty())
            }
        }
        return legacySessionStore.get()?.let { SupabaseUser(it.userId, it.email) }
    }

    suspend fun verifySessionWithServer(): Result<Boolean> = runSuspendCatching("session verification") {
        if (!SupabaseConfig.isConfigured || supabase.auth.currentSessionOrNull() == null) {
            return@runSuspendCatching false
        }
        supabase.auth.retrieveUserForCurrentSession(updateSession = true)
        SupabaseClientProvider.syncSessionStatus()
        true
    }

    suspend fun login(email: String, password: String): Result<Unit> = runSuspendCatching("login") {
        SupabaseConfig.requireConfigured()
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        legacySessionStore.clear()
        SupabaseClientProvider.syncSessionStatus()
    }

    suspend fun register(email: String, password: String): Result<RegisterResult> =
        runSuspendCatching("signup") {
            SupabaseConfig.requireConfigured()
            val user = supabase.auth.signUpWith(Email) {
                this.email = email.trim()
                this.password = password
            }
            legacySessionStore.clear()
            SupabaseClientProvider.syncSessionStatus()
            if (user == null) RegisterResult.SignedIn else RegisterResult.ConfirmationRequired
        }

    suspend fun logout(): Result<Unit> = runSuspendCatching("logout") {
        if (SupabaseConfig.isConfigured && supabase.auth.currentSessionOrNull() != null) {
            supabase.auth.signOut()
        }
        legacySessionStore.clear()
        SupabaseClientProvider.setNotAuthenticated()
    }

    suspend fun forgotPassword(email: String, redirectUrl: String? = null): Result<Unit> =
        runSuspendCatching("password reset email") {
            SupabaseConfig.requireConfigured()
            supabase.auth.resetPasswordForEmail(email = email.trim(), redirectUrl = redirectUrl)
        }

    @Suppress("UNUSED_PARAMETER")
    suspend fun updatePassword(
        newPassword: String,
        reauthNonce: String? = null,
    ): Result<UpdateResult> = runSuspendCatching("password update") {
        SupabaseConfig.requireConfigured()
        val auth = supabase.auth
        check(auth.currentSessionOrNull() != null) { "Sign in is required." }
        try {
            auth.updateUser { password = newPassword }
            UpdateResult.Updated
        } catch (error: RestException) {
            if (error.statusCode == 401 || error.statusCode == 403) {
                UpdateResult.ReauthenticationRequired
            } else {
                throw error
            }
        }
    }

    suspend fun reauthenticate(): Result<Unit> = runSuspendCatching("reauthentication") {
        val email = currentUser()?.email ?: error("Sign in is required.")
        forgotPassword(email).getOrThrow()
    }

    fun isAuthCallback(intent: Intent): Boolean =
        intent.data?.let { uri ->
            uri.scheme == SupabaseConfig.AUTH_CALLBACK_SCHEME &&
                uri.host == SupabaseConfig.AUTH_CALLBACK_HOST
        } == true

    fun isPasswordRecoveryCallback(intent: Intent): Boolean =
        callbackParameter(intent, "type") == "recovery"

    fun isSignupConfirmationCallback(intent: Intent): Boolean =
        callbackParameter(intent, "type") == "signup"

    fun authCallbackError(intent: Intent): String? =
        callbackParameter(intent, "error_description")?.takeIf(String::isNotBlank)
            ?: callbackParameter(intent, "error")?.takeIf(String::isNotBlank)

    fun hasAuthCallbackPayload(intent: Intent): Boolean =
        intent.data?.let { uri ->
            !uri.encodedFragment.isNullOrBlank() ||
                !uri.getQueryParameter("code").isNullOrBlank()
        } == true

    fun handleAuthCallback(
        intent: Intent,
        onSessionSuccess: () -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        SupabaseConfig.requireConfigured()
        supabase.handleDeeplinks(
            intent = intent,
            onSessionSuccess = {
                SupabaseClientProvider.syncSessionStatus()
                if (BuildConfig.DEBUG) Log.d(TAG, "Authentication callback completed")
                onSessionSuccess()
            },
            onError = { error ->
                if (error is CancellationException) throw error
                logAuthFailure("callback", error)
                onError(error)
            },
        )
    }

    fun passwordError(value: String): String? = when {
        value.length < 8 -> "At least 8 characters"
        value.none { it.isLetter() } -> "Must contain a letter"
        value.none { it.isDigit() } -> "Must contain a number"
        else -> null
    }

    fun friendlyMessage(error: Throwable): String = AuthErrorMessages.messageFor(error)

    private inline fun <T> runSuspendCatching(
        operation: String = "auth",
        block: () -> T,
    ): Result<T> =
        try {
            Result.success(block().also {
                if (BuildConfig.DEBUG) Log.d(TAG, "Supabase $operation succeeded")
            })
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            logAuthFailure(operation, error)
            Result.failure(error)
        }

    private fun callbackParameter(intent: Intent, name: String): String? {
        val uri = intent.data ?: return null
        return uri.getQueryParameter(name)
            ?: uri.encodedFragment
                ?.let { "https://callback/?$it".toUri().getQueryParameter(name) }
    }

    private fun logAuthFailure(operation: String, error: Throwable) {
        if (!BuildConfig.DEBUG) return
        val message = error.message.orEmpty()
            .replace(
                Regex("(?i)(bearer\\s+)[^\\s,\"}]+"),
                $$"$1[redacted]",
            )
            .replace(
                Regex("(?i)(access_token|refresh_token|apikey|api_key|anon[_-]?key)(\\s*[=:]\\s*)[^&\\s,\\\"}]+"),
            ) { match ->
                "${match.groupValues[1]}${match.groupValues[2]}[redacted]"
            }
            .replace(
                Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE),
                "[email]",
            )
            .take(240)
            .ifBlank { "No server message" }
        val statusCode = (error as? RestException)?.statusCode?.let { " HTTP $it" }.orEmpty()
        Log.e(TAG, "Supabase $operation failed (${error.javaClass.simpleName})$statusCode: $message")
    }

    companion object {
        const val TAG = "SupabaseAuth"

        @Volatile
        var applicationContext: Context? = null
            private set

        fun initialize(context: Context) {
            applicationContext = context.applicationContext
            if (!SupabaseConfig.isConfigured) {
                if (BuildConfig.DEBUG) {
                    Log.e(TAG, "Supabase config missing: set SUPABASE_URL and SUPABASE_ANON_KEY.")
                }
                return
            }
            SupabaseClientProvider.initialize()
            if (BuildConfig.DEBUG) Log.d(TAG, "Supabase client initialized")
        }
    }
}

internal object AuthErrorMessages {
    fun messageFor(error: Throwable): String {
        val message = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return when {
            "supabase isn't configured" in message || "supabase is not configured" in message ->
                "Supabase isn't configured for this build. Add the project URL and publishable key to local.properties, Gradle properties, or environment variables, then sync Gradle."
            "invalid login" in message || "invalid credentials" in message -> "Incorrect email or password."
            "already registered" in message || "already exists" in message || "email_exists" in message ->
                "An account with this email already exists."
            "email address" in message && "invalid" in message -> "Enter a valid email address."
            "email_not_confirmed" in message || "email not confirmed" in message ->
                "Confirm your email from the message in your inbox, then sign in."
            "otp_expired" in message || "token has expired" in message || "link is invalid" in message ->
                "This authentication link is invalid or expired. Request a new link and try again."
            "access_denied" in message || "user denied" in message ->
                "The authentication request was cancelled. Please try again."
            "weak" in message || "password" in message && "least" in message -> "That password is too weak. Try a longer one."
            "signup" in message && ("disabled" in message || "not allowed" in message) -> "Account registration is currently disabled."
            "rate limit" in message || "over_email_send_rate_limit" in message || "too many requests" in message ->
                "Too many requests were made. Please wait a moment and try again."
            "network" in message || "connection" in message || "connect" in message ||
                "timeout" in message || "timed out" in message || "failed to fetch" in message ->
                "Couldn't connect. Check your internet connection and try again."
            "not found" in message -> "No account was found with that email."
            "authentication link is incomplete" in message ->
                "This authentication link is incomplete or expired. Request a new one and try again."
            else -> "Something went wrong. Please try again."
        }
    }
}
