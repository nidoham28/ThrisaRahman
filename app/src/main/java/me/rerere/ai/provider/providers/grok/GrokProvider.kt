package me.rerere.ai.provider.providers.grok

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.AccountCredentialProvider
import me.rerere.ai.provider.CustomHeader
import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderQuota
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.TextGenerationResult
import me.rerere.ai.provider.UsageWindow
import me.rerere.ai.provider.providers.configureAccountAuth
import me.rerere.ai.provider.providers.openai.ResponseAPI
import me.rerere.ai.provider.providers.openai.ResponseProviderCapabilities
import me.rerere.ai.provider.providers.openai.ResponsesEndpoint
import me.rerere.ai.provider.providers.withAccountAuthenticator
import me.rerere.ai.ui.StreamChunk
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.util.fetchBody
import me.rerere.ai.util.json
import me.rerere.common.http.jsonPrimitiveOrNull
import me.rerere.common.http.stringOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.time.Clock
import kotlin.time.Instant

// Based on can1357/oh-my-pi (registry/oauth/xai-oauth.ts, usage/xai-oauth.ts, and xai-oauth.kdl in the catalog)
private const val XAI_BASE_URL = "https://api.x.ai/v1"

// The Grok CLI proxy; the model catalog and subscription billing are here
private const val GROK_CLI_BASE_URL = "https://cli-chat-proxy.grok.com/v1"

// Images, speech, and the like are not chat models
private val NON_CHAT_MODEL = Regex("imagine|tts|embed|video", RegexOption.IGNORE_CASE)

private const val WEEK_MINUTES = 7 * 24 * 60

/**
 * xAI's requirements for the request body: the system prompt goes at the start of `input` as a system message;
 * `reasoning.summary` is not accepted; see [grokEffort] for `reasoning.effort` values.
 * Sessions are not stored, and every model is asked for encrypted reasoning content to continue multi-turn reasoning.
 */
internal val GROK_CAPABILITIES = ResponseProviderCapabilities(
    supportsReasoningSummary = false,
    systemMessageRole = "system",
    alwaysIncludeEncryptedContent = true,
    reasoningEffort = ::grokEffort,
)

// grok-4.20's reasoning and non-reasoning models error with a parameter error when given any reasoning.effort (including none)
private val MODELS_WITHOUT_REASONING_EFFORT = Regex("""^grok-4\.20(-\d{4})?-(non-)?reasoning$""")

/**
 * Matches the Vercel AI SDK's xAI provider: off sends `none` (supported by grok-4.3 and newer reasoning models);
 * `xhigh` is only supported by grok-4.6, and other models fall back to `high`.
 */
private fun grokEffort(level: ReasoningLevel, modelId: String): String? {
    if (MODELS_WITHOUT_REASONING_EFFORT.matches(modelId)) return null
    return when (level) {
        ReasoningLevel.AUTO -> null
        ReasoningLevel.OFF -> "none"
        ReasoningLevel.LOW -> "low"
        ReasoningLevel.MEDIUM -> "medium"
        ReasoningLevel.HIGH -> "high"
        ReasoningLevel.XHIGH, ReasoningLevel.MAX -> if (modelId == "grok-4.6") "xhigh" else "high"
    }
}

/**
 * SuperGrok subscription (xAI account login). Chat uses api.x.ai's Responses API with an OAuth access token as Bearer:
 *
 * - See [GROK_CAPABILITIES] for request body differences
 * - The model catalog merges the Grok CLI's models-v2 with api.x.ai's /models
 * - Quota is read from the Grok CLI's billing: the older weekly quota, or the monthly quota for unified billing
 */
class GrokProvider(
    client: OkHttpClient,
    private val credentials: AccountCredentialProvider,
) : Provider<ProviderSetting.Grok> {
    private val client = client.withAccountAuthenticator(credentials)
    private val responseAPI = ResponseAPI(this.client)

    override suspend fun listModels(providerSetting: ProviderSetting.Grok): List<Model> = coroutineScope {
        // One of the two catalogs is enough
        val cliRequest = async {
            runCatching { getJson(providerSetting, "$GROK_CLI_BASE_URL/models-v2", grokCli = true) }
        }
        val apiRequest = async { runCatching { getJson(providerSetting, "$XAI_BASE_URL/models") } }
        val cli = cliRequest.await()
        val api = apiRequest.await()
        if (cli.isFailure && api.isFailure) throw cli.exceptionOrNull()!!
        parseGrokModels(cliCatalog = cli.getOrNull(), apiCatalog = api.getOrNull())
    }

    override suspend fun getQuota(providerSetting: ProviderSetting.Grok): ProviderQuota {
        val credits = getJson(providerSetting, "$GROK_CLI_BASE_URL/billing?format=credits", grokCli = true)
        val weekly = parseGrokWeeklyUsage(credits)
        if (weekly != null && !credits.isUnifiedBilling()) return weekly
        // Unified-billing accounts carry the monthly quota on the endpoint without a format parameter
        val monthly = parseGrokMonthlyUsage(getJson(providerSetting, "$GROK_CLI_BASE_URL/billing", grokCli = true))
        return monthly ?: weekly ?: ProviderQuota.UsageLimits(windows = emptyList(), limitReached = false)
    }

    override suspend fun streamText(
        providerSetting: ProviderSetting.Grok,
        messages: List<UIMessage>,
        params: TextGenerationParams
    ): Flow<StreamChunk> = responseAPI.streamText(endpoint(providerSetting, params), messages, params)

    override suspend fun generateText(
        providerSetting: ProviderSetting.Grok,
        messages: List<UIMessage>,
        params: TextGenerationParams
    ): TextGenerationResult = responseAPI.generateText(endpoint(providerSetting, params), messages, params)

    private fun endpoint(setting: ProviderSetting.Grok, params: TextGenerationParams) = ResponsesEndpoint(
        url = "$XAI_BASE_URL/responses",
        capabilities = GROK_CAPABILITIES,
        configureRequest = {
            configureAuth(setting, params.customHeaders)
            // Chat Completions spelling; Responses uses prompt_cache_key in the request body, so send it here as well
            params.sessionId?.let { header("x-grok-conv-id", it) }
        },
    )

    private suspend fun getJson(setting: ProviderSetting.Grok, url: String, grokCli: Boolean = false): JsonObject {
        val request = Request.Builder()
            .url(url)
            .apply { configureAuth(setting, grokCli = grokCli) }
            .get()
            .build()
        return json.parseToJsonElement(client.fetchBody(request)).jsonObject
    }

    private suspend fun Request.Builder.configureAuth(
        setting: ProviderSetting.Grok,
        customHeaders: List<CustomHeader> = emptyList(),
        grokCli: Boolean = false,
    ) = configureAccountAuth(credentials, setting, customHeaders) {
        // The Grok CLI proxy requires it, to use the same product channel as the official CLI
        if (grokCli) header("X-XAI-Token-Auth", "xai-grok-cli")
    }
}

/**
 * Merges the two model catalogs; when both have a model, the Grok CLI's entry wins.
 *
 * Only models whose catalog entry declares reasoning effort levels count as reasoning models, and only they send
 * `reasoning.effort`; all other models (including those with built-in reasoning that do not accept effort levels) are
 * requested as ordinary models.
 */
internal fun parseGrokModels(cliCatalog: JsonObject?, apiCatalog: JsonObject?): List<Model> {
    val models = linkedMapOf<String, Model>()
    listOfNotNull(cliCatalog, apiCatalog).forEach { catalog ->
        (catalog["data"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().forEach { row ->
            val meta = row["_meta"] as? JsonObject
            // The id in the Grok CLI catalog may differ from the model id used for reasoning
            val id = row.string("model") ?: row.string("modelId") ?: row.string("id")
                ?: meta?.string("model") ?: meta?.string("modelId") ?: return@forEach
            val hidden = (row["hidden"] ?: meta?.get("hidden"))?.jsonPrimitiveOrNull?.booleanOrNull == true
            if (hidden || NON_CHAT_MODEL.containsMatchIn(id) || id in models) return@forEach
            val efforts = (row["reasoningEfforts"] ?: row["reasoning_efforts"] ?: meta?.get("reasoningEfforts"))
                as? JsonArray
            val contextWindow = listOf(
                row["contextWindow"],
                row["context_window"],
                meta?.get("contextWindow"),
                meta?.get("totalContextTokens")
            ).firstNotNullOfOrNull { it?.number()?.toInt() }
            models[id] = Model(
                modelId = id,
                displayName = row.string("name") ?: row.string("displayName") ?: row.string("display_name")
                    ?: meta?.string("displayName") ?: id,
                inputModalities = listOf(Modality.TEXT, Modality.IMAGE),
                abilities = if (efforts.isNullOrEmpty()) {
                    listOf(ModelAbility.TOOL)
                } else {
                    listOf(ModelAbility.TOOL, ModelAbility.REASONING)
                },
                contextLength = contextWindow ?: Model().contextLength,
            )
        }
    }
    return models.values.toList()
}

/** `GET /billing?format=credits`: SuperGrok's weekly quota; returns null for accounts that are not of this kind */
internal fun parseGrokWeeklyUsage(body: JsonObject, now: Instant = Clock.System.now()): ProviderQuota.UsageLimits? {
    val config = body["config"] as? JsonObject ?: return null
    val period = config["currentPeriod"] as? JsonObject ?: return null
    val start = period.instant("start") ?: return null
    val end = period.instant("end") ?: return null
    if (end <= start || period.string("type")?.uppercase()?.contains("WEEK") != true) return null
    // When a new week has no usage yet, creditUsagePercent is not returned
    val percent = config["creditUsagePercent"]?.number() ?: if (end > now) 0.0 else return null
    return ProviderQuota.UsageLimits(
        windows = listOf(
            UsageWindow(usedPercent = percent.coerceIn(0.0, 100.0), windowMinutes = WEEK_MINUTES, resetsAt = end)
        ),
        limitReached = percent >= 100,
    )
}

/** `GET /billing`: the monthly quota of unified-billing accounts; returns null when there is no quota */
internal fun parseGrokMonthlyUsage(body: JsonObject): ProviderQuota.UsageLimits? {
    val config = body["config"] as? JsonObject ?: return null
    val start = config.instant("billingPeriodStart") ?: return null
    val end = config.instant("billingPeriodEnd") ?: return null
    val limit = (config["monthlyLimit"] as? JsonObject)?.get("val")?.number()
    val used = (config["used"] as? JsonObject)?.get("val")?.number()
    if (end <= start || limit == null || limit <= 0 || used == null) return null
    return ProviderQuota.UsageLimits(
        windows = listOf(
            UsageWindow(
                usedPercent = (used / limit * 100).coerceIn(0.0, 100.0),
                // Calendar months vary in length, so follow the billing period the API provides
                windowMinutes = (end - start).inWholeMinutes.toInt(),
                resetsAt = end,
            )
        ),
        limitReached = used >= limit,
    )
}

private fun JsonObject.isUnifiedBilling(): Boolean =
    (get("config") as? JsonObject)?.get("isUnifiedBillingUser")?.jsonPrimitiveOrNull?.booleanOrNull == true

private fun JsonObject.string(key: String): String? = stringOrNull(key)?.takeIf { it.isNotBlank() }

// Numbers may be given as strings
private fun JsonElement.number(): Double? = jsonPrimitiveOrNull?.contentOrNull?.toDoubleOrNull()

private fun JsonObject.instant(key: String): Instant? = string(
    key
)?.let { runCatching { Instant.parse(it) }.getOrNull() }
