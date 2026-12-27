package com.naira.assistant.terminal.sandbox.packages

/** Package-name rules shared by the apt install, removal and upgrade flows. */
internal object AptPackageNames {
    private val packageName = Regex("[a-z0-9][a-z0-9+.-]+(?::[a-z0-9][a-z0-9-]*)?")

    /** The trimmed [name] when it is a valid apt package name, else null. */
    fun valid(name: String): String? = name.trim().takeIf { packageName.matches(it) }

    // An explicit architecture disables apt's trailing +/- action shortcuts. Exact-name checks
    // above prevent apt-get's legacy regexp fallback for package names containing periods.
    fun operand(name: String): String = if (':' in name) name else "$name:arm64"

    /** Whether [requested] names the installed package [installed], with or without its architecture. */
    fun matches(requested: String, installed: String): Boolean =
        requested == installed || (':' !in requested && requested == installed.substringBefore(':')) ||
            (':' !in installed && requested.substringBefore(':') == installed && requested.endsWith(":arm64"))
}
