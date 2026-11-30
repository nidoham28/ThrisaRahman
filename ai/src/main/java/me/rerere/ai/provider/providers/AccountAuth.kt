package me.rerere.ai.provider.providers

import kotlinx.coroutines.runBlocking
import me.rerere.ai.provider.AccountCredentialProvider
import me.rerere.ai.provider.CustomHeader
import me.rerere.ai.provider.OAuthCredential
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.util.mergeCustomHeaders
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** Extra auth headers account-style requests need beyond the Bearer token; rewritten with fresh credentials on a 401 retry */
internal typealias AccountHeaders = Request.Builder.(OAuthCredential) -> Unit

private class AccountRequestTag(val setting: ProviderSetting.Account, val applyHeaders: AccountHeaders)

/** Client for account-style providers: refresh the token once and retry when a request is rejected with 401 */
internal fun OkHttpClient.withAccountAuthenticator(credentials: AccountCredentialProvider): OkHttpClient =
    newBuilder().authenticator(AccountTokenAuthenticator(credentials)).build()

/**
 * Adds authentication to account-style requests: custom headers go first and auth headers are written after them,
 * so they are never overwritten; then a tag is attached so [AccountTokenAuthenticator] recognizes this as an
 * account-style request.
 */
internal suspend fun Request.Builder.configureAccountAuth(
    credentials: AccountCredentialProvider,
    setting: ProviderSetting.Account,
    customHeaders: List<CustomHeader>,
    applyHeaders: AccountHeaders,
) {
    val credential = credentials.getCredential(setting, rejectedAccessToken = null)
    headers(setting.mergeCustomHeaders(customHeaders))
    applyCredential(credential, applyHeaders)
    tag(AccountRequestTag::class.java, AccountRequestTag(setting, applyHeaders))
}

private fun Request.Builder.applyCredential(credential: OAuthCredential, applyHeaders: AccountHeaders) {
    header("Authorization", "Bearer ${credential.accessToken}")
    applyHeaders(credential)
}

/** Covers streaming, non-streaming, model list, and quota query requests */
private class AccountTokenAuthenticator(
    private val credentials: AccountCredentialProvider,
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val tag = response.request.tag(AccountRequestTag::class.java) ?: return null
        // A second 401 after one retry means this is not a token expiry problem
        if (response.priorResponse != null) return null
        val rejected = response.request.header("Authorization")?.removePrefix("Bearer ")
        // OkHttp calls the Authenticator synchronously on its own thread
        val credential = runCatching {
            runBlocking { credentials.getCredential(tag.setting, rejectedAccessToken = rejected) }
        }.getOrNull() ?: return null
        if (credential.accessToken == rejected) return null
        return response.request.newBuilder()
            .apply { applyCredential(credential, tag.applyHeaders) }
            .build()
    }
}
