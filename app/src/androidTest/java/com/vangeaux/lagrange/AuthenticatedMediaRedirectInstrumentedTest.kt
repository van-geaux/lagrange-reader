package com.vangeaux.lagrange

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.http.HttpRequest

@RunWith(AndroidJUnit4::class)
@UnstableApi
class AuthenticatedMediaRedirectInstrumentedTest {
    @Test
    fun readiumRejectsSameOriginRedirectBeforeRequestingOutOfRootTarget() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/private/book.epub")
            )
            server.enqueue(MockResponse().setBody("redirected-content"))
            server.start()
            val authorization = "Basic dXNlcjpwYXNz"
            val url = AbsoluteUrl(server.url("/library/book.epub").toString())
                ?: throw AssertionError("Expected valid test URL.")
            val client = AuthenticatedReadiumHttpClient(
                delegate = RedirectDisabledReadiumHttpClient(),
                headersProvider = { mapOf("Authorization" to authorization) },
                recoverAuthentication = { false }
            )

            val result = client.stream(HttpRequest(url))
            result.getOrNull()?.body?.close()

            assertTrue(result.getOrNull() == null)
            val initialRequest = server.takeRequest(1, TimeUnit.SECONDS)
                ?: throw AssertionError("Expected initial authenticated request.")
            assertEquals(authorization, initialRequest.getHeader("Authorization"))
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
        }
    }

    @Test
    fun media3RejectsSameOriginRedirectBeforeRequestingOutOfRootTarget() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/private/audio.mp3")
            )
            server.enqueue(MockResponse().setBody("redirected-content"))
            server.start()
            val authorization = "Basic dXNlcjpwYXNz"
            val dataSource = AuthenticatedMedia3HttpDataSource(
                headersProvider = { mapOf("Authorization" to authorization) },
                recoverAuthentication = { false }
            )

            try {
                val error = runCatching {
                    dataSource.open(DataSpec.Builder().setUri(Uri.parse(server.url("/library/audio.mp3").toString())).build())
                }.exceptionOrNull()
                assertTrue(error is HttpDataSource.InvalidResponseCodeException)
                assertEquals(302, (error as HttpDataSource.InvalidResponseCodeException).responseCode)
                val initialRequest = server.takeRequest(1, TimeUnit.SECONDS)
                    ?: throw AssertionError("Expected initial authenticated request.")
                assertEquals(authorization, initialRequest.getHeader("Authorization"))
                assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
            } finally {
                dataSource.close()
            }
        }
    }
}
