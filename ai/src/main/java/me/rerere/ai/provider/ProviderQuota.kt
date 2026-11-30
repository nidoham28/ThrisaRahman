package me.rerere.ai.provider

import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * Provider quota state, returned by [Provider.getQuota].
 *
 * Types are split by semantics rather than by provider, and the UI shows each type separately; new providers
 * should reuse existing types.
 */
sealed interface ProviderQuota {
    /** Balance. Results of user-defined queries ([QuotaQuery]) all land here */
    data class Balance(val value: String) : ProviderQuota

    /** Subscription-style usage limits, tracking the used ratio per time window */
    data class UsageLimits(
        val windows: List<UsageWindow>,
        // The limit has been hit; usage is temporarily unavailable
        val limitReached: Boolean,
    ) : ProviderQuota
}

data class UsageWindow(
    // 0~100
    val usedPercent: Double,
    // Window length; null when unknown
    val windowMinutes: Int?,
    val resetsAt: Instant?,
)

/**
 * User-defined quota query, available only for API-key style providers. Account-based queries are hardcoded in
 * their own Provider so users cannot configure them, which keeps account credentials from being sent to custom
 * addresses.
 *
 * [url], the values in [headers], and [body] can reference the variables in [VARIABLES] using `{{apiKey}}` syntax.
 * [body] is only sent when [method] is POST, and is sent as JSON.
 * The query result is read from the response JSON by [resultPath]; see `evaluateJsonExpr` for the expression syntax.
 */
@Serializable
data class QuotaQuery(
    val enabled: Boolean = false,
    val method: QuotaQueryMethod = QuotaQueryMethod.GET,
    val url: String = "{{baseUrl}}/credits",
    // Auth headers are configured here too; the default follows the provider type
    val headers: List<CustomHeader> = listOf(CustomHeader("Authorization", "Bearer {{apiKey}}")),
    val body: String = "",
    val resultPath: String = "data.total_usage",
) {
    companion object {
        const val VARIABLE_BASE_URL = "baseUrl"

        // When several keys are configured, one is picked, rotating just like chat requests
        const val VARIABLE_API_KEY = "apiKey"

        val VARIABLES = listOf(VARIABLE_BASE_URL, VARIABLE_API_KEY)
    }
}

@Serializable
enum class QuotaQueryMethod {
    GET,
    POST,
}

/** Whether there is a quota to query; the UI decides from this whether to show it */
val ProviderSetting.supportsQuota: Boolean
    get() = when (this) {
        is ProviderSetting.ApiKey -> quotaQuery.enabled
        is ProviderSetting.Account -> credential != null
    }
