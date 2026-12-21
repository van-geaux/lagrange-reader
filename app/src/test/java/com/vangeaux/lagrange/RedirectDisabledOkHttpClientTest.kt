package com.vangeaux.lagrange

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class RedirectDisabledOkHttpClientTest {
    @Test
    fun `does not forward authorization through same-origin redirects`() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/outside-source/book.epub")
            )
            server.enqueue(MockResponse().setBody("redirected-content"))
            server.start()
            val authorization = "Basic dXNlcjpwYXNz"

            val response = newRedirectDisabledOkHttpClient().newCall(
                Request.Builder()
                    .url(server.url("/library/book.epub"))
                    .header("Authorization", authorization)
                    .get()
                    .build()
            ).execute()
            response.use {
                assertEquals(302, it.code)
            }

            val initialRequest = server.takeRequest(1, TimeUnit.SECONDS)
                ?: throw AssertionError("Expected initial request.")
            assertEquals(authorization, initialRequest.getHeader("Authorization"))
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
        }
    }
}
