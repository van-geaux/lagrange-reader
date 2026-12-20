package com.vangeaux.lagrange.provider.grimmory

import com.vangeaux.lagrange.BookOrbitOidc
import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GrimmoryOidcClientTest {
    @Test
    fun `discovers enabled provider while retaining proxy path prefix`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            val issuer = server.url("/issuer/").toString().trimEnd('/')
            server.enqueue(MockResponse().setBody("""{"oidcEnabled":true,"oidcProviderDetails":{"providerName":"Authentik","clientId":"client-123","issuerUri":"$issuer","scopes":"openid profile"}}"""))
            server.enqueue(MockResponse().setBody("""{"authorization_endpoint":"https://idp.example.test/authorize"}"""))

            val provider = GrimmoryOidcClient(OkHttpClient()).loadProvider(server.url("/lab").toString())!!

            assertEquals("Authentik", provider.label)
            assertEquals("client-123", provider.clientId)
            assertEquals("openid profile", provider.scopes)
            assertEquals("https://idp.example.test/authorize", provider.authorizationEndpoint)
            assertEquals("/lab/api/v1/public-settings", server.takeRequest().path)
            assertEquals("/issuer/.well-known/openid-configuration", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `disabled provider settings return no provider`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(MockResponse().setBody("""{"oidcEnabled":false}"""))
            assertNull(GrimmoryOidcClient(OkHttpClient()).loadProvider(server.url("/").toString()))
            assertEquals("/api/v1/public-settings", server.takeRequest().path)
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `requests state and exchanges callback using PKCE transaction into native token set`() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            server.enqueue(MockResponse().setBody("""{"state":"server-state"}"""))
            server.enqueue(MockResponse().setBody("""{"accessToken":"access-a","refreshToken":"refresh-a","expires":1800}"""))
            val client = GrimmoryOidcClient(OkHttpClient(), nowMillis = { 1_000L })
            val provider = BookOrbitOidcProvider(
                "grimmory", true, "Grimmory SSO", "client-123", "openid profile email", "https://idp.example.test/authorize"
            )
            val state = client.requestState(server.url("/lab").toString())
            val transaction = BookOrbitOidc.buildTransaction(
                provider, server.url("/lab").toString(), state, nowMillis = 5_000L, profileId = "profile-a"
            )!!

            val tokens = client.exchange(
                server.url("/lab").toString(), transaction,
                BookOrbitOidcCallback("auth-code", "server-state", null)
            )

            assertEquals("server-state", state.state)
            assertEquals("profile-a", transaction.profileId)
            assertEquals("/lab/api/v1/auth/oidc/state", server.takeRequest().path)
            val exchange = server.takeRequest()
            assertEquals("/lab/api/v1/auth/oidc/callback", exchange.path)
            val payload = JSONObject(exchange.body.readUtf8())
            assertEquals("auth-code", payload.optString("code"))
            assertEquals(transaction.codeVerifier, payload.optString("codeVerifier"))
            assertEquals(transaction.redirectUri, payload.optString("redirectUri"))
            assertEquals(transaction.nonce, payload.optString("nonce"))
            assertEquals("server-state", payload.optString("state"))
            assertEquals("access-a", tokens.accessToken)
            assertEquals("refresh-a", tokens.refreshToken)
            assertEquals(1_801_000L, tokens.expiresAtMillis)
            val authorizationQuery = java.net.URLDecoder.decode(
                java.net.URI(transaction.authorizationUrl).rawQuery,
                Charsets.UTF_8
            )
            assertEquals(true, authorizationQuery.contains("scope=openid profile email offline_access"))
        } finally {
            server.shutdown()
        }
    }
}
