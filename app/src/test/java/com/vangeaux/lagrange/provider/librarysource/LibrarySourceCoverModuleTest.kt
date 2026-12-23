package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.content.ContextWrapper
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.CoverCacheStore
import com.vangeaux.lagrange.DownloadRecord
import com.vangeaux.lagrange.DownloadStore
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.downloadedFilePassesIntegrity
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrarySourceCoverModuleTest {
    @Test
    fun `downloaded CB7 cover stays available from the local archive when offline`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-local-cb7-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val coverBytes = ByteArray(1024) { (it % 239).toByte() }
            val archiveFile = File(root, "book.cb7").apply { writeBytes(sevenZipArchive(coverBytes)) }
            val source = webDavSource("https://dav.example/library/")
            val book = BookSummary(
                libraryId = source.id,
                id = "cb7-offline",
                fileId = "${source.id}:file:book.cb7",
                title = "Downloaded CB7",
                filename = "book.cb7",
                format = "cb7",
                mediaKind = MediaKind.COMIC,
                localPath = archiveFile.absolutePath
            )
            val covers = LibrarySourceModuleSet(
                LibrarySourceRepository(context = context, sources = { listOf(source) }, authorization = { null })
            ).covers

            assertArrayEquals(coverBytes, covers.loadBookCover(book))
            assertNull(covers.loadHomeBannerCover(book))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `local SAF embedded cover loads through book and Home cover routes`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-local-saf-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val coverBytes = ByteArray(1024) { (it % 239).toByte() }
            val archiveFile = File(root, "book.cb7").apply { writeBytes(sevenZipArchive(coverBytes)) }
            val source = LibrarySource("local-source", "Local", LibrarySourceKind.LOCAL_FOLDER, "content://local/tree/root")
            val book = BookSummary(
                libraryId = source.id,
                id = "local-book",
                fileId = "${source.id}:file:Book/book.cb7",
                title = "Local book",
                filename = "book.cb7",
                format = "cb7",
                mediaKind = MediaKind.COMIC,
                localPath = "content://local/document/root/Book/book.cb7"
            )
            val covers = LibrarySourceModuleSet(
                LibrarySourceRepository(
                    context = context,
                    sources = { listOf(source) },
                    authorization = { null },
                    localCoverFileMaterializer = { locator, fileId, format ->
                        assertEquals(book.localPath, locator)
                        assertEquals(book.fileId, fileId)
                        assertEquals("cb7", format)
                        archiveFile
                    }
                )
            ).covers

            assertArrayEquals(coverBytes, covers.loadBookCover(book))
            assertArrayEquals(coverBytes, covers.loadHomeBannerCover(book))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `WebDAV catalog book reuses its validated local download for cover`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-downloaded-epub-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val coverBytes = ByteArray(2048) { (it % 251).toByte() }
            val downloadedFile = File(root, "downloaded-book.epub").apply { writeBytes(epubArchive(coverBytes)) }
            val source = webDavSource("https://dav.example/library/")
            val fileId = "${source.id}:file:book.epub"
            val book = BookSummary(
                libraryId = source.id,
                id = "downloaded-epub-1",
                fileId = fileId,
                title = "Downloaded EPUB",
                filename = "book.epub",
                format = "epub",
                mediaKind = MediaKind.EPUB
            )
            val storageScope = "cover-test-scope"
            val downloadStore = DownloadStore(File(root, "download-store").apply { mkdirs() })
            downloadStore.save(
                DownloadRecord(
                    serverUrl = LIBRARY_SOURCE_SERVER_URL,
                    storageScopeId = storageScope,
                    fileId = fileId,
                    bookId = book.id,
                    libraryId = source.id,
                    title = book.title,
                    filename = book.filename,
                    localPath = downloadedFile.absolutePath,
                    mediaKind = MediaKind.EPUB,
                    sizeBytes = downloadedFile.length()
                )
            )
            assertEquals(fileId, downloadStore.find(LIBRARY_SOURCE_SERVER_URL, fileId, storageScope)?.fileId)
            assertEquals(true, downloadedFilePassesIntegrity(book, downloadedFile))
            val localIdentity = "library-source-cover-v1\u0000local\u0000$fileId\u00000\u0000${downloadedFile.absolutePath}\u0000${downloadedFile.length()}\u0000${downloadedFile.lastModified()}"
            CoverCacheStore(context).save(LIBRARY_SOURCE_SERVER_URL, book.id, localIdentity, coverBytes)
            val covers = LibrarySourceModuleSet(
                LibrarySourceRepository(
                    context = context,
                    sources = { listOf(source) },
                    authorization = { null },
                    storageScopeId = { storageScope },
                    downloadStore = downloadStore
                )
            ).covers

            assertArrayEquals(coverBytes, covers.loadBookCover(book))
            assertNull(covers.loadHomeBannerCover(book))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `undownloaded WebDAV CB7 cover is extracted through bounded archive ranges`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-cb7-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val coverBytes = ByteArray(1024) { (it % 239).toByte() }
            val archiveBytes = sevenZipArchive(coverBytes)
            val ranges = mutableListOf<Pair<Long, Long>>()
            MockWebServer().use { server ->
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        val header = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                        val (start, end) = header.removePrefix("bytes=").split('-').map(String::toLong)
                        ranges += start to end
                        val last = minOf(end, archiveBytes.lastIndex.toLong())
                        val data = archiveBytes.copyOfRange(start.toInt(), (last + 1L).toInt())
                        return MockResponse()
                            .setResponseCode(206)
                            .addHeader("Content-Range", "bytes $start-$last/${archiveBytes.size}")
                            .addHeader("Content-Length", data.size)
                            .setBody(okio.Buffer().write(data))
                    }
                }
                server.start()
                val source = webDavSource(server.url("/dav/").toString())
                val book = BookSummary(
                    libraryId = source.id,
                    id = "cb7-1",
                    fileId = "${source.id}:file:book.cb7",
                    title = "Undownloaded CB7",
                    filename = "book.cb7",
                    format = "cb7",
                    mediaKind = MediaKind.COMIC,
                    downloadUrl = server.url("/dav/book.cb7").toString()
                )
                val covers = LibrarySourceModuleSet(
                    LibrarySourceRepository(context = context, sources = { listOf(source) }, authorization = { null })
                ).covers

                assertArrayEquals(coverBytes, covers.loadBookCover(book))
                assertEquals(true, ranges.isNotEmpty())
                assertEquals(true, ranges.sumOf { (start, end) -> end - start + 1L } < archiveBytes.size.toLong())
                assertEquals(ranges.size, server.requestCount)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `undownloaded WebDAV EPUB cover is extracted only through bounded ranges`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-epub-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            val coverBytes = ByteArray(2048) { (it % 251).toByte() }
            val archiveBytes = epubArchive(coverBytes)
            val ranges = mutableListOf<Pair<Long, Long>>()
            MockWebServer().use { server ->
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        val header = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                        val (start, end) = header.removePrefix("bytes=").split('-').map(String::toLong)
                        ranges += start to end
                        val last = minOf(end, archiveBytes.lastIndex.toLong())
                        val data = archiveBytes.copyOfRange(start.toInt(), (last + 1L).toInt())
                        return MockResponse()
                            .setResponseCode(206)
                            .addHeader("Content-Range", "bytes $start-$last/${archiveBytes.size}")
                            .addHeader("Content-Length", data.size)
                            .setBody(okio.Buffer().write(data))
                    }
                }
                server.start()
                val source = webDavSource(server.url("/dav/").toString())
                val book = BookSummary(
                    libraryId = source.id,
                    id = "epub-1",
                    fileId = "${source.id}:file:book.epub",
                    title = "Undownloaded EPUB",
                    filename = "book.epub",
                    format = "epub",
                    mediaKind = MediaKind.EPUB,
                    downloadUrl = server.url("/dav/book.epub").toString()
                )
                val covers = LibrarySourceModuleSet(
                    LibrarySourceRepository(context = context, sources = { listOf(source) }, authorization = { null })
                ).covers

                assertArrayEquals(coverBytes, covers.loadBookCover(book))
                assertEquals(true, ranges.isNotEmpty())
                assertEquals(true, ranges.all { (start, end) -> start >= 0L && end - start + 1L <= 1024L * 1024L })
                assertEquals(true, ranges.sumOf { (start, end) -> end - start + 1L } < archiveBytes.size.toLong())
                assertArrayEquals(coverBytes, covers.loadHomeBannerCover(book))
                assertArrayEquals(coverBytes, covers.loadBookCover(book))
                assertEquals(ranges.size, server.requestCount)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `catalog cover image uses the source scoped WebDAV range and local cache`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-catalog-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            MockWebServer().use { server ->
                val coverBytes = byteArrayOf(7, 8, 9)
                server.enqueue(
                    MockResponse()
                        .setResponseCode(206)
                        .addHeader("Content-Range", "bytes 0-2/3")
                        .addHeader("Content-Length", "3")
                        .setBody(okio.Buffer().write(coverBytes))
                )
                server.start()
                val source = webDavSource(server.url("/dav/").toString())
                val url = server.url("/dav/cover.jpg").toString()
                val covers = LibrarySourceModuleSet(
                    LibrarySourceRepository(context = context, sources = { listOf(source) }, authorization = { null })
                ).covers

                assertArrayEquals(coverBytes, covers.loadCatalogImage(url))
                val request = server.takeRequest(1, TimeUnit.SECONDS)
                    ?: throw AssertionError("Expected one catalog-image range request.")
                assertEquals("bytes=0-1048575", request.getHeader("Range"))
                assertArrayEquals(coverBytes, covers.loadCatalogImage(url))
                assertEquals(1, server.requestCount)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `WebDAV sidecar cover is range loaded and reused from local cache`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            MockWebServer().use { server ->
                val coverBytes = byteArrayOf(11, 22, 33, 44)
                server.enqueue(
                    MockResponse()
                        .setResponseCode(206)
                        .addHeader("Content-Range", "bytes 0-3/4")
                        .addHeader("Content-Length", "4")
                        .setBody(okio.Buffer().write(coverBytes))
                )
                server.start()
                val source = webDavSource(server.url("/dav/").toString())
                val book = BookSummary(
                    libraryId = source.id,
                    id = "book-1",
                    fileId = "${source.id}:file:book.pdf",
                    title = "PDF with a sidecar",
                    filename = "book.pdf",
                    format = "pdf",
                    mediaKind = MediaKind.PDF,
                    downloadUrl = server.url("/dav/book.pdf").toString(),
                    coverUrl = server.url("/dav/book.jpg").toString()
                )
                val covers = LibrarySourceModuleSet(
                    LibrarySourceRepository(context = context, sources = { listOf(source) }, authorization = { null })
                ).covers

                val first = covers.loadBookCover(book)
                assertArrayEquals(coverBytes, first)
                val request = server.takeRequest(1, TimeUnit.SECONDS)
                    ?: throw AssertionError("Expected one sidecar range request.")
                assertEquals("bytes=0-1048575", request.getHeader("Range"))

                assertArrayEquals(coverBytes, covers.loadBookCover(book))
                assertEquals(1, server.requestCount)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `WebDAV PDF without a sidecar does not request the complete book`() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory(
            File(System.getenv("TMPDIR") ?: ".").toPath(),
            "library-source-pdf-cover-"
        ).toFile()
        try {
            val context = TestContext(File(root, "files").apply { mkdirs() }, File(root, "cache").apply { mkdirs() })
            MockWebServer().use { server ->
                server.start()
                val source = webDavSource(server.url("/dav/").toString())
                val book = BookSummary(
                    libraryId = source.id,
                    id = "pdf-1",
                    fileId = "${source.id}:file:book.pdf",
                    title = "PDF without a sidecar",
                    filename = "book.pdf",
                    format = "pdf",
                    mediaKind = MediaKind.PDF,
                    downloadUrl = server.url("/dav/book.pdf").toString()
                )
                val covers = LibrarySourceModuleSet(
                    LibrarySourceRepository(context = context, sources = { listOf(source) }, authorization = { null })
                ).covers

                assertNull(covers.loadBookCover(book))
                assertEquals(0, server.requestCount)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun webDavSource(root: String) = LibrarySource(
        id = "source-webdav",
        name = "WebDAV",
        kind = LibrarySourceKind.WEBDAV,
        root = root
    )

    private class TestContext(private val files: File, private val cache: File) : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = files
        override fun getCacheDir(): File = cache
    }

    private fun epubArchive(coverBytes: ByteArray): ByteArray = ByteArrayOutputStream().use { output ->
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write("<container><rootfiles><rootfile full-path=\"OPS/package.opf\"/></rootfiles></container>".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OPS/package.opf"))
            zip.write(
                ("<package><manifest><item id=\"cover-image\" href=\"images/cover.png\" " +
                    "media-type=\"image/png\" properties=\"cover-image\"/></manifest></package>").toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OPS/images/cover.png"))
            zip.write(coverBytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OPS/unrelated.bin"))
            zip.write(ByteArray(512 * 1024).also { Random(42L).nextBytes(it) })
            zip.closeEntry()
        }
        output.toByteArray()
    }

    private fun sevenZipArchive(coverBytes: ByteArray): ByteArray {
        val file = java.nio.file.Files.createTempFile("library-source-cover", ".7z").toFile()
        try {
            SevenZOutputFile(file).use { zip ->
                listOf(
                    "pages/1.jpg" to coverBytes,
                    "pages/2.png" to ByteArray(256 * 1024).also { Random(17L).nextBytes(it) }
                ).forEach { (name, bytes) ->
                    zip.putArchiveEntry(SevenZArchiveEntry().apply { this.name = name })
                    zip.write(bytes)
                    zip.closeArchiveEntry()
                }
            }
            return file.readBytes()
        } finally {
            file.delete()
        }
    }
}
