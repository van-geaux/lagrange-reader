package com.vangeaux.lagrange.provider.kavita

import android.content.Context
import android.content.ContextWrapper
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.DownloadRecord
import com.vangeaux.lagrange.DownloadStore
import com.vangeaux.lagrange.DownloadedBookFile
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.UserFacingReason
import com.vangeaux.lagrange.core.DownloadModule
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class KavitaReaderFileStateTest {
    @Test
    fun `online reader reuses a completed local PDF without a server request`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val serverUrl = server.url("/mount/").toString().trimEnd('/')
            val localFile = Files.createTempFile("kavita-reader-local", ".pdf").toFile()
            val store = newStore()
            store.save(
                DownloadRecord(
                    serverUrl = serverUrl,
                    storageScopeId = TEST_SCOPE,
                    fileId = "99",
                    bookId = "chapter:42",
                    title = "A PDF",
                    localPath = localFile.absolutePath,
                    mediaKind = MediaKind.PDF
                )
            )
            val download = FakeDownloadModule(Files.createTempFile("unused", ".pdf").toFile())
            val module = readerModule(serverUrl, store, download)

            val state = module.buildReaderState(pdfBook().copy(progressPageIndex = 5), localOnly = false)

            assertEquals(localFile.absolutePath, state.localFile?.absolutePath)
            assertNull(state.streamUrl)
            assertEquals(localFile.absolutePath, state.book.localPath)
            assertEquals(5, state.readerPageIndex)
            assertTrue(state.serverProgressAuthoritative)
            assertEquals(0, server.requestCount)
            assertEquals(0, download.downloadCalls)
        }
    }

    @Test
    fun `online PDF without a local copy downloads through the module and returns a local file`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"seriesFormat":"PDF","pages":12}"""))
            server.start()
            val serverUrl = server.url("/mount/").toString().trimEnd('/')
            val downloadedFile = Files.createTempFile("kavita-reader-downloaded", ".pdf").toFile()
            val download = FakeDownloadModule(downloadedFile)
            val module = readerModule(serverUrl, newStore(), download)

            val state = module.buildReaderState(pdfBook().copy(progressPageIndex = 3), localOnly = false)

            assertSame(downloadedFile, state.localFile)
            assertNull(state.streamUrl)
            assertEquals(downloadedFile.absolutePath, state.book.localPath)
            assertEquals(3, state.readerPageIndex)
            assertTrue(state.serverProgressAuthoritative)
            assertEquals(1, download.downloadCalls)
            val request = server.takeRequest()
            assertEquals("/mount/api/Reader/chapter-info?chapterId=42&includeDimensions=false", request.path)
            assertEquals("Bearer test-token", request.getHeader("Authorization"))
        }
    }

    @Test
    fun `offline reader with no local PDF fails without a server request or download`() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val serverUrl = server.url("/mount/").toString().trimEnd('/')
            val download = FakeDownloadModule(Files.createTempFile("unused-offline", ".pdf").toFile())
            val module = readerModule(serverUrl, newStore(), download)

            val error = runCatching { module.buildReaderState(pdfBook(), localOnly = true) }.exceptionOrNull()

            assertTrue(error is UserFacingException)
            assertEquals(UserFacingReason.LOCAL_READER_UNAVAILABLE, (error as UserFacingException).reason)
            assertEquals(0, server.requestCount)
            assertEquals(0, download.downloadCalls)
        }
    }

    private fun readerModule(serverUrl: String, store: DownloadStore, download: FakeDownloadModule) =
        KavitaReaderModuleImpl(
            auth = FakeKavitaAuth(serverUrl),
            context = TestContext(Files.createTempDirectory("kavita-reader-context").toFile()),
            downloadStoreOverride = store,
            downloadModuleOverride = download
        )

    private fun newStore(): DownloadStore =
        DownloadStore(Files.createTempDirectory("kavita-reader-store").toFile()) { TEST_SCOPE }

    private fun pdfBook() = BookSummary(
        libraryId = "7",
        id = "chapter:42",
        fileId = "99",
        title = "A PDF",
        format = "PDF",
        mediaKind = MediaKind.PDF
    )

    private class TestContext(root: File) : ContextWrapper(null) {
        private val root = root
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = root
    }

    private class FakeKavitaAuth(private val url: String) : KavitaAuthModule {
        override fun serverUrl(): String = url
        override suspend fun checkServer(serverUrl: String) = error("Not used in reader test")
        override suspend fun authenticate(serverUrl: String, username: String, password: String) = error("Not used in reader test")
        override suspend fun sessionState(serverUrl: String) = error("Not used in reader test")
        override suspend fun clearSession() = Unit
        override suspend fun saveCurrentProfileSession() = Unit
        override suspend fun restoreCurrentProfileSession() = false
        override fun requestHeaders() = mapOf("Authorization" to "Bearer test-token")
        override fun localizedMessage(messageRes: Int, fallback: String, vararg formatArgs: Any) = fallback
    }

    private class FakeDownloadModule(private val file: File) : DownloadModule {
        var downloadCalls = 0
            private set

        override val handlesDownloadsDirectly = true
        override suspend fun downloadBook(
            book: BookSummary,
            storageScopeId: String?,
            onProgress: (Float?) -> Unit
        ): DownloadedBookFile {
            downloadCalls++
            return DownloadedBookFile(file.absolutePath, file)
        }

        override suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary> = emptyList()
        override suspend fun deleteLocalCopy(book: BookSummary) = Unit
        override suspend fun deleteLocalCopies(book: BookSummary): Set<String> = emptySet()
    }

    companion object {
        private const val TEST_SCOPE = "kavita-test-scope"
    }
}
