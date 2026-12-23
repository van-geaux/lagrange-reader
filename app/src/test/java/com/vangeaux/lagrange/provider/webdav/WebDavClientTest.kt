package com.vangeaux.lagrange.provider.webdav

import com.vangeaux.lagrange.HttpRequestException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class WebDavClientTest {
    @Test
    fun `lists one folder level and excludes the requested folder`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(207).setBody("""<d:multistatus xmlns:d="DAV:">
                <d:response><d:href>/dav/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
                <d:response><d:href>/dav/Books/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
            </d:multistatus>"""))
            server.start()

            val entries = WebDavClient().list(server.url("/dav/").toString())
            val request = server.takeRequest(1, TimeUnit.SECONDS)
                ?: throw AssertionError("Expected a WebDAV request.")

            assertEquals("PROPFIND", request.method)
            assertEquals("1", request.getHeader("Depth"))
            assertNull(request.getHeader("Authorization"))
            assertEquals(1, entries.size)
            assertEquals("Books", entries.single().name)
        }
    }

    @Test
    fun `exposes non successful response status as a typed WebDAV failure`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401))
            server.start()

            val failure = try {
                WebDavClient().list(server.url("/dav/").toString())
                null
            } catch (exception: Exception) {
                exception
            }
            val request = server.takeRequest(1, TimeUnit.SECONDS)
                ?: throw AssertionError("Expected a WebDAV request.")

            assertEquals("PROPFIND", request.method)
            assertEquals(401, (failure as? WebDavHttpException)?.statusCode)
        }
    }

    @Test
    fun `never forwards authorization to plain HTTP WebDAV requests`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(207)
                    .setBody("<d:multistatus xmlns:d=\"DAV:\"/>")
            )
            server.enqueue(MockResponse().setBody("book-bytes"))
            server.start()
            val authorization = "Basic dXNlcjpwYXNz"
            val destination = File.createTempFile("webdav", ".epub")
            try {
                val scopeRoot = server.url("/dav/").toString()
                WebDavClient().list(scopeRoot, authorization, scopeRoot)
                WebDavClient().download(server.url("/dav/book.epub").toString(), destination, authorization, scopeRoot)

                val listRequest = server.takeRequest(1, TimeUnit.SECONDS)
                    ?: throw AssertionError("Expected a WebDAV list request.")
                val downloadRequest = server.takeRequest(1, TimeUnit.SECONDS)
                    ?: throw AssertionError("Expected a WebDAV download request.")
                assertNull(listRequest.getHeader("Authorization"))
                assertNull(downloadRequest.getHeader("Authorization"))
            } finally {
                destination.delete()
            }
        }
    }

    @Test
    fun `authorization requires HTTPS and a URL inside its source root`() {
        val authorization = "Basic dXNlcjpwYXNz"
        val root = "https://dav.example.test/remote.php/dav/files/alice/library/"

        assertEquals(
            authorization,
            scopedWebDavAuthorization(
                "https://dav.example.test/remote.php/dav/files/alice/library/Books/a.epub",
                authorization,
                root
            )
        )
        assertNull(
            scopedWebDavAuthorization(
                "https://dav.example.test/remote.php/dav/files/alice/private/a.epub",
                authorization,
                root
            )
        )
        assertNull(
            scopedWebDavAuthorization(
                "http://dav.example.test/remote.php/dav/files/alice/library/Books/a.epub",
                authorization,
                root
            )
        )
        assertNull(
            scopedWebDavAuthorization(
                "https://dav.example.test/remote.php/dav/files/alice/library/Books/a.epub",
                authorization,
                root.replace("https://", "http://")
            )
        )
    }

    @Test
    fun `copies a remote file without attaching HTTP authorization`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("book-bytes"))
            server.start()
            val output = File.createTempFile("webdav", ".epub")
            try {
                val scopeRoot = server.url("/dav/").toString()
                val copied = WebDavClient().download(
                    server.url("/dav/book.epub").toString(),
                    output,
                    "Basic dXNlcjpwYXNz",
                    scopeRoot
                )
                assertEquals("book-bytes".length.toLong(), copied)
                assertEquals("book-bytes", output.readText())
                assertNull(server.takeRequest().getHeader("Authorization"))
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `follows a same-root redirect when downloading a file`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/dav/redirected/book.epub")
            )
            server.enqueue(MockResponse().setBody("book-bytes"))
            server.start()
            val output = File.createTempFile("webdav-redirect", ".epub")
            try {
                val root = server.url("/dav/").toString()
                val copied = WebDavClient().download(
                    server.url("/dav/book.epub").toString(),
                    output,
                    authorizationScopeRoot = root
                )

                assertEquals("book-bytes".length.toLong(), copied)
                assertEquals("book-bytes", output.readText())
                assertEquals("/dav/book.epub", server.takeRequest(1, TimeUnit.SECONDS)?.path)
                assertEquals("/dav/redirected/book.epub", server.takeRequest(1, TimeUnit.SECONDS)?.path)
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `reports terminal download status as a typed HTTP failure`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401))
            server.start()
            val output = File.createTempFile("webdav-status", ".epub")
            try {
                val failure = runCatching {
                    WebDavClient().download(server.url("/dav/book.epub").toString(), output)
                }.exceptionOrNull()

                assertEquals(401, (failure as? HttpRequestException)?.code)
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `accepts safe secure redirects but blocks unsafe destinations`() {
        val root = "https://dav.example.test/dav/"

        assertEquals(
            "https://dav.example.test/dav/redirected/book.epub?ticket=signed",
            safeWebDavRedirectUrl(
                "https://dav.example.test/dav/book.epub",
                "/dav/redirected/book.epub?ticket=signed",
                root
            )
        )
        val externalRedirect = safeWebDavRedirectUrl(
            "https://dav.example.test/dav/book.epub",
            "https://files.example.test/book.epub?ticket=signed",
            root
        )
        assertEquals("https://files.example.test/book.epub?ticket=signed", externalRedirect)
        assertNull(
            scopedWebDavAuthorization(
                externalRedirect.orEmpty(),
                "Basic dXNlcjpwYXNz",
                root
            )
        )
        assertNull(
            safeWebDavRedirectUrl(
                "https://dav.example.test/dav/book.epub",
                "http://dav.example.test/dav/book.epub",
                root
            )
        )
        assertNull(
            safeWebDavRedirectUrl(
                "https://dav.example.test/dav/book.epub",
                "https://user:password@files.example.test/book.epub",
                root
            )
        )
        assertNull(
            safeWebDavRedirectUrl(
                "https://dav.example.test/dav/book.epub",
                "file:///etc/passwd",
                root
            )
        )
    }

    @Test
    fun `rejects credentials embedded in the initial download URL`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val output = File.createTempFile("webdav-userinfo", ".epub")
            try {
                val url = server.url("/dav/book.epub")
                    .newBuilder()
                    .username("embedded-user")
                    .password("embedded-pass")
                    .build()
                    .toString()
                val failure = runCatching { WebDavClient().download(url, output) }.exceptionOrNull()

                assertEquals(true, failure is java.io.IOException)
                assertEquals(0, server.requestCount)
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `retains source authorization on a signed same-root redirect`() = runBlocking {
        val requests = mutableListOf<Request>()
        val authorization = "Basic dXNlcjpwYXNz"
        val root = "https://dav.example.test/dav/"
        val output = File.createTempFile("webdav-signed-redirect", ".epub")
        try {
            val copied = WebDavClient(
                oneRedirectClient("https://dav.example.test/dav/book.epub?ticket=signed", requests)
            ).download("https://dav.example.test/dav/book.epub", output, authorization, root)

            assertEquals(2, requests.size)
            assertEquals(authorization, requests[0].header("Authorization"))
            assertEquals(authorization, requests[1].header("Authorization"))
            assertEquals("book-bytes".length.toLong(), copied)
            assertEquals("book-bytes", output.readText())
        } finally {
            output.delete()
        }
    }

    @Test
    fun `does not forward source authorization to an external HTTPS redirect`() = runBlocking {
        val requests = mutableListOf<Request>()
        val authorization = "Basic dXNlcjpwYXNz"
        val root = "https://dav.example.test/dav/"
        val output = File.createTempFile("webdav-external-redirect", ".epub")
        try {
            WebDavClient(
                oneRedirectClient("https://files.example.test/book.epub?ticket=signed", requests)
            ).download("https://dav.example.test/dav/book.epub", output, authorization, root)

            assertEquals(2, requests.size)
            assertEquals(authorization, requests[0].header("Authorization"))
            assertNull(requests[1].header("Authorization"))
        } finally {
            output.delete()
        }
    }

    @Test
    fun `range read returns only the validated requested bytes`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes 4-7/20")
                    .addHeader("Content-Length", "4")
                    .setBody("EFGH")
            )
            server.start()

            val result = WebDavClient().readRange(server.url("/dav/book.epub").toString(), 4L, 4)
            assertEquals(4L, result.start)
            assertEquals(7L, result.endInclusive)
            assertEquals(20L, result.totalLength)
            assertEquals("EFGH", result.bytes.toString(Charsets.UTF_8))
            val request = server.takeRequest(1, TimeUnit.SECONDS)
                ?: throw AssertionError("Expected a WebDAV range request.")
            assertEquals("bytes=4-7", request.getHeader("Range"))
            assertEquals("identity", request.getHeader("Accept-Encoding"))
        }
    }

    @Test
    fun `range read refuses a server that ignores Range`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("whole-book"))
            server.start()

            val failure = runCatching {
                WebDavClient().readRange(server.url("/dav/book.epub").toString(), 4L, 4)
            }.exceptionOrNull()
            val request = server.takeRequest(1, TimeUnit.SECONDS)
                ?: throw AssertionError("Expected a WebDAV range request.")

            assertEquals("bytes=4-7", request.getHeader("Range"))
            assertEquals(true, failure is java.io.IOException)
        }
    }

    @Test
    fun `range read rejects a mismatched Content Range`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes 5-8/20")
                    .setBody("FGHI")
            )
            server.start()

            val failure = runCatching {
                WebDavClient().readRange(server.url("/dav/book.epub").toString(), 4L, 4)
            }.exceptionOrNull()

            assertEquals(true, failure is java.io.IOException)
        }
    }

    @Test
    fun `range read preserves scoped authorization across a safe redirect`() = runBlocking {
        val requests = mutableListOf<Request>()
        val authorization = "Basic dXNlcjpwYXNz"
        val root = "https://dav.example.test/dav/"

        WebDavClient(oneRedirectRangeClient(
            "https://dav.example.test/dav/redirected/book.epub?ticket=signed",
            requests
        )).readRange("https://dav.example.test/dav/book.epub", 4L, 4, authorization, root)

        assertEquals(2, requests.size)
        assertEquals(authorization, requests[0].header("Authorization"))
        assertEquals(authorization, requests[1].header("Authorization"))
        assertEquals("bytes=4-7", requests[0].header("Range"))
        assertEquals("bytes=4-7", requests[1].header("Range"))
    }

    @Test
    fun `range read drops scoped authorization on an external HTTPS redirect`() = runBlocking {
        val requests = mutableListOf<Request>()
        val authorization = "Basic dXNlcjpwYXNz"
        val root = "https://dav.example.test/dav/"

        WebDavClient(oneRedirectRangeClient("https://files.example.test/book.epub", requests))
            .readRange("https://dav.example.test/dav/book.epub", 4L, 4, authorization, root)

        assertEquals(2, requests.size)
        assertEquals(authorization, requests[0].header("Authorization"))
        assertNull(requests[1].header("Authorization"))
    }

    private fun oneRedirectClient(
        location: String,
        requests: MutableList<Request>,
        redirectCode: Int = 302
    ): OkHttpClient =
        OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val response = Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (requests.size == 1) redirectCode else 200)
                    .message(if (requests.size == 1) "Found" else "OK")
                    .body(
                        if (requests.size == 1) {
                            ByteArray(0).toResponseBody(null)
                        } else {
                            "book-bytes".toResponseBody("application/octet-stream".toMediaType())
                        }
                    )
                if (requests.size == 1) response.header("Location", location)
                response.build()
            }
            .build()

    private fun oneRedirectRangeClient(
        location: String,
        requests: MutableList<Request>
    ): OkHttpClient =
        OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val response = Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (requests.size == 1) 302 else 206)
                    .message(if (requests.size == 1) "Found" else "Partial Content")
                    .body(
                        if (requests.size == 1) ByteArray(0).toResponseBody(null)
                        else "EFGH".toResponseBody("application/octet-stream".toMediaType())
                    )
                if (requests.size == 1) {
                    response.header("Location", location)
                } else {
                    response.header("Content-Range", "bytes 4-7/20")
                }
                response.build()
            }
            .build()

    @Test
    fun `stops following after five redirects`() = runBlocking {
        MockWebServer().use { server ->
            repeat(6) { hop ->
                server.enqueue(
                    MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", "/dav/step-$hop")
                )
            }
            server.start()
            val output = File.createTempFile("webdav-redirect-limit", ".epub")
            try {
                val root = server.url("/dav/").toString()
                val failure = runCatching {
                    WebDavClient().download(
                        server.url("/dav/book.epub").toString(),
                        output,
                        authorizationScopeRoot = root
                    )
                }.exceptionOrNull()

                assertEquals(6, server.requestCount)
                assertEquals(302, (failure as? HttpRequestException)?.code)
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `follows every supported GET redirect status`() = runBlocking {
        val authorization = "Basic dXNlcjpwYXNz"
        val root = "https://dav.example.test/dav/"
        for (statusCode in listOf(301, 302, 303, 307, 308)) {
            val requests = mutableListOf<Request>()
            val output = File.createTempFile("webdav-status-$statusCode", ".epub")
            try {
                val copied = WebDavClient(
                    oneRedirectClient(
                        "https://dav.example.test/dav/book.epub?status=$statusCode",
                        requests,
                        statusCode
                    )
                ).download("https://dav.example.test/dav/book.epub", output, authorization, root)

                assertEquals(2, requests.size)
                assertEquals(authorization, requests[0].header("Authorization"))
                assertEquals(authorization, requests[1].header("Authorization"))
                assertEquals("book-bytes".length.toLong(), copied)
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `rejects a redirect loop before issuing a repeated request`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "/dav/book.epub")
            )
            server.start()
            val output = File.createTempFile("webdav-redirect-loop", ".epub")
            try {
                val root = server.url("/dav/").toString()
                val failure = runCatching {
                    WebDavClient().download(
                        server.url("/dav/book.epub").toString(),
                        output,
                        authorizationScopeRoot = root
                    )
                }.exceptionOrNull()

                assertEquals(true, failure is java.io.IOException)
                assertEquals(1, server.requestCount)
            } finally {
                output.delete()
            }
        }
    }

    @Test
    fun `reports redirect status when location is missing`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302))
            server.start()
            val output = File.createTempFile("webdav-missing-location", ".epub")
            try {
                val failure = runCatching {
                    WebDavClient().download(server.url("/dav/book.epub").toString(), output)
                }.exceptionOrNull()

                assertEquals(302, (failure as? HttpRequestException)?.code)
                assertEquals(1, server.requestCount)
            } finally {
                output.delete()
            }
        }
    }
}
