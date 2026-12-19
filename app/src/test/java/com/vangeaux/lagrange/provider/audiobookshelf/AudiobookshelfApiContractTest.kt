package com.vangeaux.lagrange.provider.audiobookshelf

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.CoverAspectRatio

class AudiobookshelfApiContractTest {
    @Test
    fun userInProgressItemsUseFirstPartyRouteAndAuthenticatedDefaultLimit() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """{"libraryItems":[{"id":"item-1","libraryId":"lib-1","mediaType":"book","progressLastUpdate":1700000000000}]}"""
            )
        )
        server.start()
        try {
            val api = AudiobookshelfApi(
                OkHttpClient(),
                { mapOf("Authorization" to "Bearer test") },
                { server.url("/abs/").toString() }
            )

            val items = api.itemsInProgress()

            assertEquals("item-1", items.single().getString("id"))
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/abs/api/me/items-in-progress", request.requestUrl?.encodedPath)
            assertEquals("25", request.requestUrl?.queryParameter("limit"))
            assertEquals("Bearer test", request.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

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
    fun libraryCoverAspectRatioMapsSquareAndPortraitSettings() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """{"libraries":[{"id":"square","name":"Square","mediaType":"book","settings":{"coverAspectRatio":1}},{"id":"portrait","name":"Portrait","mediaType":"book","settings":{"coverAspectRatio":0}}]}"""
            )
        )
        server.start()
        try {
            val api = AudiobookshelfApi(
                OkHttpClient(),
                { mapOf("Authorization" to "Bearer test") },
                { server.url("/abs/").toString() }
            )

            assertEquals(
                listOf(CoverAspectRatio.SQUARE, CoverAspectRatio.PORTRAIT),
                api.libraries().map { it.coverAspectRatio }
            )
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun seriesMembersUseLibraryScopedEncodedFilterAndSequenceOrder() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"results":[{"id":"first"},{"id":"second"}],"total":2,"limit":20,"page":0}"""))
        server.start()
        try {
            val api = AudiobookshelfApi(OkHttpClient(), { mapOf("Authorization" to "Bearer test") }, { server.url("/abs/").toString() })
            val page = api.seriesItems("lib", "series-1", page = 0, pageSize = 20)

            assertEquals(listOf("first", "second"), page.items.map { it.getString("id") })
            assertEquals(2, page.total)
            val request = server.takeRequest()
            assertEquals("/abs/api/libraries/lib/items", request.requestUrl?.encodedPath)
            assertEquals("20", request.requestUrl?.queryParameter("limit"))
            assertEquals("0", request.requestUrl?.queryParameter("page"))
            assertEquals("1", request.requestUrl?.queryParameter("minified"))
            assertEquals("sequence", request.requestUrl?.queryParameter("sort"))
            assertEquals("0", request.requestUrl?.queryParameter("desc"))
            assertEquals("series.c2VyaWVzLTE=", request.requestUrl?.queryParameter("filter"))
            assertEquals("Bearer test", request.getHeader("Authorization"))
        } finally { server.shutdown() }
    }

    @Test
    fun seriesDetailIncludesFirstPartyProgressForItsLibrary() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"id":"series-1","name":"Series","progress":{"libraryItemIds":["li-1","li-2"],"libraryItemIdsFinished":["li-1"],"isFinished":false}}"""))
        server.start()
        try {
            val api = AudiobookshelfApi(OkHttpClient(), { mapOf("Authorization" to "Bearer test") }, { server.url("/abs/").toString() })
            val detail = api.seriesDetail("lib", "series-1")

            assertEquals("series-1", detail.getString("id"))
            val finishedIds = detail.getJSONObject("progress").getJSONArray("libraryItemIdsFinished")
            assertEquals(1, finishedIds.length())
            assertEquals("li-1", finishedIds.getString(0))
            val request = server.takeRequest()
            assertEquals("/abs/api/libraries/lib/series/series-1", request.requestUrl?.encodedPath)
            assertEquals("progress", request.requestUrl?.queryParameter("include"))
            assertEquals("Bearer test", request.getHeader("Authorization"))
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
