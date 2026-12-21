package com.vangeaux.lagrange.provider.webdav

import kotlinx.coroutines.runBlocking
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
}
