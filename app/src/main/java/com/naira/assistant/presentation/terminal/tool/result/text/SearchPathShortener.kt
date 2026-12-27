package com.naira.assistant.presentation.terminal.tool.result.text

/**
 * Shortens result paths under [root] to root-relative ones. The root is echoed once in the header
 * only when at least one path was shortened, so absolute fallbacks stay unambiguous.
 */
internal class SearchPathShortener(root: String?) {
    private val prefix = root?.trim()?.trimEnd('/', '\\')?.takeIf { it.isNotEmpty() }
    var shortened = false
        private set
    val root: String? get() = prefix

    fun shorten(path: String): String {
        val base = prefix ?: return path
        if (path.length <= base.length + 1 || !path.startsWith(base)) return path
        val separator = path[base.length]
        if (separator != '/' && separator != '\\') return path
        shortened = true
        return path.substring(base.length + 1)
    }
}
