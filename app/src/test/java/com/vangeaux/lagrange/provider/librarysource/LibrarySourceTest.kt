package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Test
import org.json.JSONObject

class LibrarySourceTest {
    @Test
    fun `legacy organization values are ignored and not serialized`() {
        val restored = requireNotNull(
            LibrarySource.fromJson(
                JSONObject()
                    .put("id", "source-1")
                    .put("name", "Manga")
                    .put("kind", "webdav")
                    .put("root", "https://dav.example/library/")
                    .put("organization", "series_as_folders")
            )
        )

        assertEquals("source-1", restored.id)
        assertEquals("Manga", restored.name)
        org.junit.Assert.assertFalse(restored.toJson().has("organization"))
    }

    @Test
    fun `rejects WebDAV roots with credentials query or fragment`() {
        listOf(
            "https://alice:secret@dav.example/library",
            "https://dav.example/library?token=secret",
            "https://dav.example/library#fragment",
            "https://dav.example/library/../private"
        ).forEach { root ->
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                LibrarySource("unsafe", "Unsafe", LibrarySourceKind.WEBDAV, root)
            }
        }
    }

    @Test
    fun `library source download scope is stable and isolated by source`() {
        val first = requireNotNull(librarySourceDownloadStorageScopeId("source-a"))

        assertEquals(first, librarySourceDownloadStorageScopeId("source-a"))
        org.junit.Assert.assertNotEquals(first, librarySourceDownloadStorageScopeId("source-b"))
    }
}
