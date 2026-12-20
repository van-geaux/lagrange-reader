package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.BookOrbitOidc
import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import com.vangeaux.lagrange.PROVIDER_AUDIOBOOKSHELF
import com.vangeaux.lagrange.PROVIDER_BOOKORBIT
import com.vangeaux.lagrange.PROVIDER_GRIMMORY
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.shouldShowProviderOidcSignIn
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookshelfOidcClientTest {
    @Test
    fun `SSO button follows server OIDC availability without changing other providers`() {
        assertFalse(shouldShowProviderOidcSignIn(PROVIDER_AUDIOBOOKSHELF, audiobookshelfOidcAvailable = false))
        assertTrue(shouldShowProviderOidcSignIn(PROVIDER_AUDIOBOOKSHELF, audiobookshelfOidcAvailable = true))
        assertTrue(shouldShowProviderOidcSignIn(PROVIDER_BOOKORBIT, audiobookshelfOidcAvailable = false))
        assertTrue(shouldShowProviderOidcSignIn(PROVIDER_GRIMMORY, audiobookshelfOidcAvailable = false))
        assertFalse(shouldShowProviderOidcSignIn("other", audiobookshelfOidcAvailable = true))
    }

    @Test
    fun `provider discovery advertises OIDC only when server status enables it`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(MockResponse().setBody("""{"app":"audiobookshelf","authMethods":["local","openid"]}"""))
            server.enqueue(MockResponse().setBody("""{"app":"audiobookshelf","authMethods":["local"]}"""))

            val client = AudiobookshelfOidcClient(OkHttpClient())
            val providerLabel = "Translated provider label"
            val enabled = client.loadProviders(server.url("/library").toString(), providerLabel)
            val disabled = client.loadProviders(server.url("/library").toString(), providerLabel)

            assertEquals(1, enabled.size)
            assertEquals("audiobookshelf", enabled.single().slug)
            assertTrue(enabled.single().enabled)
            assertEquals(providerLabel, enabled.single().label)
            assertTrue(disabled.isEmpty())
            assertEquals("/library/status", server.takeRequest().path)
            assertEquals("/library/status", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `start uses mobile redirect PKCE and captures only provider session cookies`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(
                MockResponse().setResponseCode(302)
                    .addHeader("Location", "https://idp.example.test/authorize?client_id=abs")
                    .addHeader("Set-Cookie", "connect.sid=session-1; Path=/; HttpOnly; SameSite=Lax")
                    .addHeader("Set-Cookie", "auth_method=openid-mobile; Path=/; HttpOnly")
                    .addHeader("Set-Cookie", "theme=dark; Path=/")
            )
            val serverUrl = server.url("/prefix").toString()
            val provider = provider()
            val transaction = AudiobookshelfOidcClient(OkHttpClient()).createTransaction(
                serverUrl = serverUrl,
                provider = provider,
                profileId = "profile-1"
            )

            assertEquals("profile-1", transaction.profileId)
            assertEquals("com.vangeaux.lagrange://oauth", transaction.redirectUri)
            assertEquals("https://idp.example.test/authorize?client_id=abs", transaction.authorizationUrl)
            assertTrue(transaction.sessionCookieHeader.orEmpty().contains("connect.sid=session-1"))
            assertTrue(transaction.sessionCookieHeader.orEmpty().contains("auth_method=openid-mobile"))
            assertFalse(transaction.sessionCookieHeader.orEmpty().contains("theme=dark"))

            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/prefix/auth/openid", request.requestUrl?.encodedPath)
            assertEquals("code", request.requestUrl?.queryParameter("response_type"))
            assertEquals("com.vangeaux.lagrange://oauth", request.requestUrl?.queryParameter("redirect_uri"))
            assertEquals(transaction.state, request.requestUrl?.queryParameter("state"))
            assertEquals("S256", request.requestUrl?.queryParameter("code_challenge_method"))
            assertEquals(BookOrbitOidc.pkceChallenge(transaction.codeVerifier), request.requestUrl?.queryParameter("code_challenge"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `callback exchange sends code verifier and captured session cookie and parses session tokens`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(
                MockResponse().setBody(
                    """{"user":{"accessToken":"access-sso","refreshToken":"refresh-sso"}}"""
                )
            )
            val client = AudiobookshelfOidcClient(OkHttpClient())
            val provider = provider()
            val transaction = com.vangeaux.lagrange.BookOrbitOidcTransaction(
                provider = provider,
                serverUrl = server.url("/mount").toString(),
                redirectUri = "com.vangeaux.lagrange://oauth",
                state = "sso-state",
                nonce = "",
                codeVerifier = "test-verifier",
                authorizationUrl = "https://idp.example.test/authorize",
                createdAtMillis = 10L,
                profileId = "profile-1",
                sessionCookieHeader = "connect.sid=session-1; auth_method=openid-mobile"
            )

            val tokens = client.exchange(
                serverUrl = transaction.serverUrl,
                transaction = transaction,
                callback = BookOrbitOidcCallback("auth-code", "sso-state", null)
            )

            assertEquals("access-sso", tokens.accessToken)
            assertEquals("refresh-sso", tokens.refreshToken)
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/mount/auth/openid/callback", request.requestUrl?.encodedPath)
            assertEquals("auth-code", request.requestUrl?.queryParameter("code"))
            assertEquals("sso-state", request.requestUrl?.queryParameter("state"))
            assertEquals("test-verifier", request.requestUrl?.queryParameter("code_verifier"))
            assertEquals("connect.sid=session-1; auth_method=openid-mobile", request.getHeader("Cookie"))

            val diagnostic = transaction.toString()
            assertFalse(diagnostic.contains(transaction.state))
            assertFalse(diagnostic.contains(transaction.codeVerifier))
            assertFalse(diagnostic.contains(transaction.authorizationUrl))
            assertFalse(diagnostic.contains(transaction.sessionCookieHeader.orEmpty()))

            val callbackDiagnostic = BookOrbitOidcCallback("auth-code", "callback-state", "callback-nonce").toString()
            assertFalse(callbackDiagnostic.contains("auth-code"))
            assertFalse(callbackDiagnostic.contains("callback-state"))
            assertFalse(callbackDiagnostic.contains("callback-nonce"))
            val stateDiagnostic = com.vangeaux.lagrange.BookOrbitOidcState("state-secret", null).toString()
            assertFalse(stateDiagnostic.contains("state-secret"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `unapproved mobile redirect receives actionable admin configuration error`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(MockResponse().setResponseCode(400).setBody("Invalid redirect_uri"))

            val error = runCatching {
                AudiobookshelfOidcClient(OkHttpClient()).createTransaction(
                    server.url("/").toString(), provider(), profileId = "profile-1"
                )
            }.exceptionOrNull()

            assertNotNull(error)
            assertTrue(error is UserFacingException)
            assertTrue(error?.message.orEmpty().contains("Allowed Mobile Redirect URIs"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `mobile callback parser requires exact custom scheme and matching state`() {
        val expected = "com.vangeaux.lagrange://oauth"
        assertTrue(BookOrbitOidc.isExactCallbackUrl("$expected?code=c&state=s", expected))
        assertFalse(BookOrbitOidc.isExactCallbackUrl("com.vangeaux.lagrange://oauth.evil?code=c&state=s", expected))
        assertTrue(BookOrbitOidc.parseAndValidateCallback("$expected?code=c&state=s", expected, "s").isSuccess)
        assertTrue(BookOrbitOidc.parseAndValidateCallback("$expected?code=c&state=wrong", expected, "s").isFailure)
        assertTrue(BookOrbitOidc.parseAndValidateCallback("$expected?code=c&state=s#fragment", expected, "s").isFailure)
    }

    private fun provider() = BookOrbitOidcProvider(
        slug = "audiobookshelf",
        enabled = true,
        label = "Audiobookshelf SSO",
        clientId = "",
        scopes = "",
        authorizationEndpoint = null
    )
}
