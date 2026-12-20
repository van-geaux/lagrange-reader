package com.vangeaux.lagrange.provider.grimmory

import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import com.vangeaux.lagrange.BookOrbitOidcTransaction
import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.core.ServerHostedOidcModule
import com.vangeaux.lagrange.normalizeServerUrl
import com.vangeaux.lagrange.ServerProfileStore
import okhttp3.OkHttpClient

internal class GrimmoryOidcModuleImpl(
    private val repository: GrimmoryRepository,
    private val client: GrimmoryOidcClient = GrimmoryOidcClient(OkHttpClient())
) : ServerHostedOidcModule {
    override suspend fun loadProviders(): List<BookOrbitOidcProvider> {
        val serverUrl = repository.getServerUrl() ?: return emptyList()
        return listOfNotNull(client.loadProvider(serverUrl))
    }

    override suspend fun requestState(providerSlug: String) = when (providerSlug) {
        PROVIDER_SLUG -> {
            val serverUrl = repository.getServerUrl() ?: throw AuthenticationRequiredException()
            client.requestState(serverUrl)
        }
        else -> throw AuthenticationRequiredException()
    }

    override suspend fun exchangeCallback(
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ) {
        if (transaction.provider.slug != PROVIDER_SLUG) throw AuthenticationRequiredException()
        val currentServerUrl = repository.getServerUrl()
        if (normalizeServerUrl(currentServerUrl.orEmpty()) != normalizeServerUrl(transaction.serverUrl)) {
            throw AuthenticationRequiredException()
        }
        val expectedProfileId = transaction.profileId
            ?: ServerProfileStore(repository.appContext).activeId()
            ?: throw AuthenticationRequiredException()
        if (ServerProfileStore(repository.appContext).activeId() != expectedProfileId) {
            throw AuthenticationRequiredException()
        }
        val tokens = client.exchange(transaction.serverUrl, transaction, callback)
        repository.auth.loginWithOidc(tokens, expectedProfileId)
    }

    private companion object {
        const val PROVIDER_SLUG = "grimmory"
    }
}
