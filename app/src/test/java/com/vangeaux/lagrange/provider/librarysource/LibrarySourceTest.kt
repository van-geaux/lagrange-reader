package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Test
import org.json.JSONObject

class LibrarySourceTest {
    @Test
    fun `source keeps an independent folder organization choice`() {
        val source = LibrarySource(
            id = "source-1",
            name = "Manga",
            kind = LibrarySourceKind.WEBDAV,
            root = "https://dav.example/library/",
            organization = FolderOrganization.SERIES_AS_FOLDERS
        )

        val restored = requireNotNull(LibrarySource.fromJson(source.toJson()))

        assertEquals(source, restored)
        assertEquals(FolderOrganization.SERIES_AS_FOLDERS, restored.organization)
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
                LibrarySource("unsafe", "Unsafe", LibrarySourceKind.WEBDAV, root, FolderOrganization.BOOK_AS_FOLDER)
            }
        }
    }

    @Test
    fun `library source download scope is stable and isolated by source`() {
        val first = requireNotNull(librarySourceDownloadStorageScopeId("source-a"))

        assertEquals(first, librarySourceDownloadStorageScopeId("source-a"))
        org.junit.Assert.assertNotEquals(first, librarySourceDownloadStorageScopeId("source-b"))
    }

    @Test
    fun `unknown organization values safely default to book folders`() {
        val restored = requireNotNull(LibrarySource.fromJson(
            JSONObject()
                .put("id", "source-2")
                .put("name", "Books")
                .put("kind", "local_folder")
                .put("root", "content://tree/2")
                .put("organization", "not-a-mode")
        ))

        assertEquals(FolderOrganization.BOOK_AS_FOLDER, restored.organization)
    }
}
