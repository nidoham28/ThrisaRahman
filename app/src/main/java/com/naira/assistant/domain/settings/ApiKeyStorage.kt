package com.naira.assistant.domain.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Locale


enum class AssistantProvider(
    val info: AssistantProviderInfo,
) {
    GEMINI(
        AssistantProviderInfo(
            displayName = "Gemini",
            apiKeyPlaceholder = "AIza...",
            defaultModelId = "gemini-3.1-flash-lite",
            apiType = AssistantProviderApiType.GEMINI,
            supportsCustomModel = true,
        ),
    ),
    OPENROUTER(
        AssistantProviderInfo(
            displayName = "OpenRouter",
            apiKeyPlaceholder = "sk-or-...",
            defaultModelId = "openrouter/auto",
            apiType = AssistantProviderApiType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://openrouter.ai/api/v1",
            baseUrlPolicy = AssistantProviderBaseUrlPolicy.OPTIONAL_OVERRIDE,
            fallbackModelId = "openrouter/free",
            supportsCustomModel = true,
            normalizeApiKey = true,
        ),
    ),
    TOKENS_BD(
        AssistantProviderInfo(
            displayName = "Tokens BD",
            apiKeyPlaceholder = "tok_live_...",
            defaultModelId = "deepseek-ai/deepseek-v4.1-flash-1017",
            apiType = AssistantProviderApiType.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://tokens.bd/v1",
            baseUrlPolicy = AssistantProviderBaseUrlPolicy.FIXED,
            supportsCustomModel = true,
        ),
    ),
    CUSTOM(
        AssistantProviderInfo(
            displayName = "Custom Provider",
            apiKeyPlaceholder = "Enter your API key",
            defaultModelId = "custom-model",
            apiType = AssistantProviderApiType.OPENAI_COMPATIBLE,
            baseUrlPolicy = AssistantProviderBaseUrlPolicy.REQUIRED,
            supportsCustomModel = true,
        ),
    );

    val displayName: String
        get() = info.displayName

    val placeholder: String
        get() = info.apiKeyPlaceholder

    val defaultModelId: String
        get() = info.defaultModelId

    companion object {
        fun fromStorageValue(value: String?): AssistantProvider =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: GEMINI
    }
}

internal fun resolveSelectedProvider(accountValue: String?, deviceValue: String?): AssistantProvider =
    AssistantProvider.fromStorageValue(accountValue ?: deviceValue)

private const val LEGACY_GEMINI_DEFAULT_MODEL_ID = "gemini-3.5-flash-lite"

internal fun resolveGeminiModelId(savedModelId: String?): String =
    when {
        savedModelId.isNullOrBlank() -> AssistantProvider.GEMINI.defaultModelId
        savedModelId.equals(LEGACY_GEMINI_DEFAULT_MODEL_ID, ignoreCase = true) ->
            AssistantProvider.GEMINI.defaultModelId
        else -> savedModelId
    }

class ApiKeyStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    /** Reads the saved key directly (plaintext), falling back to the pre-vault entry. */
    fun getApiKey(provider: String, userId: String): String? {
        val selected = AssistantProvider.entries.firstOrNull {
            it.name.equals(provider, ignoreCase = true)
        } ?: return null
        return prefs.getString(apiKeyKey(selected, userId), null)
            ?.takeIf(String::isNotBlank)
            ?: prefs.getString("key_${selected.name}", null)?.takeIf(String::isNotBlank)
    }

    /** Saves the key as-is; blank values remove the entry. */
    fun saveApiKey(provider: String, userId: String, key: String) {
        val selected = AssistantProvider.entries.firstOrNull {
            it.name.equals(provider, ignoreCase = true)
        } ?: return
        val cleaned = key.trim()
        prefs.edit {
            if (cleaned.isBlank()) remove(apiKeyKey(selected, userId))
            else putString(apiKeyKey(selected, userId), cleaned)
        }
    }

    fun getCustomTtsApiKey(userId: String): String? =
        prefs.getString(customTtsApiKeyKey(userId), null)?.takeIf(String::isNotBlank)

    fun saveCustomTtsApiKey(userId: String, key: String) {
        val cleaned = key.trim()
        prefs.edit {
            if (cleaned.isBlank()) remove(customTtsApiKeyKey(userId))
            else putString(customTtsApiKeyKey(userId), cleaned)
        }
    }

    fun getCricApiKey(userId: String): String? =
        prefs.getString(cricApiKeyKey(userId), null)?.takeIf(String::isNotBlank)

    fun saveCricApiKey(userId: String, key: String) {
        saveServicePluginApiKey("cricket", cricApiKeyKey(userId), userId, key)
    }

    fun getWeatherApiKey(userId: String): String? =
        prefs.getString(weatherApiKeyKey(userId), null)?.takeIf(String::isNotBlank)

    fun saveWeatherApiKey(userId: String, key: String) {
        saveServicePluginApiKey("weather", weatherApiKeyKey(userId), userId, key)
    }

    fun isServicePluginUninstalled(pluginId: String, userId: String): Boolean {
        require(pluginId in SERVICE_PLUGIN_IDS) { "Unsupported service plugin." }
        return prefs.getBoolean(servicePluginUninstalledKey(pluginId, userId), false)
    }

    private fun saveServicePluginApiKey(
        pluginId: String,
        keyName: String,
        userId: String,
        key: String,
    ) {
        val cleaned = key.trim()
        prefs.edit {
            if (cleaned.isBlank()) {
                remove(keyName)
                putBoolean(servicePluginUninstalledKey(pluginId, userId), true)
            } else {
                putString(keyName, cleaned)
                remove(servicePluginUninstalledKey(pluginId, userId))
            }
        }
    }

    fun getSelectedProvider(userId: String? = null): AssistantProvider {
        val accountValue = userId?.let { prefs.getString(selectedProviderKey(it), null) }
        val deviceValue = prefs.getString(SELECTED_PROVIDER_KEY, null)
        return resolveSelectedProvider(accountValue, deviceValue)
    }

    fun saveSelectedProvider(provider: AssistantProvider, userId: String? = null) {
        prefs.edit {
            putString(SELECTED_PROVIDER_KEY, provider.name)
            userId?.let { putString(selectedProviderKey(it), provider.name) }
        }
    }

    fun getGeminiModelId(userId: String? = null): String {
        val savedModelId = userId?.let { prefs.getString(geminiModelKey(it), null) }
            ?: prefs.getString(geminiModelKey(null), null)
        return resolveGeminiModelId(savedModelId)
    }

    fun saveGeminiModelId(modelId: String, userId: String? = null) {
        require(modelId.isNotBlank()) { "Gemini model ID must not be blank" }
        val cleaned = modelId.trim()
        prefs.edit {
            putString(geminiModelKey(null), cleaned)
            userId?.let { putString(geminiModelKey(it), cleaned) }
        }
    }

    fun getOpenRouterModelId(userId: String? = null): String =
        userId?.let { prefs.getString(openRouterModelKey(it), null) }
            ?: prefs.getString(openRouterModelKey(null), null)
            ?: AssistantProvider.OPENROUTER.defaultModelId

    fun saveOpenRouterModelId(modelId: String, userId: String? = null) {
        require(modelId.isNotBlank()) { "OpenRouter model ID must not be blank" }
        val cleaned = modelId.trim()
        prefs.edit {
            putString(openRouterModelKey(null), cleaned)
            userId?.let { putString(openRouterModelKey(it), cleaned) }
        }
    }

    fun getOpenRouterBaseUrl(userId: String? = null): String =
        userId?.let { prefs.getString(openRouterBaseUrlKey(it), null) }
            ?: prefs.getString(openRouterBaseUrlKey(null), null)
            ?: ""

    fun saveOpenRouterBaseUrl(baseUrl: String, userId: String? = null) {
        saveBaseUrl(openRouterBaseUrlKey(null), userId?.let { openRouterBaseUrlKey(it) }, baseUrl)
    }

    fun getTokensBdModelId(userId: String? = null): String =
        userId?.let { prefs.getString(tokensBdModelKey(it), null) }
            ?: prefs.getString(tokensBdModelKey(null), null)
            ?: AssistantProvider.TOKENS_BD.defaultModelId

    fun saveTokensBdModelId(modelId: String, userId: String? = null) {
        require(modelId.isNotBlank()) { "Tokens BD model ID must not be blank" }
        val cleaned = modelId.trim()
        prefs.edit {
            putString(tokensBdModelKey(null), cleaned)
            userId?.let { putString(tokensBdModelKey(it), cleaned) }
        }
    }

    fun getCustomProviderModelId(): String =
        prefs.getString(CUSTOM_PROVIDER_MODEL_KEY, null)?.trim().orEmpty()

    fun saveCustomProviderModelId(modelId: String) {
        prefs.edit { putString(CUSTOM_PROVIDER_MODEL_KEY, modelId.trim()) }
    }

    fun getCustomProviderBaseUrl(): String =
        prefs.getString(CUSTOM_PROVIDER_BASE_URL_KEY, null)?.trim().orEmpty()

    fun saveCustomProviderBaseUrl(baseUrl: String) {
        prefs.edit { putString(CUSTOM_PROVIDER_BASE_URL_KEY, baseUrl.trim()) }
    }

    private fun saveBaseUrl(deviceKey: String, accountKey: String?, baseUrl: String) {
        val cleaned = baseUrl.trim()
        prefs.edit {
            if (cleaned.isBlank()) remove(deviceKey) else putString(deviceKey, cleaned)
            accountKey?.let {
                if (cleaned.isBlank()) remove(it) else putString(it, cleaned)
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "api_key_prefs"
        const val SELECTED_PROVIDER_KEY = "selected_provider"
        const val CUSTOM_PROVIDER_MODEL_KEY = "custom_provider_model"
        const val CUSTOM_PROVIDER_BASE_URL_KEY = "custom_provider_base_url"
        val SERVICE_PLUGIN_IDS = setOf("weather", "cricket")

        private fun customTtsApiKeyKey(userId: String) = "custom_tts_api_key_${userId.lowercase(Locale.ROOT)}"

        fun selectedProviderKey(userId: String?) =
            userId?.let { "selected_provider_${it.lowercase(Locale.ROOT)}" }
                ?: SELECTED_PROVIDER_KEY

        fun apiKeyKey(provider: AssistantProvider, userId: String) =
            "key_${provider.name}_${userId.lowercase(Locale.ROOT)}"

        fun cricApiKeyKey(userId: String) =
            "key_cricapi_${userId.lowercase(Locale.ROOT)}"

        fun weatherApiKeyKey(userId: String) =
            "key_weatherapi_${userId.lowercase(Locale.ROOT)}"

        fun servicePluginUninstalledKey(pluginId: String, userId: String) =
            "plugin_uninstalled_${pluginId}_${userId.lowercase(Locale.ROOT)}"

        fun openRouterModelKey(userId: String?) =
            userId?.let { "openrouter_model_${it.lowercase(Locale.ROOT)}" } ?: "openrouter_model"

        fun geminiModelKey(userId: String?) =
            userId?.let { "gemini_model_${it.lowercase(Locale.ROOT)}" } ?: "gemini_model"

        fun openRouterBaseUrlKey(userId: String?) =
            userId?.let { "openrouter_base_url_${it.lowercase(Locale.ROOT)}" }
                ?: "openrouter_base_url"

        fun tokensBdModelKey(userId: String?) =
            userId?.let { "tokens_bd_model_${it.lowercase(Locale.ROOT)}" } ?: "tokens_bd_model"
    }
}
