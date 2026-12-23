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
        val local = source("local", LibrarySourceKind.LOCAL_FOLDER)
        val remote = source("remote", LibrarySourceKind.WEBDAV)
        val module = catalog(listOf(local, remote))

        assertEquals(listOf("local", "remote"), module.loadLibraries().map { it.id })
    }

    @Test
    fun `file as book mode exposes folders for navigation and files separately`() = runBlocking {
        val source = source("file-books", LibrarySourceKind.WEBDAV).copy(
            relativePath = "Selected",
            organization = LibraryOrganization.FILE_AS_BOOK
        )
        val storage = FakeStorage()
        storage.add(source, "Selected", folder("Series", "Selected/Series"))
        storage.add(source, "Selected/Series", file("Book One.epub", "Selected/Series/Book One.epub"))
        storage.add(source, "Selected/Series", file("Book Two.pdf", "Selected/Series/Book Two.pdf"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Libraries" }

        val libraryPage = module.loadBooksPage(source.id, 0)
        val seriesPage = module.loadBooksPage(libraryPage.navigationEntries.single().targetId, 0)

        assertEquals(listOf("Series"), libraryPage.navigationEntries.map { it.title })
        assertEquals(listOf("Book One", "Book Two"), seriesPage.items.map { it.title }.sorted())
        assertTrue(seriesPage.items.all { it.id == it.fileId })
        assertEquals(1, module.loadBookDetail(seriesPage.items.first())?.availableFiles?.size)
    }

    @Test
    fun `folder as book mode groups files under selected path and retains child library identity`() = runBlocking {
        val source = source("folder-books", LibrarySourceKind.WEBDAV).copy(
            relativePath = "Selected",
            organization = LibraryOrganization.FOLDER_AS_BOOK
        )
        val storage = FakeStorage()
        storage.add(source, "Selected", folder("Series", "Selected/Series"))
        storage.add(source, "Selected/Series", folder("Book One", "Selected/Series/Book One"))
        storage.add(source, "Selected/Series/Book One", file("Book.epub", "Selected/Series/Book One/Book.epub"))
        storage.add(source, "Selected/Series/Book One", file("Book.pdf", "Selected/Series/Book One/Book.pdf"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Libraries" }

        val seriesPage = module.loadBooksPage(source.id, 0)
        val bookPage = module.loadBooksPage(seriesPage.navigationEntries.single().targetId, 0)

        assertEquals("folder-books", bookPage.items.single().libraryId)
        assertEquals("Book One", bookPage.items.single().title)
        assertEquals("Series", bookPage.items.single().seriesName)
        assertEquals(2, module.loadBookDetail(bookPage.items.single())?.availableFiles?.size)
    }

    @Test
    fun `book folders are projected directly at their parent`() = runBlocking {
        val source = source("source-a", LibrarySourceKind.WEBDAV)
        val storage = FakeStorage()
        storage.add(source, "", folder("Book One", "Book One"))
        storage.add(source, "Book One", file("Book 1.epub", "Book One/Book 1.epub"))
        storage.add(source, "Book One", file("Book 1.jpg", "Book One/Book 1.jpg"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val page = module.loadBooksPage(source.id, 0)

        assertEquals("Book One", page.items.single().title)
        assertEquals(null, page.items.single().seriesName)
        assertEquals(MediaKind.EPUB, page.items.single().mediaKind)
        assertEquals("https://dav.example/library/Book%20One/Book%201.epub", page.items.single().downloadUrl)
        assertEquals("https://dav.example/library/Book%20One/Book%201.jpg", page.items.single().coverUrl)
        assertTrue(page.navigationEntries.isEmpty())
    }

    @Test
    fun `legacy organization value does not change the fixed book-folder layout`() = runBlocking {
        val source = requireNotNull(
            LibrarySource.fromJson(
                org.json.JSONObject()
                    .put("id", "legacy-source")
                    .put("name", "Legacy")
                    .put("kind", "webdav")
                    .put("root", "https://dav.example/library/")
                    .put("organization", "series_as_folders")
            )
        )
        val storage = FakeStorage()
        storage.add(source, "", folder("Book One", "Book One"))
        storage.add(source, "Book One", file("Book One.epub", "Book One/Book One.epub"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val page = module.loadBooksPage(source.id, 0)

        assertEquals("Book One", page.items.single().title)
        assertTrue(page.navigationEntries.isEmpty())
    }

    @Test
    fun `generic folder cover stays inside its book folder`() = runBlocking {
        val source = source("source-covers", LibrarySourceKind.WEBDAV)
        val storage = FakeStorage()
        storage.add(source, "", folder("Book One", "Book One"))
        storage.add(source, "", folder("Book Two", "Book Two"))
        storage.add(source, "Book One", file("Book.epub", "Book One/Book.epub"))
        storage.add(source, "Book One", file("cover.jpg", "Book One/cover.jpg"))
        storage.add(source, "Book Two", file("Other.cbz", "Book Two/Other.cbz"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val page = module.loadBooksPage(source.id, 0)

        assertEquals(2, page.items.size)
        assertEquals("https://dav.example/library/Book%20One/cover.jpg", page.items.single { it.title == "Book One" }.coverUrl)
        assertEquals(null, page.items.single { it.title == "Book Two" }.coverUrl)
    }

    @Test
    fun `source root page uses supplied localized title`() = runBlocking {
        val source = source("source-root", LibrarySourceKind.LOCAL_FOLDER)
        val module = LibrarySourceCatalogModule({ listOf(source) }, FakeStorage()) { "Local libraries" }

        val rootPage = module.loadBooksPage(LIBRARY_SOURCES_ROOT_TARGET, 0)

        assertEquals("Local libraries", rootPage.title)
        assertEquals("source-root", rootPage.navigationEntries.single().targetId)
    }

    @Test
    fun `book folder appears once and detail exposes only its readable child files`() = runBlocking {
        val source = source("source-b", LibrarySourceKind.LOCAL_FOLDER)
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

    private fun source(id: String, kind: LibrarySourceKind) = LibrarySource(
        id = id,
        name = id,
        kind = kind,
        root = if (kind == LibrarySourceKind.LOCAL_FOLDER) "content://tree/$id" else "https://dav.example/library/"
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
