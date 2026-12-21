package com.vangeaux.lagrange.provider.webdav

import org.junit.Assert.assertEquals
import org.junit.Test

class WebDavPathsTest {
    @Test
    fun `joins decoded relative path segments without changing literal plus or query characters`() {
        assertEquals(
            "https://dav.example/remote.php/dav/Books/A%20%2B%20B/%23one%3F.epub",
            WebDavPaths.url(
                "https://dav.example/remote.php/dav/",
                "Books/A + B/#one?.epub"
            )
        )
    }

    @Test
    fun `folder URLs end with slash and empty path is server root`() {
        assertEquals("https://dav.example/dav/", WebDavPaths.url("https://dav.example/dav", "", folder = true))
        assertEquals("https://dav.example/dav/Books/", WebDavPaths.url("https://dav.example/dav", "Books", folder = true))
    }

    @Test
    fun `path helpers preserve plus during decode and normalize slash boundaries`() {
        assertEquals("Books/A+B.epub", WebDavPaths.join("/Books/", "/A+B.epub/"))
        assertEquals("A+B.epub", WebDavPaths.name("Books/A+B.epub"))
        assertEquals("Books", WebDavPaths.parent("Books/A+B.epub"))
        assertEquals("A+B", WebDavPaths.decode("A+B"))
        assertEquals("A+B #", WebDavPaths.decode("A%2BB%20%23"))
    }
}
