package com.vangeaux.lagrange.provider.audiobookshelf

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vangeaux.lagrange.ServerCheckResult
import com.vangeaux.lagrange.provider.resolveProviderAuthorModule
import com.vangeaux.lagrange.provider.resolveProviderCollectionCatalogModule
import com.vangeaux.lagrange.provider.resolveProviderLibraryModule
import com.vangeaux.lagrange.provider.resolveProviderLocalBooksModule
import com.vangeaux.lagrange.provider.resolveProviderSeriesCatalogModule
import com.vangeaux.lagrange.provider.resolveProviderSmartScopeModule
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudiobookshelfCompositionInstrumentedTest {
    @Test
    fun serverProbeLoginAndLibraryLoadUseComposedProviderModules() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"app":"audiobookshelf"}"""))
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.enqueue(MockResponse().setBody("""{"libraries":[{"id":"lib-1","name":"Audiobooks","mediaType":"book"},{"id":"pod-1","name":"Podcasts","mediaType":"podcast"}]}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        try {
            repository.setServerUrl(server.url("/mount/").toString())
            assertEquals(ServerCheckResult.Reachable, repository.checkServer(server.url("/mount/").toString()))
            repository.login("reader", "password")
            val libraries = resolveProviderLibraryModule(repository).loadLibraries()
            assertEquals(listOf("lib-1"), libraries.map { it.id })

            assertEquals("/mount/status", server.takeRequest().path)
            val login = server.takeRequest()
            assertEquals("POST", login.method)
            assertEquals("/mount/login", login.path)
            assertEquals("true", login.getHeader("x-return-tokens"))
            assertEquals("reader", org.json.JSONObject(login.body.readUtf8()).getString("username"))
            val authenticatedProbe = server.takeRequest()
            assertEquals("/mount/api/me", authenticatedProbe.path)
            assertEquals("Bearer access-token", authenticatedProbe.getHeader("Authorization"))
            val librariesRequest = server.takeRequest()
            assertEquals("/mount/api/libraries", librariesRequest.path)
            assertEquals("Bearer access-token", librariesRequest.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun unsupportedLocalBooksCapabilityFailsExplicitlyInsteadOfReturningEmptySuccess() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val error = runCatching {
            resolveProviderLocalBooksModule(repository).loadLocalBooks()
        }.exceptionOrNull()
        assertEquals(true, error is UnsupportedOperationException)
        assertEquals(
            "Audiobookshelf Local Books and offline media are not available in this integration.",
            error?.message
        )
    }

    @Test
    fun unsupportedCatalogModulesFailExplicitlyInsteadOfReturningEmptySuccess() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val errors = listOf(
            runCatching { resolveProviderSmartScopeModule(repository).loadSmartScopes() }.exceptionOrNull(),
            runCatching { resolveProviderCollectionCatalogModule(repository).loadCollections() }.exceptionOrNull(),
            runCatching { resolveProviderCollectionCatalogModule(repository).loadBooksPage("collection-1", 0) }.exceptionOrNull(),
            runCatching { resolveProviderAuthorModule(repository).loadAuthorsCatalog(null, 0) }.exceptionOrNull(),
            runCatching { resolveProviderAuthorModule(repository).loadAuthorBooks("author-1", 0) }.exceptionOrNull(),
            runCatching { resolveProviderSeriesCatalogModule(repository).loadSeriesCatalog(com.vangeaux.lagrange.SeriesCatalogFilter(), 0) }.exceptionOrNull(),
            runCatching { resolveProviderSeriesCatalogModule(repository).loadSeriesDetail("series-1") }.exceptionOrNull()
        )
        assertTrue(errors.all { it is UnsupportedOperationException })
    }

}
