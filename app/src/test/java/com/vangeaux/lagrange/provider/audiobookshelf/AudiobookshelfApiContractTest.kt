package com.vangeaux.lagrange.provider.audiobookshelf

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.vangeaux.lagrange.MediaKind

class AudiobookshelfApiContractTest {
    @Test
    fun listPaginationAndDetailUseUpstreamPathsAndBearerAuth() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"libraries":[{"id":"lib","name":"Audio","mediaType":"book"}]}"""))
        server.enqueue(MockResponse().setBody("""{"results":[{"id":"item"}],"total":21,"limit":20,"page":1}"""))
        server.enqueue(MockResponse().setBody("""{"id":"item","media":{"metadata":{"title":"Title"}}}"""))
        server.start()
        try {
            val api = AudiobookshelfApi(OkHttpClient(), { mapOf("Authorization" to "Bearer test") }, { server.url("/abs/").toString() })
            assertEquals("lib", api.libraries().single().id)
            val page = api.items("lib", 1, 20)
            assertEquals(21, page.total)
            assertEquals("item", page.items.single().getString("id"))
            assertEquals("item", api.item("item").getString("id"))

            val librariesRequest = server.takeRequest()
            assertEquals("/abs/api/libraries", librariesRequest.path)
            assertEquals("Bearer test", librariesRequest.getHeader("Authorization"))
            assertEquals("/abs/api/libraries/lib/items?limit=20&page=1&minified=1", server.takeRequest().path)
            assertEquals("/abs/api/items/item?expanded=1&include=progress", server.takeRequest().path)
        } finally { server.shutdown() }
    }

    @Test
    fun progressReadWriteDeleteRoutesMatchUpstream() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(200))
        server.enqueue(MockResponse().setResponseCode(200))
        server.start()
        try {
            val api = AudiobookshelfApi(OkHttpClient(), { mapOf("Authorization" to "Bearer t") }, { server.url("/mount/").toString() })
            assertEquals(null, api.progress("item-1"))
            api.saveProgress("item-1", org.json.JSONObject().put("duration", 90).put("currentTime", 12).put("progress", 0.13))
            api.deleteProgress("progress-record-9")

            val missing = server.takeRequest()
            assertEquals("GET", missing.method)
            assertEquals("/mount/api/me/progress/item-1", missing.path)
            assertEquals("Bearer t", missing.getHeader("Authorization"))
            val update = server.takeRequest()
            assertEquals("PATCH", update.method)
            assertEquals("/mount/api/me/progress/item-1", update.path)
            assertEquals(12, org.json.JSONObject(update.body.readUtf8()).getInt("currentTime"))
            val delete = server.takeRequest()
            assertEquals("DELETE", delete.method)
            assertEquals("/mount/api/me/progress/progress-record-9", delete.path)
        } finally { server.shutdown() }
    }

    @Test
    fun protectedEndpointUnauthorizedIsNotParsedAsEmptySuccess() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401).setBody("unauthorized"))
        server.start()
        try {
            val api = AudiobookshelfApi(OkHttpClient(), { emptyMap() }, { server.url("/").toString() })
            val error = runCatching { api.items("lib", 0) }.exceptionOrNull()
            assertTrue(error is com.vangeaux.lagrange.AuthenticationRequiredException)
        } finally { server.shutdown() }
    }

    @Test
    fun selectedFileIdentityChoosesAudioAndEbookRoutesWithReverseProxyPrefix() {
        val base = "https://example.test/bookshelf/"
        assertEquals(
            "https://example.test/bookshelf/api/items/book-1/file/track-ino",
            audiobookshelfDownloadEndpoint(base, "book-1", "track-ino", MediaKind.AUDIO)
        )
        assertEquals(
            "https://example.test/bookshelf/api/items/book-1/ebook/ebook-ino",
            audiobookshelfDownloadEndpoint(base, "book-1", "ebook-ino", MediaKind.EPUB)
        )
        assertEquals(
            "https://example.test/bookshelf/api/items/book-1/ebook",
            audiobookshelfDownloadEndpoint(base, "book-1", null, MediaKind.PDF)
        )
    }

}
