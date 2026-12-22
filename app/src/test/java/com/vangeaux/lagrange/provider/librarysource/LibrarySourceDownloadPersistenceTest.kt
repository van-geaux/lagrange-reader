package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.content.ContextWrapper
import com.vangeaux.lagrange.ActiveReaderStore
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.DownloadStore
import com.vangeaux.lagrange.EpubReaderPosition
import com.vangeaux.lagrange.EpubReaderPositionStore
import com.vangeaux.lagrange.EpubReaderScope
import com.vangeaux.lagrange.HomeShelfData
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.epubReaderPositionIdentity
import com.vangeaux.lagrange.homeCurrentlyReadingBooks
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
            val readerScope = EpubReaderScope(
                serverUrl = LibrarySourceRepository.LIBRARY_SOURCE_SERVER_URL,
                profileId = "library-source-profile",
                providerId = "library-source",
                accountScope = "local-profile:library-source-profile"
            )

            val downloaded = LibrarySourceModuleSet(repository)
                .downloads
                .downloadBook(book, scope) { }

            val positionStore = EpubReaderPositionStore(appFiles)
            val correctIdentity = epubReaderPositionIdentity(
                readerScope,
                book.id,
                book.fileId,
                File(downloaded.locator)
            )
            suspend fun savePosition(
                identity: EpubReaderPosition,
                sessionId: String,
                pageIndex: Int,
                progressPercent: Float,
                updatedAtMillis: Long
            ) {
                val lease = positionStore.claimWriter(identity, sessionId)
                assertTrue(
                    positionStore.saveOwned(
                        lease,
                        sequence = 1L,
                        position = identity.copy(
                            chapterIndex = 0,
                            pageIndex = pageIndex,
                            pageCount = 6,
                            updatedAtMillis = updatedAtMillis,
                            locatorJson = "{\"locations\":{\"progression\":0.3}}",
                            progressPercent = progressPercent
                        )
                    )
                )
            }
            savePosition(correctIdentity, "reader-correct", 2, 7.47f, 1_234L)
            savePosition(
                epubReaderPositionIdentity(
                    readerScope,
                    book.id,
                    "other-source-file",
                    correctIdentity.publicationFingerprint
                ),
                "reader-other-file",
                5,
                97f,
                4_000L
            )
            savePosition(
                epubReaderPositionIdentity(
                    readerScope.copy(
                        profileId = "other-profile",
                        accountScope = "local-profile:other-profile"
                    ),
                    book.id,
                    book.fileId,
                    correctIdentity.publicationFingerprint
                ),
                "reader-other-profile",
                4,
                88f,
                5_000L
            )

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
                webDavDownload = { _, _, _, _ -> error("reopened download must not request the network") },
                readerScopeResolver = { _, _ -> readerScope }
            )
            val reopenedBooks = LibrarySourceModuleSet(reopenedRepository).localBooks.loadLocalBooks()
            assertEquals(book.id, reopenedBooks.single().id)
            assertEquals(downloaded.locator, reopenedBooks.single().localPath)
            assertEquals(File(downloaded.locator).length(), reopenedBooks.single().offlineSizeBytes)
            val projectedBook = reopenedBooks.single()
            assertEquals(0, projectedBook.progressPageIndex)
            assertEquals(2, projectedBook.readerPageIndex)
            assertEquals(6, projectedBook.readerPageCount)
            assertEquals(7.47f, requireNotNull(projectedBook.progressPercent), 0.001f)
            assertEquals(1_234L, projectedBook.lastReadAtMillis)
            assertEquals(
                listOf(book.id),
                homeCurrentlyReadingBooks(
                    books = emptyList(),
                    providerShelves = HomeShelfData(),
                    downloadedLocalBooks = reopenedBooks,
                    usesLocalBooksAsHome = true
                ).map { it.id }
            )
            savePosition(correctIdentity, "reader-completed", 5, 100f, 6_000L)
            val completedBooks = LibrarySourceModuleSet(reopenedRepository).localBooks.loadLocalBooks()
            assertEquals(
                emptyList<BookSummary>(),
                homeCurrentlyReadingBooks(
                    books = emptyList(),
                    providerShelves = HomeShelfData(),
                    downloadedLocalBooks = completedBooks,
                    usesLocalBooksAsHome = true
                )
            )
            val readerBook = projectedBook.copy(
                progressPageIndex = 2,
                readerPageIndex = 7,
                readerPageCount = 24,
                readerLocatorJson = "{\"locations\":{\"progression\":0.3}}"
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
