package com.naira.assistant.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Screen : NavKey {
    @Serializable
    data object Splash : Screen

    @Serializable
    data object Login : Screen

    @Serializable
    data object Register : Screen

    @Serializable
    data object ForgotPassword : Screen

    @Serializable
    data object Main : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data class SettingsIntegration(val integration: String) : Screen

    @Serializable
    data object Schedule : Screen

    @Serializable
    data object Plugins : Screen

    @Serializable
    data object Extensions : Screen

    @Serializable
    data object DiscoverExtensions : Screen

    @Serializable
    data object Memories : Screen

    @Serializable
    data class Editor(val relativePath: String) : Screen
}
