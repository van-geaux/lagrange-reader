package com.vangeaux.lagrange



import android.content.Context
import android.webkit.CookieManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookOrbitRepositoryIntegrationTest {
    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var repository: BookOrbitRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        WorkManager.getInstance(context)
            .cancelUniqueWork(PROGRESS_SYNC_WORK_NAME)
            .result
            .get(5, TimeUnit.SECONDS)
        ProgressQueueStore(context).clear()
        LastSyncedProgressStore(context).clear()
        clearDownloads()
        File(context.cacheDir, "reader-cache").deleteRecursively()
        repository = BookOrbitRepository(context)
        repository.clearServer()
        server = MockWebServer().apply { start() }
        repository.setServerUrl(server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() = runBlocking {
        WorkManager.getInstance(context)
            .cancelUniqueWork(PROGRESS_SYNC_WORK_NAME)
            .result
            .get(5, TimeUnit.SECONDS)
        ProgressQueueStore(context).clear()
        LastSyncedProgressStore(context).clear()
        clearDownloads()
        File(context.cacheDir, "reader-cache").deleteRecursively()
        repository.clearServer()
        server.shutdown()
    }

    @Test
    fun loginTokenBootstrapsAuthenticatedSessionCheck() = runBlocking {
        server.enqueue(jsonResponse("""{"accessToken":"integration-token"}"""))
        server.enqueue(jsonResponse("""{"id":"reader-1","username":"reader"}"""))

        repository.login("reader", "secret")
        val session = repository.getSessionState()

        assertEquals(SessionState.Authenticated, session)
        val loginRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("POST", loginRequest.method)
        assertEquals("/api/v1/auth/login", loginRequest.path)
        val credentials = JSONObject(loginRequest.body.readUtf8())
        assertEquals("reader", credentials.getString("username"))
        assertEquals("secret", credentials.getString("password"))

        val sessionRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", sessionRequest.method)
        assertEquals("/api/v1/auth/me", sessionRequest.path)
        assertEquals("Bearer integration-token", sessionRequest.getHeader("Authorization"))
    }

    @Test
    fun onDeckShelfUsesBookOrbitUpNextEndpoint() = runBlocking {
        server.enqueue(
            jsonResponse(
                """{"books":[{"id":"next-1","libraryId":"library-1","title":"Next","files":[{"id":"file-1","format":"epub"}]}],"total":null}"""
            )
        )

        val shelves = repository.loadHomeShelves()

        assertEquals(listOf("next-1"), shelves.booksBySection[HomeSection.ON_DECK]?.map { it.id })
        assertTrue(shelves.providesBooks(HomeSection.ON_DECK))
        assertEquals(
            "/api/v1/dashboard/scrollers/up-next-in-series?limit=50",
            server.takeRequest(5, TimeUnit.SECONDS)?.path
        )
    }

    @Test
    fun onDeckShelfUsesEachBooksLibraryCoverAspect() = runBlocking {
        server.enqueue(jsonResponse("""[{"id":"audio","name":"Audio","coverAspectRatio":"1/1"},{"id":"epubs","name":"Books","coverAspectRatio":"2/3"}]"""))
        repository.loadLibraries()
        server.enqueue(jsonResponse("""{"books":[{"id":"1","libraryId":"audio","title":"Audio"},{"id":"2","libraryId":"epubs","title":"Book"},{"id":"3","libraryId":"unknown","title":"Unknown"}]}"""))

        val books = repository.loadHomeShelves().booksBySection.getValue(HomeSection.ON_DECK)

        assertEquals(
            listOf(CoverAspectRatio.SQUARE, CoverAspectRatio.PORTRAIT, CoverAspectRatio.PORTRAIT),
            books.map { it.coverAspectRatio }
        )
    }

    @Test
    fun collectionAndSmartScopeBooksRetainLibraryCoverAspectOnlineAndCached() = runBlocking {
        server.enqueue(jsonResponse("""[{"id":"audio","name":"Audio","coverAspectRatio":"1/1"}]"""))
        repository.loadLibraries()
        val payload = """{"items":[{"id":"1","libraryId":"audio","title":"Audio"}],"total":1,"page":0,"size":100}"""
        server.enqueue(jsonResponse(payload))
        server.enqueue(jsonResponse(payload))

        assertEquals(CoverAspectRatio.SQUARE, repository.loadCollectionBooksPage("collection", 0).items.single().coverAspectRatio)
        assertEquals(CoverAspectRatio.SQUARE, repository.loadSmartScopeBooksPage(42, 0).items.single().coverAspectRatio)

        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(CoverAspectRatio.SQUARE, repository.loadCollectionBooksPage("collection", 0).items.single().coverAspectRatio)
        assertEquals(CoverAspectRatio.SQUARE, repository.loadSmartScopeBooksPage(42, 0).items.single().coverAspectRatio)
    }

    @Test
    fun smartScopeBooksUsePaginatedQueryAndCacheEachPage() = runBlocking {
        server.enqueue(jsonResponse("""{"items":[{"id":"book-1","title":"One"}],"total":101,"page":0,"size":100}"""))
        server.enqueue(jsonResponse("""{"items":[{"id":"book-2","title":"Two"}],"total":101,"page":1,"size":100}"""))

        val first = repository.loadSmartScopeBooksPage(42, 0)
        val second = repository.loadSmartScopeBooksPage(42, 1)

        assertEquals(listOf("book-1"), first.items.map { it.id })
        assertEquals(false, first.isComplete)
        assertEquals(listOf("book-2"), second.items.map { it.id })
        assertEquals(true, second.isComplete)
        for (page in 0..1) {
            val request = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("POST", request.method)
            assertEquals("/api/v1/smart-scopes/42/books/query", request.path)
            val body = JSONObject(request.body.readUtf8())
            assertEquals(0, body.getJSONArray("sort").length())
            assertEquals(page, body.getJSONObject("pagination").getInt("page"))
            assertEquals(100, body.getJSONObject("pagination").getInt("size"))
        }

        server.enqueue(MockResponse().setResponseCode(503))
        val cached = repository.loadSmartScopeBooksPage(42, 1)
        assertEquals(listOf("book-2"), cached.items.map { it.id })
        assertEquals(1, cached.page)
        assertEquals(true, cached.isComplete)
    }

    @Test
    fun failedOnDeckEndpointDoesNotFallBackToLocallyGeneratedBooks() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))

        val shelves = repository.loadHomeShelves()

        assertTrue(shelves.providesBooks(HomeSection.ON_DECK))
        assertTrue(shelves.booksBySection[HomeSection.ON_DECK].orEmpty().isEmpty())
    }

    @Test
    fun catalogImagesAuthenticateOnlyToTheConfiguredOrigin() = runBlocking {
        val external = MockWebServer().apply { start() }
        try {
            server.enqueue(
                jsonResponse("""{"accessToken":"catalog-token"}""")
                    .setHeader("Set-Cookie", "bookorbit_session=private; Path=/")
            )
            repository.login("reader", "secret")
            server.takeRequest(5, TimeUnit.SECONDS)!!

            server.enqueue(MockResponse().setBody("same-origin-image"))
            assertEquals(
                "same-origin-image",
                requireNotNull(
                    repository.loadCatalogImage(server.url("/same-origin.jpg").toString())
                ).decodeToString()
            )
            val sameOriginRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("Bearer catalog-token", sameOriginRequest.getHeader("Authorization"))
            assertTrue(
                sameOriginRequest.getHeader("Cookie").orEmpty()
                    .contains("bookorbit_session=private")
            )

            external.enqueue(MockResponse().setBody("external-image"))
            assertEquals(
                "external-image",
                requireNotNull(
                    repository.loadCatalogImage(external.url("/external.jpg").toString())
                ).decodeToString()
            )
            val externalRequest = external.takeRequest(5, TimeUnit.SECONDS)!!
            assertNull(externalRequest.getHeader("Authorization"))
            assertNull(externalRequest.getHeader("Cookie"))
        } finally {
            external.shutdown()
        }
    }

    @Test
    fun catalogImagesPreserveCookiePathsAndSameOriginCookieUpdates() = runBlocking {
        server.enqueue(
            jsonResponse("""{"accessToken":"catalog-token"}""")
                .setHeader("Set-Cookie", "image_session=initial; Path=/api/images")
        )
        repository.login("reader", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!

        server.enqueue(
            MockResponse()
                .setBody("first-image")
                .setHeader("Set-Cookie", "image_session=rotated; Path=/api/images")
        )
        repository.loadCatalogImage(server.url("/api/images/first.jpg").toString())
        assertTrue(
            server.takeRequest(5, TimeUnit.SECONDS)!!
                .getHeader("Cookie").orEmpty()
                .contains("image_session=initial")
        )

        server.enqueue(MockResponse().setBody("outside-path"))
        repository.loadCatalogImage(server.url("/outside.jpg").toString())
        assertNull(server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Cookie"))

        server.enqueue(MockResponse().setBody("second-image"))
        repository.loadCatalogImage(server.url("/api/images/second.jpg").toString())
        assertTrue(
            server.takeRequest(5, TimeUnit.SECONDS)!!
                .getHeader("Cookie").orEmpty()
                .contains("image_session=rotated")
        )
    }

    @Test
    fun catalogImageRedirectCannotRegainCredentialsAfterCrossingOrigin() = runBlocking {
        val external = MockWebServer().apply { start() }
        try {
            server.enqueue(
                jsonResponse("""{"accessToken":"catalog-token"}""")
                    .setHeader("Set-Cookie", "bookorbit_session=private; Path=/")
            )
            repository.login("reader", "secret")
            server.takeRequest(5, TimeUnit.SECONDS)!!

            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", external.url("/external-hop"))
            )
            external.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", server.url("/returned-to-server.jpg"))
                    .setHeader("Set-Cookie", "external_cookie=bad; Path=/")
            )
            server.enqueue(
                MockResponse()
                    .setBody("redirected-image")
                    .setHeader("Set-Cookie", "returned_cookie=bad; Path=/")
            )

            assertEquals(
                "redirected-image",
                requireNotNull(
                    repository.loadCatalogImage(server.url("/start.jpg").toString())
                ).decodeToString()
            )
            val initialRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
            val externalRequest = external.takeRequest(5, TimeUnit.SECONDS)!!
            val returnedRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("Bearer catalog-token", initialRequest.getHeader("Authorization"))
            assertNull(externalRequest.getHeader("Authorization"))
            assertNull(externalRequest.getHeader("Cookie"))
            assertNull(returnedRequest.getHeader("Authorization"))
            assertNull(returnedRequest.getHeader("Cookie"))

            server.enqueue(MockResponse().setBody("verification-image"))
            repository.loadCatalogImage(server.url("/verification.jpg").toString())
            val verificationRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertTrue(
                !verificationRequest.getHeader("Cookie").orEmpty()
                    .contains("returned_cookie=bad")
            )
            assertTrue(
                !CookieManager.getInstance()
                    .getCookie(external.url("/verification.jpg").toString()).orEmpty()
                    .contains("external_cookie=bad")
            )
        } finally {
            external.shutdown()
        }
    }

    @Test
    fun externalCatalogImageRedirectDoesNotUpgradeToServerCredentials() = runBlocking {
        val external = MockWebServer().apply { start() }
        try {
            server.enqueue(
                jsonResponse("""{"accessToken":"catalog-token"}""")
                    .setHeader("Set-Cookie", "bookorbit_session=private; Path=/")
            )
            repository.login("reader", "secret")
            server.takeRequest(5, TimeUnit.SECONDS)!!

            external.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", server.url("/external-return.jpg"))
            )
            server.enqueue(MockResponse().setBody("external-redirect"))

            assertEquals(
                "external-redirect",
                requireNotNull(
                    repository.loadCatalogImage(external.url("/external-start.jpg").toString())
                ).decodeToString()
            )
            val externalRequest = external.takeRequest(5, TimeUnit.SECONDS)!!
            val serverRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertNull(externalRequest.getHeader("Authorization"))
            assertNull(externalRequest.getHeader("Cookie"))
            assertNull(serverRequest.getHeader("Authorization"))
            assertNull(serverRequest.getHeader("Cookie"))
        } finally {
            external.shutdown()
        }
    }

    @Test
    fun catalogImageRejectsOversizedDeclaredResponse() = runBlocking<Unit> {
        server.enqueue(
            MockResponse()
                .setBody("not-read")
                .setHeader("Content-Length", MAX_COVER_IMAGE_RESPONSE_BYTES + 1)
        )

        assertThrows(UserFacingException::class.java) {
            runBlocking {
                repository.loadCatalogImage(server.url("/oversized.jpg").toString())
            }
        }
    }

    @Test
    fun redirectedComicPageUsesTheLimitForTheFinalUrl() = runBlocking<Unit> {
        val external = MockWebServer().apply { start() }
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", external.url("/ordinary-image.jpg"))
            )
            external.enqueue(
                MockResponse()
                    .setBody("not-read")
                    .setHeader("Content-Length", MAX_COVER_IMAGE_RESPONSE_BYTES + 1)
            )

            assertThrows(UserFacingException::class.java) {
                runBlocking {
                    repository.loadCatalogImage(
                        server.url("/api/v1/cbz/files/file-1/pages/0").toString()
                    )
                }
            }
        } finally {
            external.shutdown()
        }
    }

    @Test
    fun concurrentCoverMissesShareOneNetworkRequest() = runBlocking {
        val workerRepository = BookOrbitRepository(context)
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(MockResponse().setBody("shared-cover"))

        val results = coroutineScope {
            listOf(
                async { repository.loadBookCover(book) },
                async { workerRepository.loadBookCover(book) }
            ).awaitAll()
        }

        assertEquals(listOf("shared-cover", "shared-cover"), results.map { it?.decodeToString() })
        assertEquals(
            "/api/v1/books/book-1/thumbnail",
            server.takeRequest(5, TimeUnit.SECONDS)!!.path
        )
        assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
    }

    @Test
    fun coverCacheDoesNotCrossAccountsOnTheSameServer() = runBlocking {
        val secondRepository = BookOrbitRepository(context)
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"account-a"}"""))
        repository.login("account-a", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.enqueue(MockResponse().setBody("account-a-cover"))
        assertEquals("account-a-cover", repository.loadBookCover(book)?.decodeToString())
        server.takeRequest(5, TimeUnit.SECONDS)!!

        server.enqueue(jsonResponse("""{"accessToken":"account-b"}"""))
        secondRepository.login("account-b", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.enqueue(MockResponse().setBody("account-b-cover"))

        assertEquals("account-b-cover", secondRepository.loadBookCover(book)?.decodeToString())
        assertEquals(
            "Bearer account-b",
            server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization")
        )
    }

    @Test
    fun sameServerAccountSwitchDuringImage401CannotRetryWithTheNewToken() = runBlocking {
        val secondRepository = BookOrbitRepository(context)
        val imageEntered = CountDownLatch(1)
        val releaseImage = CountDownLatch(1)
        val imageRequests = AtomicInteger(0)
        val observedAuthorization = AtomicReference<String?>()
        server.enqueue(jsonResponse("""{"accessToken":"account-a"}"""))
        repository.login("account-a", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return if (request.path == "/api/v1/auth/login") {
                    jsonResponse("""{"accessToken":"account-b"}""")
                } else {
                    imageRequests.incrementAndGet()
                    observedAuthorization.set(request.getHeader("Authorization"))
                    imageEntered.countDown()
                    releaseImage.await(5, TimeUnit.SECONDS)
                    MockResponse().setResponseCode(401)
                }
            }
        }

        try {
            val pending = async(Dispatchers.IO) {
                runCatching {
                    repository.loadCatalogImage(server.url("/delayed-image.jpg").toString())
                }
            }
            assertTrue(imageEntered.await(5, TimeUnit.SECONDS))
            secondRepository.login("account-b", "secret")
            repeat(2) { server.takeRequest(5, TimeUnit.SECONDS)!! }
            releaseImage.countDown()

            assertTrue(pending.await().isFailure)
            assertEquals(1, imageRequests.get())
            assertEquals("Bearer account-a", observedAuthorization.get())
        } finally {
            releaseImage.countDown()
        }
    }

    @Test
    fun staleImageResponseCannotRestoreThePreviousAccountsCookie() = runBlocking {
        val secondRepository = BookOrbitRepository(context)
        val imageEntered = CountDownLatch(1)
        val releaseImage = CountDownLatch(1)
        server.enqueue(
            jsonResponse("""{"accessToken":"account-a"}""")
                .setHeader("Set-Cookie", "account_session=account-a; Path=/")
        )
        repository.login("account-a", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/v1/auth/login" -> jsonResponse("""{"accessToken":"account-b"}""")
                    .setHeader("Set-Cookie", "account_session=account-b; Path=/")
                "/delayed-image.jpg" -> {
                    imageEntered.countDown()
                    releaseImage.await(5, TimeUnit.SECONDS)
                    MockResponse()
                        .setBody("stale-image")
                        .setHeader("Set-Cookie", "account_session=account-a-late; Path=/")
                }
                else -> MockResponse().setBody("verification-image")
            }
        }

        try {
            val pending = async(Dispatchers.IO) {
                runCatching {
                    repository.loadCatalogImage(server.url("/delayed-image.jpg").toString())
                }
            }
            assertTrue(imageEntered.await(5, TimeUnit.SECONDS))
            secondRepository.login("account-b", "secret")
            repeat(2) { server.takeRequest(5, TimeUnit.SECONDS)!! }
            releaseImage.countDown()
            assertTrue(pending.await().isFailure)

            secondRepository.loadCatalogImage(server.url("/verification.jpg").toString())
            val verification = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertTrue(
                verification.getHeader("Cookie").orEmpty()
                    .contains("account_session=account-b")
            )
            assertTrue(
                !verification.getHeader("Cookie").orEmpty()
                    .contains("account-a-late")
            )
        } finally {
            releaseImage.countDown()
        }
    }

    @Test
    fun cacheClearRejectsAndDoesNotStoreADelayedCoverResponse() = runBlocking {
        val workerRepository = BookOrbitRepository(context)
        val imageEntered = CountDownLatch(1)
        val releaseImage = CountDownLatch(1)
        val imageRequests = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val count = imageRequests.incrementAndGet()
                if (count == 1) {
                    imageEntered.countDown()
                    releaseImage.await(5, TimeUnit.SECONDS)
                    return MockResponse().setBody("stale-cover")
                }
                return MockResponse().setBody("fresh-cover")
            }
        }
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)

        val pending = async(Dispatchers.IO) { runCatching { workerRepository.loadBookCover(book) } }
        assertTrue(imageEntered.await(5, TimeUnit.SECONDS))
        repository.clearAppCache()
        releaseImage.countDown()

        assertTrue(pending.await().isFailure)
        assertEquals("fresh-cover", repository.loadBookCover(book)?.decodeToString())
        assertEquals(2, imageRequests.get())
    }

    @Test
    fun setBookUserRatingWritesHalfStarRatingAndUsesAuthoritativeDetail() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(jsonResponse("""{"id":"123","title":"Rated Book","ratingExact":4.5,"rating":5}"""))
        val rated = repository.setBookUserRating(BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book"), 4.5)
        assertEquals(4.5, rated.userRating)
        val post = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("PATCH", post.method)
        assertEquals("/api/v1/books/123/personal-rating", post.path)
        val body = JSONObject(post.body.readUtf8())
        assertEquals(4.5, body.getDouble("rating"), 0.0)
        val get = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", get.method)
        assertEquals("/api/v1/books/123", get.path)
    }

    @Test
    fun setBookUserRatingFallsBackOnlyForWholeStarOnLegacyEndpointNotFound() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(jsonResponse("""{"id":"123","title":"Rated Book","rating":4}"""))

        val rated = repository.setBookUserRating(
            BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book"),
            4.0
        )
        assertEquals(4.0, rated.userRating)
        val modern = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("PATCH", modern.method)
        assertEquals("/api/v1/books/123/personal-rating", modern.path)
        val legacy = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("POST", legacy.method)
        assertEquals("/api/v1/books/bulk-set-rating", legacy.path)
        assertEquals(4, JSONObject(legacy.body.readUtf8()).getInt("rating"))
        assertEquals("GET", server.takeRequest(5, TimeUnit.SECONDS)!!.method)
    }

    @Test
    fun setBookUserRatingDoesNotFallbackForHalfStarOnLegacyEndpoint() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        assertThrows(HttpRequestException::class.java) {
            runBlocking {
                repository.setBookUserRating(
                    BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book"),
                    4.5
                )
            }
        }
        val modern = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("PATCH", modern.method)
        assertEquals("/api/v1/books/123/personal-rating", modern.path)
        assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
    }

    @Test
    fun setBookUserRatingRejectsAuthoritativeReadbackMismatch() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(jsonResponse("""{"id":"123","title":"Rated Book","ratingExact":4.0}"""))

        val error = assertThrows(UserFacingException::class.java) {
            runBlocking {
                repository.setBookUserRating(
                    BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book"),
                    4.5
                )
            }
        }
        assertTrue(error.message.orEmpty().contains("metadata may be locked"))
    }

    @Test
    fun setBookCawpileWritesVariantAndSevenScoresThenVerifiesDetail() = runBlocking {
        val rating = CawpileRating(
            variant = CawpileVariant.FICTION,
            scores = CawpileScores(c = 10, a = 8, w = 7, p = 9, i = 6, l = 8, e = 9)
        )
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(
            jsonResponse(
                """{"id":"123","title":"Rated Book","cawpile":{"variant":"fiction","scores":{"c":10,"a":8,"w":7,"p":9,"i":6,"l":8,"e":9}}}"""
            )
        )

        assertEquals(
            rating,
            repository.setBookCawpile(
                BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book"),
                rating
            ).cawpile
        )
        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/books/123/cawpile", request.path)
        val body = JSONObject(request.body.readUtf8())
        assertEquals("fiction", body.getString("variant"))
        assertEquals(7, body.getJSONObject("scores").length())
        assertEquals(10, body.getJSONObject("scores").getInt("c"))
        assertEquals("GET", server.takeRequest(5, TimeUnit.SECONDS)!!.method)
    }

    @Test
    fun clearBookCawpileDeletesOnlyCawpileAndVerifiesPersonalStarsRemain() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(jsonResponse("""{"id":"123","title":"Rated Book","ratingExact":4.5,"cawpile":null}"""))

        val detail = repository.clearBookCawpile(
            BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book")
        )
        assertNull(detail.cawpile)
        assertEquals(4.5, detail.userRating)
        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/books/123/cawpile", request.path)
        assertEquals("GET", server.takeRequest(5, TimeUnit.SECONDS)!!.method)
    }

    @Test
    fun clearBookUserRatingWritesJsonNullAndUsesAuthoritativeDetail() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(jsonResponse("""{"id":"123","title":"Rated Book","rating":null}"""))

        val rated = repository.setBookUserRating(
            BookSummary(libraryId = "library-1", id = "123", fileId = null, title = "Rated Book"),
            null
        )

        assertNull(rated.userRating)
        val post = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("PATCH", post.method)
        assertEquals("/api/v1/books/123/personal-rating", post.path)
        val body = JSONObject(post.body.readUtf8())
        assertTrue(body.isNull("rating"))
        val get = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", get.method)
        assertEquals("/api/v1/books/123", get.path)
    }

    @Test
    fun libraryAndBookLoadingUseTheLiveHttpContract() = runBlocking {
        server.enqueue(
            jsonResponse(
                """
                {"items":[{"id":"library-1","name":"Main Library","description":"Integration catalog"}]}
                """.trimIndent()
            )
        )
        server.enqueue(
            jsonResponse(
                """
                {
                  "items":[{
                    "id":"book-1",
                    "title":"Integration Book",
                    "author":"Test Author",
                    "files":[{"id":"file-1","format":"epub","name":"integration.epub"}],
                    "readingProgress":{"percentage":37.5,"pageNumber":5}
                  }],
                  "total":1,
                  "seriesTotal":0,
                  "page":0,
                  "size":100
                }
                """.trimIndent()
            )
        )

        val libraries = repository.loadLibraries()
        val page = repository.loadBooksPage("library-1", 0)

        assertEquals(listOf(LibrarySummary("library-1", "Main Library", "Integration catalog")), libraries)
        assertEquals(1, page.total)
        assertEquals(100, page.size)
        val book = page.items.single()
        assertEquals("book-1", book.id)
        assertEquals("file-1", book.fileId)
        assertEquals("Integration Book", book.title)
        assertEquals(MediaKind.EPUB, book.mediaKind)
        assertEquals(37.5f, book.progressPercent)

        val libraryRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", libraryRequest.method)
        assertEquals("/api/v1/libraries", libraryRequest.path)
        val booksRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("POST", booksRequest.method)
        assertEquals("/api/v1/libraries/library-1/books", booksRequest.path)
        val query = JSONObject(booksRequest.body.readUtf8())
        assertEquals(0, query.getJSONObject("pagination").getInt("page"))
        assertEquals(100, query.getJSONObject("pagination").getInt("size"))
    }

    @Test
    fun dedicatedReaderProgressUsesBookAndAudioProgressGetRoutes() = runBlocking {
        server.enqueue(
            jsonResponse(
                """
                [
                  {"fileId":"file-other","percentage":12,"pageNumber":2},
                  {"fileId":"file-ebook","percentage":63.5,"pageNumber":17}
                ]
                """.trimIndent()
            )
        )
        server.enqueue(
            jsonResponse(
                """{"currentFileId":"file-audio","percentage":48.25,"positionSeconds":91.375}"""
            )
        )

        val ebook = repository.loadReaderProgress(
            BookSummary(
                libraryId = "library-1",
                id = "book-ebook",
                fileId = "file-ebook",
                title = "Fresh EPUB",
                mediaKind = MediaKind.EPUB
            )
        )
        val audiobook = repository.loadReaderProgress(
            BookSummary(
                libraryId = "library-1",
                id = "book-audio",
                fileId = "file-audio",
                title = "Fresh Audiobook",
                mediaKind = MediaKind.AUDIO
            )
        )

        assertEquals(63.5f, ebook.progressPercent)
        assertEquals(16, ebook.progressPageIndex)
        assertEquals(48.25f, audiobook.progressPercent)
        assertEquals(91_375L, audiobook.progressPositionMs)

        val ebookRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", ebookRequest.method)
        assertEquals("/api/v1/books/book-ebook/progress", ebookRequest.path)
        val audioRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", audioRequest.method)
        assertEquals("/api/v1/books/book-audio/audio-progress", audioRequest.path)
    }

    @Test
    fun genreFilteredBooksUseTheOfficialRelationRuleContract() = runBlocking {
        server.enqueue(
            jsonResponse(
                """
                {
                  "items":[{
                    "id":"book-comedy",
                    "libraryId":"library-1",
                    "title":"Comedy Book",
                    "files":[{"id":"file-comedy","format":"epub"}]
                  }],
                  "total":1,
                  "page":0,
                  "size":100
                }
                """.trimIndent()
            )
        )

        val page = repository.loadBooksPage(
            libraryId = "library-1",
            page = 0,
            filter = BookBrowseFilter(genre = "Comedy")
        )

        assertEquals(listOf("book-comedy"), page.items.map { it.id })
        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/api/v1/libraries/library-1/books", request.path)
        val rule = JSONObject(request.body.readUtf8())
            .getJSONObject("filter")
            .getJSONArray("rules")
            .getJSONObject(0)
        assertEquals("genre", rule.getString("field"))
        assertEquals("includesAny", rule.getString("operator"))
        assertEquals("Comedy", rule.getJSONArray("value").getString(0))
    }

    @Test
    fun queuedProgressStaysLocalUntilExplicitReplayThenAcknowledgesBothWrites() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/api/v1/books/files/file-1/progress" && request.method == "POST" -> {
                    jsonResponse("{}")
                }
                request.path == "/api/v1/books/book-1/status" && request.method == "PATCH" -> {
                    jsonResponse("{}")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Queued Book",
            mediaKind = MediaKind.EPUB
        )

        repository.queueProgress(book, position = 12_000L, pageIndex = 4, progressPercent = 37.5f)
        WorkManager.getInstance(context)
            .cancelUniqueWork(PROGRESS_SYNC_WORK_NAME)
            .result
            .get(5, TimeUnit.SECONDS)

        assertEquals(1, repository.pendingProgressCount())
        assertEquals(0, server.requestCount)

        assertEquals(SyncAttemptResult.Success, repository.syncPendingProgress())
        assertEquals(0, repository.pendingProgressCount())

        val progressRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/api/v1/books/files/file-1/progress", progressRequest.path)
        val progress = JSONObject(progressRequest.body.readUtf8())
        assertEquals(37.5, progress.getDouble("percentage"), 0.0)
        assertEquals(5, progress.getInt("pageNumber"))
        assertEquals(12.0, progress.getDouble("positionSeconds"), 0.0)

        val statusRequest = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/api/v1/books/book-1/status", statusRequest.path)
        assertEquals("reading", JSONObject(statusRequest.body.readUtf8()).getString("status"))
    }

    @Test
    fun staleQueuedFileIdRemapsToTheBooksCurrentPrimaryFile() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/api/v1/books/files/file-stale/progress" -> {
                    MockResponse().setResponseCode(404)
                }
                request.path == "/api/v1/books/book-remapped" && request.method == "GET" -> {
                    jsonResponse(
                        """
                            {
                              "id":"book-remapped",
                              "title":"Remapped EPUB",
                              "files":[{"id":"file-current","format":"epub","role":"primary"}]
                            }
                        """.trimIndent()
                    )
                }
                request.path == "/api/v1/books/files/file-current/progress" -> jsonResponse("{}")
                request.path == "/api/v1/books/book-remapped/status" -> jsonResponse("{}")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val book = BookSummary(
            libraryId = "light-novels",
            id = "book-remapped",
            fileId = "file-stale",
            title = "Remapped EPUB",
            mediaKind = MediaKind.EPUB
        )

        repository.queueProgress(book, position = 8_000L, pageIndex = 2, progressPercent = 20f)
        WorkManager.getInstance(context)
            .cancelUniqueWork(PROGRESS_SYNC_WORK_NAME)
            .result
            .get(5, TimeUnit.SECONDS)

        assertEquals(SyncAttemptResult.Success, repository.syncPendingProgress())
        assertEquals(0, repository.pendingProgressCount())
        assertEquals("/api/v1/books/files/file-stale/progress", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
        assertEquals("/api/v1/books/book-remapped", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
        assertEquals("/api/v1/books/files/file-current/progress", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
        assertEquals("/api/v1/books/book-remapped/status", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
    }

    @Test
    fun failedLocalUpdateKeepsOldFileAndValidRetryReplacesIt() = runBlocking {
        var downloadRequestCount = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/api/v1/books/files/file-update/download" -> {
                    downloadRequestCount += 1
                    MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "application/pdf")
                        .setBody(
                            when (downloadRequestCount) {
                                1 -> "%PDF-old"
                                2 -> "not-a-pdf"
                                else -> "%PDF-new"
                            }
                        )
                }
                request.path == "/api/v1/books/book-update" -> MockResponse().setResponseCode(404)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val original = BookSummary(
            libraryId = "library-1",
            id = "book-update",
            fileId = "file-update",
            title = "Versioned Book",
            format = "pdf",
            mediaKind = MediaKind.PDF,
            updatedAtMillis = 100L
        )

        val localFile = repository.downloadBook(original).readableFile(
            context,
            original.fileId!!,
            original.format
        )
        assertEquals("%PDF-old", localFile.readText())

        val updated = original.copy(updatedAtMillis = 200L, localPath = localFile.absolutePath)
        val failedUpdate = runCatching { repository.downloadBook(updated) }
        assertTrue(failedUpdate.exceptionOrNull() is UserFacingException)
        assertEquals("%PDF-old", localFile.readText())

        repository.downloadBook(updated)
        assertEquals("%PDF-new", localFile.readText())
        val record = DownloadStore(context).find(repository.getServerUrl().orEmpty(), "file-update")!!
        assertEquals(200L, record.sourceUpdatedAtMillis)
        assertEquals(3, downloadRequestCount)
    }

    @Test
    fun nonLocalEpubPreviewDownloadsAValidatedTemporaryReaderCopy() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/epub+zip")
                .setBody(Buffer().write(testEpubBytes()))
        )
        val book = BookSummary(
            libraryId = "library-1",
            id = "preview-epub",
            fileId = "preview-epub-file",
            title = "Remote Preview",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )

        val state = repository.buildReaderState(book, localOnly = false)

        assertTrue(state.localFile?.exists() == true)
        assertTrue(ReaderFileValidator.isReadable(MediaKind.EPUB, state.localFile!!))
        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", request.method)
        assertEquals("/api/v1/books/files/preview-epub-file/download", request.path)
    }

    @Test
    fun nonLocalAudiobookPreviewDownloadsAnAuthenticatedTemporaryReaderCopy() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "audio/mpeg")
                .setBody("test-audio-payload")
        )
        val book = BookSummary(
            libraryId = "library-1",
            id = "preview-audio",
            fileId = "preview-audio-file",
            title = "Remote Audiobook Preview",
            format = "mp3",
            mediaKind = MediaKind.AUDIO
        )

        val state = repository.buildReaderState(book, localOnly = false)

        assertTrue(state.localFile?.exists() == true)
        assertTrue(ReaderFileValidator.isReadable(MediaKind.AUDIO, state.localFile!!))
        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("GET", request.method)
        assertEquals("/api/v1/books/files/preview-audio-file/download", request.path)
    }

    @Test
    fun interruptedAudiobookPreviewDoesNotReuseAPartialReaderCopy() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "audio/mpeg")
                .setBody("partial")
                .setHeader("Content-Length", "100")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "audio/mpeg")
                .setBody("complete-audio-payload")
        )
        val book = BookSummary(
            libraryId = "library-1",
            id = "preview-audio-retry",
            fileId = "preview-audio-retry-file",
            title = "Retry Audiobook Preview",
            format = "mp3",
            mediaKind = MediaKind.AUDIO
        )

        assertTrue(runCatching { repository.buildReaderState(book, localOnly = false) }.isFailure)
        val state = repository.buildReaderState(book, localOnly = false)

        assertEquals("complete-audio-payload", state.localFile?.readText())
        assertEquals(
            "/api/v1/books/files/preview-audio-retry-file/download",
            server.takeRequest(5, TimeUnit.SECONDS)?.path
        )
        assertEquals(
            "/api/v1/books/files/preview-audio-retry-file/download",
            server.takeRequest(5, TimeUnit.SECONDS)?.path
        )
    }

    /** Every cover request fails as if the device were offline. */
    private fun goOffline(requests: Int = 4) {
        repeat(requests) {
            server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AT_START))
        }
    }

    @Test
    fun coversCachedBeforeATokenRefreshStillLoadOffline() = runBlocking {
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"token-1"}"""))
        repository.login("reader", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.enqueue(MockResponse().setBody("cached-cover"))
        assertEquals("cached-cover", repository.loadBookCover(book)?.decodeToString())
        server.takeRequest(5, TimeUnit.SECONDS)!!

        // The access token expires and is refreshed, as happens routinely.
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(jsonResponse("""{"accessToken":"token-2"}"""))
        server.enqueue(jsonResponse("""{"id":"reader"}"""))
        repository.getSessionState()
        assertEquals("/api/v1/auth/me", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
        assertEquals("/api/v1/auth/refresh", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
        assertEquals("Bearer token-2", server.takeRequest(5, TimeUnit.SECONDS)!!.getHeader("Authorization"))

        goOffline()
        assertEquals("cached-cover", repository.loadBookCover(book)?.decodeToString())
    }

    @Test
    fun serverSignInPageStartsANewCoverAccountSoCookieSessionsDoNotInheritCovers() = runBlocking {
        val serverUrl = server.url("/").toString().trimEnd('/')
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"account-a"}"""))
        repository.login("account-a", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.enqueue(MockResponse().setBody("account-a-cover"))
        assertEquals("account-a-cover", repository.loadBookCover(book)?.decodeToString())
        server.takeRequest(5, TimeUnit.SECONDS)!!

        // Back to the server, then account B signs in on the server's own page (cookie session).
        repository.clearServer()
        repository.setServerUrl(serverUrl)
        repository.beginInteractiveSignIn()
        android.webkit.CookieManager.getInstance().setCookie(serverUrl, "session=account-b")
        repository.completeInteractiveSignIn()
        server.enqueue(MockResponse().setBody("account-b-cover"))

        assertEquals("account-b-cover", repository.loadBookCover(book)?.decodeToString())
        assertEquals("/api/v1/books/book-1/thumbnail", server.takeRequest(5, TimeUnit.SECONDS)!!.path)
    }

    @Test
    fun coverRequestDuringServerSignInCannotUseTheOldAccount() = runBlocking {
        val serverUrl = server.url("/").toString().trimEnd('/')
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"account-a"}"""))
        repository.login("account-a", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        // Covers are served per account: B's session cookie gets B's cover.
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.getHeader("Cookie").orEmpty().contains("account-b")) {
                    MockResponse().setBody("account-b-cover")
                } else {
                    MockResponse().setBody("account-a-cover")
                }
        }

        // Account B opens the server sign-in page while account A's token is still stored.
        repository.beginInteractiveSignIn()
        assertEquals(null, runCatching { repository.loadBookCover(book) }.getOrNull())
        assertEquals(
            "no cover request may go out with the old account's credentials",
            null,
            server.takeRequest(1, TimeUnit.SECONDS)
        )

        // B finishes signing in: its cover comes from the server, not from a scope A filled.
        android.webkit.CookieManager.getInstance().setCookie(serverUrl, "session=account-b")
        repository.completeInteractiveSignIn()
        assertEquals("account-b-cover", repository.loadBookCover(book)?.decodeToString())
    }

    @Test
    fun closingServerSignInOrLeavingTheServerDoesNotKeepBlockingCovers() = runBlocking {
        val serverUrl = server.url("/").toString().trimEnd('/')
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"account-a"}"""))
        repository.login("account-a", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!

        // The sign-in page is closed without signing in: the signed-in account gets covers again.
        repository.beginInteractiveSignIn()
        repository.cancelInteractiveSignIn()
        server.enqueue(MockResponse().setBody("after-cancel"))
        assertEquals("after-cancel", repository.loadBookCover(book)?.decodeToString())
        server.takeRequest(5, TimeUnit.SECONDS)!!

        // A sign-in is started and the user switches to another server profile with a saved session.
        repository.beginInteractiveSignIn()
        repository.clearServer()
        repository.setServerUrl(serverUrl)
        android.webkit.CookieManager.getInstance().setCookie(serverUrl, "session=restored")
        server.enqueue(MockResponse().setBody("after-switch"))
        assertEquals("after-switch", repository.loadBookCover(book)?.decodeToString())
    }

    @Test
    fun coversSurviveSwitchingServerProfilesAndSigningBackIn() = runBlocking {
        val serverUrl = server.url("/").toString().trimEnd('/')
        val coverUrl = server.url("/api/v1/books/book-1/thumbnail").toString()
        val book = BookSummary("library-1", "book-1", null, "Book", coverUrl = coverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"token-1"}"""))
        repository.login("reader", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        server.enqueue(MockResponse().setBody("profile-cover"))
        assertEquals("profile-cover", repository.loadBookCover(book)?.decodeToString())
        server.takeRequest(5, TimeUnit.SECONDS)!!

        // Switching to another server profile and back goes through clearServer().
        repository.clearServer()
        repository.setServerUrl(serverUrl)
        server.enqueue(jsonResponse("""{"accessToken":"token-2"}"""))
        repository.login("Reader", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!

        goOffline()
        assertEquals("profile-cover", repository.loadBookCover(book)?.decodeToString())
    }

    @Test
    fun downloadedBooksUseTheirOwnCoverWhenTheServerIsUnreachable() = runBlocking {
        server.enqueue(jsonResponse("""{"accessToken":"token-1"}"""))
        repository.login("reader", "secret")
        server.takeRequest(5, TimeUnit.SECONDS)!!
        val comic = File(context.cacheDir, "offline-cover-${System.nanoTime()}.cbz")
        val epub = File(context.cacheDir, "offline-cover-${System.nanoTime()}.epub")
        try {
            java.util.zip.ZipOutputStream(comic.outputStream()).use { zip ->
                listOf("page-10.png" to android.graphics.Color.BLUE, "page-2.png" to android.graphics.Color.RED)
                    .forEach { (name, color) ->
                        zip.putNextEntry(java.util.zip.ZipEntry(name))
                        zip.write(solidPng(color))
                        zip.closeEntry()
                    }
            }
            java.util.zip.ZipOutputStream(epub.outputStream()).use { zip ->
                fun put(name: String, bytes: ByteArray) {
                    zip.putNextEntry(java.util.zip.ZipEntry(name)); zip.write(bytes); zip.closeEntry()
                }
                put("mimetype", "application/epub+zip".toByteArray())
                put(
                    "META-INF/container.xml",
                    """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>""".toByteArray()
                )
                put(
                    "OEBPS/content.opf",
                    ("""<package><manifest><item id="art" href="Images/art.png" media-type="image/png"/>""" +
                        """<item id="c" href="Images/front.png" media-type="image/png" properties="cover-image"/>""" +
                        """</manifest></package>""").toByteArray()
                )
                put("OEBPS/Images/art.png", solidPng(android.graphics.Color.BLUE))
                put("OEBPS/Images/front.png", solidPng(android.graphics.Color.GREEN))
            }
            mapOf(comic to android.graphics.Color.RED, epub to android.graphics.Color.GREEN).forEach { (file, expected) ->
                val book = BookSummary(
                    "library-1",
                    "book-${file.extension}",
                    null,
                    "Book",
                    coverUrl = server.url("/api/v1/books/book-${file.extension}/thumbnail").toString(),
                    localPath = file.absolutePath
                )
                goOffline()
                val bytes = requireNotNull(repository.loadBookCover(book)) { "no cover for ${file.name}" }
                val bitmap = requireNotNull(android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                assertEquals("${file.name} red", android.graphics.Color.red(expected), android.graphics.Color.red(pixel), 40)
                assertEquals("${file.name} green", android.graphics.Color.green(expected), android.graphics.Color.green(pixel), 40)
                assertEquals("${file.name} blue", android.graphics.Color.blue(expected), android.graphics.Color.blue(pixel), 40)
            }
        } finally {
            comic.delete()
            epub.delete()
        }
    }

    @Test
    fun achievementsRequestSendsTheAppLanguageAsAcceptLanguage() = runBlocking {
        try {
            // Iterate the real AppLocale catalog instead of hard-coding English/Chinese, so a
            // future AppLanguage entry is covered here automatically. The synthetic future-locale
            // cases for the pure mapping live in BookOrbitAcceptLanguageTest.
            val cases = AppLocale.languages.mapNotNull { language ->
                language.localeOverride?.let { locale -> language.tag to locale }
            }
            assertTrue("AppLocale must expose at least one selectable language", cases.isNotEmpty())
            for ((tag, expected) in cases) {
                AppLocale.writeTag(context, tag)
                server.enqueue(
                    jsonResponse(
                        """{"categories":[],"totalEarned":0,"totalAvailable":0}"""
                    )
                )

                repository.loadAchievements()

                val request = server.takeRequest(5, TimeUnit.SECONDS)!!
                assertEquals("/api/v1/achievements", request.path)
                assertEquals(expected, request.getHeader("Accept-Language"))
            }
        } finally {
            AppLocale.writeTag(context, AppLocale.SYSTEM)
        }
    }

    private fun assertEquals(message: String, expected: Int, actual: Int, tolerance: Int) {
        assertTrue("$message: expected $expected±$tolerance, got $actual", kotlin.math.abs(expected - actual) <= tolerance)
    }

    private fun solidPng(color: Int): ByteArray = ByteArrayOutputStream().use { out ->
        android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
            compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            recycle()
        }
        out.toByteArray()
    }

    private fun jsonResponse(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private suspend fun clearDownloads() {
        val store = DownloadStore(context)
        store.readAll().forEach { record -> File(record.localPath).delete() }
        store.clear()
    }

    private fun testEpubBytes(): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            fun entry(path: String, body: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
            entry("mimetype", "application/epub+zip")
            entry(
                "META-INF/container.xml",
                """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/package.opf"/></rootfiles></container>"""
            )
            entry(
                "OEBPS/package.opf",
                """<package><manifest><item id="chapter" href="chapter.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="chapter"/></spine></package>"""
            )
            entry("OEBPS/chapter.xhtml", "<html><body><p>Preview chapter</p></body></html>")
        }
        return output.toByteArray()
    }

    private companion object {
        const val PROGRESS_SYNC_WORK_NAME = "bookorbit-progress-sync"
    }
}
