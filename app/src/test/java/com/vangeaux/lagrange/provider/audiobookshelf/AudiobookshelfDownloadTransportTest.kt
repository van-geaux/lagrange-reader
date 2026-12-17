package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.HttpRequestException
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.core.AuthenticatedMediaModule
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookshelfDownloadTransportTest {
    @Test
    fun selectedAudioDownloadUsesAuthenticatedProxyRouteAndStreamsBody() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setChunkedBody("streamed-audiobook-bytes", 5))
        server.start()
        try {
            val auth = object : AuthenticatedMediaModule {
                override suspend fun requestHeaders(url: String): Map<String, String> {
                    assertEquals(
                        server.url("/mount/api/items/item-7/file/track-ino").toString(),
                        url
                    )
                    return mapOf("Authorization" to "Bearer current-token")
                }

                override suspend fun recoverAuthentication() = false
            }
            val transport = AudiobookshelfDownloadTransport(OkHttpClient(), auth)
            val book = BookSummary(
                libraryId = "library-1",
                id = "item-7",
                fileId = "track-ino",
                title = "Audio",
                filename = "audio.m4b",
                format = "m4b",
                mediaKind = MediaKind.AUDIO
            )

            transport.open(server.url("/mount/").toString(), book).use { response ->
                assertEquals(200, response.code)
                assertEquals("chunked", response.header("Transfer-Encoding"))
                val input = requireNotNull(response.body).byteStream()
                val first = ByteArray(5)
                assertEquals(5, input.read(first))
                assertEquals("strea", String(first, Charsets.UTF_8))
                assertEquals("med-audiobook-bytes", input.readBytes().toString(Charsets.UTF_8))
            }

            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/mount/api/items/item-7/file/track-ino", request.path)
            assertEquals("Bearer current-token", request.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun downloadTransportRetriesOnceAfter401AndMapsForbiddenAndServerErrors() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setBody("recovered"))
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(503))
        server.start()
        try {
            var recovered = false
            val auth = object : AuthenticatedMediaModule {
                override suspend fun requestHeaders(url: String) = mapOf(
                    "Authorization" to if (recovered) "Bearer renewed" else "Bearer expired"
                )

                override suspend fun recoverAuthentication(): Boolean {
                    recovered = true
                    return true
                }
            }
            val transport = AudiobookshelfDownloadTransport(OkHttpClient(), auth)
            val book = BookSummary("library-1", "item-7", "ebook-ino", "Ebook", mediaKind = MediaKind.EPUB)

            transport.open(server.url("/abs/").toString(), book).use { response ->
                assertEquals(200, response.code)
                assertEquals("recovered", requireNotNull(response.body).string())
            }
            val first = server.takeRequest()
            assertEquals("/abs/api/items/item-7/ebook/ebook-ino", first.path)
            assertEquals("Bearer expired", first.getHeader("Authorization"))
            val retry = server.takeRequest()
            assertEquals("/abs/api/items/item-7/ebook/ebook-ino", retry.path)
            assertEquals("Bearer renewed", retry.getHeader("Authorization"))

            val forbidden = transport.open(server.url("/abs/").toString(), book)
            val authError = runCatching { requireAudiobookshelfDownloadSuccess(forbidden) }.exceptionOrNull()
            forbidden.close()
            assertTrue(authError is AuthenticationRequiredException)
            assertEquals("Bearer renewed", server.takeRequest().getHeader("Authorization"))

            val unavailable = transport.open(server.url("/abs/").toString(), book)
            val httpError = runCatching { requireAudiobookshelfDownloadSuccess(unavailable) }.exceptionOrNull()
            unavailable.close()
            assertTrue(httpError is HttpRequestException)
            assertEquals(503, (httpError as HttpRequestException).code)
        } finally {
            server.shutdown()
        }
    }
}
