package com.vangeaux.lagrange

import java.io.ByteArrayInputStream
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BookOrbitRepositoryHelpersTest {
    @Test
    fun `audiobook manifest preserves asset ordering and metadata`() {
        val manifest = BookOrbitPayloadParser.parseAudiobookManifest(
            """{
                "revision":"rev-1",
                "assets":[
                    {"assetId":"aud-b","sequence":1,"format":"mp3","durationMs":2000,"sizeBytes":20,"etag":"b"},
                    {"assetId":"aud-a","sequence":0,"format":"mp3","durationMs":1000,"sizeBytes":10,"etag":"a"}
                ],
                "chapters":[{"title":"Intro","startMs":0}],
                "totalDurationMs":3000
            }"""
        )

        assertEquals("rev-1", manifest.revision)
        assertEquals(listOf("aud-b", "aud-a"), manifest.assets.map { it.assetId })
        assertEquals(2000L, manifest.assets[0].durationMs)
        assertEquals("Intro", manifest.chapters.single().title)
        assertEquals(3000L, manifest.totalDurationMs)
    }

    @Test
    fun `audiobook content URL uses opaque asset identity`() {
        assertEquals(
            "https://bookorbit.example/api/v1/audiobooks/36463/assets/aud_public/content",
            buildAudiobookAssetUrl("https://bookorbit.example/", "36463", "aud_public")
        )
    }

    @Test
    fun `reading session payload matches the BookOrbit file session contract`() {
        val payload = ReadingSessionPayload(
            sessionId = "session-1",
            fileId = "file/1",
            startedAtMillis = 0L,
            endedAtMillis = 10_000L,
            durationSeconds = 10L,
            progressDelta = 2.5,
            endProgress = 42.5
        )

        val request = buildReadingSessionPayload(payload)

        assertEquals("/api/v1/books/files/file%2F1/sessions", readingSessionPath(payload.fileId))
        assertEquals("session-1", request.getString("sessionId"))
        assertEquals("1970-01-01T00:00:00Z", request.getString("startedAt"))
        assertEquals("1970-01-01T00:00:10Z", request.getString("endedAt"))
        assertEquals(10L, request.getLong("durationSeconds"))
        assertEquals(2.5, request.getDouble("progressDelta"), 0.001)
        assertEquals(42.5, request.getDouble("endProgress"), 0.001)
    }

    @Test
    fun `reading status payload uses each server wire value`() {
        BookReadStatus.entries.forEach { status ->
            assertEquals(
                status.wireValue,
                buildBookReadingStatusPayload(status).getString("status")
            )
        }
    }
    @Test
    fun `server url comparison ignores normalization-only differences`() {
        assertTrue(serverUrlsMatch("https://books.example.test/", "BOOKS.EXAMPLE.TEST"))
        assertFalse(serverUrlsMatch("https://books.example.test", "https://other.example.test"))
        assertFalse(serverUrlsMatch("https://books.example.test/BookOrbit", "https://books.example.test/bookorbit"))
    }

    @Test
    fun `extractAccessToken accepts the login contract and nested responses`() {
        assertEquals("access-123", extractAccessToken("{\"accessToken\":\"access-123\"}"))
        assertEquals("access-456", extractAccessToken("{\"data\":{\"access_token\":\"access-456\"}}"))
        assertEquals("access-789", extractAccessToken("{\"accessToken\":{\"token\":\"access-789\"}}"))
        assertNull(extractAccessToken("{\"user\":{\"id\":\"user-1\"}}"))
    }

    @Test
    fun `normalizeStoredServerUrl trims whitespace and trailing slashes`() {
        assertEquals("https://example.test", normalizeStoredServerUrl("  https://example.test///  "))
        assertEquals("http://localhost:3000", normalizeStoredServerUrl("http://localhost:3000/"))
    }

    @Test
    fun `inferMediaKind recognizes ebook and audio format hints`() {
        assertEquals(MediaKind.EPUB, BookOrbitPayloadParser.inferMediaKind("application/epub+zip", null))
        assertEquals(MediaKind.EPUB, BookOrbitPayloadParser.inferMediaKind("kepub", "Novel.kepub.epub"))
        assertEquals(MediaKind.EPUB, BookOrbitPayloadParser.inferMediaKind("application/octet-stream", "Novel.epub"))
        assertEquals(MediaKind.PDF, BookOrbitPayloadParser.inferMediaKind("application/pdf", null))
        assertEquals(MediaKind.AUDIO, BookOrbitPayloadParser.inferMediaKind("audio/x-m4b", null))
        assertEquals(MediaKind.COMIC, BookOrbitPayloadParser.inferMediaKind(null, "Issue_01.cbz"))
        assertEquals(MediaKind.COMIC, BookOrbitPayloadParser.inferMediaKind("cbz", "Issue 01"))
        assertEquals(MediaKind.COMIC, BookOrbitPayloadParser.inferMediaKind("cbr", "Issue 02"))
        assertEquals(MediaKind.COMIC, BookOrbitPayloadParser.inferMediaKind("cb7", "Issue 03"))
    }

    @Test
    fun `inferMediaKind falls back to unknown for unsupported tokens`() {
        assertEquals(MediaKind.UNKNOWN, BookOrbitPayloadParser.inferMediaKind(null, "Novel.mobi"))
        assertEquals(MediaKind.UNKNOWN, BookOrbitPayloadParser.inferMediaKind(null, "Novel.azw"))
        assertEquals(MediaKind.UNKNOWN, BookOrbitPayloadParser.inferMediaKind(null, "Novel.azw3"))
        assertEquals(MediaKind.UNKNOWN, BookOrbitPayloadParser.inferMediaKind(null, "Novel.fb2"))
        assertEquals(MediaKind.UNKNOWN, BookOrbitPayloadParser.inferMediaKind("application/octet-stream", "mystery.bin"))
        assertEquals(MediaKind.UNKNOWN, BookOrbitPayloadParser.inferMediaKind(null, null))
    }

    @Test
    fun `readium routes distinguish direct and normalized publications`() {
        assertEquals(ReadiumPublicationRoute.EPUB, readiumPublicationRoute("kepub", "Novel.kepub.epub"))
        assertEquals(ReadiumPublicationRoute.PDF, readiumPublicationRoute("application/pdf", null))
        assertEquals(ReadiumPublicationRoute.AUDIO, readiumPublicationRoute("audio/flac", null))
        assertEquals(ReadiumPublicationRoute.COMIC, readiumPublicationRoute("cbz", null))
        assertEquals(ReadiumPublicationRoute.NORMALIZE_COMIC_TO_CBZ, readiumPublicationRoute("cbr", null))
        assertEquals(ReadiumPublicationRoute.NORMALIZE_COMIC_TO_CBZ, readiumPublicationRoute("cb7", null))
        assertEquals(ReadiumPublicationRoute.UNSUPPORTED_EBOOK, readiumPublicationRoute("mobi", null))
        assertEquals(ReadiumPublicationRoute.UNSUPPORTED_EBOOK, readiumPublicationRoute("azw", null))
        assertEquals(ReadiumPublicationRoute.UNSUPPORTED_EBOOK, readiumPublicationRoute("azw3", null))
        assertEquals(ReadiumPublicationRoute.UNSUPPORTED_EBOOK, readiumPublicationRoute("fb2", null))
        assertEquals(MediaKind.UNKNOWN, ReadiumPublicationRoute.UNSUPPORTED_EBOOK.mediaKind())
        assertEquals(ReadiumPublicationRoute.UNSUPPORTED, readiumPublicationRoute("bin", null))
    }

    @Test
    fun `normalizeOpdsFeedUrl preserves the exact feed path and query`() {
        val configured = "https://books.example.test/proxy/opds/catalog.xml?profile=main&lang=en/"

        assertEquals(configured, normalizeOpdsFeedUrl(configured))
        assertNull(normalizeOpdsFeedUrl("ftp://books.example.test/catalog"))
        assertNull(normalizeOpdsFeedUrl("https://reader:secret@books.example.test/catalog"))
        assertNull(normalizeOpdsFeedUrl("https://books.example.test/catalog#section"))
    }

    @Test
    fun `normalizeServerUrl rejects unsupported schemes`() {
        assertNull(normalizeServerUrl("ftp://example.test"))
        assertNull(normalizeServerUrl("mailto:user@example.test"))
    }

    @Test
    fun `normalizeServerUrl accepts explicit remote http and defaults bare remote hosts to https`() {
        assertEquals("https://example.test", normalizeServerUrl("https://example.test/"))
        assertEquals("http://example.test", normalizeServerUrl("http://example.test"))
        assertEquals("https://books.example.test", normalizeServerUrl("books.example.test"))
        assertEquals("https://books.example.test:8080", normalizeServerUrl("books.example.test:8080"))
    }

    @Test
    fun `normalizeServerUrl still allows cleartext for local development hosts`() {
        assertEquals("http://localhost:3000", normalizeServerUrl("localhost:3000"))
        assertEquals("http://127.0.0.1:8080", normalizeServerUrl("http://127.0.0.1:8080"))
        assertEquals("http://10.0.2.2:3000", normalizeServerUrl("10.0.2.2:3000"))
        assertEquals("http://10.0.3.2:3000", normalizeServerUrl("http://10.0.3.2:3000/"))
    }

    @Test
    fun `invalidServerUrlMessage names both supported protocols`() {
        assertTrue(invalidServerUrlMessage().contains("HTTP"))
        assertTrue(invalidServerUrlMessage().contains("HTTPS"))
    }

    @Test
    fun `resolveSelectedLibraryId keeps valid ids and falls back when stale`() {
        val libraries = listOf(
            LibrarySummary(id = "lib-a", name = "A"),
            LibrarySummary(id = "lib-b", name = "B")
        )

        assertEquals("lib-b", resolveSelectedLibraryId("lib-b", libraries))
        assertEquals("lib-a", resolveSelectedLibraryId("missing", libraries))
        assertEquals("lib-a", resolveSelectedLibraryId(null, libraries))
        assertNull(resolveSelectedLibraryId("missing", emptyList()))
    }

    @Test
    fun `owning library cover aspects enrich mixed book lists`() {
        val books = listOf(
            BookSummary(libraryId = "portrait", id = "one", fileId = null, title = "One"),
            BookSummary(libraryId = "square", id = "two", fileId = null, title = "Two"),
            BookSummary(libraryId = "missing", id = "three", fileId = null, title = "Three")
        )

        val enriched = books.withCoverAspectRatios(
            mapOf(
                "portrait" to CoverAspectRatio.PORTRAIT,
                "square" to CoverAspectRatio.SQUARE
            )
        )

        assertEquals(
            listOf(CoverAspectRatio.PORTRAIT, CoverAspectRatio.SQUARE, CoverAspectRatio.PORTRAIT),
            enriched.map { it.coverAspectRatio }
        )
    }

    @Test
    fun `buildReaderStreamUrl suppresses live stream urls for local only restores`() {
        assertNull(buildReaderStreamUrl(fileId = "file-1", serverBase = "https://example.test", localOnly = true))
        assertNull(buildReaderStreamUrl(fileId = null, serverBase = "https://example.test", localOnly = false))
        assertEquals(
            "https://example.test/api/v1/books/files/file-1/serve",
            buildReaderStreamUrl(fileId = "file-1", serverBase = "https://example.test/", localOnly = false)
        )
    }

    @Test
    fun `remote reader cache keeps small documents local and leaves audio for streaming`() {
        val epub = BookSummary("library", "epub", "epub-file", "EPUB", mediaKind = MediaKind.EPUB)
        val pdf = BookSummary("library", "pdf", "pdf-file", "PDF", mediaKind = MediaKind.PDF)
        val audio = BookSummary("library", "audio", "audio-file", "Audio", mediaKind = MediaKind.AUDIO)
        val cbz = BookSummary("library", "cbz", "cbz-file", "Comic.cbz", mediaKind = MediaKind.COMIC)
        val cbr = BookSummary("library", "cbr", "cbr-file", "Comic.cbr", mediaKind = MediaKind.COMIC)

        assertTrue(shouldCacheReadableCopy(epub, allowRemoteCache = true))
        assertTrue(shouldCacheReadableCopy(pdf, allowRemoteCache = true))
        assertFalse(shouldCacheReadableCopy(audio, allowRemoteCache = true))
        assertFalse(shouldCacheReadableCopy(cbz, allowRemoteCache = true))
        assertFalse(shouldCacheReadableCopy(cbr, allowRemoteCache = true))
        assertFalse(shouldCacheReadableCopy(epub, allowRemoteCache = false))
        assertFalse(shouldCacheReadableCopy(epub.copy(fileId = null), allowRemoteCache = true))
        assertEquals("audio-v2.m4b", readerCacheExtension(audio.copy(format = "audio/x-m4b")))
        assertEquals("audio-v2.mp3", readerCacheExtension(audio.copy(format = null, title = "Sample.mp3")))
    }

    @Test
    fun `stream authentication is restricted to the configured server origin`() {
        assertTrue(
            sameHttpOrigin(
                "https://books.example.test/api/v1/books/files/1/serve",
                "https://books.example.test"
            )
        )
        assertFalse(
            sameHttpOrigin(
                "https://cdn.example.test/audio.m4b",
                "https://books.example.test"
            )
        )
        assertFalse(
            sameHttpOrigin(
                "http://books.example.test/api/v1/books/files/1/serve",
                "https://books.example.test"
            )
        )
        assertFalse(
            sameHttpOrigin(
                "https://books.example.test:8443/api/v1/books/files/1/serve",
                "https://books.example.test"
            )
        )
        assertTrue(
            sameHttpOrigin(
                "https://books.example.test:443/cover.jpg",
                "https://BOOKS.example.test"
            )
        )
        assertFalse(sameHttpOrigin("not a URL", "https://books.example.test"))
        assertFalse(sameHttpOrigin("https://books.example.test/cover.jpg", "not a URL"))
    }

    @Test
    fun `cross origin redirects cannot regain credentials`() {
        val external = Request.Builder()
            .url("https://cdn.example.test/book.jpg")
            .header("Authorization", "Bearer secret")
            .header("Proxy-Authorization", "Basic secret")
            .header("Cookie", "session=secret")
            .build()
        val sameOrigin = external.newBuilder()
            .url("https://books.example.test/cover.jpg")
            .build()

        val latch = CredentialTrustLatch("https://books.example.test")
        assertEquals(
            "Bearer secret",
            originBoundRequest(sameOrigin, "https://books.example.test", latch)
                .header("Authorization")
        )
        val stripped = originBoundRequest(external, "https://books.example.test", latch)
        assertNull(stripped.header("Authorization"))
        assertNull(stripped.header("Proxy-Authorization"))
        assertNull(stripped.header("Cookie"))
        assertNull(
            originBoundRequest(sameOrigin, "https://books.example.test", latch)
                .header("Authorization")
        )

        val externalFirst = CredentialTrustLatch("https://books.example.test")
        originBoundRequest(external, "https://books.example.test", externalFirst)
        assertNull(
            originBoundRequest(sameOrigin, "https://books.example.test", externalFirst)
                .header("Cookie")
        )

        val downgrade = CredentialTrustLatch("https://books.example.test")
        originBoundRequest(sameOrigin, "https://books.example.test", downgrade)
        assertThrows(java.io.IOException::class.java) {
            originBoundRequest(
                sameOrigin.newBuilder().url("http://books.example.test/cover.jpg").build(),
                "https://books.example.test",
                downgrade
            )
        }
    }

    @Test
    fun `catalog image cache scope follows the account, not its token`() {
        val account = catalogImageUserAccountScope("https://books.example.test", "Reader")
        assertEquals(account, catalogImageUserAccountScope("https://books.example.test/", " reader "))
        assertFalse(account == catalogImageUserAccountScope("https://books.example.test", "someone-else"))
        assertFalse(account == catalogImageUserAccountScope("https://other.example.test", "reader"))

        val scopeA = CatalogImageRequestScope("https://books.example.test", "profile-1", "token-1", null, 1L, account)
        val refreshed = CatalogImageRequestScope("https://books.example.test", "profile-1", "token-2", "c=1", 1L, account)
        assertEquals(scopeA.cacheScopeId, refreshed.cacheScopeId)
        assertFalse(scopeA.sameCredentialScope(refreshed))

        val otherAccount = CatalogImageRequestScope(
            "https://books.example.test", "profile-1", "token-1", null, 1L,
            catalogImageUserAccountScope("https://books.example.test", "someone-else")
        )
        assertFalse(scopeA.cacheScopeId == otherAccount.cacheScopeId)
        val otherProfile = CatalogImageRequestScope("https://books.example.test", "profile-2", "token-1", null, 1L, account)
        assertFalse(scopeA.cacheScopeId == otherProfile.cacheScopeId)
    }

    @Test
    fun `catalog image credential scopes separate accounts and cookies`() {
        val first = catalogImageCredentialScopeId(
            serverUrl = "https://books.example.test",
            profileId = "profile-1",
            authorization = "Bearer account-a",
            cookie = "session=a"
        )
        assertEquals(
            first,
            catalogImageCredentialScopeId(
                serverUrl = "https://books.example.test",
                profileId = "profile-1",
                authorization = "Bearer account-a",
                cookie = "session=a"
            )
        )
        assertFalse(
            first == catalogImageCredentialScopeId(
                serverUrl = "https://books.example.test",
                profileId = "profile-1",
                authorization = "Bearer account-b",
                cookie = "session=a"
            )
        )
        assertFalse(
            first == catalogImageCredentialScopeId(
                serverUrl = "https://books.example.test",
                profileId = "profile-1",
                authorization = "Bearer account-a",
                cookie = "session=b"
            )
        )
        assertFalse(
            scopedCoverCacheIdentity(first, "book-1", "cover") ==
                scopedCoverCacheIdentity(first, "book-2", "cover")
        )
    }

    @Test
    fun `invalidated image requests lose every credential header`() {
        val request = Request.Builder()
            .url("https://books.example.test/cover.jpg")
            .header("Authorization", "Bearer secret")
            .header("Proxy-Authorization", "Basic secret")
            .header("Cookie", "session=secret")
            .build()

        val stripped = request.withoutCredentials()

        assertNull(stripped.header("Authorization"))
        assertNull(stripped.header("Proxy-Authorization"))
        assertNull(stripped.header("Cookie"))
    }

    @Test
    fun `stale or anonymous image responses cannot persist cookies`() {
        val scope = CatalogImageRequestScope(
            serverUrl = "https://books.example.test",
            profileId = "profile-1",
            accessToken = "secret",
            cookie = "session=secret",
            generation = 7L
        )
        val request = Request.Builder()
            .url("https://books.example.test/cover.jpg")
            .build()
        val trusted = CredentialTrustLatch(scope.serverUrl).apply {
            mayRetainCredentials(request)
        }

        assertTrue(catalogImageResponseMayPersistCookies(scope, 7L, trusted))
        assertFalse(catalogImageResponseMayPersistCookies(scope, 8L, trusted))
        assertFalse(
            catalogImageResponseMayPersistCookies(
                scope,
                7L,
                CredentialTrustLatch(scope.serverUrl)
            )
        )
        assertFalse(catalogImageResponseMayPersistCookies(null, 7L, trusted))
    }

    @Test
    fun `catalog image response rejects declared and streamed bytes beyond its limit`() {
        assertThrows(UserFacingException::class.java) {
            readBoundedCatalogImageBytes(
                input = ByteArrayInputStream(byteArrayOf(1)),
                declaredLength = 5,
                maxBytes = 4
            )
        }
        assertThrows(UserFacingException::class.java) {
            readBoundedCatalogImageBytes(
                input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5)),
                declaredLength = -1,
                maxBytes = 4
            )
        }
        assertEquals(
            listOf<Byte>(1, 2, 3, 4),
            readBoundedCatalogImageBytes(
                input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
                declaredLength = -1,
                maxBytes = 4
            ).toList()
        )
    }

    @Test
    fun `only same origin comic pages receive the larger response limit`() {
        val server = "https://books.example.test"
        assertEquals(
            MAX_COMIC_PAGE_IMAGE_RESPONSE_BYTES,
            catalogImageResponseLimit(
                "https://books.example.test/api/v1/cbz/files/file-1/pages/0?zero_based=true",
                server
            )
        )
        assertEquals(
            MAX_COMIC_PAGE_IMAGE_RESPONSE_BYTES,
            catalogImageResponseLimit(
                "https://books.example.test/api/v1/books/book-1/pages/0?zero_based=true",
                server
            )
        )
        assertEquals(
            MAX_COVER_IMAGE_RESPONSE_BYTES,
            catalogImageResponseLimit(
                "https://cdn.example.test/api/v1/cbz/files/file-1/pages/0",
                server
            )
        )
        assertEquals(
            MAX_COVER_IMAGE_RESPONSE_BYTES,
            catalogImageResponseLimit("https://books.example.test/cover.jpg", server)
        )
    }

    @Test
    fun `buildComicPagesUrl targets BookOrbit comic page endpoints only when online`() {
        assertNull(
            buildComicPagesUrl(
                fileId = "42",
                serverBase = "https://example.test",
                localOnly = true,
                mediaKind = MediaKind.COMIC
            )
        )
        assertNull(
            buildComicPagesUrl(
                fileId = "42",
                serverBase = "https://example.test",
                localOnly = false,
                mediaKind = MediaKind.EPUB
            )
        )
        assertEquals(
            "https://example.test/api/v1/cbz/files/42/pages",
            buildComicPagesUrl(
                fileId = "42",
                serverBase = "https://example.test/",
                localOnly = false,
                mediaKind = MediaKind.COMIC
            )
        )
    }

    @Test
    fun `comic page count parser rejects malformed and empty responses`() {
        assertEquals(24, parseComicPageCount("{\"pageCount\":24}".toByteArray()))
        assertEquals(3, parseComicPageCount("[{\"number\":0},{\"number\":1},{\"number\":2}]".toByteArray()))
        assertNull(parseComicPageCount("{\"pageCount\":0}".toByteArray()))
        assertNull(parseComicPageCount("not-json".toByteArray()))
    }

    @Test
    fun `comic page URL inserts page number before query parameters`() {
        assertEquals(
            "https://komga.example/api/v1/books/book-1/pages/0?zero_based=true",
            comicPageUrl("https://komga.example/api/v1/books/book-1/pages?zero_based=true", 0)
        )
    }

    @Test
    fun `comic page URL resolves one-based provider placeholder`() {
        assertEquals(
            "https://grimmory.example/api/v1/media/book/42/cbx/pages/1",
            comicPageUrl("https://grimmory.example/api/v1/media/book/42/cbx/pages/{page1}", 0)
        )
        assertEquals(
            "https://grimmory.example/api/v1/media/book/42/cbx/pages/3",
            comicPageUrl("https://grimmory.example/api/v1/media/book/42/cbx/pages/{page1}", 2)
        )
    }

    @Test
    fun `coverThumbnailUrl uses BookOrbit thumbnail endpoint and preserves external urls`() {
        assertEquals(
            "https://example.test/api/v1/books/book-1/thumbnail",
            coverThumbnailUrl("https://example.test/api/v1/books/book-1/cover")
        )
        assertEquals(
            "https://cdn.example.test/covers/book-1.jpg",
            coverThumbnailUrl("https://cdn.example.test/covers/book-1.jpg")
        )
    }

    @Test
    fun `book cover candidates recover missing metadata through the standard endpoint`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Your Name."
        )

        assertEquals(
            listOf("https://example.test/api/v1/books/book-1/thumbnail"),
            bookCoverCandidateUrls(book, "https://example.test/")
        )
    }

    @Test
    fun `book cover candidates try explicit metadata before the standard endpoint`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Book",
            coverUrl = "https://cdn.example.test/stale-cover.jpg"
        )

        assertEquals(
            listOf(
                "https://cdn.example.test/stale-cover.jpg",
                "https://example.test/api/v1/books/book-1/thumbnail"
            ),
            bookCoverCandidateUrls(book, "https://example.test")
        )
    }

    @Test
    fun `book cover candidates do not duplicate canonical metadata`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Book",
            coverUrl = "https://example.test/api/v1/books/book-1/cover"
        )

        assertEquals(
            listOf("https://example.test/api/v1/books/book-1/thumbnail"),
            bookCoverCandidateUrls(book, "https://example.test")
        )
    }

    @Test
    fun `cover cache identity changes with the catalog version`() {
        val url = "https://example.test/api/v1/books/book-1/thumbnail"

        assertEquals(url, coverCacheIdentity(url, null))
        assertEquals("$url#updated=100", coverCacheIdentity(url, 100L))
        assertEquals("$url#updated=101", coverCacheIdentity(url, 101L))
    }

    @Test
    fun `resolveRestoredReaderProgress keeps saved reader progress when queued progress is older`() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "Example",
            mediaKind = MediaKind.EPUB,
            progressPercent = 62f,
            progressPageIndex = 12
        )
        val queuedProgress = ProgressUpdate(
            id = "progress-1",
            serverUrl = "https://example.test",
            bookId = "book-1",
            fileId = "file-1",
            mediaKind = MediaKind.EPUB,
            positionMs = 0L,
            pageIndex = 9,
            progressPercent = 48f,
            updatedAtMillis = 1L
        )

        val restored = resolveRestoredReaderProgress(
            book,
            LocalReaderProgress(queuedProgress, queued = true),
            serverPageFetched = false
        )

        assertEquals(12, restored.pageIndex)
        assertEquals(62f, restored.progressPercent)
    }

    @Test
    fun `resolveRestoredReaderProgress uses queued progress when it is ahead`() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "Example",
            mediaKind = MediaKind.EPUB,
            progressPercent = 40f,
            progressPageIndex = 7
        )
        val queuedProgress = ProgressUpdate(
            id = "progress-1",
            serverUrl = "https://example.test",
            bookId = "book-1",
            fileId = "file-1",
            mediaKind = MediaKind.EPUB,
            positionMs = 0L,
            pageIndex = 10,
            progressPercent = 55f,
            updatedAtMillis = 1L
        )

        val restored = resolveRestoredReaderProgress(
            book,
            LocalReaderProgress(queuedProgress, queued = true),
            serverPageFetched = false
        )

        assertEquals(10, restored.pageIndex)
        assertEquals(55f, restored.progressPercent)
    }

    private fun pagedBook(
        mediaKind: MediaKind = MediaKind.PDF,
        pageIndex: Int? = 6,
        percent: Float? = 2.4f,
        serverPercent: Float? = percent,
        serverPage: Int? = pageIndex.takeIf { serverPercent != null }
    ) = BookSummary(
        libraryId = "lib-1",
        id = "book-1",
        fileId = "file-1",
        title = "Example",
        mediaKind = mediaKind,
        progressPercent = percent,
        progressPageIndex = pageIndex,
        serverProgressPercent = serverPercent,
        serverProgressPageIndex = serverPage
    )

    private fun localProgress(
        pageIndex: Int,
        percent: Float,
        queued: Boolean,
        mediaKind: MediaKind = MediaKind.PDF
    ) = LocalReaderProgress(
        progress = ProgressUpdate(
            id = "progress-1",
            serverUrl = "https://example.test",
            bookId = "book-1",
            fileId = "file-1",
            mediaKind = mediaKind,
            positionMs = 0L,
            pageIndex = pageIndex,
            progressPercent = percent,
            updatedAtMillis = 1L
        ),
        queued = queued
    )

    /** What buildReaderState decides on an open that did, or didn't, read the server's progress. */
    private fun restoreOnOpen(book: BookSummary, localProgress: LocalReaderProgress?, fetched: Boolean = true) =
        resolveRestoredReaderProgress(book, localProgress, book.hasFreshServerPage(fetched))

    private fun followsOnOpen(
        book: BookSummary,
        restored: ReaderProgressState,
        localProgress: LocalReaderProgress?,
        fetched: Boolean = true
    ) = readerFollowsInitialPage(book.mediaKind, restored, localProgress, book.hasFreshServerPage(fetched))

    private fun recordedOnOpen(
        book: BookSummary,
        localProgress: LocalReaderProgress?,
        restored: ReaderProgressState,
        fetched: Boolean = true
    ) = serverProgressToRecordAsSynced(book, localProgress, restored, book.hasFreshServerPage(fetched), nowMillis = 5L)

    @Test
    fun `restored pdf progress is the book's when this device has none`() {
        val book = pagedBook(pageIndex = 6, percent = 2.4f)

        val restored = restoreOnOpen(book, localProgress = null)

        assertEquals(6, restored.pageIndex)
        assertEquals(2.4f, restored.progressPercent)
        assertTrue(followsOnOpen(book, restored, localProgress = null))
        assertNull(recordedOnOpen(book, null, restored))
    }

    @Test
    fun `fresh server progress moved back elsewhere wins over this device's synced page`() {
        val book = pagedBook(pageIndex = 6, percent = 2.4f)
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced)

        assertEquals(6, restored.pageIndex)
        assertEquals(2.4f, restored.progressPercent)
        assertTrue(followsOnOpen(book, restored, synced))
    }

    @Test
    fun `fresh server comic progress moved back elsewhere wins over this device's synced page`() {
        val book = pagedBook(mediaKind = MediaKind.COMIC, pageIndex = 3, percent = 15f)
        val synced = localProgress(pageIndex = 9, percent = 45f, queued = false, mediaKind = MediaKind.COMIC)

        val restored = restoreOnOpen(book, synced)

        assertEquals(3, restored.pageIndex)
        assertTrue(followsOnOpen(book, restored, synced))
    }

    @Test
    fun `fresh server progress moved on elsewhere wins over this device's synced page`() {
        val book = pagedBook(pageIndex = 20, percent = 7f)
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced)

        assertEquals(20, restored.pageIndex)
        assertTrue(followsOnOpen(book, restored, synced))
    }

    @Test
    fun `queued pdf progress still wins when it is further than fresh server progress`() {
        val book = pagedBook(pageIndex = 6, percent = 2.4f)
        val queued = localProgress(pageIndex = 10, percent = 3.8f, queued = true)

        val restored = restoreOnOpen(book, queued)

        assertEquals(10, restored.pageIndex)
        assertEquals(3.8f, restored.progressPercent)
        assertFalse(followsOnOpen(book, restored, queued))
        assertNull(recordedOnOpen(book, queued, restored))
    }

    @Test
    fun `fresh server progress further than queued pdf progress wins`() {
        val book = pagedBook(pageIndex = 12, percent = 4.5f)
        val queued = localProgress(pageIndex = 10, percent = 3.8f, queued = true)

        val restored = restoreOnOpen(book, queued)

        assertEquals(12, restored.pageIndex)
        assertTrue(followsOnOpen(book, restored, queued))
    }

    @Test
    fun `synced pdf progress further than unfetched book progress wins as before`() {
        val book = pagedBook(pageIndex = 6, percent = 2.4f, serverPercent = null)
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced, fetched = false)

        assertEquals(10, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, synced, fetched = false))
        assertNull(recordedOnOpen(book, synced, restored, fetched = false))
    }

    @Test
    fun `an open without a server fetch ignores server fields carried on the book`() {
        // Books in browser state and caches can keep the server fields of an earlier fetch.
        val book = pagedBook(pageIndex = 6, percent = 2.4f, serverPercent = 2.4f, serverPage = 6)
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced, fetched = false)

        assertFalse(book.hasFreshServerPage(serverProgressFetched = false))
        assertEquals(10, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, synced, fetched = false))
        assertNull(recordedOnOpen(book, synced, restored, fetched = false))
    }

    @Test
    fun `an unfetched book page ahead of this device's queued page keeps the saved locator`() {
        // Offline on page 20, then back to page 1: the cached page 20 is still further, as before,
        // but the reader keeps the locator it saved on page 1 instead of following it.
        val book = pagedBook(pageIndex = 19, percent = 19f, serverPercent = null)
        val queued = localProgress(pageIndex = 0, percent = 1f, queued = true)

        val restored = restoreOnOpen(book, queued, fetched = false)

        assertEquals(19, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, queued, fetched = false))
        assertNull(recordedOnOpen(book, queued, restored, fetched = false))
    }

    @Test
    fun `an unfetched book page ahead of this device's synced page keeps the saved locator`() {
        val book = pagedBook(mediaKind = MediaKind.COMIC, pageIndex = 19, percent = 40f, serverPercent = 40f)
        val synced = localProgress(pageIndex = 4, percent = 10f, queued = false, mediaKind = MediaKind.COMIC)

        val restored = restoreOnOpen(book, synced, fetched = false)

        assertEquals(19, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, synced, fetched = false))
        assertNull(recordedOnOpen(book, synced, restored, fetched = false))
    }

    @Test
    fun `an unfetched book with no progress on this device keeps the saved locator`() {
        val book = pagedBook(pageIndex = 6, percent = 2.4f, serverPercent = null)

        val restored = restoreOnOpen(book, localProgress = null, fetched = false)

        assertEquals(6, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, localProgress = null, fetched = false))
    }

    @Test
    fun `fresh server progress without a page number keeps the further progress as before`() {
        // An older app on page 1, or a percentage only client, wrote no page, so BookOrbit cleared
        // it and the book still has the page cached from an earlier fetch.
        val cached = pagedBook(pageIndex = 6, percent = 2.4f, serverPercent = null)
        val book = BookOrbitPayloadParser.parseReaderProgress(
            book = cached,
            payload = """[{"fileId":"file-1","percentage":0.4}]"""
        )
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced)

        assertFalse(book.hasFreshServerPage(serverProgressFetched = true))
        assertEquals(10, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, synced))
        assertNull(recordedOnOpen(book, synced, restored))
    }

    @Test
    fun `fresh server progress with a page number wins even when it is the first page`() {
        val cached = pagedBook(pageIndex = 6, percent = 2.4f, serverPercent = null)
        val book = BookOrbitPayloadParser.parseReaderProgress(
            book = cached,
            payload = """[{"fileId":"file-1","percentage":0.4,"pageNumber":1}]"""
        )
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced)

        assertTrue(book.hasFreshServerPage(serverProgressFetched = true))
        assertEquals(0, restored.pageIndex)
        assertEquals(0.4f, restored.progressPercent)
        assertTrue(followsOnOpen(book, restored, synced))
        assertEquals(0, recordedOnOpen(book, synced, restored)?.pageIndex)
    }

    @Test
    fun `epub keeps the further progress over fresh server progress`() {
        val book = pagedBook(mediaKind = MediaKind.EPUB, pageIndex = 6, percent = 20f)
        val synced = localProgress(pageIndex = 10, percent = 35f, queued = false, mediaKind = MediaKind.EPUB)

        val restored = restoreOnOpen(book, synced)

        assertEquals(10, restored.pageIndex)
        assertEquals(35f, restored.progressPercent)
        assertFalse(followsOnOpen(book, restored, synced))
        assertNull(recordedOnOpen(book, synced, restored))
    }

    @Test
    fun `epub never follows the initial page even when fresh server progress is further`() {
        val book = pagedBook(mediaKind = MediaKind.EPUB, pageIndex = 14, percent = 50f)
        val synced = localProgress(pageIndex = 10, percent = 35f, queued = false, mediaKind = MediaKind.EPUB)

        val restored = restoreOnOpen(book, synced)

        assertEquals(14, restored.pageIndex)
        assertFalse(followsOnOpen(book, restored, synced))
    }

    @Test
    fun `reopening on the same device keeps its own page and saved locator`() {
        val book = pagedBook(pageIndex = 10, percent = 3.8f)
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)

        val restored = restoreOnOpen(book, synced)

        assertEquals(10, restored.pageIndex)
        assertEquals(3.8f, restored.progressPercent)
        assertFalse(followsOnOpen(book, restored, synced))
        assertNull(recordedOnOpen(book, synced, restored))
    }

    @Test
    fun `server progress that replaced a synced page becomes the last synced progress`() {
        val book = pagedBook(pageIndex = 6, percent = 2.4f)
        val synced = localProgress(pageIndex = 10, percent = 3.8f, queued = false)
        val restored = restoreOnOpen(book, synced)

        val recorded = recordedOnOpen(book, synced, restored)

        assertEquals(synced.progress.progressKey(), recorded?.progressKey())
        assertEquals(6, recorded?.pageIndex)
        assertEquals(2.4f, recorded?.progressPercent)
        assertEquals(5L, recorded?.updatedAtMillis)
        // A close back on this device's old page is no longer taken for one already sent.
        val closedOnOldPage = synced.progress.copy(id = "progress-2", updatedAtMillis = 9L)
        assertFalse(closedOnOldPage.isStaleComparedTo(requireNotNull(recorded)))
    }

    @Test
    fun `parses newer GitHub releases and ignores current versions`() {
        val update = parseGitHubReleaseUpdate(
            JSONObject()
                .put("tag_name", "v1.2.0")
                .put("name", "Lagrange 1.2")
                .put("body", "New reader improvements")
                .put("html_url", "https://github.com/van-geaux/lagrange-reader/releases/tag/v1.2.0")
                .put("assets", JSONArray().put(
                    JSONObject()
                        .put("name", "Lagrange-1.2.0.apk")
                        .put("browser_download_url", "https://github.com/van-geaux/lagrange-reader/releases/download/v1.2.0/Lagrange-1.2.0.apk")
                ))
                .toString(),
            "1.1.0"
        )

        requireNotNull(update)
        assertEquals("1.2.0", update.versionName)
        assertEquals("v1.2.0", update.tagName)
        assertEquals("New reader improvements", update.notes)
        assertEquals("Lagrange-1.2.0.apk", update.apkFileName)
        assertEquals(
            "https://github.com/van-geaux/lagrange-reader/releases/download/v1.2.0/Lagrange-1.2.0.apk",
            update.apkDownloadUrl
        )
        val noCombinedApk = parseGitHubReleaseUpdate(
            JSONObject()
                .put("tag_name", "v1.2.0")
                .put("assets", JSONArray().put(
                    JSONObject()
                        .put("name", "Lagrange-1.2.0-arm.apk")
                        .put("browser_download_url", "https://github.com/van-geaux/lagrange-reader/releases/download/v1.2.0/Lagrange-1.2.0-arm.apk")
                ))
                .toString(),
            "1.1.0"
        )
        assertEquals(null, noCombinedApk?.apkDownloadUrl)
        assertNull(parseGitHubReleaseUpdate(
            JSONObject().put("tag_name", "v1.1.0").toString(),
            "1.1.0"
        ))
        assertTrue(isNewerReleaseVersion("1.1.0", "v1.1.1"))
        assertFalse(isNewerReleaseVersion("1.1.0", "v1.1.0-beta"))
    }
}
