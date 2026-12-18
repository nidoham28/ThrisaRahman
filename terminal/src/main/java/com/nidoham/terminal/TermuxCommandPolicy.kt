package com.nidoham.terminal

object TermuxCommandPolicy {
    val supportedCommands = listOf(
        "pwd",
        "date",
        "uname -a",
        "id",
        "ls -la",
        "df -h",
        "free -h",
        "uptime",
    )

    val installablePackages = listOf(
        "nano",
        "tree",
        "jq",
        "python",
        "nodejs",
        "ruby",
        "golang",
        "rust",
    )

    fun validationError(command: String): String? {
        val normalized = command.trim()
        return if (normalized in supportedCommands) {
            null
        } else {
            "Unsupported command. Allowed commands: ${supportedCommands.joinToString()}."
        }
    }

    fun packageValidationError(packageName: String): String? =
        if (termuxPackageName(packageName) != null) {
            null
        } else {
            "Unsupported package. Allowed packages: ${(installablePackages + "java").joinToString()}."
        }

    fun termuxPackageName(packageName: String): String? = when (packageName) {
        "java" -> "openjdk-17"
        else -> packageName.takeIf { it in installablePackages }
    }

    fun packageCommand(packageName: String, install: Boolean): String? {
        val termuxPackage = termuxPackageName(packageName) ?: return null
        val action = if (install) "install" else "uninstall"
        return "pkg $action -y $termuxPackage"
    }
}
