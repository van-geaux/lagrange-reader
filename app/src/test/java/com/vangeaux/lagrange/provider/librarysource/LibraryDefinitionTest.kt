package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDefinitionTest {
    @Test
    fun `one root can own libraries with independent paths and organizations`() {
        val fileLibrary = LibraryDefinition("file-library", "root-a", "File books", "Manga", LibraryOrganization.FILE_AS_BOOK)
        val folderLibrary = LibraryDefinition("folder-library", "root-a", "Folder books", "Comics", LibraryOrganization.FOLDER_AS_BOOK)

        assertEquals("root-a", fileLibrary.rootId)
        assertEquals("root-a", folderLibrary.rootId)
        assertEquals(LibraryOrganization.FILE_AS_BOOK, fileLibrary.organization)
        assertEquals(LibraryOrganization.FOLDER_AS_BOOK, folderLibrary.organization)
        assertTrue(fileLibrary.id != folderLibrary.id)
    }

    @Test
    fun `library relative path rejects traversal and empty segments`() {
        listOf("../outside", "a/../outside", "a//b", "/absolute").forEach { path ->
            val result = runCatching {
                LibraryDefinition("id", "root", "Library", path, LibraryOrganization.FILE_AS_BOOK)
            }
            assertTrue("Expected invalid path: $path", result.isFailure)
        }
    }

    @Test
    fun `library definition round trips root path and organization`() {
        val original = LibraryDefinition(
            id = "child-a",
            rootId = "root-a",
            name = "Series Library",
            relativePath = "Manga/Series A",
            organization = LibraryOrganization.FILE_AS_BOOK
        )

        val restored = requireNotNull(LibraryDefinition.fromJson(original.toJson()))

        assertEquals(original, restored)
    }

    @Test
    fun `legacy roots migrate to one same-identity folder-as-book library`() {
        val root = LibrarySource("root-a", "My root", LibrarySourceKind.LOCAL_FOLDER, "content://tree/root-a")

        val library = migrateLegacyLibraries(listOf(root)).single()
        val view = librarySourceView(root, library)

        assertEquals("root-a", library.id)
        assertEquals("root-a", library.rootId)
        assertEquals("My root", library.name)
        assertEquals("", library.relativePath)
        assertEquals(LibraryOrganization.FOLDER_AS_BOOK, library.organization)
        assertEquals("root-a", view.id)
        assertEquals("content://tree/root-a", view.root)
    }

    @Test
    fun `explicit root choice stores empty path while subfolder choice preserves selected path`() {
        assertEquals("", libraryDefinitionPath(useEntireRoot = true, selectedFolder = "Series/Current"))
        assertEquals("Series/Current", libraryDefinitionPath(useEntireRoot = false, selectedFolder = "Series/Current"))
    }

    @Test
    fun `legacy library metadata defaults to folder as book`() {
        val decoded = LibraryOrganization.fromStorage(null)

        assertEquals(LibraryOrganization.FOLDER_AS_BOOK, decoded)
        assertNull(LibraryDefinition.fromJson(org.json.JSONObject()))
    }
}
