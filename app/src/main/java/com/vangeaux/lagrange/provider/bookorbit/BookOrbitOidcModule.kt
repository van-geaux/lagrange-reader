package com.vangeaux.lagrange.provider.bookorbit

import com.vangeaux.lagrange.BookOrbitDataSource
import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import com.vangeaux.lagrange.BookOrbitOidcState
import com.vangeaux.lagrange.BookOrbitOidcTransaction

import com.vangeaux.lagrange.core.ServerHostedOidcModule

internal interface BookOrbitOidcModule : ServerHostedOidcModule

internal class BookOrbitOidcModuleImpl(
    private val repository: BookOrbitDataSource
) : BookOrbitOidcModule {
    override suspend fun loadProviders(): List<BookOrbitOidcProvider> = repository.loadOidcProviders()

    override suspend fun requestState(providerSlug: String): BookOrbitOidcState =
        repository.requestOidcState(providerSlug)

    override suspend fun exchangeCallback(
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ) {
        repository.exchangeOidcCallback(transaction, callback)
    }
}
