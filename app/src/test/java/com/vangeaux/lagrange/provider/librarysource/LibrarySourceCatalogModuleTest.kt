package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.provider.webdav.WebDavPaths
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySourceCatalogModuleTest {
    @Test
    fun `multiple configured sources appear as independent libraries`() = runBlocking {
        val local = source("local", LibrarySourceKind.LOCAL_FOLDER, FolderOrganization.SERIES_AS_FOLDERS)
        val remote = source("remote", LibrarySourceKind.WEBDAV, FolderOrganization.BOOK_AS_FOLDER)
        val module = catalog(listOf(local, remote))

        assertEquals(listOf("local", "remote"), module.loadLibraries().map { it.id })
    }

    @Test
    fun `series folder is a navigation target and its files become series books`() = runBlocking {
        val source = source("source-a", LibrarySourceKind.WEBDAV, FolderOrganization.SERIES_AS_FOLDERS)
        val storage = FakeStorage()
        storage.add(source, "", folder("Series A", "Series A"))
        storage.add(source, "Series A", file("Book 1.epub", "Series A/Book 1.epub"))
        storage.add(source, "Series A", file("Book 1.jpg", "Series A/Book 1.jpg"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val rootPage = module.loadBooksPage(source.id, 0)
        val nestedPage = module.loadBooksPage(rootPage.navigationEntries.single().targetId, 0)

        assertTrue(rootPage.items.isEmpty())
        assertEquals("Series A", rootPage.navigationEntries.single().title)
        assertEquals("Book 1", nestedPage.items.single().title)
        assertEquals("Series A", nestedPage.items.single().seriesName)
        assertEquals(MediaKind.EPUB, nestedPage.items.single().mediaKind)
        assertEquals("https://dav.example/library/Series%20A/Book%201.epub", nestedPage.items.single().downloadUrl)
        assertEquals("https://dav.example/library/Series%20A/Book%201.jpg", nestedPage.items.single().coverUrl)
    }

    @Test
    fun `generic folder cover is not shared by multiple books in a series directory`() = runBlocking {
        val source = source("source-covers", LibrarySourceKind.WEBDAV, FolderOrganization.SERIES_AS_FOLDERS)
        val storage = FakeStorage()
        storage.add(source, "", folder("Series", "Series"))
        storage.add(source, "Series", file("Book.epub", "Series/Book.epub"))
        storage.add(source, "Series", file("Book.png", "Series/Book.png"))
        storage.add(source, "Series", file("Other.cbz", "Series/Other.cbz"))
        storage.add(source, "Series", file("cover.jpg", "Series/cover.jpg"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val page = module.loadBooksPage("${source.id}::Series", 0)

        assertEquals(2, page.items.size)
        assertEquals("https://dav.example/library/Series/Book.png", page.items.single { it.filename == "Book.epub" }.coverUrl)
        assertEquals(null, page.items.single { it.filename == "Other.cbz" }.coverUrl)
    }

    @Test
    fun `source root page uses supplied localized title`() = runBlocking {
        val source = source("source-root", LibrarySourceKind.LOCAL_FOLDER, FolderOrganization.SERIES_AS_FOLDERS)
        val module = LibrarySourceCatalogModule({ listOf(source) }, FakeStorage()) { "Local libraries" }

        val rootPage = module.loadBooksPage(LIBRARY_SOURCES_ROOT_TARGET, 0)

        assertEquals("Local libraries", rootPage.title)
        assertEquals("source-root", rootPage.navigationEntries.single().targetId)
    }

    @Test
    fun `book folder appears once and detail exposes only its readable child files`() = runBlocking {
        val source = source("source-b", LibrarySourceKind.LOCAL_FOLDER, FolderOrganization.BOOK_AS_FOLDER)
        val storage = FakeStorage()
        storage.add(source, "", folder("Book One", "Book One"))
        storage.add(source, "Book One", file("Book One.epub", "Book One/Book One.epub", "content://tree/book-one"))
        storage.add(source, "Book One", file("cover.jpg", "Book One/cover.jpg", "content://tree/cover"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val book = module.loadBooksPage(source.id, 0).items.single()
        val detail = module.loadBookDetail(book)

        assertNotNull(detail)
        assertEquals("Book One", book.title)
        assertEquals("content://tree/cover", book.coverUrl)
        assertEquals(1, detail!!.availableFiles.size)
        assertEquals("Book One.epub", detail.availableFiles.single().filename)
        assertEquals("content://tree/book-one", detail.availableFiles.single().localPath)
    }

    private fun catalog(sources: List<LibrarySource>) =
        LibrarySourceCatalogModule({ sources }, FakeStorage()) { "Library sources" }

    private fun source(id: String, kind: LibrarySourceKind, organization: FolderOrganization) = LibrarySource(
        id = id,
        name = id,
        kind = kind,
        root = if (kind == LibrarySourceKind.LOCAL_FOLDER) "content://tree/$id" else "https://dav.example/library/",
        organization = organization
    )

    private fun folder(name: String, path: String) = LibraryStorageEntry(name, path, true, path)
    private fun file(name: String, path: String, locator: String? = null) =
        LibraryStorageEntry(
            name,
            path,
            false,
            locator ?: WebDavPaths.url("https://dav.example/library/", path),
            sizeBytes = 7L
        )

    private class FakeStorage : LibrarySourceDirectoryAccess {
        private val entries = mutableMapOf<Pair<String, String>, MutableList<LibraryStorageEntry>>()
        fun add(source: LibrarySource, parent: String, entry: LibraryStorageEntry) {
            entries.getOrPut(source.id to parent) { mutableListOf() }.add(entry)
        }
        override suspend fun list(source: LibrarySource, relativePath: String) = entries[source.id to relativePath].orEmpty()
    }
}
