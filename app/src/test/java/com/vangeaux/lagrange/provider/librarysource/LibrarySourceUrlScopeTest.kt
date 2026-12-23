package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySourceUrlScopeTest {
    private val source = LibrarySource(
        id = "dav",
        name = "DAV",
        kind = LibrarySourceKind.WEBDAV,
        root = "https://dav.example/remote.php/dav/files/alice/"
    )

    @Test
    fun `accepts the configured WebDAV tree and descendants`() {
        assertTrue(librarySourceContainsUrl(source, "https://dav.example/remote.php/dav/files/alice/Books/a.epub"))
    }

    @Test
    fun `rejects dot segments in stored catalog paths`() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            safeLibraryRelativeSegments("Books/../private")
        }
    }
    @Test
    fun `rejects sibling paths and external origins before sending credentials`() {
        assertFalse(librarySourceContainsUrl(source, "https://dav.example/remote.php/dav/files/bob/Books/a.epub"))
        assertFalse(librarySourceContainsUrl(source, "https://dav.example/remote.php/dav/files/alice-evil/Books/a.epub"))
        assertFalse(librarySourceContainsUrl(source, "https://dav.example/remote.php/dav/files/alice/%2e%2e/bob/Books/a.epub"))
        assertFalse(librarySourceContainsUrl(source, "https://evil.example/remote.php/dav/files/alice/a.epub"))
        assertFalse(librarySourceContainsUrl(source, "https://dav.example/remote.php/dav/files/alice/a.epub?token=x"))
    }

    @Test
    fun `does not attach basic authorization to plain HTTP WebDAV roots`() {
        val insecureSource = source.copy(root = source.root.replace("https://", "http://"))
        val url = "http://dav.example/remote.php/dav/files/alice/Books/a.epub"

        assertTrue(librarySourceAuthorizationHeaders(listOf(insecureSource), url) { "Basic private" }.isEmpty())
    }

    @Test
    fun `authorization uses the narrowest matching WebDAV root and fails closed on duplicate roots`() {
        val nested = source.copy(
            id = "nested",
            name = "Nested",
            kind = LibrarySourceKind.WEBDAV,
            root = "https://dav.example/remote.php/dav/files/alice/Books/",
            rootId = "nested"
        )
        val url = "https://dav.example/remote.php/dav/files/alice/Books/a.epub"

        assertEquals(
            mapOf("Authorization" to "Basic nested"),
            librarySourceAuthorizationHeaders(listOf(source, nested), url) { id ->
                if (id == "nested") "Basic nested" else "Basic parent"
            }
        )
        assertTrue(
            librarySourceAuthorizationHeaders(listOf(source, source.copy(id = "duplicate")), url) {
                "Basic ambiguous"
            }.isEmpty()
        )
    }

    @Test
    fun `media URL and authorization stay within the configured source root`() {
        val inScope = "https://dav.example/remote.php/dav/files/alice/Books/a.epub"
        val outOfScope = "https://evil.example/remote.php/dav/files/alice/a.epub"

        assertEquals(inScope, scopedLibrarySourceWebDavUrl(source, inScope))
        assertNull(scopedLibrarySourceWebDavUrl(source, outOfScope))
        assertEquals(
            mapOf("Authorization" to "Basic scoped"),
            librarySourceAuthorizationHeaders(listOf(source), inScope) { "Basic scoped" }
        )
        assertTrue(librarySourceAuthorizationHeaders(listOf(source), outOfScope) { "Basic scoped" }.isEmpty())
    }
}
