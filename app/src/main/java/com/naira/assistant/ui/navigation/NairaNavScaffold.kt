package com.naira.assistant.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import java.io.File
import com.naira.assistant.R
import com.naira.assistant.core.service.SupabaseAuthService
import com.naira.assistant.core.service.SupabaseSessionStatus
import com.naira.assistant.core.service.hasValidatedInternet
import com.naira.assistant.domain.LoginStateStorage
import com.naira.assistant.presentation.editor.screen.EditorScreen
import com.naira.assistant.presentation.auth.pages.LoginScreen
import com.naira.assistant.presentation.auth.pages.RegisterScreen
import com.naira.assistant.presentation.auth.pages.ResetPasswordScreen
import com.naira.assistant.presentation.extensions.DiscoverExtensionsScreen
import com.naira.assistant.presentation.extensions.ExtensionsScreen
import com.naira.assistant.presentation.main.MainScreen
import com.naira.assistant.presentation.memories.MemoriesScreen
import com.naira.assistant.presentation.plugins.PluginsScreen
import com.naira.assistant.presentation.schedule.ScheduleScreen
import com.naira.assistant.presentation.settings.screen.SettingsScreen
import com.naira.assistant.presentation.splash.SplashScreen
import com.nidoham.terminal.TermuxWorkspace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun NairaNavScaffold(
    modifier: Modifier = Modifier,
    passwordRecoveryCallback: Boolean = false,
    emailConfirmationCallback: Boolean = false,
) {
    val backStack = rememberNavBackStack(Screen.Splash)

    val context = LocalContext.current.applicationContext

    val loginStateStorage = remember(context) {
        LoginStateStorage(context)
    }

    // Shared authentication service.
    val authService = remember {
        SupabaseAuthService()
    }

    var checkingSignIn by remember {
        mutableStateOf(true)
    }

    var startupOffline by remember {
        mutableStateOf(false)
    }

    var canContinueOffline by remember {
        mutableStateOf(false)
    }

    var retryStartup by remember {
        mutableIntStateOf(0)
    }

    var loginNotice by remember {
        mutableStateOf<String?>(null)
    }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        entryProvider = { key ->
            when (val screen = key as Screen) {
                is Screen.Splash -> {
                    NavEntry(key) {
                        LaunchedEffect(retryStartup, passwordRecoveryCallback, emailConfirmationCallback) {

                            checkingSignIn = true
                            startupOffline = false
                            canContinueOffline = false

                            try {
                                authService.awaitInitialization()

                                if (passwordRecoveryCallback) {
                                    navigateToRoot(backStack, Screen.ForgotPassword)
                                    checkingSignIn = false
                                    return@LaunchedEffect
                                }

                                if (emailConfirmationCallback) {
                                    val signedIn = withTimeoutOrNull(15_000L.milliseconds) {
                                        authService.sessionStatus.first {
                                            it is SupabaseSessionStatus.Authenticated
                                        }
                                        true
                                    } ?: false
                                    if (signedIn) {
                                        loginStateStorage.saveLoggedIn(true)
                                        navigateToRoot(backStack, Screen.Main)
                                    } else {
                                        navigateToRoot(backStack, Screen.Login)
                                        loginNotice = context.getString(R.string.auth_email_confirmed_sign_in)
                                    }
                                    checkingSignIn = false
                                    return@LaunchedEffect
                                }

                                val cachedLogin =
                                    loginStateStorage.getLastKnownLoggedIn() == true

                                val hasInternet = hasValidatedInternet(context)

                                if (!hasInternet) {
                                    canContinueOffline = cachedLogin
                                    startupOffline = true
                                    checkingSignIn = false
                                    return@LaunchedEffect
                                }

                                authService.verifySessionWithServer().fold(

                                    onSuccess = { isLoggedIn ->

                                        loginStateStorage.saveLoggedIn(isLoggedIn)

                                        navigateToRoot(
                                            backStack = backStack,
                                            destination = if (isLoggedIn) {
                                                Screen.Main
                                            } else {
                                                Screen.Login
                                            }
                                        )
                                    },

                                    onFailure = {
                                        canContinueOffline = cachedLogin
                                        startupOffline = true
                                        checkingSignIn = false
                                    }
                                )

                            } catch (error: CancellationException) {
                                throw error

                            } catch (_: Exception) {
                                val cachedLogin =
                                    loginStateStorage.getLastKnownLoggedIn() == true

                                canContinueOffline = cachedLogin
                                startupOffline = true
                                checkingSignIn = false
                            }
                        }

                        SplashScreen(
                            isChecking = checkingSignIn,
                            isOffline = startupOffline,
                            canContinueOffline = canContinueOffline,

                            onRetry = {
                                retryStartup++
                            },

                            onContinueOffline = {
                                navigateToRoot(
                                    backStack = backStack,
                                    destination = Screen.Main
                                )
                            }
                        )
                    }
                }

                is Screen.Login -> {
                    NavEntry(key) {
                        LoginScreen(
                            authService = authService,

                            onLoggedIn = {
                                loginStateStorage.saveLoggedIn(true)

                                navigateToRoot(
                                    backStack,
                                    Screen.Main
                                )
                            },

                            onRegisterClick = {
                                backStack.add(Screen.Register)
                            },

                            onForgotPasswordClick = {
                                backStack.add(Screen.ForgotPassword)
                            },

                            notice = loginNotice,

                            onNoticeShown = {
                                loginNotice = null
                            }
                        )
                    }
                }

                is Screen.Register -> {
                    NavEntry(key) {
                        RegisterScreen(
                            authService = authService,

                            onBack = {
                                backStack.removeLastOrNull()
                            },

                            onRegistered = {

                                loginStateStorage.saveLoggedIn(true)

                                navigateToRoot(
                                    backStack,
                                    Screen.Main
                                )
                            },

                            onRequiresConfirmation = {

                                navigateToRoot(
                                    backStack,
                                    Screen.Login
                                )

                                loginNotice = "Check your email to confirm your account, then sign in."
                            },

                            onLogin = {
                                backStack.removeLastOrNull()
                            }
                        )
                    }
                }

                is Screen.ForgotPassword -> {
                    NavEntry(key) {
                        ResetPasswordScreen(
                            authService = authService,

                            onBack = {
                                backStack.removeLastOrNull()
                            },

                            onCompleted = {

                                navigateToRoot(
                                    backStack,
                                    Screen.Login
                                )

                                loginNotice = "Password updated. Sign in with your new password."
                            }
                        )
                    }
                }

                is Screen.Main -> {
                    NavEntry(key) {
                        MainScreen(
                            onOpenSettings = {
                                backStack.add(Screen.Settings)
                            },

                            onOpenSchedule = {
                                backStack.add(Screen.Schedule)
                            },

                            onOpenPlugins = {
                                backStack.add(Screen.Plugins)
                            },

                            onOpenSkills = {
                                backStack.add(Screen.Extensions)
                            },

                            onOpenMemories = {
                                backStack.add(Screen.Memories)
                            },

                            onOpenEditor = { relativePath ->
                                backStack.add(Screen.Editor(relativePath))
                            }
                        )
                    }
                }

                is Screen.Editor -> {
                    NavEntry(key) {
                        val editorContext = LocalContext.current.applicationContext
                        val root = remember(editorContext) {
                            File(editorContext.filesDir, TermuxWorkspace.DIRECTORY_NAME)
                        }
                        val file = remember(root, screen.relativePath) {
                            File(root, screen.relativePath)
                        }

                        Box(
                            modifier = Modifier.wrapContentSize()
                                .padding(top = 20.dp)
                        ){
                            EditorScreen(
                                file = file,
                                relativePath = screen.relativePath,
                                root = root,
                                onClose = { backStack.removeLastOrNull() },
                            )
                        }
                    }
                }

                is Screen.Memories -> {
                    NavEntry(key) {
                        MemoriesScreen(
                            onBack = {
                                backStack.removeLastOrNull()
                            }
                        )
                    }
                }

                is Screen.Settings -> {
                    NavEntry(key) {
                        SettingsScreen(
                            onBack = {
                                backStack.removeLastOrNull()
                            },
                            onLogout = {
                                loginStateStorage.saveLoggedIn(false)
                                navigateToRoot(backStack, Screen.Login)
                            },
                        )
                    }
                }

                is Screen.SettingsIntegration -> {
                    NavEntry(key) {
                        SettingsScreen(
                            initialIntegration = screen.integration,
                            onBack = { backStack.removeLastOrNull() },
                            onLogout = {
                                loginStateStorage.saveLoggedIn(false)
                                navigateToRoot(backStack, Screen.Login)
                            },
                        )
                    }
                }

                is Screen.Schedule -> {
                    NavEntry(key) {
                        ScheduleScreen(
                            onBack = {
                                backStack.removeLastOrNull()
                            }
                        )
                    }
                }

                is Screen.Plugins -> {
                    NavEntry(key) {
                        PluginsScreen()
                    }
                }

                is Screen.Extensions -> {
                    NavEntry(key) {
                        ExtensionsScreen(
                            onBack = {
                                backStack.removeLastOrNull()
                            },
                            onDiscover = {
                                backStack.add(Screen.DiscoverExtensions)
                            },
                        )
                    }
                }

                is Screen.DiscoverExtensions -> {
                    NavEntry(key) {
                        DiscoverExtensionsScreen(
                            onBack = {
                                backStack.removeLastOrNull()
                            },
                        )
                    }
                }
            }
        }
    )
}

// -----------------------------------------------------
// ROOT NAVIGATION HELPER
// -----------------------------------------------------

private fun navigateToRoot(
    backStack: MutableList<NavKey>,
    destination: Screen
) {
    backStack.clear()
    backStack.add(destination)
}
