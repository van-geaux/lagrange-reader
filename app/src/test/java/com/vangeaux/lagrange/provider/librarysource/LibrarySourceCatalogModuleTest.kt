package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.provider.webdav.WebDavPaths
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySourceCatalogModuleTest {
    @Test
    fun `folder-as-book library root presents books from its series`() = runBlocking {
        val source = source("folder-root", LibrarySourceKind.WEBDAV).copy(
            relativePath = "Selected",
            organization = LibraryOrganization.FOLDER_AS_BOOK
        )
        val storage = FakeStorage()
        storage.add(source, "Selected", folder("Test1", "Selected/Test1"))
        storage.add(source, "Selected", folder("Test2", "Selected/Test2"))
        storage.add(source, "Selected", file("Standalone.epub", "Selected/Standalone.epub"))
        storage.add(source, "Selected/Test1", folder("Book A", "Selected/Test1/Book A"))
        storage.add(source, "Selected/Test1", file("Book B.pdf", "Selected/Test1/Book B.pdf"))
        storage.add(source, "Selected/Test1/Book A", file("Book A.epub", "Selected/Test1/Book A/Book A.epub"))
        storage.add(source, "Selected/Test2", folder("Book C", "Selected/Test2/Book C"))
        storage.add(source, "Selected/Test2/Book C", file("Book C.epub", "Selected/Test2/Book C/Book C.epub"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Libraries" }

        val libraryPage = module.loadBooksPage(source.id, 0)

        assertTrue(libraryPage.navigationEntries.isEmpty())
        assertEquals(listOf("Book A", "Book B", "Book C", "Standalone"), libraryPage.items.map { it.title })
        assertEquals(listOf("Test1", "Test1", "Test2", "Standalone"), libraryPage.items.map { it.seriesName })
        assertEquals(listOf(1.0, 2.0, 1.0, 1.0), libraryPage.items.map { it.seriesIndex })
    }

    @Test
    fun `multiple configured sources appear as independent libraries`() = runBlocking {
        val local = source("local", LibrarySourceKind.LOCAL_FOLDER)
        val remote = source("remote", LibrarySourceKind.WEBDAV)
        val module = catalog(listOf(local, remote))

        assertEquals(listOf("local", "remote"), module.loadLibraries().map { it.id })
    }

    @Test
    fun `file as book uses direct child folders as series and filename order as index`() = runBlocking {
        val source = source("file-books", LibrarySourceKind.WEBDAV).copy(
            relativePath = "Selected",
            organization = LibraryOrganization.FILE_AS_BOOK
        )
        val storage = FakeStorage()
        storage.add(source, "Selected", folder("Series", "Selected/Series"))
        storage.add(source, "Selected", file("Standalone.epub", "Selected/Standalone.epub"))
        storage.add(source, "Selected/Series", file("02 Second.pdf", "Selected/Series/02 Second.pdf"))
        storage.add(source, "Selected/Series", file("01 First.epub", "Selected/Series/01 First.epub"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Libraries" }

        val libraryPage = module.loadBooksPage(source.id, 0)
        val seriesPage = module.loadBooksPage(libraryPage.navigationEntries.single().targetId, 0)

        assertEquals(listOf("Series"), libraryPage.navigationEntries.map { it.title })
        val orderedBooks = seriesPage.items.sortedBy(BookSummary::seriesIndex)
        assertEquals(listOf("01 First", "02 Second"), orderedBooks.map { it.title })
        assertEquals(listOf(1.0, 2.0), orderedBooks.map { it.seriesIndex })
        assertTrue(orderedBooks.all { it.seriesName == "Series" && it.id == it.fileId })
        val standalone = libraryPage.items.single()
        assertEquals("Standalone", standalone.seriesName)
        assertEquals(1.0, standalone.seriesIndex)
        assertEquals(1, module.loadBookDetail(orderedBooks.first())?.availableFiles?.size)
    }

    @Test
    fun `local embedded metadata overrides folder and filename fallbacks but WebDAV never reads it`() = runBlocking {
        val local = source("local-metadata", LibrarySourceKind.LOCAL_FOLDER).copy(
            organization = LibraryOrganization.FILE_AS_BOOK
        )
        val remote = source("remote-metadata", LibrarySourceKind.WEBDAV).copy(
            organization = LibraryOrganization.FILE_AS_BOOK
        )
        val storage = FakeStorage()
        listOf(local, remote).forEach { source ->
            storage.add(source, "", folder("Folder Series", "Folder Series"))
            storage.add(source, "Folder Series", file("01 First.epub", "Folder Series/01 First.epub"))
            storage.add(source, "Folder Series", file("02 Second.epub", "Folder Series/02 Second.epub"))
        }
        val metadataReads = mutableListOf<String>()
        val module = LibrarySourceCatalogModule(
            sources = { listOf(local, remote) },
            storage = storage,
            embeddedMetadata = { source, entry ->
                metadataReads += "${source.kind}:${entry.name}"
                if (entry.name == "01 First.epub") EmbeddedLibraryMetadata(seriesName = "Embedded Saga", seriesIndex = 7.0)
                else null
            },
            rootTitle = { "Libraries" }
        )

        suspend fun seriesBooks(source: LibrarySource): List<BookSummary> {
            val root = module.loadBooksPage(source.id, 0)
            return module.loadBooksPage(root.navigationEntries.single { it.title == "Folder Series" }.targetId, 0).items
        }
        val localBooks = seriesBooks(local)
        val remoteBooks = seriesBooks(remote)

        assertEquals("Embedded Saga", localBooks.single { it.title == "01 First" }.seriesName)
        assertEquals(7.0, localBooks.single { it.title == "01 First" }.seriesIndex)
        assertEquals("Folder Series", localBooks.single { it.title == "02 Second" }.seriesName)
        assertEquals(2.0, localBooks.single { it.title == "02 Second" }.seriesIndex)
        assertTrue(remoteBooks.all { it.seriesName == "Folder Series" })
        assertEquals(listOf("LOCAL_FOLDER:01 First.epub", "LOCAL_FOLDER:02 Second.epub"), metadataReads)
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
        val bookPage = seriesPage

        assertTrue(seriesPage.navigationEntries.isEmpty())
        assertEquals("folder-books", bookPage.items.single().libraryId)
        assertEquals("Book One", bookPage.items.single().title)
        assertEquals("Series", bookPage.items.single().seriesName)
        assertEquals(2, module.loadBookDetail(bookPage.items.single())?.availableFiles?.size)
    }

    @Test
    fun `book folders are projected inside a series at their parent`() = runBlocking {
        val source = source("source-a", LibrarySourceKind.WEBDAV).copy(organization = LibraryOrganization.FOLDER_AS_BOOK)
        val storage = FakeStorage()
        storage.add(source, "", folder("Series", "Series"))
        storage.add(source, "Series", folder("Book One", "Series/Book One"))
        storage.add(source, "Series/Book One", file("Book 1.epub", "Series/Book One/Book 1.epub"))
        storage.add(source, "Series/Book One", file("Book 1.jpg", "Series/Book One/Book 1.jpg"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val root = module.loadBooksPage(source.id, 0)
        val page = root

        assertEquals("Book One", page.items.single().title)
        assertEquals("Series", page.items.single().seriesName)
        assertEquals(MediaKind.EPUB, page.items.single().mediaKind)
        assertEquals("https://dav.example/library/Series/Book%20One/Book%201.epub", page.items.single().downloadUrl)
        assertEquals("https://dav.example/library/Series/Book%20One/Book%201.jpg", page.items.single().coverUrl)
        assertTrue(root.navigationEntries.isEmpty())
        assertTrue(page.navigationEntries.isEmpty())
    }

    @Test
    fun `folder as book treats library folders as series and folders inside series as books`() = runBlocking {
        val source = source("folder-books", LibrarySourceKind.WEBDAV).copy(
            relativePath = "Selected",
            organization = LibraryOrganization.FOLDER_AS_BOOK
        )
        val storage = FakeStorage()
        storage.add(source, "Selected", folder("Series", "Selected/Series"))
        storage.add(source, "Selected", file("Standalone.cbz", "Selected/Standalone.cbz"))
        storage.add(source, "Selected/Series", folder("02 Folder Book", "Selected/Series/02 Folder Book"))
        storage.add(source, "Selected/Series", file("01 Direct Book.pdf", "Selected/Series/01 Direct Book.pdf"))
        storage.add(source, "Selected/Series/02 Folder Book", file("Book.pdf", "Selected/Series/02 Folder Book/Book.pdf"))
        storage.add(source, "Selected/Series/02 Folder Book", file("Book.epub", "Selected/Series/02 Folder Book/Book.epub"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Libraries" }

        val libraryPage = module.loadBooksPage(source.id, 0)
        val seriesPage = libraryPage

        assertTrue(libraryPage.navigationEntries.isEmpty())
        assertEquals("Standalone", libraryPage.items.single { it.title == "Standalone" }.title)
        assertEquals("Standalone", libraryPage.items.single { it.title == "Standalone" }.seriesName)
        assertEquals(1.0, libraryPage.items.single { it.title == "Standalone" }.seriesIndex)
        val directBook = seriesPage.items.single { it.title == "01 Direct Book" }
        val folderBook = seriesPage.items.single { it.title == "02 Folder Book" }
        assertEquals("Series", directBook.seriesName)
        assertEquals(1.0, directBook.seriesIndex)
        assertEquals("Series", folderBook.seriesName)
        assertEquals(2.0, folderBook.seriesIndex)
        val detail = requireNotNull(module.loadBookDetail(folderBook))
        assertEquals(listOf("Book.epub", "Book.pdf"), detail.availableFiles.map { it.filename })
        assertEquals(MediaKind.EPUB, detail.availableFiles.first().book.mediaKind)
    }

    @Test
    fun `folder as book selects preferred alternate metadata and falls back per missing field`() = runBlocking {
        val source = source("local-folder-books", LibrarySourceKind.LOCAL_FOLDER)
        val storage = FakeStorage()
        storage.add(source, "", folder("Series", "Series"))
        storage.add(source, "Series", folder("Folder Book", "Series/Folder Book"))
        storage.add(source, "Series", file("Direct.pdf", "Series/Direct.pdf"))
        storage.add(source, "Series/Folder Book", file("Book.pdf", "Series/Folder Book/Book.pdf"))
        storage.add(source, "Series/Folder Book", file("Book.mp3", "Series/Folder Book/Book.mp3"))
        storage.add(source, "Series/Folder Book", file("Book.epub", "Series/Folder Book/Book.epub"))
        val reads = mutableListOf<String>()
        val module = LibrarySourceCatalogModule(
            sources = { listOf(source) },
            storage = storage,
            embeddedMetadata = { _, entry ->
                reads += entry.name
                when (entry.name) {
                    "Book.epub" -> EmbeddedLibraryMetadata(seriesName = "Embedded Series")
                    "Book.mp3" -> EmbeddedLibraryMetadata(seriesIndex = 8.0)
                    else -> null
                }
            },
            rootTitle = { "Libraries" }
        )

        val root = module.loadBooksPage(source.id, 0)
        val series = root
        val folderBook = series.items.single { it.title == "Folder Book" }

        assertEquals("Embedded Series", folderBook.seriesName)
        assertEquals(2.0, folderBook.seriesIndex)
        assertEquals(listOf("Book.epub"), reads.filter { it.startsWith("Book.") })
    }

    @Test
    fun `legacy organization value uses the fixed folder-as-book layout`() = runBlocking {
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
        storage.add(source, "", folder("Series", "Series"))
        storage.add(source, "Series", folder("Book One", "Series/Book One"))
        storage.add(source, "Series/Book One", file("Book One.epub", "Series/Book One/Book One.epub"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val root = module.loadBooksPage(source.id, 0)
        val page = root

        assertEquals("Book One", page.items.single().title)
        assertTrue(page.navigationEntries.isEmpty())
    }

    @Test
    fun `generic folder cover stays inside its book folder`() = runBlocking {
        val source = source("source-covers", LibrarySourceKind.WEBDAV)
        val storage = FakeStorage()
        storage.add(source, "", folder("Series", "Series"))
        storage.add(source, "Series", folder("Book One", "Series/Book One"))
        storage.add(source, "Series", folder("Book Two", "Series/Book Two"))
        storage.add(source, "Series/Book One", file("Book.epub", "Series/Book One/Book.epub"))
        storage.add(source, "Series/Book One", file("cover.jpg", "Series/Book One/cover.jpg"))
        storage.add(source, "Series/Book Two", file("Other.cbz", "Series/Book Two/Other.cbz"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val root = module.loadBooksPage(source.id, 0)
        val page = root

        assertEquals(2, page.items.size)
        assertEquals("https://dav.example/library/Series/Book%20One/cover.jpg", page.items.single { it.title == "Book One" }.coverUrl)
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
        storage.add(source, "", folder("Series", "Series"))
        storage.add(source, "Series", folder("Book One", "Series/Book One"))
        storage.add(source, "Series/Book One", file("Book One.epub", "Series/Book One/Book One.epub", "content://tree/book-one"))
        storage.add(source, "Series/Book One", file("cover.jpg", "Series/Book One/cover.jpg", "content://tree/cover"))
        val module = LibrarySourceCatalogModule({ listOf(source) }, storage) { "Library root" }

        val root = module.loadBooksPage(source.id, 0)
        assertTrue(root.navigationEntries.isEmpty())
        val book = root.items.single()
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
