package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import com.vangeaux.lagrange.BookOrbitOidcTransaction
import com.vangeaux.lagrange.PROVIDER_AUDIOBOOKSHELF
import com.vangeaux.lagrange.R
import com.vangeaux.lagrange.ServerProfileStore
import com.vangeaux.lagrange.core.ServerHostedOidcModule
import com.vangeaux.lagrange.normalizeServerUrl

internal class AudiobookshelfOidcModuleImpl(
    private val repository: AudiobookshelfRepository,
    private val client: AudiobookshelfOidcClient = AudiobookshelfOidcClient(repository.httpClient)
) : ServerHostedOidcModule {
    private val profiles = ServerProfileStore(repository.appContext)

    override suspend fun loadProviders(): List<BookOrbitOidcProvider> {
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?: return emptyList()
        return client.loadProviders(
            profile.serverUrl,
            repository.appContext.getString(R.string.provider_audiobookshelf_name)
        )
    }

    override suspend fun createTransaction(
        provider: BookOrbitOidcProvider,
        serverUrl: String,
        profileId: String?
    ): BookOrbitOidcTransaction {
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?: throw AuthenticationRequiredException()
        val expectedProfileId = profileId ?: profile.id
        if (profile.id != expectedProfileId ||
            normalizeServerUrl(profile.serverUrl) != normalizeServerUrl(serverUrl)
        ) {
            throw AuthenticationRequiredException()
        }
        return client.createTransaction(serverUrl, provider, expectedProfileId)
    }

    override suspend fun exchangeCallback(
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ) {
        val expectedProfileId = transaction.profileId ?: throw AuthenticationRequiredException()
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF && it.id == expectedProfileId }
            ?: throw AuthenticationRequiredException()
        if (normalizeServerUrl(profile.serverUrl) != normalizeServerUrl(transaction.serverUrl)) {
            throw AuthenticationRequiredException()
        }
        val tokens = client.exchange(profile.serverUrl, transaction, callback)
        repository.authModule.loginWithOidc(tokens, expectedProfileId)
    }
}
