package com.vangeaux.lagrange

import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.DelicateReadiumApi
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.asset.ResourceAsset
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.mediatype.MediaType

@RunWith(AndroidJUnit4::class)
@OptIn(DelicateReadiumApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
class ReadiumRemoteResourceInstrumentedTest {
    @Test
    fun rangeProbeRejectsServerThatIgnoresTheRangeHeader() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Accept-Ranges", "bytes")
                .setHeader("Content-Type", "audio/mp4")
                .setBody(Buffer().write(ByteArray(1_024)))
        )
        server.start()
        try {
            val url = requireNotNull(AbsoluteUrl(server.url("/audio.m4b").toString()))
            val result = probeRemoteByteRangeSupport(url, DefaultHttpClient())

            assertEquals(RemoteByteRangeSupport.UNSUPPORTED, result)
            assertEquals("bytes=0-0", server.takeRequest().getHeader("Range"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun rangeProbeRenewsAuthenticationOnceBeforeRetrying() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Accept-Ranges", "bytes")
                .setHeader("Content-Range", "bytes 0-0/128")
                .setHeader("Content-Length", 1)
                .setHeader("Content-Type", "audio/mp4")
                .setBody(Buffer().writeByte(0))
        )
        server.start()
        try {
            var token = "stale"
            var recoveryCount = 0
            val client = AuthenticatedReadiumHttpClient(
                delegate = DefaultHttpClient(),
                headersProvider = { mapOf("Authorization" to "Bearer " + token) },
                recoverAuthentication = {
                    recoveryCount += 1
                    token = "current"
                    true
                }
            )
            val url = requireNotNull(AbsoluteUrl(server.url("/audio.m4b").toString()))

            assertEquals(
                RemoteByteRangeSupport.SUPPORTED,
                probeRemoteByteRangeSupport(url, client)
            )
            assertEquals(1, recoveryCount)
            val first = server.takeRequest()
            val second = server.takeRequest()
            assertEquals("Bearer stale", first.getHeader("Authorization"))
            assertEquals("Bearer current", second.getHeader("Authorization"))
            assertEquals("bytes=0-0", second.getHeader("Range"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun remoteEpubIntentCarriesPublicationUrlWithoutInventingLocalFile() {
        val context = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
        val url = "https://books.example/api/items/book-1/ebook/ebook-1"
        val intent = ReadiumEpubReaderActivity.createIntent(
            context = context,
            file = null,
            remotePublicationUrl = url,
            title = "Remote EPUB",
            readerKey = "remote-epub-intent",
            launchMode = ReaderLaunchMode.NORMAL,
            initialChapter = 0,
            initialPage = 0
        )

        assertEquals(url, ReadiumEpubReaderActivity.readRemotePublicationUrl(intent))
        assertNull(ReadiumEpubReaderActivity.readLocalPublicationFile(intent))
    }

    @Test
    fun authenticatedRemoteEpubOpensSelectedAudiobookshelfFileThroughReadium() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
        val epubBytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("Lagrange-Footnote-Test.epub")
            .use { it.readBytes() }
        val requests = java.util.concurrent.CopyOnWriteArrayList<RecordedRequest>()
        val server = MockWebServer()
        var firstResponse = true
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                if (firstResponse) {
                    firstResponse = false
                    return MockResponse().setResponseCode(401)
                }
                if (request.getHeader("Authorization") != "Bearer current") {
                    return MockResponse().setResponseCode(401)
                }
                if (request.method == "HEAD") {
                    return MockResponse()
                        .setResponseCode(200)
                        .setHeader("Accept-Ranges", "bytes")
                        .setHeader("Content-Length", epubBytes.size.toString())
                        .setHeader("Content-Type", "application/epub+zip")
                }
                val range = RANGE.matchEntire(request.getHeader("Range").orEmpty())
                    ?: return MockResponse()
                        .setResponseCode(200)
                        .setHeader("Accept-Ranges", "bytes")
                        .setHeader("Content-Type", "application/epub+zip")
                        .setBody(Buffer().write(epubBytes))
                val start = range.groupValues[1].toInt()
                if (start >= epubBytes.size) return MockResponse().setResponseCode(416)
                val end = (range.groupValues[2].toIntOrNull() ?: epubBytes.lastIndex)
                    .coerceAtMost(epubBytes.lastIndex)
                val slice = epubBytes.copyOfRange(start, end + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .setHeader("Accept-Ranges", "bytes")
                    .setHeader("Content-Range", "bytes $start-$end/${epubBytes.size}")
                    .setHeader("Content-Length", slice.size.toString())
                    .setHeader("Content-Type", "application/epub+zip")
                    .setBody(Buffer().write(slice))
            }
        }
        server.start()
        try {
            var token = "stale"
            var recoveryCount = 0
            val client = AuthenticatedReadiumHttpClient(
                delegate = DefaultHttpClient(),
                headersProvider = { mapOf("Authorization" to "Bearer $token") },
                recoverAuthentication = {
                    recoveryCount += 1
                    token = "current"
                    true
                }
            )
            val sourceUrl = server.url("/api/items/book-1/ebook/ebook-1").toString()
            val result = openReadiumEpub(
                context = context,
                source = EpubReaderSource.Remote(sourceUrl),
                httpClient = client
            )
            val publication = (result as? ReadiumEpubOpenResult.Opened)?.publication
                ?: error("Readium did not open the selected remote EPUB: $result")
            try {
                assertTrue(publication.conformsTo(org.readium.r2.shared.publication.Publication.Profile.EPUB))
                assertTrue(publication.readingOrder.isNotEmpty())
            } finally {
                publication.close()
            }

            assertEquals(1, recoveryCount)
            assertTrue(requests.any { it.method == "GET" })
            val safePaths = requests.map { it.method to it.path?.substringBefore('?') }
            assertTrue(
                "Readium did not request the selected ebook endpoint: $safePaths",
                safePaths.any { (_, path) ->
                    path?.trimEnd('/') == "/api/items/book-1/ebook/ebook-1"
                }
            )
            assertEquals("Bearer stale", requests.first().getHeader("Authorization"))
            assertTrue(requests.takeLast(2).all { it.getHeader("Authorization") == "Bearer current" })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun authenticatedMedia3DataSourceReadsOnlyTheRequestedByteRange() {
        val content = ByteArray(128) { it.toByte() }
        val server = MockWebServer()
        server.dispatcher = rangeDispatcher(content)
        server.start()
        try {
            val source = AuthenticatedMedia3HttpDataSourceFactory(
                headersProvider = {
                    mapOf(
                        "Authorization" to "Bearer test-token",
                        "Cookie" to "session=test-session"
                    )
                },
                recoverAuthentication = { false }
            ).createDataSource()
            val dataSpec = DataSpec.Builder()
                .setUri(server.url("/api/v1/books/files/42/serve").toString())
                .setPosition(32L)
                .setLength(16L)
                .build()
            val bytes = ByteArray(16)

            source.open(dataSpec)
            var offset = 0
            while (offset < bytes.size) {
                val read = source.read(bytes, offset, bytes.size - offset)
                if (read == -1) break
                offset += read
            }
            source.close()

            assertEquals(16, offset)
            assertArrayEquals(content.copyOfRange(32, 48), bytes)
            val request = server.takeRequest()
            assertEquals("bytes=32-47", request.getHeader("Range"))
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
            assertEquals("session=test-session", request.getHeader("Cookie"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun media3DataSourceRenewsAuthenticationOnceBeforeRetrying() {
        val content = byteArrayOf(42)
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Accept-Ranges", "bytes")
                .setHeader("Content-Range", "bytes 0-0/1")
                .setHeader("Content-Length", 1)
                .setHeader("Content-Type", "audio/mp4")
                .setBody(Buffer().write(content))
        )
        server.start()
        try {
            var token = "stale"
            var recoveryCount = 0
            val source = AuthenticatedMedia3HttpDataSourceFactory(
                headersProvider = { mapOf("Authorization" to "Bearer " + token) },
                recoverAuthentication = {
                    recoveryCount += 1
                    token = "current"
                    true
                }
            ).createDataSource()
            val dataSpec = DataSpec.Builder()
                .setUri(server.url("/audio.m4b").toString())
                .setLength(1L)
                .build()

            source.open(dataSpec)
            val byte = ByteArray(1)
            assertEquals(1, source.read(byte, 0, 1))
            assertEquals(42, byte[0].toInt())
            source.close()

            assertEquals(1, recoveryCount)
            assertEquals("Bearer stale", server.takeRequest().getHeader("Authorization"))
            assertEquals("Bearer current", server.takeRequest().getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun authenticatedReadiumResourceReadsOnlyTheRequestedByteRange() = runBlocking {
        val content = ByteArray(128) { it.toByte() }
        val server = MockWebServer()
        server.dispatcher = rangeDispatcher(content)
        server.start()
        try {
            val application = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
            val url = requireNotNull(
                AbsoluteUrl(server.url("/api/v1/books/files/42/serve").toString())
            )
            val client = AuthenticatedReadiumHttpClient(
                delegate = DefaultHttpClient(),
                headersProvider = {
                    mapOf(
                        "Authorization" to "Bearer test-token",
                        "Cookie" to "session=test-session"
                    )
                },
                recoverAuthentication = { false }
            )
            val asset = AssetRetriever(application.contentResolver, client)
                .retrieve(url, MediaType.MP4)
                .getOrNull() as? ResourceAsset
                ?: error("Readium did not create a remote resource asset.")

            val bytes = asset.resource.read(32L..47L).getOrNull()
                ?: error("Readium could not read the requested remote range.")

            assertArrayEquals(content.copyOfRange(32, 48), bytes)
            val requests = buildList {
                repeat(server.requestCount) {
                    add(server.takeRequest())
                }
            }
            val rangedRequest = requests.last { it.getHeader("Range") == "bytes=32-47" }
            assertEquals("Bearer test-token", rangedRequest.getHeader("Authorization"))
            assertEquals("session=test-session", rangedRequest.getHeader("Cookie"))
            assertTrue(requests.none { it.getHeader("Range") == null && it.method == "GET" })
            asset.close()
        } finally {
            server.shutdown()
        }
    }

    private fun rangeDispatcher(content: ByteArray): Dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            if (request.method == "HEAD") {
                return MockResponse()
                    .setResponseCode(200)
                    .setHeader("Accept-Ranges", "bytes")
                    .setHeader("Content-Length", content.size)
                    .setHeader("Content-Type", "audio/mp4")
            }
            val match = RANGE.matchEntire(request.getHeader("Range").orEmpty())
                ?: return MockResponse()
                    .setResponseCode(200)
                    .setHeader("Accept-Ranges", "bytes")
                    .setHeader("Content-Type", "audio/mp4")
                    .setBody(Buffer().write(content))
            val start = match.groupValues[1].toInt()
            val end = match.groupValues[2].toIntOrNull() ?: content.lastIndex
            val slice = content.copyOfRange(start, end + 1)
            return MockResponse()
                .setResponseCode(206)
                .setHeader("Accept-Ranges", "bytes")
                .setHeader("Content-Range", "bytes " + start + "-" + end + "/" + content.size)
                .setHeader("Content-Length", slice.size)
                .setHeader("Content-Type", "audio/mp4")
                .setBody(Buffer().write(slice))
        }
    }

    private companion object {
        val RANGE = Regex("bytes=([0-9]+)-([0-9]*)")
    }
}
