package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.AuthenticationRequiredException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer

class AudiobookshelfAuthContractTest {
    @Test
    fun loginUsesRootPathAndJsonFormExpectedByServer() {
        assertEquals("https://books.example/audiobookshelf/status", audiobookshelfStatusUrl("https://books.example/audiobookshelf/"))
        assertEquals(true, audiobookshelfServerRecognized("""{"app":"audiobookshelf"}"""))
        assertEquals(false, audiobookshelfServerRecognized("""{"app":"other"}"""))
        assertEquals(false, audiobookshelfStatusResponseRecognized(401, """{"app":"audiobookshelf"}"""))
        assertEquals(false, audiobookshelfStatusResponseRecognized(200, """{"app":"other"}"""))
        assertEquals("https://books.example/audiobookshelf/login", audiobookshelfLoginUrl("https://books.example/audiobookshelf/"))
        val payload = org.json.JSONObject(audiobookshelfLoginPayload("reader", "secret"))
        assertEquals("reader", payload.getString("username"))
        assertEquals("secret", payload.getString("password"))
    }

    @Test
    fun refreshUsesTheRootAuthRouteAndHeaderToken() {
        assertEquals("https://books.example/audiobookshelf/auth/refresh", audiobookshelfRefreshUrl("https://books.example/audiobookshelf"))
        assertEquals("refresh-token", audiobookshelfRefreshTokenFromHeader("refresh-token"))
        assertNull(audiobookshelfRefreshTokenFromHeader("  "))
    }

    @Test
    fun loginPostsUpstreamJsonAndRefreshRotatesThroughHeader() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access","refreshToken":"refresh"}}"""))
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access2","refreshToken":"refresh2"}}"""))
        server.start()
        try {
            val store = MemoryTokens()
            val auth = AudiobookshelfAuthClient(OkHttpClient(), store, { "profile" })
            val base = server.url("/audiobookshelf/").toString()
            auth.login(base, "reader", "pw")
            val login = server.takeRequest()
            assertEquals("POST", login.method)
            assertEquals("/audiobookshelf/login", login.path)
            assertEquals("true", login.getHeader("x-return-tokens"))
            val body = org.json.JSONObject(login.body.readUtf8())
            assertEquals("reader", body.getString("username"))
            assertEquals("pw", body.getString("password"))

            val expiredPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"exp\":1}".toByteArray())
            val expiredToken = "e30.$expiredPayload.sig"
            assertEquals(1_000L, audiobookshelfExpiryMillis(expiredToken))
            store.write("profile", AudiobookshelfTokens(expiredToken, "refresh"))
            auth.restore()
            val authenticated = auth.requestHeaders(base + "api/items/x", base)
            assertEquals("Bearer access2", authenticated["Authorization"])
            val refresh = server.takeRequest()
            assertEquals("POST", refresh.method)
            assertEquals("/audiobookshelf/auth/refresh", refresh.path)
            assertEquals("refresh", refresh.getHeader("x-refresh-token"))
            assertEquals("refresh2", store.read("profile")?.refreshToken)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun oidcTokenInstallationIsScopedToTheProfileThatStartedSignIn() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            var activeProfileId: String? = "profile-a"
            val store = MemoryTokens()
            val auth = AudiobookshelfAuthClient(OkHttpClient(), store, { activeProfileId })
            val base = server.url("/mount/").toString()
            auth.install(AudiobookshelfTokens("sso-access", "sso-refresh"), "profile-a")

            assertEquals("sso-access", store.read("profile-a")?.accessToken)
            assertEquals("Bearer sso-access", auth.requestHeaders(base + "api/me", base)["Authorization"])

            activeProfileId = "profile-b"
            val error = runCatching {
                auth.install(AudiobookshelfTokens("other-access", "other-refresh"), "profile-a")
            }.exceptionOrNull()
            assertTrue(error is AuthenticationRequiredException)
            assertNull(store.read("profile-b"))
            assertEquals("sso-access", store.read("profile-a")?.accessToken)
        } finally {
            server.shutdown()
        }
    }

    private class MemoryTokens : AudiobookshelfTokenStore {
        private val values = mutableMapOf<String, AudiobookshelfTokens>()
        override fun read(profileId: String) = values[profileId]
        override fun write(profileId: String, tokens: AudiobookshelfTokens): Boolean { values[profileId] = tokens; return true }
        override fun clear(profileId: String) { values.remove(profileId) }
    }
}
