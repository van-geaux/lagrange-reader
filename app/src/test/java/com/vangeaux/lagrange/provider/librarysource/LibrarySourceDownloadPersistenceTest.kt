package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.content.ContextWrapper
import com.vangeaux.lagrange.ActiveReaderStore
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.DownloadStore
import com.vangeaux.lagrange.EpubReaderScope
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

class LibrarySourceDownloadPersistenceTest {
    @Test
    fun `WebDAV EPUB download survives repository recreation`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-download-"
        ).toFile()
        try {
            val appFiles = File(root, "files").apply { mkdirs() }
            val context = TestContext(appFiles, File(root, "cache").apply { mkdirs() })
            val source = LibrarySource(
                id = "source-webdav",
                name = "Test WebDAV",
                kind = LibrarySourceKind.WEBDAV,
                root = "https://dav.example/library",
                organization = FolderOrganization.SERIES_AS_FOLDERS
            )
            val scope = "library-source-test-scope"
            val store = DownloadStore(appFiles) { scope }
            val epubBytes = minimalEpubBytes()
            val repository = LibrarySourceRepository(
                context = context,
                sources = { listOf(source) },
                authorization = { null },
                storageScopeId = { scope },
                downloadStore = store,
                webDavDownload = { _, target, _, _ ->
                    target.parentFile?.mkdirs()
                    target.writeBytes(epubBytes)
                }
            )
            val book = BookSummary(
                libraryId = source.id,
                id = "book-1",
                fileId = "source-webdav:book-1",
                title = "Synthetic Test Book",
                filename = "book.epub",
                format = "application/epub+zip",
                mediaKind = MediaKind.EPUB,
                downloadUrl = "https://dav.example/library/book.epub"
            )

            val downloaded = LibrarySourceModuleSet(repository)
                .downloads
                .downloadBook(book, scope) { }

            val reopenedStore = DownloadStore(appFiles) { scope }
            val record = reopenedStore.find(
                LibrarySourceRepository.LIBRARY_SOURCE_SERVER_URL,
                requireNotNull(book.fileId),
                scope
            )
            assertNotNull("completed download record must survive repository recreation", record)
            assertTrue("downloaded EPUB must live outside evictable cache storage", downloaded.locator.startsWith(appFiles.canonicalPath))
            assertTrue(File(downloaded.locator).isFile)
            val reopenedRepository = LibrarySourceRepository(
                context = context,
                sources = { listOf(source) },
                authorization = { null },
                storageScopeId = { scope },
                downloadStore = DownloadStore(appFiles) { scope },
                webDavDownload = { _, _, _, _ -> error("reopened download must not request the network") }
            )
            val reopenedBooks = LibrarySourceModuleSet(reopenedRepository).localBooks.loadLocalBooks()
            assertEquals(book.id, reopenedBooks.single().id)
            assertEquals(downloaded.locator, reopenedBooks.single().localPath)
            val readerBook = reopenedBooks.single().copy(
                progressPageIndex = 2,
                readerPageIndex = 7,
                readerPageCount = 24,
                readerLocatorJson = "{\"locations\":{\"progression\":0.3}}"
            )
            val readerScope = EpubReaderScope(
                serverUrl = LibrarySourceRepository.LIBRARY_SOURCE_SERVER_URL,
                profileId = "library-source-profile",
                providerId = "library-source",
                accountScope = "local-profile:library-source-profile"
            )
            ActiveReaderStore(appFiles).save(readerScope, "local-storage-scope", readerBook)
            val session = ActiveReaderStore(appFiles).readSession(readerScope)
            assertNotNull("active reader session must survive store recreation", session)
            val restored = LibrarySourceModuleSet(reopenedRepository).reader.restoreActiveReaderState(
                requireNotNull(session),
                localOnly = true
            )
            assertNotNull("saved reader should restore from the persistent local EPUB", restored)
            assertEquals(downloaded.locator, restored?.book?.localPath)
            assertEquals(7, restored?.book?.readerPageIndex)
            assertEquals(24, restored?.book?.readerPageCount)
        } finally {
            root.deleteRecursively()
        }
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

    private class TestContext(
        private val files: File,
        private val cache: File
    ) : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = files
        override fun getCacheDir(): File = cache
    }
}
