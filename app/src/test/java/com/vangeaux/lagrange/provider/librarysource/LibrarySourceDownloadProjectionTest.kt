package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.content.ContextWrapper
import com.vangeaux.lagrange.DownloadRecord
import com.vangeaux.lagrange.DownloadStore
import com.vangeaux.lagrange.MediaKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LibrarySourceDownloadProjectionTest {
    @Test
    fun `completed WebDAV download is projected into catalog and detail`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-download-projection-"
        ).toFile()
        try {
            val filesDir = File(root, "files").apply { mkdirs() }
            val context = TestContext(filesDir, File(root, "cache").apply { mkdirs() })
            val source = LibrarySource(
                id = "source-projection",
                name = "Projection WebDAV",
                kind = LibrarySourceKind.WEBDAV,
                root = "https://dav.example/library"
            )
            val remoteFile = LibraryStorageEntry(
                name = "Book.epub",
                relativePath = "Series/Book/Book.epub",
                isDirectory = false,
                locator = "https://dav.example/library/Series/Book/Book.epub",
                sizeBytes = 777L,
                modifiedAtMillis = 1_000L
            )
            val alternateFile = LibraryStorageEntry(
                name = "Book.pdf",
                relativePath = "Series/Book/Book.pdf",
                isDirectory = false,
                locator = "https://dav.example/library/Series/Book/Book.pdf",
                sizeBytes = 888L,
                modifiedAtMillis = 2_000L
            )
            val storage = FakeStorage().apply {
                add(source, "", LibraryStorageEntry("Series", "Series", true, "https://dav.example/library/Series/"))
                add(source, "Series", LibraryStorageEntry("Book", "Series/Book", true, "https://dav.example/library/Series/Book/"))
                add(source, "Series/Book", remoteFile)
                add(source, "Series/Book", alternateFile)
            }
            val localFile = File(root, "Book.epub").apply { writeBytes(minimalEpubBytes()) }
            val fileId = "${source.id}:file:Series/Book/Book.epub"
            val bookId = "${source.id}:book:Series/Book"
            val scope = "projection-scope"
            val store = DownloadStore(File(root, "download-store").apply { mkdirs() }) { scope }
            store.save(
                DownloadRecord(
                    serverUrl = LibrarySourceRepository.LIBRARY_SOURCE_SERVER_URL,
                    storageScopeId = scope,
                    fileId = fileId,
                    bookId = bookId,
                    libraryId = source.id,
                    title = "Book",
                    filename = "Book.epub",
                    localPath = localFile.absolutePath,
                    mediaKind = MediaKind.EPUB,
                    mimeType = "epub",
                    sourceUpdatedAtMillis = 1_000L,
                    sizeBytes = localFile.length()
                )
            )
            val repository = LibrarySourceRepository(
                context = context,
                sources = { listOf(source) },
                authorization = { null },
                storageScopeId = { scope },
                downloadStore = store,
                catalogStorage = storage
            )
            val catalog = LibrarySourceModuleSet(repository).catalog
            val detailModule = LibrarySourceModuleSet(repository).detail

            val libraryRoot = catalog.loadBooksPage(source.id, 0)
            val seriesPage = catalog.loadBooksPage(libraryRoot.navigationEntries.single().targetId, 0)
            val book = seriesPage.items.single()

            assertTrue("library card must carry completed local state", book.isDownloaded)
            assertEquals(localFile.absolutePath, book.localPath)
            assertEquals(listOf("EPUB"), book.downloadedFormats)
            assertEquals(localFile.length(), book.offlineSizeBytes)
            assertTrue("available formats remain independent from download state", book.availableFormats.contains("PDF"))
            val detail = detailModule.loadBookDetail(book)
            assertNotNull(detail)
            assertTrue("Book Detail must carry completed local state", detail!!.book.isDownloaded)
            assertEquals(localFile.absolutePath, detail.availableFiles.first { it.fileId == fileId }.localPath)
            assertEquals(null, detail.availableFiles.first { it.fileId != fileId }.localPath)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `stale and other-scope WebDAV downloads are not projected into the library`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-download-projection-rejected-"
        ).toFile()
        try {
            val context = TestContext(
                File(root, "files").apply { mkdirs() },
                File(root, "cache").apply { mkdirs() }
            )
            val staleSource = source("source-stale")
            val wrongScopeSource = source("source-wrong-scope")
            val staleEntry = file(staleSource, "Stale.epub", modifiedAtMillis = 2_000L)
            val wrongScopeEntry = file(wrongScopeSource, "WrongScope.epub", modifiedAtMillis = 1_000L)
            val storage = FakeStorage().apply {
                add(staleSource, "", staleEntry)
                add(wrongScopeSource, "", wrongScopeEntry)
            }
            val stalePath = File(root, "stale.epub").apply { writeBytes(minimalEpubBytes()) }
            val wrongScopePath = File(root, "wrong-scope.epub").apply { writeBytes(minimalEpubBytes()) }
            val staleId = "${staleSource.id}:file:Stale.epub"
            val wrongScopeId = "${wrongScopeSource.id}:file:WrongScope.epub"
            val store = DownloadStore(File(root, "download-store").apply { mkdirs() }) { "unused" }
            store.save(
                DownloadRecord(
                    serverUrl = LibrarySourceRepository.LIBRARY_SOURCE_SERVER_URL,
                    storageScopeId = "${staleSource.id}-scope",
                    fileId = staleId,
                    bookId = staleId,
                    libraryId = staleSource.id,
                    title = "Stale",
                    localPath = stalePath.absolutePath,
                    mediaKind = MediaKind.EPUB,
                    mimeType = "epub",
                    sourceUpdatedAtMillis = 1_000L,
                    sizeBytes = stalePath.length()
                )
            )
            store.save(
                DownloadRecord(
                    serverUrl = LibrarySourceRepository.LIBRARY_SOURCE_SERVER_URL,
                    storageScopeId = "foreign-profile-scope",
                    fileId = wrongScopeId,
                    bookId = wrongScopeId,
                    libraryId = wrongScopeSource.id,
                    title = "Wrong scope",
                    localPath = wrongScopePath.absolutePath,
                    mediaKind = MediaKind.EPUB,
                    mimeType = "epub",
                    sourceUpdatedAtMillis = 1_000L,
                    sizeBytes = wrongScopePath.length()
                )
            )
            val repository = LibrarySourceRepository(
                context = context,
                sources = { listOf(staleSource, wrongScopeSource) },
                authorization = { null },
                storageScopeId = { "$it-scope" },
                downloadStore = store,
                catalogStorage = storage
            )
            val catalog = LibrarySourceModuleSet(repository).catalog

            val staleBook = catalog.loadBooksPage(staleSource.id, 0).items.single()
            val wrongScopeBook = catalog.loadBooksPage(wrongScopeSource.id, 0).items.single()

            assertEquals(false, staleBook.isDownloaded)
            assertEquals(emptyList<String>(), staleBook.downloadedFormats)
            assertEquals(false, wrongScopeBook.isDownloaded)
            assertEquals(emptyList<String>(), wrongScopeBook.downloadedFormats)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun source(id: String) = LibrarySource(
        id = id,
        name = id,
        kind = LibrarySourceKind.WEBDAV,
        root = "https://dav.example/library/$id"
    )

    private fun file(source: LibrarySource, name: String, modifiedAtMillis: Long) = LibraryStorageEntry(
        name = name,
        relativePath = name,
        isDirectory = false,
        locator = "${source.root}/$name",
        sizeBytes = 900L,
        modifiedAtMillis = modifiedAtMillis
    )

    private class FakeStorage : LibrarySourceDirectoryAccess {
        private val entries = mutableMapOf<Pair<String, String>, MutableList<LibraryStorageEntry>>()

        fun add(source: LibrarySource, parent: String, entry: LibraryStorageEntry) {
            entries.getOrPut(source.id to parent) { mutableListOf() }.add(entry)
        }

        override suspend fun list(source: LibrarySource, relativePath: String): List<LibraryStorageEntry> =
            entries[source.id to relativePath].orEmpty()
    }

    private class TestContext(
        private val files: File,
        private val cache: File
    ) : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = files
        override fun getCacheDir(): File = cache
    }

    private fun minimalEpubBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            listOf(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to "<container/>",
                "OEBPS/chapter.xhtml" to "<html><body>Test</body></html>"
            ).forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()
}
