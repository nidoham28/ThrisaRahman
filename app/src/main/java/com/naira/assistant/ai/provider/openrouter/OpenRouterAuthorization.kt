package com.naira.assistant.ai.provider.openrouter

import okhttp3.Request

/**
 * Cleans an OpenRouter key as the user pasted it: outer quotes, stray spacing
 * and an accidental "Bearer" prefix (a saved "Bearer sk-or-…" becomes a wire
 * header of "Bearer Bearer sk-or-…", which OpenRouter rejects).
 */
internal fun sanitizeOpenRouterApiKey(raw: String): String {
    var token = raw.trim()
    val bearerPrefix = Regex("^bearer\\s+", RegexOption.IGNORE_CASE)
    while (true) {
        val stripped = when {
            token.length >= 2 &&
                ((token.first() == '"' && token.last() == '"') ||
                    (token.first() == '\'' && token.last() == '\'')) ->
                token.substring(1, token.length - 1).trim()
            else -> bearerPrefix.replace(token, "").trim()
        }
        if (stripped == token) return token
        token = stripped
    }
}

internal fun normalizeOpenRouterAuthorization(request: Request): Request {
    if (request.url.host != "openrouter.ai") return request

    val apiKey = request.headers.values("Authorization")
        .asReversed()
        .firstNotNullOfOrNull { header ->
            if (!header.startsWith("Bearer ", ignoreCase = true)) return@firstNotNullOfOrNull null
            sanitizeOpenRouterApiKey(header.substringAfter(' ')).takeIf(String::isNotEmpty)
        }
        ?: error("OpenRouter API key is missing from the request authorization header.")

    return request.newBuilder()
        .header("Authorization", "Bearer $apiKey")
        .build()
}
