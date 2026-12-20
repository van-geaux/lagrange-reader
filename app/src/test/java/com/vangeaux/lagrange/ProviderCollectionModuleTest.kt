package com.vangeaux.lagrange

import com.vangeaux.lagrange.provider.kavita.KavitaAuthModule
import com.vangeaux.lagrange.provider.kavita.KavitaBookCatalogModuleImpl
import com.vangeaux.lagrange.provider.kavita.KavitaCollectionCatalogModuleImpl
import com.vangeaux.lagrange.provider.komga.KomgaAuthModule
import com.vangeaux.lagrange.provider.komga.KomgaBookCatalogModule
import com.vangeaux.lagrange.provider.komga.KomgaCollectionModuleImpl
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProviderCollectionModuleTest {
    @Test
    fun `Kavita complete library load uses the unpaged selected-library index`() = runBlocking {
        MockWebServer().use { server ->
            val seriesCount = 21
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl ?: return MockResponse().setResponseCode(400)
                    return when (url.encodedPath) {
                        "/api/Series/v2" -> {
                            val body = JSONArray()
                            for (index in 0 until seriesCount) {
                                body.put(JSONObject().apply {
                                    put("id", index + 1)
                                    put("libraryId", 2)
                                    put("name", "Series ${index + 1}")
                                })
                            }
                            jsonResponse(body.toString())
                        }
                        "/api/Series/series-detail" -> {
                            val seriesId = url.queryParameter("seriesId")?.toIntOrNull()
                                ?: return MockResponse().setResponseCode(400)
                            jsonResponse(JSONObject().apply {
                                put("id", seriesId)
                                put("libraryId", 2)
                                put("name", "Series $seriesId")
                                put("chapters", JSONArray().put(JSONObject().apply {
                                    put("id", 1000 + seriesId)
                                    put("titleName", "Book $seriesId")
                                    put("pages", 100)
                                    put("pagesRead", 0)
                                    put("files", JSONArray().put(JSONObject().apply {
                                        put("id", 2000 + seriesId)
                                        put("filePath", "book-$seriesId.epub")
                                        put("format", "EPUB")
                                    }))
                                }))
                            }.toString())
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }

            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            val books = module.loadCompleteLibraryBooks("2")

            assertEquals(seriesCount, books.size)
            assertEquals((1001..1021).map { "chapter:$it" }.toSet(), books.map { it.id }.toSet())
            assertEquals(22, server.requestCount)
            val requests = (0 until server.requestCount).map { server.takeRequest() }
            val seriesPages = requests.filter { it.requestUrl?.encodedPath == "/api/Series/v2" }
            assertEquals(1, seriesPages.size)
            assertEquals(null, seriesPages.single().requestUrl?.queryParameter("PageNumber"))
            seriesPages.forEach { request ->
                assertEquals("POST", request.method)
                assertEquals("application/json; charset=utf-8", request.getHeader("Content-Type"))
                val statement = JSONObject(request.body.readUtf8()).getJSONArray("statements").getJSONObject(0)
                assertEquals(19, statement.getInt("field"))
                assertEquals("2", statement.getString("value"))
            }
        }
    }

    @Test
    fun `Kavita search uses native search and preserves chapter and parent series identity`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""
                {"chapters":[{"id":101,"volumeId":301,"titleName":"Moon & Sun Chapter","pages":120,"pagesRead":12,
                  "files":[{"id":501,"filePath":"Moon.epub","format":"EPUB"}],
                  "writers":[{"name":"A. Author"}]}]}
            """.trimIndent()))
            server.enqueue(jsonResponse("""{"id":12,"libraryId":2,"name":"Moon Saga"}"""))

            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            val results = module.searchBooks("Moon & Sun")

            assertEquals(1, results.size)
            assertEquals("chapter:101", results.single().id)
            assertEquals("501", results.single().fileId)
            assertEquals("Moon & Sun Chapter", results.single().title)
            assertEquals("12", results.single().seriesId)
            assertEquals("Moon Saga", results.single().seriesName)
            assertEquals("2", results.single().libraryId)
            assertEquals("A. Author", results.single().author)

            val searchRequest = server.takeRequest()
            assertEquals("GET", searchRequest.method)
            assertEquals("/api/Search/search", searchRequest.requestUrl?.encodedPath)
            assertEquals("Moon & Sun", searchRequest.requestUrl?.queryParameter("queryString"))
            assertEquals("true", searchRequest.requestUrl?.queryParameter("includeChapterAndFiles"))
            assertEquals("Bearer test-token", searchRequest.getHeader("Authorization"))
            val parentRequest = server.takeRequest()
            assertEquals("/api/Search/series-for-chapter", parentRequest.requestUrl?.encodedPath)
            assertEquals("101", parentRequest.requestUrl?.queryParameter("chapterId"))
        }
    }

    @Test
    fun `Kavita search uses paged series filter and writer endpoint when those result groups are present`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""{"series":[{"seriesId":12}],"persons":[{"id":8,"name":"A. Author"}]}"""))
            server.enqueue(jsonResponse("""[{"id":12,"libraryId":2,"name":"Moon Saga"}]"""))
            server.enqueue(kavitaSeriesResponse("12", "Moon Chapter"))
            server.enqueue(jsonResponse("""[]"""))

            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            val results = module.searchBooks("Moon")

            assertEquals(listOf("chapter:101"), results.map { it.id })
            assertEquals("Moon Chapter", results.single().title)
            val search = server.takeRequest()
            assertEquals("/api/Search/search", search.requestUrl?.encodedPath)
            val titleFilter = server.takeRequest()
            assertEquals("/api/Series/v2", titleFilter.requestUrl?.encodedPath)
            assertEquals(0, titleFilter.requestUrl?.queryParameter("PageNumber")?.toInt())
            assertEquals(20, titleFilter.requestUrl?.queryParameter("PageSize")?.toInt())
            val titleStatement = org.json.JSONObject(titleFilter.body.readUtf8())
                .getJSONArray("statements").getJSONObject(0)
            assertEquals(1, titleStatement.getInt("field"))
            assertEquals(7, titleStatement.getInt("comparison"))
            assertEquals("Moon", titleStatement.getString("value"))
            assertEquals("/api/Series/series-detail", server.takeRequest().requestUrl?.encodedPath)
            val writerRequest = server.takeRequest()
            assertEquals("/api/Person/chapters-by-role", writerRequest.requestUrl?.encodedPath)
            assertEquals("8", writerRequest.requestUrl?.queryParameter("personId"))
            assertEquals("3", writerRequest.requestUrl?.queryParameter("role"))
        }
    }

    @Test
    fun `Kavita author search resolves writer chapters and retains file and parent identity`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""{"persons":[{"id":8,"name":"A. Author"}]}"""))
            server.enqueue(jsonResponse("""[{"id":102,"volumeId":302,"titleName":"Author Chapter","pages":90,"pagesRead":0,
                "files":[{"id":502,"filePath":"Author.epub","format":"EPUB"}],"writers":[{"name":"A. Author"}]}]"""))
            server.enqueue(jsonResponse("""{"id":13,"libraryId":2,"name":"Author Series"}"""))

            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            val results = module.searchBooks("A. Author")

            assertEquals(listOf("chapter:102"), results.map { it.id })
            assertEquals("502", results.single().fileId)
            assertEquals("13", results.single().seriesId)
            assertEquals("2", results.single().libraryId)
            assertEquals("A. Author", results.single().author)
            val search = server.takeRequest()
            assertEquals("/api/Search/search", search.requestUrl?.encodedPath)
            val writer = server.takeRequest()
            assertEquals("/api/Person/chapters-by-role", writer.requestUrl?.encodedPath)
            assertEquals("3", writer.requestUrl?.queryParameter("role"))
            val parent = server.takeRequest()
            assertEquals("/api/Search/series-for-chapter", parent.requestUrl?.encodedPath)
            assertEquals("102", parent.requestUrl?.queryParameter("chapterId"))
        }
    }

    @Test
    fun `Kavita search surfaces malformed chapter series responses`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""
                {"chapters":[{"id":103,"volumeId":303,"titleName":"Moon Chapter","pages":1,"pagesRead":0,
                  "files":[{"id":503,"filePath":"Moon.epub","format":"EPUB"}],"writers":[]}]}
            """.trimIndent()))
            server.enqueue(jsonResponse("{invalid"))

            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            assertThrows(UserFacingException::class.java) {
                runBlocking { module.searchBooks("Moon") }
            }
            assertEquals("/api/Search/search", server.takeRequest().requestUrl?.encodedPath)
            assertEquals("/api/Search/series-for-chapter", server.takeRequest().requestUrl?.encodedPath)
        }
    }

    @Test
    fun `Kavita search returns empty results without catalog requests and surfaces auth failures`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""{"chapters":[],"series":[],"persons":[]}"""))
            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            assertEquals(emptyList<BookSummary>(), module.searchBooks("missing"))
            assertEquals(1, server.requestCount)
            server.takeRequest()
        }

        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401))
            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            assertThrows(AuthenticationRequiredException::class.java) {
                runBlocking { module.searchBooks("private") }
            }
            assertEquals("/api/Search/search", server.takeRequest().requestUrl?.encodedPath)
        }

        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503))
            val module = KavitaBookCatalogModuleImpl(FakeKavitaAuth(server.url("/").toString().trimEnd('/')))
            assertThrows(UserFacingException::class.java) {
                runBlocking { module.searchBooks("unavailable") }
            }
            assertEquals("/api/Search/search", server.takeRequest().requestUrl?.encodedPath)
        }
    }

    @Test
    fun `Komga exposes collections and read lists and loads their books from separate endpoints`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""{"content":[{"id":"collection-1","name":"Favorites","booksCount":2}],"last":true}"""))
            server.enqueue(jsonResponse("""{"content":[{"id":"read-list-1","name":"Reading","booksCount":1}],"last":true}"""))
            server.enqueue(jsonResponse("""{"content":[{"id":"book-1","metadata":{"title":"Read List Book"}}],"last":true}"""))
            server.enqueue(jsonResponse("""{"content":[{"id":"series-1"}],"last":true}"""))

            val catalog = FakeKomgaBookCatalog()
            val module = KomgaCollectionModuleImpl(
                auth = FakeKomgaCollectionAuth(server.url("/").toString().trimEnd('/')),
                catalog = catalog,
                client = OkHttpClient()
            )

            val collections = module.loadCollections()
            assertEquals(listOf("collection-1", "readlist:read-list-1"), collections.map { it.id })
            assertEquals("Favorites", collections[0].name)
            assertEquals(2, collections[0].bookCount)
            assertEquals("Reading", collections[1].name)
            assertEquals(1, collections[1].bookCount)

            val readListBooks = module.loadBooksPage("readlist:read-list-1", 0)
            assertEquals(listOf("book-1"), readListBooks.items.map { it.id })
            assertEquals("Read List Book", readListBooks.items.single().title)
            assertEquals(1, readListBooks.total)

            val collectionBooks = module.loadBooksPage("collection-1", 0)
            assertEquals(listOf("series-book"), collectionBooks.items.map { it.id })
            assertEquals(listOf("series-1"), catalog.loadedSeriesIds)

            assertEquals("/api/v1/collections?page=0&size=100&sort=name,asc", server.takeRequest().path)
            assertEquals("/api/v1/readlists?page=0&size=100&sort=name,asc", server.takeRequest().path)
            assertEquals("/api/v1/readlists/read-list-1/books?page=0&size=100", server.takeRequest().path)
            assertEquals(
                "/api/v1/collections/collection-1/series?page=0&size=100&sort=metadata.title,asc",
                server.takeRequest().path
            )
        }
    }

    @Test
    fun `Kavita collections and Want To Read resolve series into book pages`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(jsonResponse("""[{"id":4,"title":"Favorites","summary":"Picked series"}]"""))
            server.enqueue(jsonResponse("""[{"id":12}]"""))
            server.enqueue(kavitaSeriesResponse("12", "Collection Chapter"))
            server.enqueue(jsonResponse("""{"items":[{"id":12}],"totalCount":1}"""))
            server.enqueue(kavitaSeriesResponse("12", "Want To Read Chapter"))

            val auth = FakeKavitaAuth(server.url("/").toString().trimEnd('/'))
            val client = OkHttpClient()
            val catalog = KavitaBookCatalogModuleImpl(auth, client)
            val module = KavitaCollectionCatalogModuleImpl(auth, catalog, client)

            val collections = module.loadCollections()
            assertEquals(listOf("want-to-read", "4"), collections.map { it.id })
            assertEquals("Picked series", collections.last().description)

            val collectionPage = module.loadBooksPage("4", 0)
            assertEquals(listOf("chapter:101"), collectionPage.items.map { it.id })
            assertEquals("Collection Chapter", collectionPage.items.single().title)

            val wantToReadPage = module.loadBooksPage("want-to-read", 0)
            assertEquals(listOf("chapter:101"), wantToReadPage.items.map { it.id })
            assertEquals("Want To Read Chapter", wantToReadPage.items.single().title)

            val collectionRequest = server.takeRequest()
            assertEquals("/api/Collection", collectionRequest.path)
            assertEquals("/api/Series/series-by-collection", server.takeRequest().requestUrl?.encodedPath)
            val collectionSeriesRequest = server.takeRequest()
            assertEquals("/api/Series/series-detail", collectionSeriesRequest.requestUrl?.encodedPath)
            assertEquals("seriesId=12", collectionSeriesRequest.requestUrl?.query)
            val wantToReadRequest = server.takeRequest()
            assertEquals("POST", wantToReadRequest.method)
            assertEquals("/api/want-to-read/v2", wantToReadRequest.requestUrl?.encodedPath)
            assertEquals("1", wantToReadRequest.requestUrl?.queryParameter("pageNumber"))
            assertEquals("{}", wantToReadRequest.body.readUtf8())
            val wantToReadSeriesRequest = server.takeRequest()
            assertEquals("/api/Series/series-detail", wantToReadSeriesRequest.requestUrl?.encodedPath)
            assertEquals("seriesId=12", wantToReadSeriesRequest.requestUrl?.query)
            assertEquals("Bearer test-token", wantToReadSeriesRequest.getHeader("Authorization"))
        }
    }

    @Test
    fun `collection catalog requests preserve authentication failures`() {
        MockWebServer().use { komgaServer ->
            komgaServer.enqueue(MockResponse().setResponseCode(401))
            val komga = KomgaCollectionModuleImpl(
                auth = FakeKomgaCollectionAuth(komgaServer.url("/").toString().trimEnd('/')),
                catalog = FakeKomgaBookCatalog(),
                client = OkHttpClient()
            )
            assertThrows(AuthenticationRequiredException::class.java) {
                runBlocking { komga.loadCollections() }
            }
        }

        MockWebServer().use { kavitaServer ->
            kavitaServer.enqueue(MockResponse().setResponseCode(401))
            val auth = FakeKavitaAuth(kavitaServer.url("/").toString().trimEnd('/'))
            val client = OkHttpClient()
            val kavita = KavitaCollectionCatalogModuleImpl(
                auth,
                KavitaBookCatalogModuleImpl(auth, client),
                client
            )
            assertThrows(AuthenticationRequiredException::class.java) {
                runBlocking { kavita.loadCollections() }
            }
        }
    }

    private fun jsonResponse(body: String) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private fun kavitaSeriesResponse(seriesId: String, chapterTitle: String) = jsonResponse(
        """
        {
          "id": $seriesId,
          "libraryId": 2,
          "name": "Test Series",
          "chapters": [
            {"id": 101, "title": "$chapterTitle", "files": [{"id": 501, "filePath": "chapter.epub"}]}
          ]
        }
        """.trimIndent()
    )

    private class FakeKomgaCollectionAuth(
        private val serverUrl: String
    ) : KomgaAuthModule {
        override fun credentialOrigin(): String = serverUrl
        override fun requestHeaders(serverUrl: String): Map<String, String> = mapOf("Authorization" to "Basic test")
        override fun localizedMessage(messageRes: Int, fallback: String, vararg formatArgs: Any): String = fallback
        override suspend fun checkServer(serverUrl: String) = ServerCheckResult.Reachable
        override suspend fun login(serverUrl: String, username: String, password: String) = Unit
        override suspend fun sessionState(serverUrl: String) = SessionState.Unauthenticated
        override suspend fun clearSession() = Unit
    }

    private class FakeKomgaBookCatalog : KomgaBookCatalogModule {
        val loadedSeriesIds = mutableListOf<String>()

        override suspend fun loadBooks(serverUrl: String, libraryId: String, page: Int) =
            LibraryBooksPage(page = page)

        override suspend fun searchBooks(serverUrl: String, query: String) = emptyList<BookSummary>()

        override suspend fun loadSeriesBooks(serverUrl: String, seriesId: String): List<BookSummary> {
            loadedSeriesIds += seriesId
            return listOf(BookSummary("library", "series-book", "series-file", "Series Book"))
        }
    }

    private class FakeKavitaAuth(
        private val baseUrl: String
    ) : KavitaAuthModule {
        override fun serverUrl(): String = baseUrl
        override suspend fun checkServer(serverUrl: String) = ServerCheckResult.Reachable
        override suspend fun authenticate(serverUrl: String, username: String, password: String) = Unit
        override suspend fun sessionState(serverUrl: String) = SessionState.Unauthenticated
        override suspend fun clearSession() = Unit
        override suspend fun saveCurrentProfileSession() = Unit
        override suspend fun restoreCurrentProfileSession() = false
        override fun requestHeaders(): Map<String, String> = mapOf("Authorization" to "Bearer test-token")
        override fun localizedMessage(messageRes: Int, fallback: String, vararg formatArgs: Any): String = fallback
    }
}
