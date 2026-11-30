package me.rerere.ai.provider

/**
 * Provides a usable credential for [ProviderSetting.Account].
 *
 * The implementation (app layer) is responsible for refreshing the token on demand and writing the
 * new credential back to the settings; the Provider only consumes it.
 */
fun interface AccountCredentialProvider {
    /**
     * Returns the currently usable credential for [setting], refreshing first if it is about to expire.
     *
     * [rejectedAccessToken] is the token that the server just rejected with 401: if the stored token is
     * still this one, force a refresh; if a concurrent request has already refreshed it, just return the
     * new one, so that the same refresh token is not used twice.
     *
     * Throws an exception when not signed in or when the refresh fails.
     */
    suspend fun getCredential(
        setting: ProviderSetting.Account,
        rejectedAccessToken: String?,
    ): OAuthCredential
}
