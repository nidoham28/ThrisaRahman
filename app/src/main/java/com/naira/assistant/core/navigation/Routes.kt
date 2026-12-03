package com.naira.assistant.core.navigation

object Routes {
    const val Splash = "splash"
    const val Login = "login"
    const val Register = "register"
    const val ForgotPassword = "forgot-password"
    const val Main = "main"
    const val Settings = "settings"
    const val SettingsIntegration = "settings/integration/{integration}"
    const val Schedule = "schedule"
    const val Plugins = "plugins"
    const val Extensions = "extensions"
    const val DiscoverExtensions = "extensions/discover"
    const val Memories = "memories"

    fun settingsIntegration(integration: String): String =
        "settings/integration/$integration"
}
