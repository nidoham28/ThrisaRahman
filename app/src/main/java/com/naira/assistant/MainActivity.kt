package com.naira.assistant

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.naira.assistant.core.navigation.NairaNavScaffold
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseConfig
import com.naira.assistant.core.theme.NairaTheme
import com.naira.assistant.domain.settings.UserSettingsStorage

class MainActivity : ComponentActivity() {
    private val passwordRecoveryCallback = mutableStateOf(false)
    private val emailConfirmationCallback = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),

            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        handleAuthCallback(intent)

        setContent {
            val themePreference = remember { UserSettingsStorage() }.getTheme()
            val darkTheme = when (themePreference.lowercase()) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            NairaTheme(darkTheme = darkTheme) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    NairaNavScaffold(
                        emailConfirmationCallback = emailConfirmationCallback.value,
                        passwordRecoveryCallback = passwordRecoveryCallback.value,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    private fun handleAuthCallback(intent: Intent?) {
        val callbackIntent = intent ?: return
        val authService = SupabaseAuthService(applicationContext)
        if (!authService.isAuthCallback(callbackIntent)) return

        val callbackError = authService.authCallbackError(callbackIntent)
        if (callbackError != null) {
            showAuthCallbackError(authService, IllegalStateException(callbackError))
            return
        }
        if (!authService.hasAuthCallbackPayload(callbackIntent)) {
            showAuthCallbackError(
                authService,
                IllegalStateException(getString(R.string.auth_callback_incomplete)),
            )
            return
        }
        if (!SupabaseConfig.isConfigured) {
            showAuthCallbackError(
                authService,
                IllegalStateException("Supabase isn't configured"),
            )
            return
        }

        passwordRecoveryCallback.value = authService.isPasswordRecoveryCallback(callbackIntent)
        emailConfirmationCallback.value = authService.isSignupConfirmationCallback(callbackIntent)

        authService.handleAuthCallback(
            intent = callbackIntent,
            onSessionSuccess = {
                if (authService.isSignupConfirmationCallback(callbackIntent)) {
                    runOnUiThread {
                        Toast.makeText(
                            this,
                            getString(R.string.auth_email_confirmed),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            },
            onError = { error ->
                runOnUiThread { showAuthCallbackError(authService, error) }
            },
        )
    }

    private fun showAuthCallbackError(
        authService: SupabaseAuthService,
        error: Throwable,
    ) {
        if (BuildConfig.DEBUG) {
            Log.e(
                SupabaseAuthService.TAG,
                "Supabase callback rejected (${error.javaClass.simpleName}): ${authService.friendlyMessage(error)}",
            )
        }
        Toast.makeText(this, authService.friendlyMessage(error), Toast.LENGTH_LONG).show()
    }
}
