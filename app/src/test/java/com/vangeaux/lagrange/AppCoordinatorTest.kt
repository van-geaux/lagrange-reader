package com.vangeaux.lagrange

import com.vangeaux.lagrange.core.HomeShelfModule
import com.vangeaux.lagrange.core.ActiveReaderSession
import com.vangeaux.lagrange.core.BookCatalogModule
import com.vangeaux.lagrange.core.SeriesCatalogModule
import com.vangeaux.lagrange.core.ProviderSessionModule
import com.vangeaux.lagrange.core.ReaderLifecycleModule
import com.vangeaux.lagrange.core.ReadingProgressModule
import com.vangeaux.lagrange.core.ReaderModule
import com.vangeaux.lagrange.provider.resolveProviderHomeShelfModule
import com.vangeaux.lagrange.provider.grimmory.GrimmoryRepository
import com.vangeaux.lagrange.provider.audiobookshelf.AudiobookshelfRepository
import com.vangeaux.lagrange.provider.librarysource.LIBRARY_SOURCES_ROOT_TARGET
import com.vangeaux.lagrange.provider.kavita.KavitaRepository
import com.vangeaux.lagrange.provider.komga.KomgaRepository

import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppCoordinatorTest {
    private val serverUrl = "https://books.example.test"
    private val library = LibrarySummary(id = "lib-1", name = "Main")
    private val book = BookSummary(
        libraryId = library.id,
        id = "book-1",
        fileId = "file-1",
        title = "Sample Book",
        mediaKind = MediaKind.EPUB
    )

    private class RecordingBookCatalogModule(
        private val pagesByLibrary: Map<String, LibraryBooksPage>,
        private val searchAvailable: Boolean = true,
        private val completeLibraryBooks: List<BookSummary>? = null,
        private val completeLibraryBooksError: Throwable? = null,
        override val loadsCompleteLibraryOnBrowseOpen: Boolean = false
    ) : BookCatalogModule {
        override suspend fun isSearchAvailable(): Boolean = searchAvailable
        val refreshedLibraryIds = mutableListOf<String>()

        override suspend fun loadBooks(libraryId: String): List<BookSummary> =
            pagesByLibrary[libraryId]?.items.orEmpty()

        override suspend fun loadCompleteLibraryBooks(libraryId: String): List<BookSummary>? {
            completeLibraryBooksError?.let { throw it }
            return completeLibraryBooks
        }

        override suspend fun loadBooksPage(
            libraryId: String,
            page: Int,
            filter: BookBrowseFilter
        ): LibraryBooksPage = pagesByLibrary[libraryId]?.copy(page = page) ?: LibraryBooksPage(page = page)

        override suspend fun loadRecentBooksPage(
            libraryId: String,
            section: HomeSection,
            page: Int
        ): LibraryBooksPage = pagesByLibrary[libraryId]?.copy(page = page) ?: LibraryBooksPage(page = page)

        override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? = null

        override suspend fun refreshLibraryCatalog(
            libraryId: String,
            firstPage: LibraryBooksPage?
        ): LibraryBooksPage {
            refreshedLibraryIds += libraryId
            return pagesByLibrary[libraryId]?.copy(isComplete = true)
                ?: firstPage?.copy(isComplete = true)
                ?: LibraryBooksPage(isComplete = true)
        }

        override suspend fun searchBooks(query: String): List<BookSummary> = emptyList()
    }

    @Test
    fun `login provider follows matching configured server profile`() {
        assertEquals(
            PROVIDER_KOMGA,
            providerIdForLogin(
                "https://komga.example.test/",
                listOf(
                    ServerProfile(
                        id = "https://komga.example.test",
                        serverUrl = "https://komga.example.test",
                        providerId = PROVIDER_KOMGA
                    )
                )
            )
        )
    }

    @Test
    fun `exact OPDS feed profile wins over normalized server matches`() {
        val feedUrl = "https://books.example.test/opds?feed=fiction"
        val profiles = listOf(
            ServerProfile(
                id = "bookorbit",
                serverUrl = "https://books.example.test/opds?feed=general",
                providerId = PROVIDER_BOOKORBIT
            ),
            ServerProfile(
                id = "opds-fiction",
                serverUrl = feedUrl,
                providerId = PROVIDER_OPDS
            )
        )

        assertEquals(PROVIDER_OPDS, providerIdForLogin(feedUrl, profiles))
    }

    @Test
    fun `library search availability follows provider catalog capability`() = runTest {
        val module = RecordingBookCatalogModule(emptyMap(), searchAvailable = false)
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        assertFalse(coordinator.librarySearchAvailable())
    }

    @Test
    fun `complete library load replaces the partial browse catalog and marks full totals`() = runTest {
        val secondBook = book.copy(id = "book-2", fileId = "file-2", title = "Second Book")
        val module = RecordingBookCatalogModule(
            pagesByLibrary = emptyMap(),
            completeLibraryBooks = listOf(book, secondBook),
            loadsCompleteLibraryOnBrowseOpen = true
        )
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(serverUrl = serverUrl),
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                booksTotal = 1,
                booksPage = 0,
                booksPageSize = 1,
                hasLoadedCatalogPage = true,
                isCatalogComplete = false
            )
        )

        assertTrue(coordinator.loadsCompleteLibraryOnBrowseOpen())
        coordinator.loadCompleteLibraryOnBrowseOpen()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(book.id, secondBook.id), state.books.map { it.id })
        assertEquals(2, state.booksTotal)
        assertEquals(2, state.booksPageSize)
        assertTrue(state.isCatalogComplete)
        assertFalse(state.isCatalogSyncing)
    }

    @Test
    fun `failed complete library load retains partial books and exposes an error`() = runTest {
        val module = RecordingBookCatalogModule(
            pagesByLibrary = emptyMap(),
            completeLibraryBooksError = IOException("catalog request failed"),
            loadsCompleteLibraryOnBrowseOpen = true
        )
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(serverUrl = serverUrl),
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                booksTotal = 1,
                isCatalogComplete = false
            )
        )

        coordinator.loadCompleteLibraryOnBrowseOpen()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(book.id), state.books.map { it.id })
        assertFalse(state.isCatalogComplete)
        assertFalse(state.isCatalogSyncing)
        assertTrue(state.message.orEmpty().isNotBlank())
    }

    @Test
    fun `series detail request keeps its library scope`() = runTest {
        var requestedLibraryId: String? = null
        val detail = SeriesDetailInfo(id = "series-1", name = "Saga", bookCount = 1, readCount = 0)
        val seriesModule = object : SeriesCatalogModule {
            override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int) =
                SeriesCatalogPage()

            override suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo? =
                error("The coordinator should use the library-scoped overload.")

            override suspend fun loadSeriesDetail(seriesId: String, libraryId: String?): SeriesDetailInfo? {
                requestedLibraryId = libraryId
                return detail
            }
        }
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(testScheduler),
            seriesCatalogModuleResolver = { seriesModule }
        )

        val result = coordinator.loadSeriesDetail("series-1", "lib-1")

        assertSame(detail, result)
        assertEquals("lib-1", requestedLibraryId)
    }

    @Test
    fun `interrupted download record preserves physical filename`() {
        val record = interruptedDownloadRecord(
            DownloadAttempt(
                serverUrl = serverUrl,
                fileId = "file-2",
                bookId = "book-1",
                title = "Sample Book",
                filename = "Chapter 02.mp3",
                targetPath = "/downloads/chapter-02.mp3",
                mediaKind = MediaKind.AUDIO
            )
        )

        assertEquals("Chapter 02.mp3", record.filename)
    }

    @Test
    fun `reconciled download filename comes from matching detail file`() {
        val titleOnlyBook = book.copy(fileId = "file-2", filename = null)
        val detail = BookDetailInfo(
            book = titleOnlyBook,
            availableFiles = listOf(
                BookFileOption(
                    book = titleOnlyBook,
                    filename = "Chapter 02.mp3"
                )
            )
        )

        assertEquals(
            "Chapter 02.mp3",
            recoveredDownloadFilename(titleOnlyBook, "file-2", detail)
        )
        assertNull(recoveredDownloadFilename(titleOnlyBook, "file-1", detail))
    }

    @Test
    fun `full audio player overlays current browser screen and dismisses without navigation`() = runTest {
        val audiobook = book.copy(
            id = "audio-1",
            fileId = "audio-file-1",
            title = "Sample Audiobook",
            mediaKind = MediaKind.AUDIO
        )
        val repository = FakeBookOrbitDataSource(
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book, audiobook)
            ),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book, audiobook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()
        val origin = coordinator.screen.value

        coordinator.openAudioPlayer(audiobook)

        assertEquals(origin, coordinator.screen.value)
        assertEquals(audiobook, coordinator.fullAudioPlayerBook.value)

        coordinator.closeAudioPlayer()

        assertEquals(origin, coordinator.screen.value)
        assertNull(coordinator.fullAudioPlayerBook.value)
    }

    @Test
    fun `disabling full player on start keeps direct and continue audiobook starts compact`() = runTest {
        val audiobook = book.copy(
            id = "audio-compact-start",
            fileId = "audio-file-compact-start",
            title = "Compact-start audiobook",
            mediaKind = MediaKind.AUDIO
        )
        fun coordinator() = AppCoordinator(
            FakeBookOrbitDataSource(
                buildReaderResult = ReaderState(
                    book = audiobook,
                    streamUrl = "$serverUrl/audio"
                )
            ),
            StandardTestDispatcher(testScheduler)
        ).also { it.setAudioPlaybackOpener { _, _ -> true } }

        val directCoordinator = coordinator()
        directCoordinator.openBook(audiobook, openFullAudioPlayerOnStart = false)
        advanceUntilIdle()
        assertNull(directCoordinator.fullAudioPlayerBook.value)

        val continueCoordinator = coordinator()
        continueCoordinator.continueBook(audiobook, openFullAudioPlayerOnStart = false)
        advanceUntilIdle()
        assertNull(continueCoordinator.fullAudioPlayerBook.value)
    }

    @Test
    fun `opening grouped audiobook passes complete selected format to playback`() = runTest {
        val selectedBook = book.copy(
            id = "audio-1",
            fileId = "mp3-2",
            title = "Sample Audiobook",
            format = "mp3",
            mediaKind = MediaKind.AUDIO,
            streamUrl = "$serverUrl/api/v1/books/files/mp3-2/serve"
        )
        fun option(fileId: String, format: String, filename: String, groupingPath: String) = BookFileOption(
            book = selectedBook.copy(
                fileId = fileId,
                format = format,
                streamUrl = "$serverUrl/api/v1/books/files/$fileId/serve"
            ),
            filename = filename,
            durationMs = 100_000L,
            role = "content",
            groupingPath = groupingPath
        )
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(
                book = selectedBook,
                durationSeconds = 801L,
                availableFiles = listOf(
                    option("mp3-1", "mp3", "Chapter 01.mp3", "books/sample/CD 1"),
                    option("mp3-2", "mp3", "Chapter 02.mp3", "books/sample/CD 1"),
                    option("mp3-3", "mp3", "Chapter 01.mp3", "books/sample/CD 2"),
                    option("m4b", "m4b", "Sample Audiobook.m4b", "books/sample")
                )
            ),
            buildReaderResult = ReaderState(book = selectedBook, streamUrl = selectedBook.streamUrl)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        var openedState: ReaderState? = null
        coordinator.setAudioPlaybackOpener { state, _ ->
            openedState = state
            true
        }

        coordinator.openBook(selectedBook)
        advanceUntilIdle()

        assertEquals(listOf("mp3-1", "mp3-2", "mp3-3"), openedState?.audioFiles?.map { it.fileId })
        assertEquals(801_000L, openedState?.audioTotalDurationMs)
    }

    @Test
    fun `Grimmory audiobook open is routed to its selected file opener`() = runTest {
        val streamUrl = "$serverUrl/api/v1/audiobooks/book-audio/stream?bookType=AUDIOBOOK"
        val selectedBook = book.copy(
            id = "book-audio",
            fileId = "m4b-file",
            title = "Sample Audio",
            format = "M4B",
            mediaKind = MediaKind.AUDIO,
            streamUrl = streamUrl
        )
        val selectedFile = BookFileOption(
            book = selectedBook,
            filename = "Sample Audio.m4b",
            durationMs = 120_000L,
            role = "content"
        )
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = selectedBook, availableFiles = listOf(selectedFile)),
            buildReaderResult = ReaderState(book = selectedBook, streamUrl = streamUrl)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        var openedState: ReaderState? = null
        val opener = audioPlaybackOpenerForRepositoryType(GrimmoryRepository::class.java) { state, _ ->
            openedState = state
            true
        }

        coordinator.setAudioPlaybackOpener(requireNotNull(opener))
        coordinator.openBook(selectedBook)
        advanceUntilIdle()

        assertEquals("m4b-file", openedState?.book?.fileId)
        assertEquals("M4B", openedState?.book?.format)
        assertEquals(streamUrl, openedState?.streamUrl)
        assertNotNull(audioPlaybackOpenerForRepositoryType(BookOrbitRepository::class.java) { _, _ -> true })
        assertNotNull(audioPlaybackOpenerForRepositoryType(AudiobookshelfRepository::class.java) { _, _ -> true })
        assertNull(audioPlaybackOpenerForRepositoryType(KomgaRepository::class.java) { _, _ -> true })
        assertNull(audioPlaybackOpenerForRepositoryType(KavitaRepository::class.java) { _, _ -> true })

    }

    @Test
    fun `Audiobookshelf selected M4B reaches the coordinator playback opener`() = runTest {
        val streamUrl = "https://audiobooks.example.test/api/items/item-1/file/audio-1"
        val selectedBook = book.copy(
            id = "item-1",
            fileId = "audio-1",
            title = "Selected Audiobook",
            format = "m4b",
            mediaKind = MediaKind.AUDIO,
            streamUrl = streamUrl
        )
        val selectedFile = BookFileOption(
            book = selectedBook,
            filename = "Selected Audiobook.m4b",
            durationMs = 120_000L,
            role = "content"
        )
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(
                book = selectedBook,
                durationSeconds = 120L,
                availableFiles = listOf(selectedFile)
            ),
            buildReaderResult = ReaderState(book = selectedBook, streamUrl = streamUrl)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        var openedState: ReaderState? = null
        val opener = audioPlaybackOpenerForRepositoryType(AudiobookshelfRepository::class.java) { state, _ ->
            openedState = state
            true
        }

        coordinator.setAudioPlaybackOpener(requireNotNull(opener))
        coordinator.openBook(selectedBook)
        advanceUntilIdle()

        assertEquals("audio-1", openedState?.book?.fileId)
        assertEquals("m4b", openedState?.book?.format)
        assertEquals(streamUrl, openedState?.streamUrl)
        assertEquals(listOf("audio-1"), openedState?.audioFiles?.map { it.fileId })
        assertEquals(120_000L, openedState?.audioTotalDurationMs)
        assertEquals(selectedBook, coordinator.fullAudioPlayerBook.value)
    }

    @Test
    fun `cached grouped audiobook passes complete local-capable playlist to playback`() = runTest {
        val selectedBook = book.copy(
            id = "audio-1",
            fileId = "mp3-2",
            title = "Downloaded Audiobook",
            format = "mp3",
            mediaKind = MediaKind.AUDIO
        )
        fun option(fileId: String, filename: String) = BookFileOption(
            book = selectedBook.copy(
                fileId = fileId,
                streamUrl = "https://server.example.test/files/$fileId"
            ),
            filename = filename,
            durationMs = 100_000L,
            role = "content"
        )
        val detail = BookDetailInfo(
            book = selectedBook,
            durationSeconds = 200L,
            availableFiles = listOf(
                option("mp3-1", "Chapter 01.mp3"),
                option("mp3-2", "Chapter 02.mp3")
            )
        )
        val repository = FakeBookOrbitDataSource(
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(selectedBook),
                isOfflineSnapshot = true
            ),
            cachedBookDetailResult = detail,
            buildReaderResult = ReaderState(book = selectedBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        var openedState: ReaderState? = null
        coordinator.setAudioPlaybackOpener { state, _ ->
            openedState = state
            true
        }

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.openBook(selectedBook)
        advanceUntilIdle()

        assertEquals(listOf("mp3-1", "mp3-2"), openedState?.audioFiles?.map { it.fileId })
        assertTrue(openedState?.audioFiles?.all { it.book.streamUrl != null } == true)
        assertEquals(200_000L, openedState?.audioTotalDurationMs)
    }

    @Test
    fun `loadBrowser restores persisted interrupted download as failed metadata row`() = runTest {
        val interrupted = DownloadRecord(
            serverUrl = serverUrl,
            fileId = "file-interrupted",
            bookId = "book-interrupted",
            title = "Interrupted Book",
            localPath = "/tmp/interrupted.epub",
            mediaKind = MediaKind.EPUB,
            status = DownloadRecordStatus.INTERRUPTED
        )
        val repository = FakeBookOrbitDataSource(
            interruptedDownloads = listOf(interrupted),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertTrue("file-interrupted" in state.failedDownloadFileIds)
        assertEquals("Interrupted Book", downloadTransferRows(state).single().book.title)
        assertEquals(DownloadRecordStatus.INTERRUPTED, state.downloadMetadataByFileId["file-interrupted"]?.status)
    }

    @Test
    fun `clearFailedDownload removes only the failed id and preserves active transfer state`() = runTest {
        val activeBook = book.copy(id = "book-active", fileId = "file-active", title = "Active Book")
        val repository = FakeBookOrbitDataSource(
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book, activeBook),
                downloadingFileIds = setOf("file-active"),
                downloadProgressByFileId = mapOf("file-active" to 0.4f),
                failedDownloadFileIds = setOf("file-1")
            ),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book, activeBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.clearFailedDownload(book)

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(setOf("file-active"), state.downloadingFileIds)
        assertEquals(mapOf("file-active" to 0.4f), state.downloadProgressByFileId)
        assertTrue(state.failedDownloadFileIds.isEmpty())
    }

    @Test
    fun `clearAllFailedDownloads removes failures without canceling active transfers`() = runTest {
        val activeBook = book.copy(id = "book-active", fileId = "file-active", title = "Active Book")
        val repository = FakeBookOrbitDataSource(
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book, activeBook),
                downloadingFileIds = setOf("file-active"),
                downloadProgressByFileId = mapOf("file-active" to 0.4f),
                failedDownloadFileIds = setOf("file-1")
            ),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book, activeBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.clearAllFailedDownloads()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(setOf("file-active"), state.downloadingFileIds)
        assertEquals(mapOf("file-active" to 0.4f), state.downloadProgressByFileId)
        assertTrue(state.failedDownloadFileIds.isEmpty())
    }

    @Test
    fun `download transfer rows include active and failed ids from catalog state`() {
        val activeBook = book.copy(
            id = "book-active",
            fileId = "file-active",
            title = "Active Book",
            filename = "Chapter 02.mp3"
        )
        val state = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(activeBook),
            homeBooks = listOf(book),
            downloadingFileIds = setOf("file-active"),
            downloadProgressByFileId = mapOf("file-active" to 0.4f),
            failedDownloadFileIds = setOf("file-1")
        )

        val rows = downloadTransferRows(state)

        assertEquals(listOf("file-1", "file-active"), rows.map { it.fileId })
        assertTrue(rows.first { it.fileId == "file-1" }.isFailed)
        assertTrue(rows.first { it.fileId == "file-active" }.isActive)
        assertEquals(0.4f, rows.first { it.fileId == "file-active" }.progress)
        assertEquals("Chapter 02.mp3", rows.first { it.fileId == "file-active" }.filename)
    }

    @Test
    fun `download transfer rows provide fallback identity for unknown files`() {
        val state = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = emptyList(),
            failedDownloadFileIds = setOf("unknown-file")
        )

        val rows = downloadTransferRows(state)

        assertEquals(1, rows.size)
        assertEquals("unknown-file", rows.single().fileId)
        assertEquals("File unknown-file", rows.single().book.title)
    }

    @Test
    fun `active download count includes only active transfer rows`() {
        val active = DownloadTransferRow(book, "file-1", isActive = true, isFailed = false, progress = 0.5f)
        val secondActive = DownloadTransferRow(
            book.copy(id = "book-2", fileId = "file-2"),
            "file-2",
            isActive = true,
            isFailed = false,
            progress = null
        )
        val failed = DownloadTransferRow(book, "file-3", isActive = false, isFailed = true, progress = null)

        assertEquals(0, activeDownloadCount(emptyList()))
        assertEquals(1, activeDownloadCount(listOf(active)))
        assertEquals(2, activeDownloadCount(listOf(active, secondActive, failed)))
    }

    @Test
    fun `in process scheduler executes downloads one at a time in submission order`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(downloadGate = gate)
        val scheduler = InProcessDownloadScheduler(repository)
        val first = book.copy(fileId = "file-1", filename = "Chapter 01.mp3")
        val second = book.copy(fileId = "file-2", filename = "Chapter 02.mp3")
        val outcomes = mutableListOf<String>()

        scheduler.start(
            scope = this,
            serverUrl = serverUrl,
            book = first,
            fileId = requireNotNull(first.fileId),
            cellularConsentGranted = true,
            onProgress = {},
            onOutcome = { outcomes += "file-1" }
        )
        scheduler.start(
            scope = this,
            serverUrl = serverUrl,
            book = second,
            fileId = requireNotNull(second.fileId),
            cellularConsentGranted = true,
            onProgress = {},
            onOutcome = { outcomes += "file-2" }
        )

        runCurrent()
        assertEquals(listOf("file-1"), repository.downloadedBooks.map { it.fileId })

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("file-1", "file-2"), repository.downloadedBooks.map { it.fileId })
        assertEquals(listOf("file-1", "file-2"), outcomes)
    }

    @Test
    fun `physical transfer gate serializes legacy workers`() = runTest {
        val gate = DownloadTransferGate()
        var active = 0
        var maximum = 0

        coroutineScope {
            repeat(50) {
                launch {
                    gate.withPermit {
                        active += 1
                        maximum = maxOf(maximum, active)
                        yield()
                        active -= 1
                    }
                }
            }
        }

        assertEquals(1, maximum)
    }

    @Test
    fun `in process scheduler keeps a 199 file batch serialized`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl, downloadGate = gate)
        val scheduler = InProcessDownloadScheduler(repository)
        val books = (1..199).map { index ->
            BookSummary("library", "book-1", "file-$index", "Part $index", mediaKind = MediaKind.AUDIO)
        }

        scheduler.startBatch(
            scope = this,
            serverUrl = serverUrl,
            downloads = books.map { ScheduledDownload(it, requireNotNull(it.fileId)) },
            cellularConsentGranted = true,
            onProgress = { _, _ -> },
            onOutcome = { _, _ -> }
        )

        runCurrent()
        assertEquals(listOf("file-1"), repository.downloadedBooks.map { it.fileId })
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals((1..199).map { "file-$it" }, repository.downloadedBooks.map { it.fileId })
        assertEquals(1, repository.maxConcurrentDownloads)
    }

    @Test
    fun `failed file does not block the next queued sibling`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            downloadErrorsByFileId = mapOf("file-1" to IllegalStateException("broken part"))
        )
        val scheduler = InProcessDownloadScheduler(repository)
        val outcomes = mutableListOf<Pair<String, DownloadOutcome>>()
        val books = (1..2).map { index ->
            BookSummary("library", "book-1", "file-$index", "Part $index", mediaKind = MediaKind.AUDIO)
        }

        scheduler.startBatch(
            scope = this,
            serverUrl = serverUrl,
            downloads = books.map { ScheduledDownload(it, requireNotNull(it.fileId)) },
            cellularConsentGranted = true,
            onProgress = { _, _ -> },
            onOutcome = { fileId, outcome -> outcomes += fileId to outcome }
        )
        advanceUntilIdle()

        assertEquals(listOf("file-1", "file-2"), repository.downloadedBooks.map { it.fileId })
        assertTrue(outcomes[0].second is DownloadOutcome.Failed)
        assertTrue(outcomes[1].second is DownloadOutcome.Success)
    }

    @Test
    fun `retrying a failed audio file does not enqueue its whole multipart group`() = runTest {
        val first = book.copy(fileId = "file-1", mediaKind = MediaKind.AUDIO)
        val second = book.copy(fileId = "file-2", mediaKind = MediaKind.AUDIO)
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            audiobookDownloadFilesResult = listOf(first, second)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(first),
                failedDownloadFileIds = setOf("file-1"),
                downloadBooksByFileId = mapOf("file-1" to first)
            )
        )

        coordinator.downloadBook(first)
        advanceUntilIdle()

        assertEquals(listOf("file-1"), repository.downloadedBooks.map { it.fileId })
    }

    @Test
    fun `single file download does not enqueue its whole multipart group`() = runTest {
        val first = book.copy(fileId = "file-1", mediaKind = MediaKind.AUDIO)
        val second = book.copy(fileId = "file-2", mediaKind = MediaKind.AUDIO)
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            audiobookDownloadFilesResult = listOf(first, second)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.downloadSingleFile(first)
        advanceUntilIdle()

        assertEquals(listOf("file-1"), repository.downloadedBooks.map { it.fileId })
    }

    @Test
    fun `canceled file does not block the next queued sibling`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl, downloadGate = gate)
        val scheduler = InProcessDownloadScheduler(repository)
        val outcomes = mutableListOf<Pair<String, DownloadOutcome>>()
        val books = (1..2).map { index ->
            BookSummary("library", "book-1", "file-$index", "Part $index", mediaKind = MediaKind.AUDIO)
        }
        scheduler.startBatch(
            scope = this,
            serverUrl = serverUrl,
            downloads = books.map { ScheduledDownload(it, requireNotNull(it.fileId)) },
            cellularConsentGranted = true,
            onProgress = { _, _ -> },
            onOutcome = { fileId, outcome -> outcomes += fileId to outcome }
        )

        runCurrent()
        scheduler.cancel(serverUrl, "file-1")
        runCurrent()
        assertEquals(listOf("file-1", "file-2"), repository.downloadedBooks.map { it.fileId })
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(outcomes[0].second is DownloadOutcome.Canceled)
        assertTrue(outcomes[1].second is DownloadOutcome.Success)
    }

    @Test
    fun `logical download refresh waits for the final sibling`() {
        val books = mapOf(
            "file-1" to BookSummary("library", "book-1", "file-1", "Part 1"),
            "file-2" to BookSummary("library", "book-1", "file-2", "Part 2"),
            "other" to BookSummary("library", "book-2", "other", "Other")
        )

        assertEquals(
            false,
            shouldRefreshAfterDownloadOutcome("book-1", setOf("file-2", "other"), books)
        )
        assertEquals(
            true,
            shouldRefreshAfterDownloadOutcome("book-1", setOf("other"), books)
        )
    }

    @Test
    fun `queued download batch projects active and waiting rows in one browser state`() {
        val first = BookSummary("library", "book-1", "file-1", "Part 1")
        val second = BookSummary("library", "book-1", "file-2", "Part 2")
        val state = BrowserState(
            serverUrl = serverUrl,
            libraries = emptyList(),
            selectedLibraryId = null,
            books = emptyList(),
            failedDownloadFileIds = setOf("file-1"),
            permissionDeniedDownloadFileIds = setOf("file-2"),
            downloadProgressByFileId = mapOf("file-1" to 0.4f)
        )

        val projected = state.withQueuedDownloads(
            listOf(ScheduledDownload(first, "file-1"), ScheduledDownload(second, "file-2"))
        )

        assertEquals(setOf("file-1"), projected.downloadingFileIds)
        assertEquals(setOf("file-2"), projected.queuedDownloadFileIds)
        assertEquals(mapOf("file-1" to first, "file-2" to second), projected.downloadBooksByFileId)
        assertTrue(projected.failedDownloadFileIds.isEmpty())
        assertTrue(projected.permissionDeniedDownloadFileIds.isEmpty())
        assertTrue(projected.downloadProgressByFileId.isEmpty())
    }

    @Test
    fun `queued batch preserves existing active file and queues every new file in order`() {
        val first = BookSummary("library", "book-1", "file-1", "Part 1")
        val second = BookSummary("library", "book-1", "file-2", "Part 2")
        val state = BrowserState(
            serverUrl = serverUrl,
            libraries = emptyList(),
            selectedLibraryId = null,
            books = emptyList(),
            downloadingFileIds = setOf("file-active")
        )

        val projected = state.withQueuedDownloads(
            listOf(ScheduledDownload(first, "file-1"), ScheduledDownload(second, "file-2"))
        )

        assertEquals(setOf("file-active"), projected.downloadingFileIds)
        assertEquals(listOf("file-1", "file-2"), projected.queuedDownloadFileIds.toList())
    }

    @Test
    fun `download transfer rows prefer restored attempt metadata over unknown active files`() {
        val state = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = emptyList(),
            downloadingFileIds = setOf("unknown-file"),
            downloadMetadataByFileId = mapOf(
                "unknown-file" to DownloadRecord(
                    serverUrl = serverUrl,
                    fileId = "unknown-file",
                    bookId = "restored-book",
                    title = "Restored title",
                    localPath = "/tmp/restored-book.epub",
                    mediaKind = MediaKind.EPUB
                )
            )
        )

        val rows = downloadTransferRows(state)

        assertEquals("Restored title", rows.single().book.title)
        assertEquals("restored-book", rows.single().book.id)
        assertTrue(rows.single().isActive)
    }

    @Test
    fun `download transfer rows prefer restored attempt metadata over a numeric catalog title`() {
        val catalogBook = book.copy(fileId = "file-1", title = "413921")
        val state = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(catalogBook),
            downloadingFileIds = setOf("file-1"),
            downloadMetadataByFileId = mapOf(
                "file-1" to DownloadRecord(
                    serverUrl = serverUrl,
                    fileId = "file-1",
                    bookId = "book-1",
                    title = "Original title",
                    localPath = "/tmp/original.epub",
                    mediaKind = MediaKind.EPUB
                )
            )
        )

        val rows = downloadTransferRows(state)

        assertEquals("Original title", rows.single().book.title)
    }

    @Test
    fun `bootstrap shows server setup when no server is saved`() = runTest {
        val repository = FakeBookOrbitDataSource(serverUrl = null)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()

        assertEquals(AppScreen.ServerSetup(), coordinator.screen.value)
    }

    @Test
    fun `bootstrap leaves platform loading before waiting for session validation`() = runTest {
        val sessionGate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(sessionStateGate = sessionGate)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        runCurrent()

        assertFalse(coordinator.screen.value is AppScreen.Loading)
        sessionGate.complete(Unit)
    }

    @Test
    fun `bootstrap restores provider session before offline session validation`() = runTest {
        val cached = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = emptyList()
        )
        var restored = false
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unavailable,
            cachedBrowserState = cached
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean = true

                    override suspend fun restoreCurrentProfileSession(): Boolean {
                        restored = true
                        return true
                    }
                }
            }
        )

        coordinator.bootstrap()
        advanceUntilIdle()

        assertTrue(restored)
        assertTrue(coordinator.screen.value is AppScreen.Browser)
        assertTrue((coordinator.screen.value as AppScreen.Browser).browserState.isOfflineSnapshot)
    }

    @Test
    fun `bootstrap does not expose cached account state when no profile session was restored`() = runTest {
        val cached = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(book)
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unavailable,
            cachedBrowserState = cached,
            restoreActiveReaderLocalOnlyResult = ReaderState(book)
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean = false
                    override suspend fun restoreCurrentProfileSession(): Boolean = false
                }
            }
        )

        coordinator.bootstrap()
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Login)
        assertEquals(0, repository.cachedBrowserStateCalls)
        assertTrue(repository.restoreActiveReaderCalls.isEmpty())

        coordinator.refreshLoginState()
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Login)
        assertEquals(0, repository.cachedBrowserStateCalls)
    }

    @Test
    fun `checkForAppUpdate exposes and dismisses the release notification`() = runTest {
        val update = ReleaseUpdate(
            versionName = "1.2.0",
            tagName = "v1.2.0",
            title = "Lagrange 1.2",
            notes = "Notes",
            htmlUrl = "https://github.com/van-geaux/lagrange-reader/releases/tag/v1.2.0"
        )
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(testScheduler),
            releaseChecker = { update }
        )

        coordinator.checkForAppUpdate()
        advanceUntilIdle()

        assertEquals(update, coordinator.releaseUpdate.value)
        coordinator.dismissReleaseUpdate()
        assertNull(coordinator.releaseUpdate.value)

        coordinator.checkForAppUpdate()
        advanceUntilIdle()

        assertNull(coordinator.releaseUpdate.value)
    }

    @Test
    fun `ignoreReleaseUpdate persists the ignored tag across a fresh coordinator instance`() = runTest {
        val update = ReleaseUpdate(
            versionName = "1.2.0",
            tagName = "v1.2.0",
            title = "Lagrange 1.2",
            notes = "Notes",
            htmlUrl = "https://github.com/van-geaux/lagrange-reader/releases/tag/v1.2.0"
        )
        var storedIgnoredTag: String? = null
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(testScheduler),
            releaseChecker = { update },
            readIgnoredReleaseTag = { storedIgnoredTag },
            saveIgnoredReleaseTag = { storedIgnoredTag = it }
        )

        coordinator.checkForAppUpdate()
        advanceUntilIdle()
        assertEquals(update, coordinator.releaseUpdate.value)

        coordinator.ignoreReleaseUpdate()
        assertNull(coordinator.releaseUpdate.value)
        assertEquals("v1.2.0", storedIgnoredTag)

        val freshCoordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(testScheduler),
            releaseChecker = { update },
            readIgnoredReleaseTag = { storedIgnoredTag },
            saveIgnoredReleaseTag = { storedIgnoredTag = it }
        )

        freshCoordinator.checkForAppUpdate()
        advanceUntilIdle()

        assertNull(freshCoordinator.releaseUpdate.value)
    }

    @Test
    fun `manual update check resurfaces an ignored release and reports availability`() = runTest {
        val update = ReleaseUpdate(
            versionName = "1.2.0",
            tagName = "v1.2.0",
            title = "Lagrange 1.2",
            notes = "Notes",
            htmlUrl = "https://github.com/van-geaux/lagrange-reader/releases/tag/v1.2.0"
        )
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(testScheduler),
            releaseChecker = { update },
            readIgnoredReleaseTag = { "v1.2.0" }
        )

        coordinator.checkForAppUpdate()
        advanceUntilIdle()
        assertNull(coordinator.releaseUpdate.value)

        coordinator.checkForAppUpdate(forceShow = true)
        advanceUntilIdle()

        assertEquals(update, coordinator.releaseUpdate.value)
        assertEquals(ReleaseCheckStatus.UPDATE_AVAILABLE, coordinator.releaseCheckStatus.value)
    }

    @Test
    fun `manual update check reports up to date and errors`() = runTest {
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            releaseChecker = { null }
        )

        coordinator.checkForAppUpdate(forceShow = true)
        advanceUntilIdle()
        assertEquals(ReleaseCheckStatus.UP_TO_DATE, coordinator.releaseCheckStatus.value)

        val failingCoordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            releaseChecker = { error("network failure") }
        )
        failingCoordinator.checkForAppUpdate(forceShow = true)
        advanceUntilIdle()
        assertEquals(ReleaseCheckStatus.ERROR, failingCoordinator.releaseCheckStatus.value)
    }

    @Test
    fun `bootstrap prefers local only active reader restore before session checks`() = runTest {
        val readerState = ReaderState(book = book, localFile = File("offline.epub"))
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            restoreActiveReaderLocalOnlyResult = readerState
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()

        assertEquals(AppScreen.Reader(readerState), coordinator.screen.value)
        assertEquals(listOf(true), repository.restoreActiveReaderCalls)
        assertFalse(repository.sessionStateRequested)
    }

    @Test
    fun `bootstrap restores authenticated reader state after relaunch when offline only restore misses`() = runTest {
        val readerState = ReaderState(book = book, streamUrl = "$serverUrl/stream")
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated,
            restoreActiveReaderResult = readerState
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()

        assertEquals(AppScreen.Reader(readerState), coordinator.screen.value)
        assertEquals(listOf(true, false), repository.restoreActiveReaderCalls)
    }

    @Test
    fun `bootstrap skips persisted audiobook reader and reopens browser for compact playback`() = runTest {
        val audiobook = book.copy(
            id = "audio-1",
            fileId = "audio-file-1",
            title = "Sample Audiobook",
            mediaKind = MediaKind.AUDIO,
            progressPositionMs = 12_000L
        )
        val readerState = ReaderState(
            book = audiobook,
            localFile = File("sample.m4b"),
            lastKnownPosition = 12_000L
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated,
            restoreActiveReaderLocalOnlyResult = readerState,
            restoreActiveReaderResult = readerState
        ).apply {
            loadLibrariesResult = listOf(library)
            loadBooksResult = listOf(audiobook)
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        val autoplayRequests = mutableListOf<Boolean>()
        coordinator.setAudioPlaybackOpener { _, playWhenReady ->
            autoplayRequests += playWhenReady
            true
        }

        coordinator.bootstrap()
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Browser)
        assertEquals(listOf(false), autoplayRequests)
        assertEquals(listOf(true, false), repository.restoreActiveReaderCalls)
    }

    @Test
    fun `bootstrap loads browser for authenticated session when no reader state can be restored`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated
        ).apply {
            loadLibrariesResult = listOf(library)
            loadBooksResult = listOf(book)
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(true, false), repository.restoreActiveReaderCalls)
        assertEquals(listOf(library), screen.browserState.libraries)
        assertEquals(library.id, screen.browserState.selectedLibraryId)
        assertEquals(listOf(book), screen.browserState.books)
        assertTrue(screen.browserState.isCatalogComplete)
        assertEquals(listOf(listOf(book)), repository.refreshFirstPages.map { it?.items })
    }

    @Test
    fun `home aggregates every server library while selected books stay scoped`() = runTest {
        val mangaLibrary = LibrarySummary(id = "lib-manga", name = "Manga")
        val mangaBook = book.copy(
            libraryId = mangaLibrary.id,
            id = "book-manga",
            fileId = "file-manga",
            title = "Reading Manga",
            readStatus = BookReadStatus.READING,
            progressPercent = 35f,
            lastReadAtMillis = 500L
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library, mangaLibrary),
            loadBooksResult = listOf(book),
            refreshLibraryCatalogResults = mapOf(
                library.id to LibraryBooksPage(items = listOf(book), total = 1, isComplete = true),
                mangaLibrary.id to LibraryBooksPage(items = listOf(mangaBook), total = 1, isComplete = true)
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(book), state.books)
        assertEquals(setOf(book.id, mangaBook.id), state.homeBooks.mapTo(mutableSetOf()) { it.id })
        assertEquals(listOf(mangaBook.id), currentlyReadingBooks(state.homeBooks).map { it.id })
        assertEquals(listOf(library.id, mangaLibrary.id), repository.refreshedLibraryIds)
    }

    @Test
    fun `browser catalog refreshes use provider catalog module`() = runTest {
        val mangaLibrary = LibrarySummary(id = "lib-manga", name = "Manga")
        val mangaBook = book.copy(libraryId = mangaLibrary.id, id = "book-manga", fileId = "file-manga")
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library, mangaLibrary)
        )
        val catalogModule = RecordingBookCatalogModule(
            mapOf(
                library.id to LibraryBooksPage(items = listOf(book), total = 1),
                mangaLibrary.id to LibraryBooksPage(items = listOf(mangaBook), total = 1)
            )
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { catalogModule }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()

        assertEquals(listOf(library.id, mangaLibrary.id), catalogModule.refreshedLibraryIds)
        assertTrue(repository.refreshedLibraryIds.isEmpty())
    }

    @Test
    fun `library selection refresh uses provider catalog module`() = runTest {
        val mangaLibrary = LibrarySummary(id = "lib-manga", name = "Manga")
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library, mangaLibrary)
        )
        val catalogModule = RecordingBookCatalogModule(
            mapOf(library.id to LibraryBooksPage(items = listOf(book), total = 1))
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { catalogModule }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()
        catalogModule.refreshedLibraryIds.clear()
        repository.refreshedLibraryIds.clear()

        coordinator.selectLibrary(mangaLibrary.id)
        advanceUntilIdle()

        assertEquals(listOf(mangaLibrary.id), catalogModule.refreshedLibraryIds)
        assertTrue(repository.refreshedLibraryIds.isEmpty())
    }

    @Test
    fun `home drops cached books from libraries removed on the server`() = runTest {
        val removedLibrary = LibrarySummary(id = "lib-removed", name = "Removed")
        val staleBook = book.copy(
            libraryId = removedLibrary.id,
            id = "book-removed",
            fileId = "file-removed",
            title = "Stale in-progress book",
            readStatus = BookReadStatus.READING
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book),
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library, removedLibrary),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book, staleBook)
            ),
            refreshLibraryCatalogResults = mapOf(
                library.id to LibraryBooksPage(items = listOf(book), total = 1, isComplete = true)
            )
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            homeShelfModuleResolver = { resolveProviderHomeShelfModule(it) }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(book.id), state.homeBooks.map { it.id })
        assertTrue(currentlyReadingBooks(state.homeBooks).isEmpty())
    }

    @Test
    fun `home keeps another library cached when only its refresh fails`() = runTest {
        val mangaLibrary = LibrarySummary(id = "lib-manga", name = "Manga")
        val cachedManga = book.copy(
            libraryId = mangaLibrary.id,
            id = "book-manga",
            fileId = "file-manga",
            title = "Cached Manga"
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library, mangaLibrary),
            loadBooksResult = listOf(book),
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library, mangaLibrary),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book, cachedManga)
            ),
            refreshLibraryCatalogResults = mapOf(
                library.id to LibraryBooksPage(items = listOf(book), total = 1, isComplete = true)
            ),
            refreshLibraryCatalogErrors = mapOf(
                mangaLibrary.id to java.io.IOException("offline")
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(setOf(book.id, cachedManga.id), state.homeBooks.mapTo(mutableSetOf()) { it.id })
        assertTrue(state.message.orEmpty().contains(mangaLibrary.name))
        assertFalse(state.isRefreshing)
    }

    @Test
    fun `home refreshes nonselected libraries in bounded concurrent batches`() = runTest {
        val additionalLibraries = (2..7).map { index ->
            LibrarySummary(id = "lib-$index", name = "Library $index")
        }
        val allLibraries = listOf(library) + additionalLibraries
        val gates = additionalLibraries.associate { it.id to CompletableDeferred<Unit>() }
        val refreshedBooks = allLibraries.associate { currentLibrary ->
            currentLibrary.id to LibraryBooksPage(
                items = listOf(
                    book.copy(
                        libraryId = currentLibrary.id,
                        id = "book-${currentLibrary.id}",
                        fileId = "file-${currentLibrary.id}",
                        title = "Book from ${currentLibrary.name}"
                    )
                ),
                total = 1,
                isComplete = true
            )
        }
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = allLibraries,
            loadBooksResult = refreshedBooks.getValue(library.id).items,
            refreshLibraryCatalogResults = refreshedBooks,
            refreshLibraryCatalogGates = gates
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        runCurrent()

        assertEquals(
            listOf(library.id) + additionalLibraries.take(3).map { it.id },
            repository.refreshedLibraryIds
        )
        assertEquals(3, repository.maxConcurrentLibraryRefreshes)
        assertFalse((coordinator.screen.value as AppScreen.Browser).browserState.isRefreshing)

        additionalLibraries.take(3).forEach { gates.getValue(it.id).complete(Unit) }
        runCurrent()

        assertEquals(
            listOf(library.id) + additionalLibraries.take(6).map { it.id },
            repository.refreshedLibraryIds
        )
        assertEquals(3, repository.maxConcurrentLibraryRefreshes)

        additionalLibraries.drop(3).forEach { gates.getValue(it.id).complete(Unit) }
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(allLibraries.map { "book-${it.id}" }.toSet(), state.homeBooks.map { it.id }.toSet())
        assertFalse(state.isRefreshing)
        assertEquals(3, repository.maxConcurrentLibraryRefreshes)
    }

    @Test
    fun `automatic browser load keeps the manual refresh indicator hidden`() = runTest {
        val refreshGate = CompletableDeferred<Unit>()
        val cachedPage = LibraryBooksPage(
            items = listOf(book),
            total = 1,
            isComplete = true
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = cachedPage,
            refreshLibraryCatalogResult = cachedPage,
            refreshLibraryCatalogGate = refreshGate
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book)
            )
        )

        coordinator.loadBrowser()
        runCurrent()

        assertFalse((coordinator.screen.value as AppScreen.Browser).browserState.isRefreshing)
        refreshGate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `manual refresh with deferred catalog loading ends its spinner after shelves load`() = runTest {
        val cachedPage = LibraryBooksPage(
            items = listOf(book),
            total = 1,
            isComplete = true
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = cachedPage
        )
        val deferredHomeShelfModule = object : HomeShelfModule {
            override val deferInitialCatalogLoad: Boolean = true
            override suspend fun loadCachedHomeBooks(): List<BookSummary> = listOf(book)
            override suspend fun loadHomeShelves() = HomeShelfData(
                isServerProvided = true,
                deferInitialCatalogLoad = true
            )
        }
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            homeShelfModuleResolver = { deferredHomeShelfModule }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book)
            )
        )

        coordinator.refreshBrowser()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertFalse(state.isRefreshing)
        assertFalse(state.isCatalogSyncing)
        assertEquals(emptyList<String>(), repository.refreshedLibraryIds)
    }

    @Test
    fun `manual browser refresh stays active until catalog reconciliation completes`() = runTest {
        val refreshGate = CompletableDeferred<Unit>()
        val cachedPage = LibraryBooksPage(
            items = listOf(book),
            total = 1,
            isComplete = true
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = cachedPage,
            refreshLibraryCatalogResult = cachedPage,
            refreshLibraryCatalogGate = refreshGate
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book)
            )
        )

        coordinator.refreshBrowser()
        runCurrent()

        assertTrue((coordinator.screen.value as AppScreen.Browser).browserState.isRefreshing)

        refreshGate.complete(Unit)
        advanceUntilIdle()

        assertFalse((coordinator.screen.value as AppScreen.Browser).browserState.isRefreshing)
    }

    @Test
    fun `manual browser refresh ignores a duplicate request while active`() = runTest {
        val refreshGate = CompletableDeferred<Unit>()
        val cachedPage = LibraryBooksPage(
            items = listOf(book),
            total = 1,
            isComplete = true
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = cachedPage,
            refreshLibraryCatalogResult = cachedPage,
            refreshLibraryCatalogGate = refreshGate
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book)
            )
        )

        coordinator.refreshBrowser()
        runCurrent()
        coordinator.refreshBrowser()
        runCurrent()

        assertEquals(listOf(library.id), repository.refreshedLibraryIds)

        refreshGate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `load browser shows cached catalog before reconciling to the complete server result`() = runTest {
        val cachedBook = book.copy(title = "Cached title")
        val refreshedBook = book.copy(title = "Server title")
        val refreshGate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = LibraryBooksPage(
                items = listOf(cachedBook),
                total = 1,
                page = 0,
                size = 50,
                isComplete = true
            ),
            refreshLibraryCatalogResult = LibraryBooksPage(
                items = listOf(refreshedBook),
                total = 1,
                page = 0,
                size = 50,
                isComplete = true
            ),
            refreshLibraryCatalogGate = refreshGate
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        runCurrent()

        val cachedScreen = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(cachedBook), cachedScreen.browserState.books)
        assertTrue(cachedScreen.browserState.isCatalogComplete)
        assertTrue(cachedScreen.browserState.isCatalogSyncing)

        refreshGate.complete(Unit)
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(refreshedBook), screen.browserState.books)
        assertTrue(screen.browserState.isCatalogComplete)
        assertFalse(screen.browserState.isCatalogSyncing)
        assertEquals(listOf(null), repository.refreshFirstPages)
    }

    @Test
    fun `finishing refresh updates browser snapshot without replacing active reader`() = runTest {
        val cachedBook = book.copy(title = "Cached title")
        val refreshedBook = book.copy(title = "Refreshed title")
        val refreshGate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = LibraryBooksPage(
                items = listOf(cachedBook),
                total = 1,
                isComplete = true
            ),
            refreshLibraryCatalogResult = LibraryBooksPage(
                items = listOf(refreshedBook),
                total = 1,
                isComplete = true
            ),
            refreshLibraryCatalogGate = refreshGate,
            buildReaderResult = ReaderState(book = cachedBook, localFile = File("cached.epub"))
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        runCurrent()
        coordinator.openBook(cachedBook)
        runCurrent()
        assertTrue(coordinator.screen.value is AppScreen.Reader)

        refreshGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Reader)
        coordinator.closeReader()
        val restored = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(refreshedBook), restored.browserState.books)
    }

    @Test
    fun `download state updates do not replace active reader`() = runTest {
        val downloadGate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(downloadGate = downloadGate)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        coordinator.downloadBook(book)
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))
        runCurrent()

        assertTrue(coordinator.screen.value is AppScreen.Reader)
        downloadGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(coordinator.screen.value is AppScreen.Reader)
    }

    @Test
    fun `image library download callback receives the durable local book after success`() = runTest {
        val downloadGate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(downloadGate = downloadGate)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )
        var downloadedBook: BookSummary? = null

        coordinator.downloadBookForEpubImageLibrary(book) { downloadedBook = it }
        runCurrent()

        assertNull(downloadedBook)
        downloadGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(File("downloaded.bin").absolutePath, downloadedBook?.localPath)
        assertEquals(book.fileId, downloadedBook?.fileId)
        assertEquals(listOf(book), repository.downloadedBooks)
    }

    @Test
    fun `failed reconciliation keeps the complete cached catalog usable`() = runTest {
        val cachedBook = book.copy(title = "Cached title")
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            cachedLibraryCatalog = LibraryBooksPage(
                items = listOf(cachedBook),
                total = 1,
                page = 0,
                size = 50,
                isComplete = true
            ),
            refreshLibraryCatalogError = java.io.IOException("offline")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(cachedBook), screen.browserState.books)
        assertTrue(screen.browserState.isCatalogComplete)
        assertFalse(screen.browserState.isCatalogSyncing)
        assertFalse(screen.browserState.isRefreshing)
        assertTrue(screen.browserState.message.orEmpty().contains("network error"))
    }

    @Test
    fun `bootstrap opens login instead of cached browser when server rejects saved session`() = runTest {
        val cachedState = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(book)
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = cachedState
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Login
        assertEquals(serverUrl, screen.serverUrl)
        assertTrue(screen.message.orEmpty().contains("no longer authenticated"))
    }

    @Test
    fun `refresh login resumes opening the requested book after authentication recovers`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            buildReaderError = AuthenticationRequiredException()
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.openBook(book)
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertTrue(loginScreen.message.orEmpty().contains("reopen ${book.title}"))

        repository.buildReaderError = null
        repository.buildReaderResult = ReaderState(book = book, streamUrl = "$serverUrl/stream")
        repository.sessionState = SessionState.Authenticated

        coordinator.refreshLoginState()
        advanceUntilIdle()

        val readerScreen = coordinator.screen.value as AppScreen.Reader
        assertEquals(book, readerScreen.readerState.book)
        assertEquals(listOf(false, false), repository.buildReaderLocalOnlyCalls)
        assertEquals(listOf(book), repository.savedActiveReaders)
    }

    @Test
    fun `openBook falls back to the local copy when the online attempt fails`() = runTest {
        val localBook = book.copy(localPath = "/downloads/sample.epub")
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            buildReaderError = IOException("network down"),
            buildReaderLocalOnlyResult = ReaderState(book = localBook, localFile = File("/downloads/sample.epub"))
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.openBook(localBook)
        advanceUntilIdle()

        val readerScreen = coordinator.screen.value as AppScreen.Reader
        assertEquals(localBook, readerScreen.readerState.book)
        assertEquals(listOf(false, true), repository.buildReaderLocalOnlyCalls)
        assertEquals(listOf(localBook, localBook), repository.buildReaderBooks)
    }

    @Test
    fun `openBook local fallback covers every reader media kind`() = runTest {
        listOf(MediaKind.EPUB, MediaKind.PDF, MediaKind.COMIC, MediaKind.AUDIO).forEach { mediaKind ->
            val localBook = book.copy(
                mediaKind = mediaKind,
                format = mediaKind.name.lowercase(),
                localPath = "/downloads/sample-${mediaKind.name.lowercase()}"
            )
            val repository = FakeBookOrbitDataSource(
                serverUrl = serverUrl,
                buildReaderError = IOException("network down"),
                buildReaderLocalOnlyResult = ReaderState(
                    book = localBook,
                    localFile = File(localBook.localPath!!)
                )
            )
            val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
            if (mediaKind == MediaKind.AUDIO) {
                coordinator.setAudioPlaybackOpener { _, _ -> true }
            }

            coordinator.openBook(localBook)
            advanceUntilIdle()

            assertEquals(listOf(false, true), repository.buildReaderLocalOnlyCalls)
        }
    }

    @Test
    fun `openBook keeps local identity when detail hydration returns another book representation`() = runTest {
        val localBook = book.copy(fileId = "local-file", localPath = "/downloads/sample.epub")
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            bookDetailResult = BookDetailInfo(
                book = localBook.copy(fileId = "server-file", localPath = null)
            ),
            buildReaderResult = ReaderState(book = localBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.openBook(localBook)
        advanceUntilIdle()

        assertEquals(listOf(localBook), repository.buildReaderBooks)
    }

    @Test
    fun `openBook preserves the original network error when no local copy exists`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            ),
            buildReaderError = IOException("network down"),
            buildReaderLocalOnlyError = UserFacingException(
                "This EPUB could not be prepared for reading. Download it first or reconnect to the server."
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()

        coordinator.openBook(book)
        advanceUntilIdle()

        val browserScreen = coordinator.screen.value as AppScreen.Browser
        assertTrue(browserScreen.browserState.message.orEmpty().contains("network error"))
        assertEquals(listOf(false, true), repository.buildReaderLocalOnlyCalls)
    }

    @Test
    fun `openBook surfaces a corrupt local archive error rather than the network failure`() = runTest {
        val comicBook = book.copy(
            id = "book-comic",
            fileId = "file-comic",
            mediaKind = MediaKind.COMIC,
            localPath = "/downloads/sample.cbz"
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(comicBook)
            ),
            buildReaderError = IOException("network down"),
            buildReaderLocalOnlyError = UserFacingException("This comic archive is corrupted and could not be extracted.")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()

        coordinator.openBook(comicBook)
        advanceUntilIdle()

        val browserScreen = coordinator.screen.value as AppScreen.Browser
        assertTrue(browserScreen.browserState.message.orEmpty().contains("corrupted"))
        assertFalse(browserScreen.browserState.message.orEmpty().contains("network down"))
    }

    @Test
    fun `openBook does not attempt a local fallback when authentication expired`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            buildReaderError = AuthenticationRequiredException()
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.openBook(book)
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertTrue(loginScreen.message.orEmpty().contains("reopen ${book.title}"))
        assertEquals(listOf(false), repository.buildReaderLocalOnlyCalls)
    }

    @Test
    fun `opening an annotation preserves its cfi, page, text and chapter index into reader state`() = runTest {
        val annotation = BookAnnotation(
            id = "annotation-1",
            bookId = book.id,
            cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
            pageno = 42,
            text = "selected words",
            chapterIndex = 2,
            bookTitle = book.title
        )
        val repository = FakeBookOrbitDataSource(
            buildReaderResult = ReaderState(book = book, streamUrl = "$serverUrl/stream")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.openAnnotation(annotation)
        advanceUntilIdle()

        val readerState = (coordinator.screen.value as AppScreen.Reader).readerState
        assertEquals(ReaderLaunchMode.PREVIEW, readerState.launchMode)
        assertEquals(annotation.cfi, readerState.initialCfi)
        assertEquals(annotation.pageno, readerState.pageIndex)
        assertEquals(annotation.text, readerState.annotationText)
        assertEquals(annotation.chapterIndex, readerState.annotationChapterIndex)
        assertEquals(annotation.id, readerState.annotationId)
        assertTrue(repository.savedActiveReaders.isEmpty())
        assertEquals(0, repository.syncPendingProgressCalls)
    }

    @Test
    fun `updateAnnotation delegates to the durable update-mutation queue and returns true on success`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.updateAnnotation(annotation, note = "a note", color = "green", style = "highlight")
        advanceUntilIdle()

        assertTrue(result)
        assertEquals(1, repository.updateAnnotationCalls.size)
        val call = repository.updateAnnotationCalls.single()
        assertEquals(book.id, call.bookId)
        assertEquals("annotation-1", call.annotationId)
        assertEquals("a note", call.note)
        assertEquals("green", call.color)
        assertEquals("highlight", call.style)
    }

    @Test
    fun `updateAnnotation recovers the session and returns false on authentication failure`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")
        val repository = FakeBookOrbitDataSource(updateAnnotationError = AuthenticationRequiredException())
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.updateAnnotation(annotation, note = "a note", color = null, style = null)
        advanceUntilIdle()

        assertFalse(result)
        assertTrue(coordinator.screen.value is AppScreen.Login)
    }

    @Test
    fun `trashAnnotation delegates to the durable delete-mutation queue and returns true on success`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.trashAnnotation(annotation)
        advanceUntilIdle()

        assertTrue(result)
        assertEquals(listOf(book.id to "annotation-1"), repository.deleteAnnotationCalls)
    }

    @Test
    fun `trashAnnotation returns false without recovering session on a generic failure`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")
        val repository = FakeBookOrbitDataSource(deleteAnnotationError = IllegalStateException("boom"))
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.trashAnnotation(annotation)
        advanceUntilIdle()

        assertFalse(result)
        assertTrue(coordinator.screen.value is AppScreen.Loading)
    }

    @Test
    fun `restoreAnnotation calls the online-only restore route and returns true on success`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text", deletedAt = "2026-08-01T00:00:00Z")
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.restoreAnnotation(annotation)
        advanceUntilIdle()

        assertTrue(result)
        assertEquals(listOf("annotation-1"), repository.restoreAnnotationCalls)
    }

    @Test
    fun `restoreAnnotation surfaces failure as false instead of a fake success`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text", deletedAt = "2026-08-01T00:00:00Z")
        val repository = FakeBookOrbitDataSource(restoreAnnotationError = UserFacingException("not synced yet"))
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.restoreAnnotation(annotation)
        advanceUntilIdle()

        assertFalse(result)
    }

    @Test
    fun `purgeAnnotation calls the online-only purge route and returns true on success`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text", deletedAt = "2026-08-01T00:00:00Z")
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.purgeAnnotation(annotation)
        advanceUntilIdle()

        assertTrue(result)
        assertEquals(listOf("annotation-1"), repository.purgeAnnotationCalls)
    }

    @Test
    fun `purgeAnnotation surfaces a server conflict as false instead of swallowing it`() = runTest {
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text", deletedAt = "2026-08-01T00:00:00Z")
        val repository = FakeBookOrbitDataSource(purgeAnnotationError = HttpRequestException(409, "purge annotation"))
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.purgeAnnotation(annotation)
        advanceUntilIdle()

        assertFalse(result)
    }

    @Test
    fun `normal open refreshes the book before building reader state`() = runTest {
        val staleBook = book.copy(
            progressPositionMs = 0L,
            progressPageIndex = 0,
            progressPercent = 0f
        )
        val authoritativeBook = staleBook.copy(
            progressPositionMs = 90_000L,
            progressPageIndex = 9,
            progressPercent = 50f,
            progressLabel = "50%"
        )
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = authoritativeBook),
            buildReaderResult = ReaderState(book = authoritativeBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(staleBook),
                isOfflineSnapshot = false
            )
        )

        coordinator.openBook(staleBook)
        advanceUntilIdle()

        assertEquals(1, repository.syncPendingProgressCalls)
        assertEquals(listOf(authoritativeBook), repository.buildReaderBooks)
        assertEquals(authoritativeBook, (coordinator.screen.value as AppScreen.Reader).readerState.book)
    }

    @Test
    fun `fresh normal ebook open hydrates dedicated server progress before reader state`() = runTest {
        val freshBook = book.copy(progressLabel = null)
        val serverBook = freshBook.copy(
            progressPositionMs = 90_000L,
            progressPageIndex = 9,
            progressPercent = 50f,
            progressLabel = "50%"
        )
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = freshBook),
            readerProgressResult = serverBook,
            buildReaderResult = ReaderState(book = serverBook),
            syncPendingProgressResult = SyncAttemptResult.Unsupported
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(freshBook),
                isOfflineSnapshot = false
            )
        )

        coordinator.openBook(freshBook)
        advanceUntilIdle()

        assertEquals(1, repository.syncPendingProgressCalls)
        assertEquals(listOf(freshBook), repository.readerProgressBooks)
        assertEquals(listOf(serverBook), repository.buildReaderBooks)
        assertEquals(serverBook, (coordinator.screen.value as AppScreen.Reader).readerState.book)
    }

    @Test
    fun `fresh normal audiobook open hydrates matching server position before playback`() = runTest {
        val chapter = AudiobookChapter(title = "Opening", startMs = 0L)
        val freshBook = book.copy(
            title = "Sample Audiobook",
            format = "m4b",
            mediaKind = MediaKind.AUDIO,
            audioChapters = emptyList()
        )
        val serverBook = freshBook.copy(
            audioChapters = listOf(chapter),
            progressPositionMs = 91_375L,
            progressPercent = 48.25f,
            progressLabel = "48.25%"
        )
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = freshBook, audioChapters = listOf(chapter)),
            readerProgressResult = serverBook,
            buildReaderResult = ReaderState(book = serverBook, lastKnownPosition = 91_375L)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(freshBook),
                isOfflineSnapshot = false
            )
        )
        var openedState: ReaderState? = null
        coordinator.setAudioPlaybackOpener { state, playWhenReady ->
            openedState = state
            playWhenReady
        }

        coordinator.openBook(freshBook)
        advanceUntilIdle()

        assertEquals(1, repository.syncPendingProgressCalls)
        assertEquals(listOf(freshBook.copy(audioChapters = listOf(chapter))), repository.readerProgressBooks)
        assertEquals(listOf(serverBook), repository.buildReaderBooks)
        assertEquals(listOf(serverBook), repository.savedActiveReaders)
        assertEquals(91_375L, openedState?.lastKnownPosition)
    }

    @Test
    fun `normal open preserves local progress when pending sync is transiently unavailable`() = runTest {
        val localBook = book.copy(
            progressPositionMs = 12_000L,
            progressPageIndex = 2,
            progressPercent = 25f,
            progressLabel = "25%"
        )
        val staleServerBook = localBook.copy(
            progressPositionMs = 4_000L,
            progressPageIndex = 0,
            progressPercent = 5f,
            progressLabel = "5%"
        )
        val repository = FakeBookOrbitDataSource(
            syncPendingProgressResult = SyncAttemptResult.TransientFailure,
            bookDetailResult = BookDetailInfo(book = localBook),
            readerProgressResult = staleServerBook,
            buildReaderResult = ReaderState(book = localBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(localBook),
                isOfflineSnapshot = false
            )
        )

        coordinator.openBook(localBook)
        advanceUntilIdle()

        assertEquals(listOf(localBook), repository.buildReaderBooks)
        assertTrue(repository.readerProgressBooks.isEmpty())
    }

    @Test
    fun `normal open says it fetched server progress and drops server fields carried in`() = runTest {
        val carriedBook = book.copy(serverProgressPercent = 40f, serverProgressPageIndex = 19)
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = carriedBook),
            buildReaderResult = ReaderState(book = book)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(carriedBook),
                isOfflineSnapshot = false
            )
        )

        coordinator.openBook(carriedBook)
        advanceUntilIdle()

        assertEquals(listOf(book), repository.readerProgressBooks)
        assertEquals(listOf(book), repository.buildReaderBooks)
        assertEquals(listOf(true), repository.buildReaderServerProgressFetched)
    }

    @Test
    fun `open without a server fetch says so and drops server fields carried in`() = runTest {
        val carriedBook = book.copy(serverProgressPercent = 40f, serverProgressPageIndex = 19)
        val transient = FakeBookOrbitDataSource(
            syncPendingProgressResult = SyncAttemptResult.TransientFailure,
            bookDetailResult = BookDetailInfo(book = carriedBook),
            buildReaderResult = ReaderState(book = book)
        )
        val offline = FakeBookOrbitDataSource(buildReaderResult = ReaderState(book = book))
        listOf(transient to false, offline to true).forEach { (repository, offlineSnapshot) ->
            val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
            coordinator.bootstrapIntoBrowser(
                BrowserState(
                    serverUrl = serverUrl,
                    libraries = listOf(library),
                    selectedLibraryId = library.id,
                    books = listOf(carriedBook),
                    isOfflineSnapshot = offlineSnapshot
                )
            )

            coordinator.openBook(carriedBook)
            advanceUntilIdle()

            assertTrue(repository.readerProgressBooks.isEmpty())
            assertEquals(listOf(book), repository.buildReaderBooks)
            assertEquals(listOf(false), repository.buildReaderServerProgressFetched)
        }
    }

    @Test
    fun `offline normal open keeps cached progress without server refresh`() = runTest {
        val staleBook = book.copy(progressPositionMs = 12_000L, progressPageIndex = 2, progressPercent = 25f)
        val authoritativeBook = staleBook.copy(progressPositionMs = 90_000L, progressPageIndex = 9, progressPercent = 50f)
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = authoritativeBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(staleBook),
                isOfflineSnapshot = true
            )
        )

        coordinator.openBook(staleBook)
        advanceUntilIdle()

        assertEquals(0, repository.syncPendingProgressCalls)
        assertEquals(listOf(staleBook), repository.buildReaderBooks)
    }

    @Test
    fun `preview open does not refresh server progress`() = runTest {
        val staleBook = book.copy(progressPositionMs = 12_000L, progressPageIndex = 2, progressPercent = 25f)
        val authoritativeBook = staleBook.copy(progressPositionMs = 90_000L, progressPageIndex = 9, progressPercent = 50f)
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = authoritativeBook)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.previewBook(staleBook)
        advanceUntilIdle()

        assertEquals(0, repository.syncPendingProgressCalls)
        assertEquals(listOf(staleBook), repository.buildReaderBooks)
        assertEquals(ReaderLaunchMode.PREVIEW, (coordinator.screen.value as AppScreen.Reader).readerState.launchMode)
    }

    @Test
    fun `audio reader is not persisted until Readium playback succeeds`() = runTest {
        val audiobook = book.copy(
            title = "Sample Audiobook",
            format = "m4b",
            mediaKind = MediaKind.AUDIO
        )
        val repository = FakeBookOrbitDataSource(
            buildReaderResult = ReaderState(
                book = audiobook,
                localFile = File("sample.m4b")
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(audiobook)
            )
        )
        var requestedAutoPlay: Boolean? = null
        coordinator.setAudioPlaybackOpener { _, playWhenReady ->
            requestedAutoPlay = playWhenReady
            false
        }

        coordinator.openBook(audiobook)
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Browser)
        assertEquals(true, requestedAutoPlay)
        assertEquals(listOf(audiobook), repository.savedActiveReaders)
        assertEquals(1, repository.clearActiveReaderCalls)
        assertNull(coordinator.fullAudioPlayerBook.value)
    }

    @Test
    fun `audio reader loads chapter metadata before preparing playback`() = runTest {
        val audiobook = book.copy(
            title = "Sample Audiobook",
            format = "m4b",
            mediaKind = MediaKind.AUDIO
        )
        val chapters = listOf(AudiobookChapter("Opening", 0L))
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(
                book = audiobook.copy(
                    fileId = "different-detail-file",
                    format = "different-detail-format",
                    localPath = "different-detail-path",
                    audioChapters = chapters
                ),
                audioChapters = chapters
            ),
            buildReaderResult = ReaderState(
                book = audiobook.copy(audioChapters = chapters),
                localFile = File("sample.m4b")
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(audiobook)
            )
        )

        coordinator.openBook(audiobook)
        advanceUntilIdle()

        assertEquals(audiobook.copy(audioChapters = chapters), repository.buildReaderBooks.single())
    }

    @Test
    fun `failed Readium audio launch clears active reader and returns to browser`() = runTest {
        val audiobook = book.copy(
            title = "Sample Audiobook",
            format = "m4b",
            mediaKind = MediaKind.AUDIO
        )
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(audiobook)
            )
        )
        coordinator.setScreenForTest(
            AppScreen.Reader(
                ReaderState(book = audiobook, localFile = File("sample.m4b"))
            )
        )

        coordinator.onAudioPlaybackFailed(audiobook, "Audiobook preparation failed safely.")
        advanceUntilIdle()

        assertEquals(1, repository.clearActiveReaderCalls)
        val browser = coordinator.screen.value as AppScreen.Browser
        assertTrue(browser.browserState.message.orEmpty().contains("Unable to open Sample Audiobook"))
    }

    @Test
    fun `load browser falls back to cached snapshot on network failure`() = runTest {
        val cachedState = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(book)
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = cachedState,
            loadLibrariesError = java.io.IOException("offline")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Browser
        assertTrue(screen.browserState.isOfflineSnapshot)
        assertTrue(screen.browserState.message.orEmpty().contains("Showing the last cached library snapshot."))
        assertTrue(screen.browserState.message.orEmpty().contains("network error"))
    }

    @Test
    fun `background authenticated request sends the user to login when session expires`() = runTest {
        val repository = FakeBookOrbitDataSource().apply {
            searchBooksError = AuthenticationRequiredException()
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        assertTrue(coordinator.searchBooks("sample").isEmpty())

        val login = coordinator.screen.value as AppScreen.Login
        assertEquals(serverUrl, login.serverUrl)
        assertTrue(login.message.orEmpty().contains("session expired"))
    }

    @Test
    fun `load browser shows recoverable empty browser state when initial load fails without cache`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesError = java.io.IOException("offline")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Browser
        assertEquals(serverUrl, screen.browserState.serverUrl)
        assertTrue(screen.browserState.libraries.isEmpty())
        assertTrue(screen.browserState.books.isEmpty())
        assertFalse(screen.browserState.isOfflineSnapshot)
        assertEquals("A network error interrupted the request.", screen.browserState.message)
    }

    @Test
    fun `load browser can recover from empty error state on retry`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesError = java.io.IOException("offline")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        repository.loadLibrariesError = null
        repository.loadLibrariesResult = listOf(library)
        repository.loadBooksResult = listOf(book)

        coordinator.loadBrowser()
        advanceUntilIdle()

        val screen = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(library), screen.browserState.libraries)
        assertEquals(library.id, screen.browserState.selectedLibraryId)
        assertEquals(listOf(book), screen.browserState.books)
        assertNull(screen.browserState.message)
    }

    @Test
    fun `save server surfaces url validation failures without persisting the server`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = null,
            checkServerResult = ServerCheckResult.Redirected
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.saveServer("https://redirected.example.test")
        advanceUntilIdle()

        assertEquals(
            AppScreen.ServerSetup(
                serverUrl = "https://redirected.example.test",
                message = "The server redirected this URL. Enter the final base URL directly.",
                providerId = PROVIDER_BOOKORBIT
            ),
            coordinator.screen.value
        )
        assertNull(repository.serverUrl)
    }

    @Test
    fun `change server clears current state and opens login for the reachable replacement`() = runTest {
        val replacement = "https://replacement.example.test"
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        var ttsPlaybackClosed = false
        coordinator.setEpubTtsPlaybackCloser { ttsPlaybackClosed = true }

        coordinator.changeServer(replacement)
        advanceUntilIdle()

        assertEquals(1, repository.clearServerCalls)
        assertTrue(ttsPlaybackClosed)
        assertEquals(replacement, repository.serverUrl)
        val login = coordinator.screen.value as AppScreen.Login
        assertEquals(replacement, login.serverUrl)
        assertTrue(login.message.orEmpty().contains("Server changed"))
    }

    @Test
    fun `change server reconfigures audiobook playback for the replacement repository`() = runTest {
        val replacement = "https://replacement.example.test"
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacementRepository = FakeBookOrbitDataSource(serverUrl = null)
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacementRepository }
        )
        var reconfiguredRepository: BookOrbitDataSource? = null
        coordinator.setAudioPlaybackReconfigurer { reconfiguredRepository = it }

        coordinator.changeServer(replacement)
        advanceUntilIdle()

        assertSame(replacementRepository, reconfiguredRepository)
        assertEquals(replacement, replacementRepository.serverUrl)
    }

    @Test
    fun `change server restores a reachable Komga replacement without reopening login`() = runTest {
        val komgaUrl = "https://komga.example.test"
        val bookOrbitRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val komgaRepository = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Authenticated,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(
            repository = bookOrbitRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> komgaRepository },
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean = true
                    override suspend fun restoreCurrentProfileSession(): Boolean = true
                }
            }
        )

        coordinator.changeServer(komgaUrl, providerId = PROVIDER_KOMGA)
        advanceUntilIdle()

        assertEquals(komgaUrl, komgaRepository.serverUrl)
        assertFalse(coordinator.screen.value is AppScreen.Login)
    }

    @Test
    fun `a server change gives the next library a new session generation`() = runTest {
        val komgaRepository = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Authenticated,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(serverUrl = serverUrl, loadLibrariesResult = listOf(library)),
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> komgaRepository },
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean = true
                    override suspend fun restoreCurrentProfileSession(): Boolean = true
                }
            }
        )
        coordinator.loadBrowser()
        advanceUntilIdle()
        val before = (coordinator.screen.value as AppScreen.Browser).browserState.sessionGeneration

        coordinator.changeServer("https://komga.example.test", providerId = PROVIDER_KOMGA)
        advanceUntilIdle()

        val after = (coordinator.screen.value as AppScreen.Browser).browserState.sessionGeneration
        assertNotEquals(before, after)
    }

    @Test
    fun `signing out and back in gives the library a new session generation`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()
        val before = (coordinator.screen.value as AppScreen.Browser).browserState.sessionGeneration

        coordinator.signOut()
        advanceUntilIdle()
        assertTrue(coordinator.screen.value is AppScreen.Login)
        repository.sessionState = SessionState.Authenticated
        coordinator.refreshLoginState()
        advanceUntilIdle()

        val after = (coordinator.screen.value as AppScreen.Browser).browserState.sessionGeneration
        assertNotEquals(before, after)
    }

    @Test
    fun `signing in again after the session expired gives the library a new session generation`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()
        val before = (coordinator.screen.value as AppScreen.Browser).browserState.sessionGeneration

        // The session expires without a sign-out; another account may sign in next.
        repository.sessionState = SessionState.Unauthenticated
        repository.loadLibrariesError = AuthenticationRequiredException()
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertTrue(coordinator.screen.value is AppScreen.Login)
        repository.sessionState = SessionState.Authenticated
        repository.loadLibrariesError = null
        coordinator.submitLogin("other-reader", "secret")
        advanceUntilIdle()

        val after = (coordinator.screen.value as AppScreen.Browser).browserState.sessionGeneration
        assertNotEquals(before, after)
    }

    @Test
    fun `a coordinator created again in the same process never reuses a session generation`() = runTest {
        val revisions = LocalBooksRevisions()
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        suspend fun AppCoordinator.signOutAndIn(): Int {
            signOut()
            advanceUntilIdle()
            repository.sessionState = SessionState.Authenticated
            refreshLoginState()
            advanceUntilIdle()
            return (screen.value as AppScreen.Browser).browserState.sessionGeneration
        }
        val before = AppCoordinator(repository, StandardTestDispatcher(testScheduler), localBooksRevisions = revisions)
        before.loadBrowser()
        advanceUntilIdle()
        val used = before.signOutAndIn()
        assertTrue(used > 0)

        // After a language change, the activity makes a new coordinator on the same account.
        val after = AppCoordinator(repository, StandardTestDispatcher(testScheduler), localBooksRevisions = revisions)
        after.loadBrowser()
        advanceUntilIdle()
        assertEquals(used, (after.screen.value as AppScreen.Browser).browserState.sessionGeneration)
        assertTrue(after.signOutAndIn() > used)
    }

    @Test
    fun `change server restores a reachable BookOrbit replacement without reopening login`() = runTest {
        val bookOrbitUrl = "https://bookorbit.example.test"
        val komgaRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val bookOrbitRepository = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Authenticated,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(
            repository = komgaRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> bookOrbitRepository },
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean = true
                    override suspend fun restoreCurrentProfileSession(): Boolean = true
                }
            }
        )

        coordinator.changeServer(bookOrbitUrl, providerId = PROVIDER_BOOKORBIT)
        advanceUntilIdle()

        assertEquals(bookOrbitUrl, bookOrbitRepository.serverUrl)
        assertFalse(coordinator.screen.value is AppScreen.Login)
    }

    @Test
    fun `change server keeps an expired saved session on login`() = runTest {
        val replacement = "https://expired.example.test"
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacementRepository = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated
        )
        val coordinator = AppCoordinator(
            repository = currentRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacementRepository },
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean = true

                    override suspend fun restoreCurrentProfileSession(): Boolean = true
                }
            }
        )

        coordinator.changeServer(replacement)
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Login)
        assertEquals(1, replacementRepository.clearSessionCalls)
    }

    @Test
    fun `change server validates the current session before saving it`() = runTest {
        val events = mutableListOf<String>()
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl).apply {
            onSessionState = { events += "current-session" }
        }
        val replacementRepository = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Authenticated,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        ).apply {
            onSessionState = { events += "target-session" }
        }
        val coordinator = AppCoordinator(
            repository = currentRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacementRepository },
            providerSessionModuleResolver = {
                object : ProviderSessionModule {
                    override suspend fun saveCurrentProfileSession(): Boolean {
                        events += "save"
                        return true
                    }

                    override suspend fun restoreCurrentProfileSession(): Boolean {
                        events += "restore"
                        return true
                    }
                }
            }
        )

        coordinator.changeServer("https://target.example.test")
        advanceUntilIdle()

        assertEquals(listOf("current-session", "save", "restore", "target-session"), events)
    }

    @Test
    fun `choosing the server already in use reconnects instead of clearing it`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            checkServerResult = ServerCheckResult.UnreachableHost
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.changeServer("$serverUrl/")
        advanceUntilIdle()

        assertEquals(0, repository.clearServerCalls)
        assertEquals("the current server is reconnected, not re-validated as a switch", 0, repository.checkServerCalls)
        assertEquals(serverUrl, repository.serverUrl)
        assertFalse(coordinator.screen.value is AppScreen.ServerSetup)
    }

    @Test
    fun `changing provider at the same address is a real switch`() = runTest {
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.changeServer(serverUrl, providerId = PROVIDER_KOMGA)
        advanceUntilIdle()

        assertEquals(1, repository.checkServerCalls)
        assertEquals(1, repository.clearServerCalls)
    }

    @Test
    fun `continuing setup after a failed switch keeps the current server until the target is reachable`() = runTest {
        val replacement = "https://replacement.example.test"
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            checkServerResult = ServerCheckResult.UnreachableHost
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.saveServer(replacement)
        advanceUntilIdle()
        assertEquals(0, repository.clearServerCalls)
        assertEquals(serverUrl, repository.serverUrl)
        assertTrue(coordinator.screen.value is AppScreen.ServerSetup)

        // Once the replacement is reachable, the previous server's session is cleared first.
        repository.checkServerResult = ServerCheckResult.Reachable
        coordinator.saveServer(replacement)
        advanceUntilIdle()
        assertEquals(1, repository.clearServerCalls)
    }

    @Test
    fun `change server leaves the replacement prefilled when its validation fails`() = runTest {
        val replacement = "https://unreachable.example.test"
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            checkServerResult = ServerCheckResult.UnreachableHost
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.changeServer(replacement)
        advanceUntilIdle()

        // Nothing is cleared before the replacement is reachable: the current server, its session,
        // caches and unsynced progress stay as they were.
        assertEquals(0, repository.clearServerCalls)
        assertEquals(serverUrl, repository.serverUrl)
        assertEquals(
            AppScreen.ServerSetup(
                serverUrl = replacement,
                message = "The server host could not be resolved.",
                providerId = PROVIDER_BOOKORBIT
            ),
            coordinator.screen.value
        )
    }

    @Test
    fun `select library resumes after authentication recovers`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadBooksError = AuthenticationRequiredException()
        ).apply {
            loadLibrariesResult = listOf(library)
            loadBooksResult = listOf(book)
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.selectLibrary(library.id)
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertTrue(loginScreen.message.orEmpty().contains("continue in this library"))

        repository.loadBooksError = null
        repository.sessionState = SessionState.Authenticated

        coordinator.refreshLoginState()
        advanceUntilIdle()

        val browserScreen = coordinator.screen.value as AppScreen.Browser
        assertEquals(library.id, browserScreen.browserState.selectedLibraryId)
        assertEquals(listOf(book), browserScreen.browserState.books)
    }

    @Test
    fun `download resumes after authentication recovers`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            downloadError = AuthenticationRequiredException()
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.downloadBook(book)
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertTrue(loginScreen.message.orEmpty().contains("continue downloading ${book.title}"))

        repository.downloadError = null
        repository.sessionState = SessionState.Authenticated

        coordinator.refreshLoginState()
        advanceUntilIdle()

        assertEquals(listOf(book, book), repository.downloadedBooks)
    }

    @Test
    fun `download permission denial keeps the user in the browser`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            downloadError = HttpRequestException(403, "download this title")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        coordinator.downloadBook(book)
        advanceUntilIdle()

        val browser = coordinator.screen.value as AppScreen.Browser
        assertTrue(browser.browserState.message.orEmpty().contains("don’t have permission"))
        assertTrue(book.fileId in browser.browserState.permissionDeniedDownloadFileIds)
        assertTrue(book.fileId !in browser.browserState.failedDownloadFileIds)
    }

    @Test
    fun `active download exposes determinate progress in browser state`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(downloadGate = gate)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        coordinator.downloadBook(book)
        runCurrent()

        val downloading = (coordinator.screen.value as AppScreen.Browser).browserState
        assertTrue(book.fileId in downloading.downloadingFileIds)
        assertEquals(0.5f, downloading.downloadProgressByFileId[book.fileId])

        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `active download keeps initiating title when book is absent from browser catalog`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeBookOrbitDataSource(downloadGate = gate)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = emptyList(),
                homeBooks = emptyList()
            )
        )

        coordinator.downloadBook(book)
        runCurrent()

        val downloading = (coordinator.screen.value as AppScreen.Browser).browserState
        val row = downloadTransferRows(downloading).single()
        assertEquals(book.title, row.book.title)
        assertTrue(row.isActive)

        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `deleting a local copy updates open detail state without a catalog reload`() = runTest {
        val downloadedBook = book.copy(localPath = "/downloads/sample.epub")
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            localBooksRevisions = LocalBooksRevisions()
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = emptyList()
            )
        )

        coordinator.deleteLocalCopy(downloadedBook)
        advanceUntilIdle()

        val browser = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(downloadedBook), repository.deletedLocalBooks)
        assertTrue(browser.localFilePathOverrides.containsKey(requireNotNull(book.fileId)))
        assertEquals(null, browser.localFilePathOverrides[book.fileId])
        assertEquals(1, browser.localBooksRevision)
        assertEquals(mapOf(requireNotNull(book.fileId) to 1), browser.localCopyRemovedAtRevision)
    }

    @Test
    fun `the local books revision never goes back when the library is rebuilt`() = runTest {
        val downloadedBook = book.copy(localPath = "/downloads/sample.epub")
        val snapshot = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(book)
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = snapshot,
            loadLibrariesError = IOException("offline")
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            localBooksRevisions = LocalBooksRevisions()
        )
        coordinator.bootstrapIntoBrowser(snapshot)
        coordinator.deleteLocalCopy(downloadedBook)
        advanceUntilIdle()
        assertEquals(1, (coordinator.screen.value as AppScreen.Browser).browserState.localBooksRevision)

        // A failed refresh falls back to the saved snapshot, which was saved at revision 0.
        coordinator.loadBrowser()
        advanceUntilIdle()

        val browser = (coordinator.screen.value as AppScreen.Browser).browserState
        assertTrue(browser.isOfflineSnapshot)
        assertEquals(1, browser.localBooksRevision)
        // The removal survives the snapshot too.
        assertEquals(mapOf(requireNotNull(book.fileId) to 1), browser.localCopyRemovedAtRevision)
        assertTrue(browser.localFilePathOverrides.containsKey(book.fileId))
    }

    @Test
    fun `local copy removals survive a library reload with or without a library`() = runTest {
        val downloadedBook = book.copy(localPath = "/downloads/sample.epub")
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl).apply {
            loadLibrariesResult = listOf(library)
        }
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            localBooksRevisions = LocalBooksRevisions()
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = emptyList())
        )
        coordinator.deleteLocalCopy(downloadedBook)
        advanceUntilIdle()
        val fileId = requireNotNull(book.fileId)

        coordinator.loadBrowser()
        advanceUntilIdle()
        val reloaded = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(library.id, reloaded.selectedLibraryId)
        assertEquals(mapOf(fileId to 1), reloaded.localCopyRemovedAtRevision)
        assertTrue(reloaded.localFilePathOverrides.containsKey(fileId))

        repository.loadLibrariesResult = emptyList()
        coordinator.loadBrowser()
        advanceUntilIdle()
        val noLibrary = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(null, noLibrary.selectedLibraryId)
        assertEquals(mapOf(fileId to 1), noLibrary.localCopyRemovedAtRevision)
        assertTrue(noLibrary.localFilePathOverrides.containsKey(fileId))
    }

    @Test
    fun `a coordinator created again in the same process carries on the revision and removals`() = runTest {
        val revisions = LocalBooksRevisions()
        val first = book.copy(localPath = "/downloads/first.epub")
        val second = book.copy(id = "book-2", fileId = "file-2", localPath = "/downloads/second.epub")
        val state = BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = emptyList())
        val before = AppCoordinator(FakeBookOrbitDataSource(), StandardTestDispatcher(testScheduler), localBooksRevisions = revisions)
        before.bootstrapIntoBrowser(state)
        before.deleteLocalCopy(first)
        advanceUntilIdle()

        // After a language change, the activity makes a new coordinator.
        val offline = FakeBookOrbitDataSource(serverUrl = serverUrl, loadLibrariesError = IOException("offline"))
        val after = AppCoordinator(offline, StandardTestDispatcher(testScheduler), localBooksRevisions = revisions)
        after.loadBrowser()
        advanceUntilIdle()
        // Rebuilt from scratch, with no cache, the state still has the revision and the removal.
        val rebuilt = (after.screen.value as AppScreen.Browser).browserState
        assertEquals(1, rebuilt.localBooksRevision)
        assertEquals(mapOf(requireNotNull(first.fileId) to 1), rebuilt.localCopyRemovedAtRevision)

        after.bootstrapIntoBrowser(state)
        after.deleteLocalCopy(second)
        advanceUntilIdle()
        val browser = (after.screen.value as AppScreen.Browser).browserState
        assertEquals(2, browser.localBooksRevision)
        assertEquals(mapOf(requireNotNull(first.fileId) to 1, "file-2" to 2), browser.localCopyRemovedAtRevision)
    }

    @Test
    fun `downloading a removed copy again in the app clears its removal`() = runTest {
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            localBooksRevisions = LocalBooksRevisions()
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = listOf(book))
        )
        coordinator.deleteLocalCopy(book.copy(localPath = "/downloads/sample.epub"))
        advanceUntilIdle()
        val fileId = requireNotNull(book.fileId)
        assertEquals(mapOf(fileId to 1), (coordinator.screen.value as AppScreen.Browser).browserState.localCopyRemovedAtRevision)

        coordinator.downloadBook(book)
        advanceUntilIdle()

        val browser = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(emptyMap<String, Int>(), browser.localCopyRemovedAtRevision)
        assertTrue(browser.localFilePathOverrides[fileId] != null)
    }

    @Test
    fun `bulk local deletion reconciles successes and reports partial failures`() = runTest {
        val first = book.copy(localPath = "/downloads/first.epub")
        val second = book.copy(
            id = "book-2",
            fileId = "file-2",
            title = "Second Book",
            localPath = "/downloads/second.epub"
        )
        val repository = FakeBookOrbitDataSource(
            deleteLocalErrorsByBookId = mapOf(second.id to IOException("File is locked."))
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            localBooksRevisions = LocalBooksRevisions()
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(first, second)
            )
        )

        coordinator.deleteLocalCopies(listOf(first, second))
        advanceUntilIdle()

        val browser = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(first), repository.deletedLocalBooks)
        assertEquals(null, browser.books.first { it.id == first.id }.localPath)
        assertEquals(second.localPath, browser.books.first { it.id == second.id }.localPath)
        assertTrue(browser.localFilePathOverrides.containsKey(requireNotNull(first.fileId)))
        assertFalse(browser.localFilePathOverrides.containsKey(requireNotNull(second.fileId)))
        assertEquals(1, browser.localBooksRevision)
        assertEquals(mapOf(requireNotNull(first.fileId) to 1), browser.localCopyRemovedAtRevision)
        assertEquals(
            "Removed 1 of 2 local copies. 1 could not be removed.",
            browser.message
        )
    }

    @Test
    fun `dismissing a browser message clears it immediately`() = runTest {
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                message = "Refresh failed."
            )
        )

        coordinator.dismissBrowserMessage()

        val browser = coordinator.screen.value as AppScreen.Browser
        assertEquals(null, browser.browserState.message)
    }

    @Test
    fun `load browser redirects to login when browsing session expires`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertEquals(serverUrl, loginScreen.serverUrl)
        assertTrue(loginScreen.message.orEmpty().contains("continue browsing"))
    }

    @Test
    fun `offline browser session action routes back to sign in instead of clearing the server`() = runTest {
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                isOfflineSnapshot = true
            )
        )

        coordinator.onBrowserSessionAction()
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertTrue(loginScreen.message.orEmpty().contains("Sign in again"))
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `explicit sign in from cached browser stays on login until authentication succeeds`() = runTest {
        val cachedState = BrowserState(
            serverUrl = serverUrl,
            libraries = listOf(library),
            selectedLibraryId = library.id,
            books = listOf(book),
            isOfflineSnapshot = true
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = cachedState
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(cachedState)

        coordinator.beginSignIn()
        advanceUntilIdle()
        assertTrue(coordinator.screen.value is AppScreen.Login)

        coordinator.refreshLoginState()
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertTrue(login.message.orEmpty().contains("Waiting for an authenticated session"))
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `submit login verifies the session and resumes the browser`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()
        coordinator.submitLogin("reader", "secret")
        advanceUntilIdle()

        assertEquals(listOf("reader" to "secret"), repository.loginCalls)
        val browser = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(library), browser.browserState.libraries)
        assertEquals(listOf(book), browser.browserState.books)
        assertTrue(repository.sessionStateRequested)
    }

    @Test
    fun `submit login keeps credentials failure on login`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            loginError = InvalidCredentialsException()
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()
        coordinator.submitLogin("reader", "wrong")
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertTrue(login.message.orEmpty().contains("username or password"))
        assertFalse(login.isSubmitting)
    }

    @Test
    fun `preview starts at the beginning and does not persist reader state or progress`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            buildReaderResult = ReaderState(
                book = book,
                lastKnownPosition = 84_000L,
                pageIndex = 8,
                progressPercent = 42f
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        coordinator.previewBook(book)
        advanceUntilIdle()

        val preview = coordinator.screen.value as AppScreen.Reader
        assertEquals(ReaderLaunchMode.PREVIEW, preview.readerState.launchMode)
        assertEquals(0L, preview.readerState.lastKnownPosition)
        assertEquals(0, preview.readerState.pageIndex)
        assertNull(preview.readerState.progressPercent)
        assertTrue(repository.savedActiveReaders.isEmpty())

        coordinator.onProgress(book, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        advanceUntilIdle()
        coordinator.closeReader()
        advanceUntilIdle()

        assertTrue(repository.savedActiveReaders.isEmpty())
        assertTrue(repository.queuedProgress.isEmpty())
        assertEquals(0, repository.clearActiveReaderCalls)
    }

    @Test
    fun `preview to read promotes progress and refreshes continue reading`() = runTest {
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book)
            )
        )

        coordinator.previewBook(book)
        advanceUntilIdle()
        coordinator.onPreviewProgress(book, position = 90_000L, pageIndex = 9, progressPercent = 50f)

        val promoted = coordinator.screen.value as AppScreen.Reader
        assertEquals(ReaderLaunchMode.NORMAL, promoted.readerState.launchMode)
        coordinator.closeReader()

        val restored = coordinator.screen.value as AppScreen.Browser
        assertEquals(50f, restored.browserState.homeBooks.single().progressPercent)
        advanceUntilIdle()

        assertEquals(listOf(book), repository.queuedProgress)
        assertTrue(repository.syncPendingProgressCalls >= 1)
    }

    @Test
    fun `reader progress is captured before close and synced before browser refresh`() = runTest {
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))

        coordinator.onProgress(book, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        advanceUntilIdle()

        assertEquals(listOf(book), repository.queuedProgress)
        assertTrue(repository.syncPendingProgressCalls >= 1)
        assertEquals(1, repository.clearActiveReaderCalls)
    }

    @Test
    fun `reopening at the server's page lets a close back on this device's old page queue again`() = runTest {
        val pdf = book.copy(format = "pdf", mediaKind = MediaKind.PDF)
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = pdf),
            buildReaderResult = ReaderState(book = pdf, pageIndex = 10)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(pdf),
                isOfflineSnapshot = false
            )
        )
        coordinator.openBook(pdf)
        advanceUntilIdle()
        coordinator.onProgress(pdf, position = 0L, pageIndex = 10, progressPercent = 3.8f)
        coordinator.closeReader()
        advanceUntilIdle()

        // Another device went back to page 7 and this open follows it, with no full refresh between.
        repository.buildReaderResult = ReaderState(book = pdf, pageIndex = 6, followInitialPage = true)
        coordinator.openBook(pdf)
        advanceUntilIdle()
        coordinator.onProgress(pdf, position = 0L, pageIndex = 10, progressPercent = 3.8f)
        coordinator.closeReader()
        advanceUntilIdle()

        assertEquals(listOf(10, 10), repository.queuedProgressPages)
    }

    @Test
    fun `reopening at this device's own page still skips an unchanged close`() = runTest {
        val pdf = book.copy(format = "pdf", mediaKind = MediaKind.PDF)
        val repository = FakeBookOrbitDataSource(
            bookDetailResult = BookDetailInfo(book = pdf),
            buildReaderResult = ReaderState(book = pdf, pageIndex = 10)
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(pdf),
                isOfflineSnapshot = false
            )
        )
        coordinator.openBook(pdf)
        advanceUntilIdle()
        coordinator.onProgress(pdf, position = 0L, pageIndex = 10, progressPercent = 3.8f)
        coordinator.closeReader()
        advanceUntilIdle()

        coordinator.openBook(pdf)
        advanceUntilIdle()
        coordinator.onProgress(pdf, position = 0L, pageIndex = 10, progressPercent = 3.8f)
        coordinator.closeReader()
        advanceUntilIdle()

        assertEquals(listOf(10), repository.queuedProgressPages)
    }

    @Test
    fun `adjacent comic preparation does not wait for pending progress sync`() = runTest {
        val current = book.copy(
            mediaKind = MediaKind.COMIC,
            format = "cbz",
            seriesId = "series-1",
            seriesName = "Series",
            seriesIndex = 1.0
        )
        val next = current.copy(id = "book-2", fileId = "file-2", title = "Volume 2", seriesIndex = 2.0)
        val repository = FakeBookOrbitDataSource()
        val syncStarted = CompletableDeferred<Unit>()
        val syncGate = CompletableDeferred<Unit>()
        repository.syncPendingProgressStarted = syncStarted
        repository.syncPendingProgressGate = syncGate
        val readerModule = object : ReaderModule {
            override suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption>) = book
            override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean) = ReaderState(book)
            override suspend fun buildComicReaderState(
                book: BookSummary,
                localOnly: Boolean,
                sourcePreference: ComicReaderSourcePreference
            ) = ReaderState(book, comicPageCount = 57)
            override suspend fun prepareEpubImageLibrarySource(
                book: BookSummary,
                allowRemoteCache: Boolean
            ) = EpubImageLibrarySourceResult.Unavailable("not used")
            override suspend fun restoreActiveReaderState(
                session: ActiveReaderSession,
                localOnly: Boolean
            ): ReaderState? = null
        }
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            readerModuleResolver = { readerModule }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current, next)
            )
        )

        val preparation = async {
            coordinator.prepareAdjacentPaginatedComicVolume(
                ReaderState(current, comicPageCount = 57),
                ComicVolumeNavigationDirection.NEXT
            )
        }
        runCurrent()

        assertTrue(syncStarted.isCompleted)
        assertTrue("neighbor preparation should finish while upload is pending", preparation.isCompleted)
        assertEquals(next.id, preparation.await()?.book?.id)
        assertFalse(syncGate.isCompleted)

        syncGate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `audio close clears active reader without waiting for pending progress sync`() = runTest {
        val audiobook = book.copy(mediaKind = MediaKind.AUDIO, format = "m4b")
        val repository = FakeBookOrbitDataSource()
        val syncStarted = CompletableDeferred<Unit>()
        val syncGate = CompletableDeferred<Unit>()
        repository.syncPendingProgressStarted = syncStarted
        repository.syncPendingProgressGate = syncGate
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(audiobook)
            )
        )

        coordinator.onAudioPlaybackProgress(audiobook, position = 90_000L, progressPercent = 50f, launchMode = ReaderLaunchMode.NORMAL)
        runCurrent()
        coordinator.onAudioPlaybackClosed(audiobook, ReaderLaunchMode.NORMAL)
        runCurrent()

        assertTrue(syncStarted.isCompleted)
        assertEquals(1, repository.clearActiveReaderCalls)
        assertFalse(syncGate.isCompleted)

        syncGate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `continuous comic results complete outgoing book and persist active page`() = runTest {
        val completedBook = book.copy(
            id = "comic-a",
            fileId = "file-a",
            format = "CBZ",
            mediaKind = MediaKind.COMIC
        )
        val activeBook = book.copy(
            id = "comic-b",
            fileId = "file-b",
            format = "CBZ",
            mediaKind = MediaKind.COMIC
        )
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook(completedBook.id, completedBook.fileId, 3),
                ContinuousComicStreamBook(activeBook.id, activeBook.fileId, 3)
            )
        )
        val tracker = ContinuousComicProgressTracker(pages)
        tracker.recordPage(0)
        tracker.recordPage(3)
        tracker.recordPage(4)
        val updates = continuousComicProgressUpdates(
            progressResults = continuousComicProgressResultPayload(tracker.progressPages()),
            continuousSources = listOf(
                ContinuousComicReaderSource(completedBook, null, null, 3, 0),
                ContinuousComicReaderSource(activeBook, null, null, 3, 0)
            ),
            fallbackBook = activeBook
        )
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(completedBook, activeBook)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = activeBook)))

        updates.forEach { progress ->
            coordinator.onContinuousComicProgress(
                progress.book,
                position = 0L,
                pageIndex = progress.pageIndex,
                progressPercent = progress.percent
            )
        }
        coordinator.closeReader()

        val booksById = (coordinator.screen.value as AppScreen.Browser).browserState.books.associateBy { it.id }
        assertEquals(100f, booksById.getValue(completedBook.id).progressPercent)
        assertEquals(BookReadStatus.READ, booksById.getValue(completedBook.id).readStatus)
        assertEquals(2, booksById.getValue(completedBook.id).progressPageIndex)
        assertEquals(50f, booksById.getValue(activeBook.id).progressPercent)
        assertEquals(BookReadStatus.READING, booksById.getValue(activeBook.id).readStatus)
        assertEquals(1, booksById.getValue(activeBook.id).progressPageIndex)
        advanceUntilIdle()
        assertEquals(listOf(completedBook.id), repository.markedReadBooks.map { it.id })
    }

    @Test
    fun `regular comic progress does not auto mark read`() = runTest {
        val comic = book.copy(format = "CBZ", mediaKind = MediaKind.COMIC)
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = comic)))

        coordinator.onProgress(comic, position = 0L, pageIndex = 4, progressPercent = 100f)
        advanceUntilIdle()

        assertTrue(repository.markedReadBooks.isEmpty())
    }

    @Test
    fun `provider local progress refreshes local-books Home while browsing`() = runTest {
        val epub = book.copy(format = "EPUB", mediaKind = MediaKind.EPUB)
        val repository = FakeBookOrbitDataSource()
        val progressModule = object : ReadingProgressModule {
            override val refreshesLocalBooksHomeAfterProgress = true
            override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) = Unit
            override suspend fun pendingProgressCount() = 0
            override suspend fun syncPendingProgress() = SyncAttemptResult.Unsupported
        }
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            readingProgressModuleResolver = { progressModule }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(epub),
                localBooksRevision = 3
            )
        )
        val initialRevision = (coordinator.screen.value as AppScreen.Browser).browserState.localBooksRevision
        coordinator.onProgress(epub, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        advanceUntilIdle()

        val browser = (coordinator.screen.value as AppScreen.Browser).browserState
        assertTrue(browser.localBooksRevision > initialRevision)
    }

    @Test
    fun `provider local progress does not leave reader while Home refresh is enabled`() = runTest {
        val epub = book.copy(format = "EPUB", mediaKind = MediaKind.EPUB)
        val repository = FakeBookOrbitDataSource()
        val progressModule = object : ReadingProgressModule {
            override val refreshesLocalBooksHomeAfterProgress = true
            override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) = Unit
            override suspend fun pendingProgressCount() = 0
            override suspend fun syncPendingProgress() = SyncAttemptResult.Unsupported
        }
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            readingProgressModuleResolver = { progressModule }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(epub)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = epub)))

        coordinator.onProgress(epub, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Reader)
    }

    @Test
    fun `close reader still cleans up when final progress queueing fails`() = runTest {
        val epub = book.copy(format = "EPUB", mediaKind = MediaKind.EPUB)
        val repository = FakeBookOrbitDataSource(
            queueProgressError = IllegalStateException("synthetic missing CFI")
        )
        val clearCalls = mutableListOf<Unit>()
        val lifecycle = object : ReaderLifecycleModule {
            override suspend fun saveActiveReader(
                serverUrl: String,
                book: BookSummary,
                launchMode: ReaderLaunchMode
            ) = Unit

            override suspend fun clearActiveReader() {
                clearCalls += Unit
            }

            override suspend fun readActiveReaderSession(serverUrl: String): ActiveReaderSession? = null
            override suspend fun saveEpubReaderPosition(serverUrl: String, book: BookSummary) = Unit
            override suspend fun clearEpubReaderPosition(serverUrl: String, book: BookSummary) = Unit
            override suspend fun restoreEpubReaderPosition(serverUrl: String, state: ReaderState): ReaderState = state
        }
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            readerLifecycleModule = lifecycle
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(epub)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = epub, launchMode = ReaderLaunchMode.NORMAL)))
        assertEquals(ReaderLaunchMode.NORMAL, (coordinator.screen.value as AppScreen.Reader).readerState.launchMode)

        coordinator.onProgress(epub, position = 0L, pageIndex = 0, progressPercent = 42.5f)
        advanceUntilIdle()
        coordinator.closeReader()
        advanceUntilIdle()

        assertEquals(1, clearCalls.size)
        assertTrue(repository.queuedProgress.isEmpty())
    }

    @Test
    fun `close reader restores cached browser before background work runs`() = runTest {
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                homeBooks = listOf(book)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))
        coordinator.onProgress(book, position = 90_000L, pageIndex = 9, progressPercent = 50f)

        coordinator.closeReader()

        val restored = coordinator.screen.value as AppScreen.Browser
        assertTrue(restored.browserState.isRefreshing)
        assertEquals(50f, restored.browserState.books.single().progressPercent)
        assertEquals(50f, restored.browserState.homeBooks.single().progressPercent)
        assertTrue(repository.queuedProgress.isEmpty())
        assertEquals(0, repository.syncPendingProgressCalls)
        assertEquals(0, repository.clearActiveReaderCalls)

        advanceUntilIdle()

        assertEquals(listOf(book), repository.queuedProgress)
        assertTrue(repository.syncPendingProgressCalls >= 1)
        assertEquals(1, repository.clearActiveReaderCalls)
    }

    @Test
    fun `live progress updates cached home shelf books and series`() = runTest {
        val audiobook = book.copy(format = "m4b", mediaKind = MediaKind.AUDIO)
        val coordinator = AppCoordinator(
            FakeBookOrbitDataSource(),
            StandardTestDispatcher(testScheduler)
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = emptyList(),
                homeShelves = HomeShelfData(
                    booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(audiobook)),
                    seriesBySection = mapOf(HomeSection.RECENTLY_ADDED_SERIES to listOf(audiobook))
                )
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = audiobook)))

        coordinator.onProgress(audiobook, position = 90_000L, pageIndex = 0, progressPercent = 50f)
        advanceUntilIdle()
        coordinator.minimizeAudioReader()

        val shelves = (coordinator.screen.value as AppScreen.Browser).browserState.homeShelves
        assertEquals(50f, shelves.booksBySection[HomeSection.CURRENTLY_READING]?.single()?.progressPercent)
        assertEquals(50f, shelves.seriesBySection[HomeSection.RECENTLY_ADDED_SERIES]?.single()?.progressPercent)
    }

    @Test
    fun `currently reading keeps just read book first after stale catalog refresh`() = runTest {
        val justRead = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(justRead, other)
        ).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(justRead, other)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = justRead)))

        coordinator.onProgress(justRead, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()

        val restored = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(justRead.id, other.id), currentlyReadingBooks(restored.homeBooks, limit = null).map { it.id })

        advanceUntilIdle()

        assertTrue(repository.syncPendingProgressCalls > 0)
        assertEquals(listOf(library.id), repository.refreshedLibraryIds)
        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(justRead.id, other.id), currentlyReadingBooks(refreshed.homeBooks, limit = null).map { it.id })
    }

    @Test
    fun `currently reading preserves order when server timestamp differs by less than a second`() = runTest {
        val justRead = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(loadLibrariesResult = listOf(library)).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(justRead, other)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = justRead)))
        coordinator.onProgress(justRead, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()

        val restored = (coordinator.screen.value as AppScreen.Browser).browserState
        val localReadAt = requireNotNull(restored.homeBooks.single { it.id == justRead.id }.lastReadAtMillis)
        val nearbyBook = other.copy(lastReadAtMillis = localReadAt - 500L)
        val localBooks = restored.homeBooks.map { if (it.id == other.id) nearbyBook else it }
        // Establish exact sub-second timestamps after the coordinator captures the wall clock.
        coordinator.bootstrapIntoBrowser(restored.copy(books = localBooks, homeBooks = localBooks))
        repository.loadBooksResult = listOf(
            justRead.copy(lastReadAtMillis = localReadAt - 900L, progressPercent = 50f),
            nearbyBook
        )
        assertEquals(listOf(justRead.id, other.id), currentlyReadingBooks(localBooks, limit = null).map { it.id })

        advanceUntilIdle()

        assertTrue(repository.syncPendingProgressCalls > 0)
        assertEquals(listOf(library.id), repository.refreshedLibraryIds)
        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(justRead.id, other.id), currentlyReadingBooks(refreshed.homeBooks, limit = null).map { it.id })
    }

    @Test
    fun `two local reads keep subsecond order across server refresh and restart`() = runTest {
        val first = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 1_002_000L)
        val second = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 1_003_000L
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(second, first)
        ).apply {
            selectedLibraryId = library.id
        }
        repository.recordReadingActivity(serverUrl, ReadingActivityKey(library.id, first.id), 1_000_900L)
        repository.recordReadingActivity(serverUrl, ReadingActivityKey(library.id, second.id), 1_000_500L)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.loadBrowser()
        advanceUntilIdle()
        val initial = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(listOf(second.id, first.id), currentlyReadingBooks(initial, limit = null).map { it.id })

        repository.loadBooksResult = listOf(
            second.copy(lastReadAtMillis = 1_004_000L),
            first.copy(lastReadAtMillis = 1_004_000L)
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(listOf(second.id, first.id), currentlyReadingBooks(refreshed, limit = null).map { it.id })

        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        val afterRestart = (restarted.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(listOf(second.id, first.id), currentlyReadingBooks(afterRestart, limit = null).map { it.id })
    }

    @Test
    fun `currently reading retains local activity order after coordinator restart`() = runTest {
        val justRead = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(justRead, other)
        ).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(justRead, other)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = justRead)))
        coordinator.onProgress(justRead, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()

        val beforeRestart = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(justRead.id, other.id), currentlyReadingBooks(beforeRestart.homeBooks, limit = null).map { it.id })
        advanceUntilIdle()

        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()

        val afterRestart = (restarted.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(justRead.id, other.id), currentlyReadingBooks(afterRestart.homeBooks, limit = null).map { it.id })
    }

    @Test
    fun `reading activity is restored from disk by a new repository and coordinator`() = runTest {
        val directory = Files.createTempDirectory("coordinator-reading-activity").toFile()
        val store = ReadingActivityStore(directory)
        try {
            val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
            val other = book.copy(
                id = "book-2",
                fileId = "file-2",
                readStatus = BookReadStatus.READING,
                lastReadAtMillis = 200L
            )
            val repository = FakeBookOrbitDataSource(
                loadLibrariesResult = listOf(library),
                loadBooksResult = listOf(current, other),
                readingActivityStore = store
            ).apply { selectedLibraryId = library.id }
            val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
            coordinator.bootstrapIntoBrowser(
                BrowserState(
                    serverUrl = serverUrl,
                    libraries = listOf(library),
                    selectedLibraryId = library.id,
                    books = listOf(current, other)
                )
            )
            coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
            coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
            coordinator.closeReader()
            val localTimestamp = requireNotNull(
                (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
                    .single { it.id == current.id }.lastReadAtMillis
            )
            advanceUntilIdle()
            assertEquals(localTimestamp, store.read(serverUrl)[ReadingActivityKey(library.id, current.id)])

            val newRepository = FakeBookOrbitDataSource(
                loadLibrariesResult = listOf(library),
                loadBooksResult = listOf(current, other),
                readingActivityStore = ReadingActivityStore(directory)
            ).apply { selectedLibraryId = library.id }
            val restarted = AppCoordinator(newRepository, StandardTestDispatcher(testScheduler))
            restarted.loadBrowser()
            advanceUntilIdle()
            val books = (restarted.screen.value as AppScreen.Browser).browserState.homeBooks
            assertEquals(localTimestamp, books.single { it.id == current.id }.lastReadAtMillis)
            assertEquals(listOf(current.id, other.id), currentlyReadingBooks(books, limit = null).map { it.id })

            restarted.removeFromCurrentlyReading(current)
            advanceUntilIdle()
            assertEquals(emptyMap<ReadingActivityKey, Long>(), store.read(serverUrl))
            newRepository.loadBooksResult = listOf(current.withReadingStateReset(), other)
            val afterReset = AppCoordinator(newRepository, StandardTestDispatcher(testScheduler))
            afterReset.loadBrowser()
            advanceUntilIdle()
            val resetBooks = (afterReset.screen.value as AppScreen.Browser).browserState.homeBooks
            assertEquals(listOf(other.id), currentlyReadingBooks(resetBooks, limit = null).map { it.id })
            assertNull(resetBooks.single { it.id == current.id }.lastReadAtMillis)
        } finally {
            store.clear()
            Files.delete(directory.toPath())
        }
    }

    @Test
    fun `offline startup applies persisted reading activity to cached books`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(
            sessionState = SessionState.Unavailable,
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current, other)
            )
        )
        repository.recordReadingActivity(serverUrl, ReadingActivityKey(library.id, current.id), 300L)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertTrue(state.isOfflineSnapshot)
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(state.homeBooks, limit = null).map { it.id })
    }

    @Test
    fun `reset reading state stays removed after refresh and coordinator restart`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(current, other)
        ).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current, other)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        advanceUntilIdle()

        coordinator.removeFromCurrentlyReading(current)
        advanceUntilIdle()
        assertEquals(listOf(current), repository.resetReadingStateBooks)
        assertTrue(repository.loadReadingActivity(serverUrl).isEmpty())
        val afterReset = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(other.id), currentlyReadingBooks(afterReset.homeBooks, limit = null).map { it.id })

        repository.loadBooksResult = listOf(current.withReadingStateReset(), other)
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val afterRefresh = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(other.id), currentlyReadingBooks(afterRefresh.homeBooks, limit = null).map { it.id })
        assertNull(afterRefresh.homeBooks.single { it.id == current.id }.lastReadAtMillis)

        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        val afterRestart = (restarted.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(other.id), currentlyReadingBooks(afterRestart.homeBooks, limit = null).map { it.id })
        assertNull(afterRestart.homeBooks.single { it.id == current.id }.lastReadAtMillis)
    }

    @Test
    fun `explicit nonreading statuses stay out of currently reading after refresh and restart`() = runTest {
        for (status in listOf(BookReadStatus.ON_HOLD, BookReadStatus.READ)) {
            val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
            val repository = FakeBookOrbitDataSource(
                loadLibrariesResult = listOf(library),
                loadBooksResult = listOf(current)
            ).apply {
                selectedLibraryId = library.id
            }
            val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
            coordinator.bootstrapIntoBrowser(
                BrowserState(
                    serverUrl = serverUrl,
                    libraries = listOf(library),
                    selectedLibraryId = library.id,
                    books = listOf(current)
                )
            )
            coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
            coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
            coordinator.closeReader()
            advanceUntilIdle()

            coordinator.setBookReadingStatus(current, status)
            advanceUntilIdle()
            assertTrue(repository.loadReadingActivity(serverUrl).isEmpty())
            val changed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks.single()
            assertEquals(status, changed.readStatus)
            assertTrue(currentlyReadingBooks(listOf(changed), limit = null).isEmpty())

            repository.loadBooksResult = listOf(changed)
            coordinator.refreshBrowser()
            advanceUntilIdle()
            val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
            assertEquals(status, refreshed.single().readStatus)
            assertTrue(currentlyReadingBooks(refreshed, limit = null).isEmpty())

            val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
            restarted.loadBrowser()
            advanceUntilIdle()
            val afterRestart = (restarted.screen.value as AppScreen.Browser).browserState.homeBooks
            assertEquals(status, afterRestart.single().readStatus)
            assertTrue(currentlyReadingBooks(afterRestart, limit = null).isEmpty())
        }
    }

    @Test
    fun `remote reading activity orders books without local activity`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(loadLibrariesResult = listOf(library)).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current, other)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        val local = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        val localReadAt = requireNotNull(local.single { it.id == current.id }.lastReadAtMillis)
        val remoteReadAt = localReadAt + 10_000L
        repository.loadBooksResult = listOf(
            current.copy(lastReadAtMillis = localReadAt - 1_000L, progressPercent = 75f),
            other.copy(lastReadAtMillis = remoteReadAt)
        )

        advanceUntilIdle()

        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(localReadAt, refreshed.single { it.id == current.id }.lastReadAtMillis)
        assertEquals(remoteReadAt, refreshed.single { it.id == other.id }.lastReadAtMillis)
        assertEquals(listOf(other.id, current.id), currentlyReadingBooks(refreshed, limit = null).map { it.id })

        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        val afterRestart = (restarted.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(localReadAt, afterRestart.single { it.id == current.id }.lastReadAtMillis)
        assertEquals(remoteReadAt, afterRestart.single { it.id == other.id }.lastReadAtMillis)
        assertEquals(listOf(other.id, current.id), currentlyReadingBooks(afterRestart, limit = null).map { it.id })
    }

    @Test
    fun `newer provider timestamp wins over persisted local activity`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(loadLibrariesResult = listOf(library)).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current, other)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        val local = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        val localReadAt = requireNotNull(local.single { it.id == current.id }.lastReadAtMillis)
        repository.loadBooksResult = listOf(
            current.copy(lastReadAtMillis = localReadAt + 10_000L, progressPercent = 75f),
            other.copy(lastReadAtMillis = localReadAt + 5_000L)
        )
        advanceUntilIdle()

        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(localReadAt + 10_000L, refreshed.single { it.id == current.id }.lastReadAtMillis)
        assertEquals(75f, refreshed.single { it.id == current.id }.progressPercent)
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(refreshed, limit = null).map { it.id })

        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        val afterRestart = (restarted.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(localReadAt + 10_000L, afterRestart.single { it.id == current.id }.lastReadAtMillis)
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(afterRestart, limit = null).map { it.id })
    }

    @Test
    fun `remote last read at one minute lead overtakes persisted local order and survives stale refresh`() = runTest {
        val remote = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100_000L)
        val local = book.copy(id = "book-2", fileId = "file-2", readStatus = BookReadStatus.READING, lastReadAtMillis = 130_000L)
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(remote, local)
        ).apply { selectedLibraryId = library.id }
        val remoteKey = ReadingActivityKey(library.id, remote.id)
        repository.recordReadingActivity(serverUrl, remoteKey, 100_000L)
        repository.recordReadingActivity(serverUrl, ReadingActivityKey(library.id, local.id), 130_000L)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()

        repository.loadBooksResult = listOf(
            remote.copy(lastReadAtMillis = 159_999L, serverLastReadAtMillis = 159_999L), local
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(100_000L, repository.loadReadingActivity(serverUrl)[remoteKey])
        assertEquals(listOf(remote.id, local.id), currentlyReadingBooks(
            (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null
        ).map { it.id })

        repository.loadBooksResult = listOf(
            remote.copy(lastReadAtMillis = 160_000L, serverLastReadAtMillis = 160_000L), local
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(160_000L, repository.loadReadingActivity(serverUrl)[remoteKey])
        assertEquals(listOf(remote.id, local.id), currentlyReadingBooks(
            (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null
        ).map { it.id })

        repository.loadBooksResult = listOf(
            remote.copy(lastReadAtMillis = 160_100L, serverLastReadAtMillis = 160_100L), local
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(160_100L, repository.loadReadingActivity(serverUrl)[remoteKey])

        repository.loadBooksResult = listOf(remote, local)
        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        assertEquals(listOf(remote.id, local.id), currentlyReadingBooks(
            (restarted.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null
        ).map { it.id })
        repository.loadBooksResult = listOf(
            remote.copy(lastReadAtMillis = 160_200L, serverLastReadAtMillis = 160_200L), local
        )
        restarted.refreshBrowser()
        advanceUntilIdle()
        assertEquals(160_200L, repository.loadReadingActivity(serverUrl)[remoteKey])
    }

    @Test
    fun `pending local progress and non-authoritative timestamps do not reconcile local activity`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 200_000L)
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(current),
            pendingProgressCountResult = 1
        ).apply { selectedLibraryId = library.id }
        val key = ReadingActivityKey(library.id, current.id)
        repository.recordReadingActivity(serverUrl, key, 100_000L)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertEquals(100_000L, repository.loadReadingActivity(serverUrl)[key])

        repository.loadBooksResult = listOf(current.copy(serverLastReadAtMillis = 200_000L))
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(100_000L, repository.loadReadingActivity(serverUrl)[key])

        repository.pendingProgressCountResult = 0
        repository.loadBooksResult = listOf(current)
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(100_000L, repository.loadReadingActivity(serverUrl)[key])
    }

    /* Requires a server acknowledgment that identifies the local read.
    @Test
    fun `remote reread overtakes a more recent local book after server acknowledgment`() = runTest {
        val remote = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 10_000L, progressPercent = 20f)
        val local = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 20_000L,
            progressPercent = 30f
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(remote, local)
        ).apply { selectedLibraryId = library.id }
        repository.recordReadingActivity(serverUrl, ReadingActivityKey(library.id, remote.id), 10_000L)
        repository.recordReadingActivity(serverUrl, ReadingActivityKey(library.id, local.id), 20_000L)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(local.id, remote.id),
            currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )

        repository.loadBooksResult = listOf(
            remote.copy(lastReadAtMillis = 30_000L, progressPercent = 70f),
            local
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()

        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(remote.id, local.id), currentlyReadingBooks(refreshed.homeBooks, limit = null).map { it.id })
        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(remote.id, local.id),
            currentlyReadingBooks((restarted.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )
    }

    @Test
    fun `delayed acknowledgment keeps local order until server activity is reflected`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L, progressPercent = 10f)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(current, other)
        ).apply { selectedLibraryId = library.id }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = listOf(current, other))
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        val localAt = requireNotNull((coordinator.screen.value as AppScreen.Browser)
            .browserState.homeBooks.single { it.id == current.id }.lastReadAtMillis)
        advanceUntilIdle()

        repeat(2) {
            coordinator.refreshBrowser()
            advanceUntilIdle()
            assertEquals(
                listOf(current.id, other.id),
                currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
            )
        }
        val acknowledgedAt = localAt - 250L
        repository.loadBooksResult = listOf(
            current.copy(lastReadAtMillis = acknowledgedAt, progressPercent = 50f),
            other.copy(lastReadAtMillis = localAt - 500L)
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val acknowledged = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(acknowledged, limit = null).map { it.id })

        val remoteAt = localAt + 10_000L
        repository.loadBooksResult = listOf(
            current.copy(lastReadAtMillis = remoteAt, progressPercent = 75f),
            other.copy(lastReadAtMillis = localAt + 5_000L)
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val afterRemoteRead = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(afterRemoteRead, limit = null).map { it.id })
        assertEquals(remoteAt, afterRemoteRead.single { it.id == current.id }.lastReadAtMillis)
    }

    */

    @Test
    fun `equal server timestamps retain previous shelf order across refresh and restart`() = runTest {
        val first = book.copy(id = "book-z", fileId = "file-z", readStatus = BookReadStatus.READING, lastReadAtMillis = 300L)
        val second = book.copy(id = "book-a", fileId = "file-a", readStatus = BookReadStatus.READING, lastReadAtMillis = 200L)
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(first, second)
        ).apply { selectedLibraryId = library.id }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(first.id, second.id),
            currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )

        repository.loadBooksResult = listOf(second.copy(lastReadAtMillis = 400L), first.copy(lastReadAtMillis = 400L))
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(first.id, second.id),
            currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )
        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(first.id, second.id),
            currentlyReadingBooks((restarted.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )
    }

    @Test
    fun `background reading activity orders ahead of cached books despite device clock skew`() = runTest {
        val other = book.copy(
            id = "book-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 5_000L
        )
        val repository = FakeBookOrbitDataSource(
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(other)
            )
        )
        val key = ReadingActivityKey(library.id, book.id)

        repository.recordBackgroundReadingActivity(serverUrl, key, 100L)

        assertEquals(5_001L, repository.loadReadingActivity(serverUrl)[key])
    }

    @Test
    fun `later unequal server activity updates the tie order used after another refresh`() = runTest {
        val first = book.copy(id = "book-z", fileId = "file-z", readStatus = BookReadStatus.READING, lastReadAtMillis = 300L)
        val second = book.copy(id = "book-a", fileId = "file-a", readStatus = BookReadStatus.READING, lastReadAtMillis = 200L)
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(first, second)
        ).apply { selectedLibraryId = library.id }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.loadBrowser()
        advanceUntilIdle()

        repository.loadBooksResult = listOf(first, second.copy(lastReadAtMillis = 400L))
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(second.id, first.id),
            currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )

        repository.loadBooksResult = listOf(first.copy(lastReadAtMillis = 500L), second.copy(lastReadAtMillis = 500L))
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(second.id, first.id),
            currentlyReadingBooks((restarted.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )
    }

    /* Requires a server acknowledgment that identifies the local read.
    @Test
    fun `server activity wins after acknowledgment despite device clock ahead`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L, progressPercent = 10f)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(current, other)
        ).apply { selectedLibraryId = library.id }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = listOf(current, other))
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        val deviceAt = requireNotNull((coordinator.screen.value as AppScreen.Browser)
            .browserState.homeBooks.single { it.id == current.id }.lastReadAtMillis)
        advanceUntilIdle()

        val serverAcknowledgedAt = deviceAt - 120_000L
        repository.loadBooksResult = listOf(
            current.copy(lastReadAtMillis = serverAcknowledgedAt, progressPercent = 50f),
            other.copy(lastReadAtMillis = serverAcknowledgedAt - 1_000L)
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertEquals(
            listOf(current.id, other.id),
            currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).map { it.id }
        )

        val remoteAt = serverAcknowledgedAt + 5_000L
        repository.loadBooksResult = listOf(
            current.copy(lastReadAtMillis = remoteAt, progressPercent = 75f),
            other.copy(lastReadAtMillis = serverAcknowledgedAt + 3_000L)
        )
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(remoteAt, refreshed.single { it.id == current.id }.lastReadAtMillis)
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(refreshed, limit = null).map { it.id })
    }

    */

    @Test
    fun `local read stays first before acknowledgment when device clock is behind`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L)
        val other = book.copy(
            id = "book-2",
            fileId = "file-2",
            readStatus = BookReadStatus.READING,
            lastReadAtMillis = System.currentTimeMillis() + 120_000L
        )
        val repository = FakeBookOrbitDataSource(loadLibrariesResult = listOf(library)).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = listOf(current, other))
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        val restored = (coordinator.screen.value as AppScreen.Browser).browserState
        repository.loadBooksResult = listOf(current, other)

        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(restored.homeBooks, limit = null).map { it.id })
        advanceUntilIdle()
        val refreshed = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks
        assertEquals(listOf(current.id, other.id), currentlyReadingBooks(refreshed, limit = null).map { it.id })
    }

    /* Requires a server acknowledgment that distinguishes a reset from a stale refresh.
    @Test
    fun `remote reset invalidates local activity before book is read again`() = runTest {
        val current = book.copy(readStatus = BookReadStatus.READING, lastReadAtMillis = 100L, progressPercent = 10f)
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(current)
        ).apply { selectedLibraryId = library.id }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(serverUrl = serverUrl, libraries = listOf(library), selectedLibraryId = library.id, books = listOf(current))
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = current)))
        coordinator.onProgress(current, position = 90_000L, pageIndex = 9, progressPercent = 50f)
        coordinator.closeReader()
        advanceUntilIdle()
        assertTrue(repository.loadReadingActivity(serverUrl).isNotEmpty())

        repository.loadBooksResult = listOf(current.withReadingStateReset())
        coordinator.refreshBrowser()
        advanceUntilIdle()
        assertTrue(currentlyReadingBooks((coordinator.screen.value as AppScreen.Browser).browserState.homeBooks, limit = null).isEmpty())

        val remoteRereadAt = 500L
        repository.loadBooksResult = listOf(current.copy(lastReadAtMillis = remoteRereadAt, progressPercent = 20f))
        coordinator.refreshBrowser()
        advanceUntilIdle()
        val reread = (coordinator.screen.value as AppScreen.Browser).browserState.homeBooks.single()
        assertEquals(remoteRereadAt, reread.lastReadAtMillis)
        val restarted = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        restarted.loadBrowser()
        advanceUntilIdle()
        assertEquals(remoteRereadAt, (restarted.screen.value as AppScreen.Browser).browserState.homeBooks.single().lastReadAtMillis)
    }

    */

    @Test
    fun `successful sync lets refreshed server progress replace the local overlay`() = runTest {
        val serverBook = book.copy(progressPercent = 72f, progressLabel = "72%")
        val repository = FakeBookOrbitDataSource(
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(serverBook)
        ).apply {
            selectedLibraryId = library.id
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))

        coordinator.onProgress(book, position = 0L, pageIndex = 2, progressPercent = 25f)
        coordinator.closeReader()
        advanceUntilIdle()

        val refreshed = coordinator.screen.value as AppScreen.Browser
        assertEquals(72f, refreshed.browserState.books.single().progressPercent)
        assertEquals("72%", refreshed.browserState.books.single().progressLabel)
    }

    @Test
    fun `removing missing currently reading book treats server 404 as already removed`() = runTest {
        val current = book.copy(
            progressLabel = "42%",
            progressPercent = 42f,
            progressPositionMs = 10_000L,
            progressPageIndex = 4,
            readStatus = BookReadStatus.READING
        )
        val repository = FakeBookOrbitDataSource(
            pendingProgressCountResult = 0,
            resetBookReadingStateError = HttpRequestException(404, "reset progress")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current),
                homeBooks = listOf(current),
                debugPendingProgressCount = 1
            )
        )

        coordinator.removeFromCurrentlyReading(current)
        advanceUntilIdle()

        val browser = coordinator.screen.value as AppScreen.Browser
        assertEquals(listOf(current), repository.resetReadingStateBooks)
        assertNull(browser.browserState.homeBooks.single().progressPercent)
        assertTrue(currentlyReadingBooks(browser.browserState.homeBooks).isEmpty())
        assertTrue(browser.browserState.message.orEmpty().contains("Removed ${current.title}"))
    }

    @Test
    fun `removing currently reading resets repository and browser progress`() = runTest {
        val current = book.copy(
            progressLabel = "42%",
            progressPercent = 42f,
            progressPositionMs = 10_000L,
            progressPageIndex = 4,
            lastReadAtMillis = 200L,
            readerPageIndex = 2,
            readerPageCount = 8
        )
        val repository = FakeBookOrbitDataSource(pendingProgressCountResult = 0)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current),
                debugPendingProgressCount = 1
            )
        )

        coordinator.removeFromCurrentlyReading(current)
        advanceUntilIdle()

        assertEquals(listOf(current), repository.resetReadingStateBooks)
        val browser = coordinator.screen.value as AppScreen.Browser
        val reset = browser.browserState.books.single()
        assertNull(reset.progressLabel)
        assertNull(reset.progressPercent)
        assertNull(reset.progressPositionMs)
        assertNull(reset.progressPageIndex)
        assertNull(reset.lastReadAtMillis)
        assertNull(reset.readerPageIndex)
        assertNull(reset.readerPageCount)
        assertFalse(reset.isRead)
        assertEquals(0, browser.browserState.debugPendingProgressCount)
        assertTrue(browser.browserState.message.orEmpty().contains("reset its progress"))
    }

    @Test
    fun `removing currently reading clears provider neutral EPUB position`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            pendingProgressCountResult = 0
        )
        val cleared = mutableListOf<Pair<String, BookSummary>>()
        val lifecycle = object : ReaderLifecycleModule {
            override suspend fun saveActiveReader(
                serverUrl: String,
                book: BookSummary,
                launchMode: ReaderLaunchMode
            ) = Unit

            override suspend fun clearActiveReader() = Unit

            override suspend fun readActiveReaderSession(serverUrl: String): ActiveReaderSession? = null

            override suspend fun saveEpubReaderPosition(serverUrl: String, book: BookSummary) = Unit

            override suspend fun clearEpubReaderPosition(serverUrl: String, book: BookSummary) {
                cleared += serverUrl to book
            }

            override suspend fun restoreEpubReaderPosition(
                serverUrl: String,
                state: ReaderState
            ): ReaderState = state
        }
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            readerLifecycleModule = lifecycle
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        coordinator.removeFromCurrentlyReading(book)
        advanceUntilIdle()

        assertEquals(listOf(serverUrl to book), cleared)
    }

    @Test
    fun `mark as read updates repository and browser status without clearing progress`() = runTest {
        val current = book.copy(
            progressLabel = "42%",
            progressPercent = 42f,
            progressPositionMs = 10_000L,
            progressPageIndex = 4,
            readStatus = BookReadStatus.READING
        )
        val repository = FakeBookOrbitDataSource(pendingProgressCountResult = 0)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current),
                debugPendingProgressCount = 1
            )
        )

        coordinator.markBookAsRead(current)
        advanceUntilIdle()

        assertEquals(listOf(current), repository.markedReadBooks)
        val browser = coordinator.screen.value as AppScreen.Browser
        val marked = browser.browserState.books.single()
        assertEquals(BookReadStatus.READ, marked.readStatus)
        assertTrue(marked.isRead)
        assertTrue((marked.lastReadAtMillis ?: 0L) > 0L)
        assertEquals("100%", marked.progressLabel)
        assertEquals(100f, marked.progressPercent)
        assertEquals(0, browser.browserState.debugPendingProgressCount)
        assertTrue(browser.browserState.message.orEmpty().contains("as read"))
    }

    @Test
    fun `mark as read refreshes BookOrbit provider owned On Deck shelf`() = runTest {
        val current = book.copy(
            readStatus = BookReadStatus.READING,
            progressPercent = 42f
        )
        val replacement = book.copy(id = "book-2", title = "Next book")
        val repository = FakeBookOrbitDataSource(
            homeShelvesResult = HomeShelfData(
                booksBySection = mapOf(HomeSection.ON_DECK to listOf(replacement))
            )
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            homeShelfModuleResolver = { resolveProviderHomeShelfModule(it) }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current),
                homeShelves = HomeShelfData(
                    booksBySection = mapOf(HomeSection.ON_DECK to listOf(current))
                )
            )
        )

        coordinator.markBookAsRead(current)
        advanceUntilIdle()

        val browser = coordinator.screen.value as AppScreen.Browser
        assertEquals(1, repository.loadHomeShelvesCalls)
        assertEquals(
            listOf(replacement),
            browser.browserState.homeShelves.booksBySection[HomeSection.ON_DECK]
        )
    }

    @Test
    fun `mark as read refreshes a partial Currently Reading provider shelf`() = runTest {
        val current = book.copy(
            readStatus = BookReadStatus.READING,
            progressPercent = 42f
        )
        val replacement = book.copy(id = "book-2", title = "Next book")
        val repository = FakeBookOrbitDataSource(
            homeShelvesResult = HomeShelfData(
                booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(replacement)),
                isAggregatedAcrossLibraries = true
            )
        )
        val coordinator = AppCoordinator(
            repository,
            StandardTestDispatcher(testScheduler),
            homeShelfModuleResolver = { resolveProviderHomeShelfModule(it) }
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current),
                homeShelves = HomeShelfData(
                    booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(current)),
                    isAggregatedAcrossLibraries = true
                )
            )
        )

        coordinator.markBookAsRead(current)
        advanceUntilIdle()

        val browser = coordinator.screen.value as AppScreen.Browser
        assertEquals(1, repository.loadHomeShelvesCalls)
        assertEquals(
            listOf(replacement),
            browser.browserState.homeShelves.booksBySection[HomeSection.CURRENTLY_READING]
        )
    }

    @Test
    fun `selecting an intermediate status updates repository and browser without clearing progress`() = runTest {
        val current = book.copy(
            progressLabel = "42%",
            progressPercent = 42f,
            progressPositionMs = 10_000L,
            progressPageIndex = 4,
            readStatus = BookReadStatus.READING
        )
        val repository = FakeBookOrbitDataSource(pendingProgressCountResult = 0)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(current),
                debugPendingProgressCount = 1
            )
        )

        coordinator.setBookReadingStatus(current, BookReadStatus.ON_HOLD)
        advanceUntilIdle()

        assertEquals(listOf(current to BookReadStatus.ON_HOLD), repository.readingStatusUpdates)
        val browser = coordinator.screen.value as AppScreen.Browser
        val updated = browser.browserState.books.single()
        assertEquals(BookReadStatus.ON_HOLD, updated.readStatus)
        assertFalse(updated.isRead)
        assertEquals("42%", updated.progressLabel)
        assertEquals(42f, updated.progressPercent)
        assertEquals(0, browser.browserState.debugPendingProgressCount)
        assertTrue(browser.browserState.message.orEmpty().contains("On hold"))
    }

    @Test
    fun `mark as unread resets repository and browser progress`() = runTest {
        val completed = book.copy(
            progressLabel = "100%",
            progressPercent = 100f,
            readStatus = BookReadStatus.READ,
            isRead = true,
            lastReadAtMillis = 200L
        )
        val repository = FakeBookOrbitDataSource(pendingProgressCountResult = 0)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(completed)
            )
        )

        coordinator.markBookAsUnread(completed)
        advanceUntilIdle()

        assertEquals(listOf(completed), repository.resetReadingStateBooks)
        val browser = coordinator.screen.value as AppScreen.Browser
        val reset = browser.browserState.books.single()
        assertEquals(BookReadStatus.UNREAD, reset.readStatus)
        assertFalse(reset.isRead)
        assertNull(reset.progressPercent)
        assertNull(reset.progressLabel)
        assertNull(reset.lastReadAtMillis)
        assertTrue(browser.browserState.message.orEmpty().contains("as unread"))
    }

    @Test
    fun `mark as unread resets home shelf books and series`() = runTest {
        val completed = book.copy(
            progressLabel = "100%",
            progressPercent = 100f,
            progressPositionMs = 10_000L,
            progressPageIndex = 4,
            readStatus = BookReadStatus.READ,
            isRead = true,
            lastReadAtMillis = 200L,
            readerPageIndex = 2,
            readerPageCount = 8
        )
        val coordinator = AppCoordinator(
            FakeBookOrbitDataSource(pendingProgressCountResult = 0),
            StandardTestDispatcher(testScheduler)
        )
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = emptyList(),
                homeShelves = HomeShelfData(
                    booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(completed)),
                    seriesBySection = mapOf(HomeSection.RECENTLY_ADDED_SERIES to listOf(completed))
                )
            )
        )

        coordinator.markBookAsUnread(completed)
        advanceUntilIdle()

        val shelves = (coordinator.screen.value as AppScreen.Browser).browserState.homeShelves
        val expected = listOf(completed.withReadingStateReset())
        assertEquals(expected, shelves.booksBySection[HomeSection.CURRENTLY_READING])
        assertEquals(expected, shelves.seriesBySection[HomeSection.RECENTLY_ADDED_SERIES])
    }

    @Test
    fun `setting a personal rating returns authoritative detail and records request`() = runTest {
        val authoritativeDetail = BookDetailInfo(book = book, userRating = 4.0)
        val repository = FakeBookOrbitDataSource(userRatingResult = authoritativeDetail)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        val result = coordinator.setBookUserRating(book, 5.0)

        assertEquals(authoritativeDetail, result)
        assertEquals(listOf(book to 5.0), repository.userRatingUpdates)
    }

    @Test
    fun `personal rating failure returns null and shows book specific message`() = runTest {
        val repository = FakeBookOrbitDataSource(
            setBookUserRatingError = IOException("rating write failed")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        val result = coordinator.setBookUserRating(book, 2.0)

        assertNull(result)
        assertEquals(listOf(book to 2.0), repository.userRatingUpdates)
        val browser = coordinator.screen.value as AppScreen.Browser
        assertTrue(
            browser.browserState.message.orEmpty()
                .contains("Unable to update the rating for Sample Book.")
        )
    }

    @Test
    fun `personal rating HTTP failure exposes the response status`() = runTest {
        val repository = FakeBookOrbitDataSource(
            setBookUserRatingError = HttpRequestException(403, "update personal rating")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        val result = coordinator.setBookUserRating(book, 2.0)

        assertNull(result)
        val browser = coordinator.screen.value as AppScreen.Browser
        assertTrue(browser.browserState.message.orEmpty().contains("HTTP 403"))
    }

    @Test
    fun `personal rating user facing failure preserves safe provider explanation`() = runTest {
        val repository = FakeBookOrbitDataSource(
            setBookUserRatingError = UserFacingException("Rating is locked by this book's metadata.")
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )

        assertNull(coordinator.setBookUserRating(book, 2.0))
        val browser = coordinator.screen.value as AppScreen.Browser
        assertEquals("Rating is locked by this book's metadata.", browser.browserState.message)
    }


    @Test
    fun `personal rating cancellation is rethrown`() = runTest {
        val cancellation = CancellationException("rating cancelled")
        val repository = FakeBookOrbitDataSource(setBookUserRatingError = cancellation)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        var thrown: Throwable? = null
        try {
            coordinator.setBookUserRating(book, null)
        } catch (error: Throwable) {
            thrown = error
        }

        assertEquals(cancellation, thrown)
        assertEquals(listOf(book to null), repository.userRatingUpdates)
    }

    @Test
    fun `live browser sign out clears session and returns to login`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book)
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrapIntoBrowser(
            BrowserState(
                serverUrl = serverUrl,
                libraries = listOf(library),
                selectedLibraryId = library.id,
                books = listOf(book),
                isOfflineSnapshot = false
            )
        )

        coordinator.onBrowserSessionAction()
        advanceUntilIdle()

        val loginScreen = coordinator.screen.value as AppScreen.Login
        assertTrue(loginScreen.message.orEmpty().contains("Signed out"))
        assertEquals(1, repository.clearSessionCalls)

        coordinator.refreshLoginState()
        advanceUntilIdle()

        val refreshedLogin = coordinator.screen.value as AppScreen.Login
        assertTrue(refreshedLogin.message.orEmpty().contains("Waiting for an authenticated session."))
    }

    @Test
    fun `sign out closes audio playback and dismisses full player before showing login`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        var playbackClosed = false
        var ttsPlaybackClosed = false
        coordinator.setAudioPlaybackCloser { playbackClosed = true }
        coordinator.setEpubTtsPlaybackCloser {
            assertEquals(0, repository.clearSessionCalls)
            ttsPlaybackClosed = true
        }
        coordinator.openAudioPlayer(book.copy(mediaKind = MediaKind.AUDIO))

        coordinator.signOut()
        advanceUntilIdle()

        assertTrue(playbackClosed)
        assertTrue(ttsPlaybackClosed)
        assertNull(coordinator.fullAudioPlayerBook.value)
        assertTrue(coordinator.screen.value is AppScreen.Login)

        coordinator.onAudioPlaybackProgress(
            book = book.copy(mediaKind = MediaKind.AUDIO),
            position = 12_000L,
            progressPercent = 0.2f,
            launchMode = ReaderLaunchMode.NORMAL
        )
        advanceUntilIdle()
        assertTrue(repository.queuedProgress.isEmpty())
    }

    @Test
    fun `server sign-in can open and close without changing native login state`() = runTest {
        val repository = FakeBookOrbitDataSource(sessionState = SessionState.Unauthenticated)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()
        coordinator.openServerSignIn()
        runCurrent()

        assertNotNull((coordinator.screen.value as AppScreen.Login).serverSignIn)

        coordinator.closeServerSignIn()
        runCurrent()

        assertNull((coordinator.screen.value as AppScreen.Login).serverSignIn)
    }

    @Test
    fun `authenticated server sign-in resumes the browser destination`() = runTest {
        val repository = FakeBookOrbitDataSource(sessionState = SessionState.Unauthenticated)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()
        repository.sessionState = SessionState.Authenticated

        coordinator.openServerSignIn()
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Browser)
    }

    @Test
    fun `server sign-in retries a transient unauthenticated session before resuming`() = runTest {
        val repository = FakeBookOrbitDataSource(
            sessionState = SessionState.Unauthenticated,
            sessionStateSequence = listOf(
                SessionState.Unauthenticated,
                SessionState.Authenticated
            )
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()
        repository.sessionState = SessionState.Authenticated
        repository.sessionStateCalls = 0

        coordinator.openServerSignIn()
        advanceUntilIdle()

        assertTrue("screen=${coordinator.screen.value}", coordinator.screen.value is AppScreen.Browser)
        assertEquals(2, repository.sessionStateCalls)
    }

    @Test
    fun `server sign-in keeps watching until asynchronous web authentication completes`() = runTest {
        val repository = FakeBookOrbitDataSource(sessionState = SessionState.Unauthenticated)
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.bootstrap()
        advanceUntilIdle()
        repository.sessionStateSequence = List(6) { SessionState.Unauthenticated } + SessionState.Authenticated
        repository.sessionStateCalls = 0

        coordinator.openServerSignIn()
        advanceUntilIdle()

        assertTrue("screen=${coordinator.screen.value}", coordinator.screen.value is AppScreen.Browser)
        assertEquals(7, repository.sessionStateCalls)
    }

    @Test
    fun `BookOrbit Home resolver forwards authoritative server shelves`() = runTest {
        val expected = HomeShelfData(
            booksBySection = mapOf(
                HomeSection.ON_DECK to listOf(book.copy(id = "on-deck"))
            ),
            isServerProvided = true
        )
        val repository = FakeBookOrbitDataSource(homeShelvesResult = expected)

        val actual = resolveProviderHomeShelfModule(repository).loadHomeShelves()

        assertSame(expected, actual)
        assertEquals(1, repository.loadHomeShelvesCalls)
    }

    @Test
    fun `remembered login stores credentials for the active profile`() = runTest {
        val repository = FakeBookOrbitDataSource(sessionState = SessionState.Unauthenticated)
        val credentials = FakeSavedLoginCredentialsStore()
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "profile-a" }
        )

        coordinator.bootstrap()
        advanceUntilIdle()
        coordinator.submitLogin("reader", "secret", rememberPassword = true)
        advanceUntilIdle()

        assertEquals(
            SavedLoginCredentials(username = "reader", password = "secret"),
            credentials.values["profile-a"]
        )
    }

    @Test
    fun `successful unchecked login clears an existing remembered password`() = runTest {
        val repository = FakeBookOrbitDataSource(sessionState = SessionState.Unauthenticated)
        val credentials = FakeSavedLoginCredentialsStore()
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "profile-a" }
        )

        coordinator.bootstrap()
        advanceUntilIdle()
        credentials.values["profile-a"] = SavedLoginCredentials("reader", "old")
        coordinator.submitLogin("reader", "secret", rememberPassword = false)
        advanceUntilIdle()

        assertNull(credentials.values["profile-a"])
    }

    @Test
    fun `switching to a profile with saved credentials signs in automatically`() = runTest {
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacement = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["target-profile"] = SavedLoginCredentials("reader", "secret")
        }
        val coordinator = AppCoordinator(
            repository = currentRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacement },
            providerSessionModuleResolver = { FakeProviderSessionModule() },
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "target-profile" }
        )

        coordinator.changeServer("https://replacement.example.test")
        advanceUntilIdle()

        assertEquals(listOf("reader" to "secret"), replacement.loginCalls)
        assertTrue("screen=${coordinator.screen.value}", coordinator.screen.value is AppScreen.Browser)
        assertNotNull(credentials.values["target-profile"])
    }

    @Test
    fun `invalid saved credentials clear the secret and show username prefilled`() = runTest {
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacement = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated,
            loginError = InvalidCredentialsException()
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["target-profile"] = SavedLoginCredentials("reader", "wrong")
        }
        val coordinator = AppCoordinator(
            repository = currentRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacement },
            providerSessionModuleResolver = { FakeProviderSessionModule() },
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "target-profile" }
        )

        coordinator.changeServer("https://replacement.example.test")
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertEquals("reader", login.savedUsername)
        assertNull(login.savedPassword)
        assertFalse(login.rememberCredentials)
        assertNull(credentials.values["target-profile"])
    }

    @Test
    fun `saved credentials are not retried after an automatic login failure`() = runTest {
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacement = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated,
            loginError = InvalidCredentialsException()
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["target-profile"] = SavedLoginCredentials("reader", "wrong")
        }
        val coordinator = AppCoordinator(
            repository = currentRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacement },
            providerSessionModuleResolver = { FakeProviderSessionModule() },
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "target-profile" }
        )

        coordinator.changeServer("https://replacement.example.test")
        advanceUntilIdle()
        assertEquals(1, replacement.loginCalls.size)

        coordinator.bootstrap()
        advanceUntilIdle()
        assertEquals(1, replacement.loginCalls.size)
        assertTrue(coordinator.screen.value is AppScreen.Login)
    }

    @Test
    fun `removing a server profile clears its saved credentials`() {
        val repository = FakeBookOrbitDataSource()
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader", "secret")
        }
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(),
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "profile-a" }
        )

        coordinator.removeServerProfile("profile-a")

        assertNull(credentials.values["profile-a"])
    }

    @Test
    fun `previous epub series volume opens at publication end`() = runTest {
        val previous = BookSummary(
            libraryId = "lib-1",
            id = "previous",
            fileId = "file-previous",
            title = "Previous volume",
            mediaKind = MediaKind.EPUB,
            seriesId = "series-1",
            seriesIndex = 1.0
        )
        val current = previous.copy(
            id = "current",
            fileId = "file-current",
            title = "Current volume",
            seriesIndex = 2.0
        )
        val repository = FakeBookOrbitDataSource().apply {
            buildReaderResult = ReaderState(book = previous)
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.openAdjacentEpubVolume(
            ReaderState(book = current, epubSeriesBooks = listOf(previous, current)),
            EpubSeriesVolumeDirection.PREVIOUS
        )
        advanceUntilIdle()

        val opened = (coordinator.screen.value as AppScreen.Reader).readerState
        assertEquals(previous.id, opened.book.id)
        assertTrue(opened.openAtPublicationEnd)
        assertTrue(opened.epubSeriesBooks.any { it.id == current.id })
    }

    @Test
    fun `next epub series volume opens at publication start`() = runTest {
        val current = BookSummary(
            libraryId = "lib-1",
            id = "current",
            fileId = "file-current",
            title = "Current volume",
            mediaKind = MediaKind.EPUB,
            seriesId = "series-1",
            seriesIndex = 2.0
        )
        val next = current.copy(
            id = "next",
            fileId = "file-next",
            title = "Next volume",
            seriesIndex = 3.0
        )
        val repository = FakeBookOrbitDataSource().apply {
            buildReaderResult = ReaderState(book = next)
        }
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.setScreenForTest(
            AppScreen.Reader(ReaderState(book = current, epubSeriesBooks = listOf(current, next)))
        )
        coordinator.onProgress(current, position = 1_000L, pageIndex = 12, progressPercent = 100f)
        coordinator.openAdjacentEpubVolume(
            ReaderState(book = current, epubSeriesBooks = listOf(current, next)),
            EpubSeriesVolumeDirection.NEXT
        )
        advanceUntilIdle()

        val opened = (coordinator.screen.value as AppScreen.Reader).readerState
        assertEquals(next.id, opened.book.id)
        assertFalse(opened.openAtPublicationEnd)
        assertTrue(opened.epubSeriesBooks.any { it.id == current.id })
        assertTrue(repository.queuedProgress.any { it.id == current.id })
    }

    @Test
    fun `offline EPUB handoff does not open an unavailable adjacent volume`() = runTest {
        val current = BookSummary(
            libraryId = "lib-1",
            id = "current",
            fileId = "current-file",
            title = "Current volume",
            mediaKind = MediaKind.EPUB,
            localPath = "current.epub",
            seriesId = "series-1",
            seriesIndex = 1.0
        )
        val state = ReaderState(
            book = current,
            localFile = File("current.epub"),
            epubSeriesBooks = listOf(current)
        )
        val repository = FakeBookOrbitDataSource()
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))
        coordinator.setScreenForTest(AppScreen.Reader(state))

        coordinator.openAdjacentEpubVolume(state, EpubSeriesVolumeDirection.NEXT)
        advanceUntilIdle()

        assertEquals(state, (coordinator.screen.value as AppScreen.Reader).readerState)
        assertTrue(repository.buildReaderBooks.isEmpty())
    }

    @Test
    fun `forget saved credentials clears every stored profile`() {
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader-a", "secret-a")
            values["profile-b"] = SavedLoginCredentials("reader-b", "secret-b")
        }
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(),
            savedLoginCredentialsStore = credentials
        )

        coordinator.forgetSavedLoginCredentials()

        assertTrue(credentials.values.isEmpty())
    }

    @Test
    fun `unchecking remember immediately clears the active profile password`() {
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader", "secret")
        }
        val coordinator = AppCoordinator(
            repository = FakeBookOrbitDataSource(),
            dispatcher = StandardTestDispatcher(),
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "profile-a" }
        )

        coordinator.setRememberLoginCredentials(false)

        assertNull(credentials.values["profile-a"])
    }

    @Test
    fun `network failure keeps saved credentials and prefills login`() = runTest {
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacement = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated,
            loginError = IOException("offline")
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["target-profile"] = SavedLoginCredentials("reader", "secret")
        }
        val coordinator = AppCoordinator(
            repository = currentRepository,
            dispatcher = StandardTestDispatcher(testScheduler),
            repositoryResolver = { _, _, _ -> replacement },
            providerSessionModuleResolver = { FakeProviderSessionModule() },
            savedLoginCredentialsStore = credentials,
            activeProfileIdProvider = { "target-profile" }
        )

        coordinator.changeServer("https://replacement.example.test")
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertEquals("reader", login.savedUsername)
        assertEquals("secret", login.savedPassword)
        assertTrue(login.rememberCredentials)
        assertNotNull(credentials.values["target-profile"])
    }

    // region Server loss-friendly mode

    private fun TestScope.lossFriendlyCoordinator(
        repository: FakeBookOrbitDataSource,
        modeEnabled: Boolean = true,
        synced: () -> Boolean = { true },
        credentials: FakeSavedLoginCredentialsStore? = null,
        providerSessionModule: ProviderSessionModule? = null,
        repositoryResolver: (suspend (String, String, BookOrbitDataSource) -> BookOrbitDataSource)? = null,
        accountScope: () -> String? = { null },
        activeProfileId: () -> String? = { "profile-a" },
        sessionConfirmedListener: (suspend (String?) -> Unit)? = null
    ): AppCoordinator = AppCoordinator(
        repository = repository,
        dispatcher = StandardTestDispatcher(testScheduler),
        repositoryResolver = repositoryResolver,
        providerSessionModuleResolver = providerSessionModule?.let { module -> { _: BookOrbitDataSource -> module } },
        savedLoginCredentialsStore = credentials,
        activeProfileIdProvider = activeProfileId,
        serverLossFriendlyModeProvider = { modeEnabled },
        syncedAccountProvider = synced,
        accountScopeProvider = accountScope,
        sessionConfirmedListener = sessionConfirmedListener
    )

    private fun offlineLibraryState() = BrowserState(
        serverUrl = serverUrl,
        libraries = listOf(library),
        selectedLibraryId = library.id,
        books = listOf(book)
    )

    private fun AppCoordinator.browserStateOrFail(): BrowserState =
        (screen.value as? AppScreen.Browser)?.browserState
            ?: throw AssertionError("expected Browser, screen=${screen.value}")

    private fun assertSignedOutOffline(state: BrowserState?) {
        assertNotNull(state)
        assertTrue("isOfflineSnapshot", state!!.isOfflineSnapshot)
        assertEquals(OfflineSessionNotice.SIGNED_OUT, state.offlineSessionNotice)
    }

    @Test
    fun `loss-friendly bootstrap opens the offline library when the server signed the account out`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(repository)

        coordinator.bootstrap()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertSignedOutOffline(state)
        assertEquals(listOf(library), state.libraries)
        assertEquals(0, repository.clearSessionCalls)
        assertEquals(0, repository.clearServerCalls)
    }

    @Test
    fun `bootstrap keeps sign-in when loss-friendly mode is off and offers the offline library`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(repository, modeEnabled = false)

        coordinator.bootstrap()
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertTrue(login.offlineLibraryAvailable)
    }

    @Test
    fun `loss-friendly mode does not open an account that was never synced here`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(repository, synced = { false })

        coordinator.bootstrap()
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertFalse(login.offlineLibraryAvailable)
    }

    @Test
    fun `loss-friendly bootstrap shows the server unavailable banner without the snapshot message`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unavailable,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(repository)

        coordinator.bootstrap()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertTrue(state.isOfflineSnapshot)
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, state.offlineSessionNotice)
        assertNull(state.message)
    }

    @Test
    fun `loss-friendly bootstrap reaches the offline library when no provider session was restored`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            providerSessionModule = FakeProviderSessionModule()
        )

        coordinator.bootstrap()
        advanceUntilIdle()

        assertSignedOutOffline(coordinator.browserStateOrFail())
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `loss-friendly saved sign-in network failure keeps the password and the offline library`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            loginError = IOException("offline")
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader", "secret")
        }
        val coordinator = lossFriendlyCoordinator(repository, credentials = credentials)

        coordinator.bootstrap()
        advanceUntilIdle()

        assertSignedOutOffline(coordinator.browserStateOrFail())
        assertEquals(1, repository.loginCalls.size)
        assertNotNull(credentials.values["profile-a"])
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `loss-friendly rejected saved password is forgotten but the offline library stays`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            loginError = InvalidCredentialsException()
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader", "wrong")
        }
        val coordinator = lossFriendlyCoordinator(repository, credentials = credentials)

        coordinator.bootstrap()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertSignedOutOffline(state)
        assertTrue(state.message.orEmpty().contains("saved password was rejected"))
        assertNull(credentials.values["profile-a"])
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `loss-friendly library refresh 401 moves to the offline library instead of sign-in`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertSignedOutOffline(state)
        assertEquals(listOf(book), state.books)
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `library refresh 401 still shows sign-in when loss-friendly mode is off`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository, modeEnabled = false)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.loadBrowser()
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Login)
    }

    @Test
    fun `loss-friendly secondary 401 with a valid session keeps the online library`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated,
            updateAnnotationError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")

        val updated = coordinator.updateAnnotation(annotation, note = null, color = null, style = null)
        advanceUntilIdle()

        assertFalse(updated)
        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertNull(state.offlineSessionNotice)
    }

    @Test
    fun `loss-friendly secondary 401s keep the reader open and confirm the session once`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            updateAnnotationError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        val reader = AppScreen.Reader(ReaderState(book = book))
        coordinator.setScreenForTest(reader)
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")
        // Hold the first session check open so the whole burst of 401s overlaps it.
        val sessionCheck = CompletableDeferred<Unit>()
        repository.sessionStateGate = sessionCheck
        var sessionChecksStarted = 0
        repository.onSessionState = { sessionChecksStarted += 1 }

        repeat(3) {
            launch { coordinator.updateAnnotation(annotation, note = null, color = null, style = null) }
        }
        runCurrent()

        assertEquals("concurrent 401s must share one session check", 1, sessionChecksStarted)
        sessionCheck.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, sessionChecksStarted)
        assertSame(reader, coordinator.screen.value)
        assertSignedOutOffline(coordinator.lastBrowserStateForTest())
        val sessionChecks = repository.sessionStateCalls

        coordinator.updateAnnotation(annotation, note = null, color = null, style = null)
        coordinator.updateAnnotation(annotation, note = null, color = null, style = null)
        advanceUntilIdle()

        assertEquals(sessionChecks, repository.sessionStateCalls)
        assertSame(reader, coordinator.screen.value)
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `loss-friendly openBook 401 still opens the downloaded copy`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            buildReaderError = AuthenticationRequiredException(),
            buildReaderLocalOnlyResult = ReaderState(book = book, localFile = File("book.epub"))
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.openBook(book)
        advanceUntilIdle()

        val reader = coordinator.screen.value as AppScreen.Reader
        assertEquals(book.id, reader.readerState.book.id)
        assertTrue(repository.buildReaderLocalOnlyCalls.contains(true))
        assertSignedOutOffline(coordinator.lastBrowserStateForTest())
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `loss-friendly openBook 401 without a downloaded copy explains why on the offline library`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            buildReaderError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.openBook(book)
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertSignedOutOffline(state)
        assertTrue(state.message.orEmpty().contains(book.title))
        assertTrue(state.message.orEmpty().contains("downloaded"))
    }

    @Test
    fun `loss-friendly download 401 keeps the offline library`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            // A download 401 confirms the session first; here the server really rejected it.
            sessionState = SessionState.Unauthenticated,
            downloadError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.downloadBook(book)
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertSignedOutOffline(state)
        assertTrue(state.message.orEmpty().contains("continue downloading ${book.title}"))
        // The session loss stopped the download, so it stays retryable.
        assertTrue(state.failedDownloadFileIds.contains(book.fileId))
    }

    @Test
    fun `closing the reader while signed out keeps the offline library and banner`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())

        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))
        coordinator.closeReader()

        assertSignedOutOffline(coordinator.browserStateOrFail())
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `signing in from the offline library clears the banner`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())

        coordinator.beginSignIn()
        advanceUntilIdle()
        assertTrue((coordinator.screen.value as AppScreen.Login).offlineLibraryAvailable)

        repository.loadLibrariesError = null
        repository.loadLibrariesResult = listOf(library)
        repository.loadBooksResult = listOf(book)
        coordinator.submitLogin("reader", "secret")
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertNull(state.offlineSessionNotice)
    }

    @Test
    fun `opening the offline library from sign-in records reading progress`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        // An account transition (profile switch or sign-out) leaves progress recording off.
        coordinator.setBooleanFieldForTest("acceptAudioProgress", false)
        coordinator.setScreenForTest(AppScreen.Login(serverUrl = serverUrl, offlineLibraryAvailable = true))

        coordinator.openOfflineLibrary()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())

        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))
        coordinator.onProgress(book, position = 1_000L, pageIndex = 3, progressPercent = 10f)
        advanceUntilIdle()

        assertTrue(repository.queuedProgress.any { it.id == book.id })
    }

    @Test
    fun `open offline library reports when nothing is saved for the account`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = null
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.setScreenForTest(AppScreen.Login(serverUrl = serverUrl, offlineLibraryAvailable = true))

        coordinator.openOfflineLibrary()
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertFalse(login.offlineLibraryAvailable)
        assertTrue(login.message.orEmpty().contains("No offline library"))
    }

    @Test
    fun `switching to a profile whose saved session expired clears it when loss-friendly mode is off`() = runTest {
        val currentRepository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        val replacement = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState().copy(serverUrl = "https://replacement.example.test")
        )
        val coordinator = lossFriendlyCoordinator(
            currentRepository,
            modeEnabled = false,
            providerSessionModule = FakeProviderSessionModule(restoreResult = true),
            repositoryResolver = { _, _, _ -> replacement }
        )

        coordinator.changeServer("https://replacement.example.test")
        advanceUntilIdle()

        assertTrue(coordinator.screen.value is AppScreen.Login)
        assertEquals(1, replacement.clearSessionCalls)
    }

    @Test
    fun `explicit sign out still ends at sign-in without the offline library`() = runTest {
        val repository = FakeBookOrbitDataSource(serverUrl = serverUrl)
        // Signing out removes the account binding, which is what marks a synced account.
        val coordinator = lossFriendlyCoordinator(repository, synced = { repository.clearSessionCalls == 0 })
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.signOut()
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertFalse(login.offlineLibraryAvailable)
        assertEquals(1, repository.clearSessionCalls)
    }

    @Test
    fun `signing in from the offline library resumes work that paused for sign-in`() = runTest {
        var confirmations = 0
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            sessionConfirmedListener = { confirmations += 1 }
        )
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())
        assertEquals("a rejected session must not resume paused work", 0, confirmations)

        coordinator.beginSignIn()
        advanceUntilIdle()
        repository.loadLibrariesError = null
        repository.loadLibrariesResult = listOf(library)
        repository.loadBooksResult = listOf(book)
        coordinator.submitLogin("reader", "secret")
        advanceUntilIdle()

        assertEquals(1, confirmations)
        assertFalse(coordinator.browserStateOrFail().isOfflineSnapshot)
    }

    @Test
    fun `startup with a valid session resumes work that paused for sign-in`() = runTest {
        var confirmations = 0
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated,
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            sessionConfirmedListener = { confirmations += 1 }
        )

        coordinator.bootstrap()
        advanceUntilIdle()

        assertEquals(1, confirmations)
    }

    @Test
    fun `signed-out offline startup does not resume work that paused for sign-in`() = runTest {
        var confirmations = 0
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            sessionConfirmedListener = { confirmations += 1 }
        )

        coordinator.bootstrap()
        advanceUntilIdle()

        assertSignedOutOffline(coordinator.browserStateOrFail())
        assertEquals(0, confirmations)
    }

    @Test
    fun `signed-out refresh stays offline when the provider answers libraries from its cache`() = runTest {
        var confirmations = 0
        // Komga answers a library request from its cache even after a 401.
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            sessionConfirmedListener = { confirmations += 1 }
        )
        coordinator.bootstrap()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())

        coordinator.refreshBrowser()
        advanceUntilIdle()

        assertSignedOutOffline(coordinator.browserStateOrFail())
        assertEquals(0, confirmations)
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `signed-out refresh goes online once the session is valid again`() = runTest {
        var confirmations = 0
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            sessionConfirmedListener = { confirmations += 1 }
        )
        coordinator.bootstrap()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())

        repository.sessionState = SessionState.Authenticated
        coordinator.refreshBrowser()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertNull(state.offlineSessionNotice)
        assertEquals(1, confirmations)
    }

    @Test
    fun `signing out from the signed-out offline library ends at sign-in for good`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        // Signing out removes the account binding, which is what marks a synced account.
        val synced = { repository.clearSessionCalls == 0 }
        val coordinator = lossFriendlyCoordinator(repository, synced = synced)
        coordinator.bootstrap()
        advanceUntilIdle()
        val offline = coordinator.browserStateOrFail()
        assertSignedOutOffline(offline)
        assertTrue(offline.offersSignOutWhileOffline())

        coordinator.signOut()
        advanceUntilIdle()

        val login = coordinator.screen.value as AppScreen.Login
        assertFalse(login.offlineLibraryAvailable)
        assertEquals(1, repository.clearSessionCalls)

        val relaunched = lossFriendlyCoordinator(repository, synced = synced)
        relaunched.bootstrap()
        advanceUntilIdle()

        val relaunchLogin = relaunched.screen.value as? AppScreen.Login
            ?: throw AssertionError("expected Login, screen=${relaunched.screen.value}")
        assertFalse(relaunchLogin.offlineLibraryAvailable)
        assertEquals(1, repository.clearSessionCalls)
    }

    @Test
    fun `the offline sign-out is offered only with a loss-friendly notice`() {
        val online = offlineLibraryState()
        assertFalse(online.offersSignOutWhileOffline())
        // Loss-friendly mode off: an offline snapshot never carries a notice.
        assertFalse(online.copy(isOfflineSnapshot = true).offersSignOutWhileOffline())
        OfflineSessionNotice.values().forEach { notice ->
            assertTrue(
                online.copy(isOfflineSnapshot = true, offlineSessionNotice = notice).offersSignOutWhileOffline()
            )
        }
    }

    private fun TestScope.readBookAsAccountA(coordinator: AppCoordinator) {
        coordinator.setScreenForTest(AppScreen.Reader(ReaderState(book = book)))
        coordinator.onProgress(book, position = 1_000L, pageIndex = 3, progressPercent = 40f)
        advanceUntilIdle()
        coordinator.closeReader()
        advanceUntilIdle()
    }

    @Test
    fun `another account signing in discards the previous account's local state`() = runTest {
        var accountScope = "account-a"
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            // Progress the server has not taken yet stays on top of the fresh catalog.
            syncPendingProgressResult = SyncAttemptResult.TransientFailure
        )
        val coordinator = lossFriendlyCoordinator(repository, accountScope = { accountScope })
        coordinator.bootstrap()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())
        readBookAsAccountA(coordinator)
        assertTrue(repository.queuedProgress.any { it.id == book.id })
        val generationBefore = coordinator.browserStateOrFail().sessionGeneration

        coordinator.beginSignIn()
        advanceUntilIdle()
        // Account B signs in on the same profile; its sign-in replaces the binding.
        accountScope = "account-b"
        repository.loadLibrariesResult = listOf(library)
        repository.loadBooksResult = listOf(book)
        coordinator.submitLogin("other-reader", "secret")
        advanceUntilIdle()

        assertEquals(1, repository.discardPreviousAccountStateCalls)
        assertTrue(repository.queuedProgress.isEmpty())
        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertTrue(
            "account A's progress must not show for account B",
            (state.books + state.homeBooks).none { it.progressPercent == 40f }
        )
        assertNotEquals("Home caches must not carry over to account B", generationBefore, state.sessionGeneration)
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `the same account signing in again keeps its local state`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            // Progress the server has not taken yet stays on top of the fresh catalog.
            syncPendingProgressResult = SyncAttemptResult.TransientFailure
        )
        val coordinator = lossFriendlyCoordinator(repository, accountScope = { "account-a" })
        coordinator.bootstrap()
        advanceUntilIdle()
        readBookAsAccountA(coordinator)

        coordinator.beginSignIn()
        advanceUntilIdle()
        repository.loadLibrariesResult = listOf(library)
        repository.loadBooksResult = listOf(book)
        coordinator.submitLogin("reader", "secret")
        advanceUntilIdle()

        assertEquals(0, repository.discardPreviousAccountStateCalls)
        assertTrue(repository.queuedProgress.any { it.id == book.id })
        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertTrue(
            "the account's own progress stays",
            (state.books + state.homeBooks).any { it.id == book.id && it.progressPercent == 40f }
        )
    }

    @Test
    fun `signing in after an openBook 401 opens the book`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            buildReaderError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.openBook(book)
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())

        coordinator.beginSignIn()
        advanceUntilIdle()
        repository.buildReaderError = null
        repository.buildReaderResult = ReaderState(book = book)
        coordinator.submitLogin("reader", "secret")
        advanceUntilIdle()

        val reader = coordinator.screen.value as? AppScreen.Reader
            ?: throw AssertionError("expected Reader, screen=${coordinator.screen.value}")
        assertEquals(book.id, reader.readerState.book.id)
    }

    @Test
    fun `loss-friendly refresh failure from the server keeps its message without the unavailable banner`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesError = HttpRequestException(500, "load libraries")
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertTrue(state.isOfflineSnapshot)
        assertNull(state.offlineSessionNotice)
        assertTrue(state.message.orEmpty().contains("Showing the last cached library snapshot"))
    }

    @Test
    fun `loss-friendly refresh that cannot reach the server shows only the banner`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesError = IOException("offline")
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertTrue(state.isOfflineSnapshot)
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, state.offlineSessionNotice)
        assertNull(state.message)

        // The server answers again, but with an error: it is reachable, so its message shows.
        repository.loadLibrariesError = HttpRequestException(500, "load libraries")
        coordinator.loadBrowser()
        advanceUntilIdle()

        val answered = coordinator.browserStateOrFail()
        assertTrue(answered.isOfflineSnapshot)
        assertNull(answered.offlineSessionNotice)
        assertTrue(answered.message.orEmpty().contains("Showing the last cached library snapshot"))
    }

    @Test
    fun `an account that was never synced keeps the historical snapshot message`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesError = IOException("offline")
        )
        val coordinator = lossFriendlyCoordinator(repository, synced = { false })
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertTrue(state.isOfflineSnapshot)
        assertNull(state.offlineSessionNotice)
        assertTrue(state.message.orEmpty().contains("Showing the last cached library snapshot"))
    }

    @Test
    fun `loss-friendly saved sign-in the server did not confirm keeps the password`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionStateSequence = listOf(SessionState.Unauthenticated, SessionState.Unavailable),
            cachedBrowserState = null
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader", "secret")
        }
        val coordinator = lossFriendlyCoordinator(repository, credentials = credentials)

        coordinator.bootstrap()
        advanceUntilIdle()

        val login = coordinator.screen.value as? AppScreen.Login
            ?: throw AssertionError("expected Login, screen=${coordinator.screen.value}")
        assertFalse(login.message.orEmpty(), login.message.orEmpty().contains("rejected"))
        assertTrue(login.message.orEmpty(), login.message.orEmpty().contains("did not confirm"))
        assertEquals("secret", login.savedPassword)
        assertNotNull(credentials.values["profile-a"])
    }

    @Test
    fun `work resumed after sign-in belongs to the profile that confirmed the session`() = runTest {
        var activeProfile = "profile-a"
        val resumedFor = mutableListOf<String?>()
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            loadLibrariesError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(
            repository,
            activeProfileId = { activeProfile },
            sessionConfirmedListener = { profileId -> resumedFor += profileId }
        )
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.beginSignIn()
        advanceUntilIdle()
        repository.loadLibrariesError = null

        coordinator.submitLogin("reader", "secret")
        // Another profile becomes active after the sign-in is confirmed but before the
        // resumed work runs.
        launch { activeProfile = "profile-b" }
        advanceUntilIdle()

        assertEquals(listOf("profile-a"), resumedFor)
    }

    @Test
    fun `loss-friendly download 401 with a valid session fails the download and stays online`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated,
            downloadError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())

        coordinator.downloadBook(book)
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertNull(state.offlineSessionNotice)
        assertTrue(state.failedDownloadFileIds.contains(book.fileId))
        assertEquals(1, repository.sessionStateCalls)
        assertEquals(0, repository.clearSessionCalls)
    }

    @Test
    fun `a download 401 during another session check is still marked failed`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Authenticated,
            updateAnnotationError = AuthenticationRequiredException(),
            downloadError = AuthenticationRequiredException()
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        // An annotation 401 holds the session check open while the download fails.
        val sessionCheck = CompletableDeferred<Unit>()
        repository.sessionStateGate = sessionCheck
        val annotation = BookAnnotation(id = "annotation-1", bookId = book.id, text = "text")
        launch { coordinator.updateAnnotation(annotation, note = null, color = null, style = null) }
        runCurrent()

        coordinator.downloadBook(book)
        advanceUntilIdle()

        assertTrue(coordinator.browserStateOrFail().failedDownloadFileIds.contains(book.fileId))
        sessionCheck.complete(Unit)
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertTrue(state.failedDownloadFileIds.contains(book.fileId))
        assertFalse(state.isOfflineSnapshot)
        assertEquals(1, repository.sessionStateCalls)
    }

    @Test
    fun `a retry the provider answers from its cache keeps the unavailable banner`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesError = IOException("offline")
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, coordinator.browserStateOrFail().offlineSessionNotice)

        // Komga answers library requests from its cache while the server cannot be reached.
        repository.loadLibrariesError = null
        repository.loadLibrariesResult = listOf(library)
        repository.sessionState = SessionState.Unavailable
        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = coordinator.browserStateOrFail()
        assertTrue(state.isOfflineSnapshot)
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, state.offlineSessionNotice)
        assertNull(state.message)
    }

    @Test
    fun `the unavailable banner stays up while a retry is running`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesError = IOException("offline")
        )
        val coordinator = lossFriendlyCoordinator(repository)
        coordinator.bootstrapIntoBrowser(offlineLibraryState())
        coordinator.loadBrowser()
        advanceUntilIdle()
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, coordinator.browserStateOrFail().offlineSessionNotice)

        // Hold the retry's session check open to look at the screen while it runs.
        val sessionCheck = CompletableDeferred<Unit>()
        repository.sessionStateGate = sessionCheck
        coordinator.refreshBrowser()
        advanceUntilIdle()

        val retrying = coordinator.browserStateOrFail()
        assertTrue(retrying.isOfflineSnapshot)
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, retrying.offlineSessionNotice)
        assertTrue(retrying.offersSignOutWhileOffline())

        sessionCheck.complete(Unit)
        advanceUntilIdle()
        assertEquals(OfflineSessionNotice.SERVER_UNREACHABLE, coordinator.browserStateOrFail().offlineSessionNotice)
    }

    @Test
    fun `an ordinary refresh does not resume work that paused for sign-in`() = runTest {
        for (modeEnabled in listOf(false, true)) {
            var confirmations = 0
            val repository = FakeBookOrbitDataSource(
                serverUrl = serverUrl,
                loadLibrariesResult = listOf(library),
                loadBooksResult = listOf(book)
            )
            val coordinator = lossFriendlyCoordinator(
                repository,
                modeEnabled = modeEnabled,
                sessionConfirmedListener = { confirmations += 1 }
            )
            coordinator.bootstrapIntoBrowser(offlineLibraryState())

            coordinator.loadBrowser()
            advanceUntilIdle()

            assertFalse("mode $modeEnabled", coordinator.browserStateOrFail().isOfflineSnapshot)
            assertEquals("mode $modeEnabled", 0, confirmations)
        }
    }

    @Test
    fun `another account found by a refresh after a web sign-in discards the previous account's state`() = runTest {
        var accountScope = "account-a"
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            syncPendingProgressResult = SyncAttemptResult.TransientFailure
        )
        val coordinator = lossFriendlyCoordinator(repository, accountScope = { accountScope })
        coordinator.bootstrap()
        advanceUntilIdle()
        readBookAsAccountA(coordinator)
        val generationBefore = coordinator.browserStateOrFail().sessionGeneration
        coordinator.beginSignIn()
        advanceUntilIdle()

        // Account B finishes a web sign-in, which does not pass through submitLogin().
        accountScope = "account-b"
        repository.sessionState = SessionState.Authenticated
        repository.loadLibrariesResult = listOf(library)
        repository.loadBooksResult = listOf(book)
        coordinator.loadBrowser()
        advanceUntilIdle()

        assertEquals(1, repository.discardPreviousAccountStateCalls)
        assertTrue(repository.queuedProgress.isEmpty())
        val state = coordinator.browserStateOrFail()
        assertFalse(state.isOfflineSnapshot)
        assertTrue(
            "account A's progress must not show for account B",
            (state.books + state.homeBooks).none { it.progressPercent == 40f }
        )
        assertNotEquals("Home caches must not carry over to account B", generationBefore, state.sessionGeneration)
    }

    @Test
    fun `a refresh that finds another account and then fails does not show the previous account's library`() = runTest {
        var accountScope = "account-a"
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState()
        )
        val coordinator = lossFriendlyCoordinator(repository, accountScope = { accountScope })
        coordinator.bootstrap()
        advanceUntilIdle()
        assertSignedOutOffline(coordinator.browserStateOrFail())
        coordinator.beginSignIn()
        advanceUntilIdle()

        accountScope = "account-b"
        repository.sessionState = SessionState.Authenticated
        repository.loadLibrariesError = HttpRequestException(500, "load libraries")
        coordinator.loadBrowser()
        advanceUntilIdle()

        assertEquals(1, repository.discardPreviousAccountStateCalls)
        val state = coordinator.browserStateOrFail()
        assertTrue("account A's library must not stand in for account B", state.libraries.isEmpty())
        assertTrue(state.books.isEmpty())
    }

    @Test
    fun `signing out waits for a saved-credential sign-in behind the offline library`() = runTest {
        val repository = FakeBookOrbitDataSource(
            serverUrl = serverUrl,
            sessionState = SessionState.Unauthenticated,
            cachedBrowserState = offlineLibraryState(),
            loadLibrariesResult = listOf(library),
            loadBooksResult = listOf(book)
        )
        val credentials = FakeSavedLoginCredentialsStore().apply {
            values["profile-a"] = SavedLoginCredentials("reader", "secret")
        }
        val loginAnswer = CompletableDeferred<Unit>()
        repository.loginGate = loginAnswer
        val coordinator = lossFriendlyCoordinator(repository, credentials = credentials)
        coordinator.bootstrap()
        advanceUntilIdle()
        assertEquals(1, repository.loginCalls.size)
        assertTrue(coordinator.screen.value is AppScreen.Browser)

        coordinator.signOut()
        advanceUntilIdle()
        assertEquals("sign-out must wait for the sign-in in flight", 0, repository.clearSessionCalls)

        loginAnswer.complete(Unit)
        advanceUntilIdle()

        // The late answer does not undo the sign-out.
        val login = coordinator.screen.value as? AppScreen.Login
            ?: throw AssertionError("expected Login, screen=${coordinator.screen.value}")
        assertTrue(login.message.orEmpty(), login.message.orEmpty().contains("Signed out"))
        assertEquals(1, repository.clearSessionCalls)
        assertNull(credentials.values["profile-a"])
    }

    // endregion

    @Test
    fun `connecting to authenticated OPDS feed opens the credential form`() = runTest {
        val feedUrl = "https://books.example.test/api/v1/opds"
        val repository = FakeBookOrbitDataSource(
            serverUrl = null,
            sessionState = SessionState.Unauthenticated,
            checkServerResult = ServerCheckResult.Reachable
        )
        val coordinator = AppCoordinator(repository, StandardTestDispatcher(testScheduler))

        coordinator.saveServer(feedUrl, providerId = PROVIDER_OPDS)
        advanceUntilIdle()

        val screen = coordinator.screen.value
        assertTrue(screen is AppScreen.Login)
        assertEquals(feedUrl, (screen as AppScreen.Login).serverUrl)
        assertTrue(screen.message.orEmpty().contains("This feed requires authentication"))
    }

    @Test
    fun `catalog navigation keeps server targets while paging and returns to root`() = runTest {
        val root = "https://books.example.test/proxy/opds/root"
        val section = "https://books.example.test/proxy/opds/fiction"
        val rootTarget = CatalogNavigationEntry(id = "fiction", title = "Fiction", targetId = section)
        val recentTarget = CatalogNavigationEntry(id = "recent", title = "Recent Books", targetId = "https://books.example.test/proxy/opds/recent")
        val rootPage = LibraryBooksPage(page = 0, isComplete = true, navigationEntries = listOf(rootTarget, recentTarget))
        val recentPage = LibraryBooksPage(page = 0, isComplete = true, title = "Recent Books")
        val firstNestedTarget = CatalogNavigationEntry(id = "2024", title = "2024", targetId = "$section/2024")
        val laterNestedTarget = CatalogNavigationEntry(id = "recent", title = "Recent", targetId = "$section/recent")
        val emptyNestedPage = LibraryBooksPage(
            page = 0, isComplete = false, title = "Fiction", navigationEntries = listOf(firstNestedTarget)
        )
        val laterBook = BookSummary(root, "book-2", "book-2:file", "Later book")
        val laterPage = LibraryBooksPage(
            items = listOf(laterBook), page = 1, isComplete = true, title = "Fiction",
            navigationEntries = listOf(laterNestedTarget)
        )
        val module = NavigationCatalogModule(
            mapOf(root to listOf(rootPage), section to listOf(emptyNestedPage, laterPage), recentTarget.targetId to listOf(recentPage))
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = root,
            loadLibrariesResult = listOf(LibrarySummary(id = root, name = "Library"))
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()
        assertEquals(listOf(rootTarget, recentTarget), (coordinator.screen.value as AppScreen.Browser).browserState.catalogNavigationEntries)

        coordinator.openCatalogFeed(rootTarget.targetId, rootTarget.title)
        advanceUntilIdle()
        var state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertTrue(state.books.isEmpty())
        assertEquals(listOf(rootTarget, recentTarget), state.catalogNavigationEntries)
        assertFalse(state.isCatalogComplete)
        assertEquals(section, state.activeCatalogTargetId)
        assertEquals(listOf(firstNestedTarget), state.catalogNavigationEntriesByTargetId[section])

        coordinator.loadMoreLibraryBooks()
        advanceUntilIdle()
        state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf("book-2"), state.books.map { it.id })
        assertEquals(section to 1, module.requests.last())
        assertEquals(
            listOf(firstNestedTarget, laterNestedTarget),
            state.catalogNavigationEntriesByTargetId[section]
        )

        coordinator.openCatalogFeedPath(listOf(CatalogNavigationTarget(recentTarget.targetId, recentTarget.title)))
        advanceUntilIdle()
        state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(CatalogNavigationTarget(recentTarget.targetId, recentTarget.title)), state.catalogNavigationStack)
        assertEquals(recentTarget.targetId, state.activeCatalogTargetId)
        assertEquals(recentTarget.targetId to 0, module.requests.last())

        coordinator.navigateBackCatalogFeed()
        advanceUntilIdle()
        state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertNull(state.activeCatalogTargetId)
        assertEquals(listOf(rootTarget, recentTarget), state.catalogNavigationEntries)
        assertEquals(root to 0, module.requests.last())
    }

    @Test
    fun `provider root is loaded when no library definition is selected`() = runTest {
        val rootTarget = "file-library-sources-root"
        val rootEntry = CatalogNavigationEntry("source-root", "Registered root", "source-root")
        val module = NavigationCatalogModule(
            pages = mapOf(rootTarget to listOf(LibraryBooksPage(page = 0, isComplete = true, navigationEntries = listOf(rootEntry)))),
            catalogRootTargetId = rootTarget
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = "library-source://local",
            loadLibrariesResult = emptyList()
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(rootTarget to 0, module.requests.single())
        assertEquals(rootTarget, state.catalogRootTargetId)
        assertEquals(listOf(rootEntry), state.catalogNavigationEntries)
        assertNull(state.selectedLibraryId)
    }

    @Test
    fun `opening the file library root explicitly keeps the directory tree selected`() = runTest {
        val rootTarget = LIBRARY_SOURCES_ROOT_TARGET
        val libraryId = "library-test2"
        val rootEntry = CatalogNavigationEntry("test2", "test2", libraryId)
        val module = NavigationCatalogModule(
            pages = mapOf(
                rootTarget to listOf(
                    LibraryBooksPage(page = 0, isComplete = true, navigationEntries = listOf(rootEntry))
                ),
                libraryId to listOf(LibraryBooksPage(page = 0, isComplete = true, title = "test2"))
            ),
            catalogRootTargetId = rootTarget
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = "library-source://local",
            loadLibrariesResult = listOf(LibrarySummary(id = libraryId, name = "test2"))
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.openCatalogFeedPath(emptyList())
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(rootTarget to 0, module.requests.last())
        assertEquals(rootTarget, state.activeCatalogTargetId)
        assertNull(libraryIdToOpenOnLibraryScreen(state))
        assertTrue(state.catalogNavigationStack.isEmpty())
        assertEquals(listOf(rootEntry), state.catalogNavigationEntries)

        coordinator.openCatalogFeedPath(listOf(CatalogNavigationTarget(libraryId, "test2")))
        advanceUntilIdle()
        coordinator.navigateBackCatalogFeed()
        advanceUntilIdle()

        val backAtRoot = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(rootTarget to 0, module.requests.last())
        assertEquals(rootTarget, backAtRoot.activeCatalogTargetId)
        assertNull(libraryIdToOpenOnLibraryScreen(backAtRoot))
    }

    @Test
    fun `selecting a Home catalog entry keeps a route back to the configured root`() = runTest {
        val root = "https://books.example.test/proxy/opds/root"
        val recent = "https://books.example.test/proxy/opds/recent"
        val rootId = "opds-root"
        val recentEntry = CatalogNavigationEntry(id = "recent", title = "Recent Books", targetId = recent)
        val module = NavigationCatalogModule(
            pages = mapOf(
                rootId to listOf(LibraryBooksPage(page = 0, isComplete = true, navigationEntries = listOf(recentEntry))),
                recent to listOf(LibraryBooksPage(page = 0, isComplete = true, title = "Recent Books"))
            ),
            catalogRootTargetId = rootId
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = root,
            loadLibrariesResult = listOf(LibrarySummary(id = recent, name = "Recent Books"))
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.selectLibrary(recent)
        advanceUntilIdle()

        var state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(CatalogNavigationTarget(recent, "Recent Books")), state.catalogNavigationStack)
        assertEquals(recent, state.activeCatalogTargetId)

        coordinator.openCatalogFeedPath(emptyList())
        advanceUntilIdle()
        state = (coordinator.screen.value as AppScreen.Browser).browserState

        assertEquals(rootId to 0, module.requests.last())
        assertTrue(state.catalogNavigationStack.isEmpty())
        assertEquals(listOf(recentEntry), state.catalogNavigationEntries)

        coordinator.openCatalogFeedPath(listOf(CatalogNavigationTarget(recent, "Recent Books")))
        advanceUntilIdle()
        coordinator.navigateBackCatalogFeed()
        advanceUntilIdle()
        state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(rootId to 0, module.requests.last())
        assertTrue(state.catalogNavigationStack.isEmpty())
    }

    @Test
    fun `completed download keeps the active nested OPDS feed open`() = runTest {
        val root = "https://books.example.test/opds"
        val section = "https://books.example.test/opds/new"
        val target = CatalogNavigationEntry(id = "new", title = "New", targetId = section)
        val book = BookSummary(root, "nested-book", "nested-file", "Nested book")
        val module = NavigationCatalogModule(
            mapOf(
                root to listOf(LibraryBooksPage(page = 0, isComplete = true, navigationEntries = listOf(target))),
                section to listOf(LibraryBooksPage(items = listOf(book), page = 0, isComplete = true, title = "New"))
            )
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = root,
            loadLibrariesResult = listOf(LibrarySummary(id = root, name = "Library"))
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.openCatalogFeed(target.targetId, target.title)
        advanceUntilIdle()

        coordinator.downloadBook(book)
        advanceUntilIdle()

        val state = (coordinator.screen.value as AppScreen.Browser).browserState
        assertEquals(listOf(book), repository.downloadedBooks)
        assertEquals(section to 0, module.requests.last())
        assertEquals(section, state.activeCatalogTargetId)
        assertEquals(listOf(CatalogNavigationTarget(target.targetId, target.title)), state.catalogNavigationStack)
    }

    @Test
    fun `refresh on nested OPDS feed reloads current target instead of root`() = runTest {
        val root = "https://books.example.test/opds"
        val section = "https://books.example.test/opds/new"
        val target = CatalogNavigationEntry(id = "new", title = "New", targetId = section)
        val module = NavigationCatalogModule(
            mapOf(
                root to listOf(LibraryBooksPage(page = 0, isComplete = true, navigationEntries = listOf(target))),
                section to listOf(LibraryBooksPage(page = 0, isComplete = false, title = "New"))
            )
        )
        val repository = FakeBookOrbitDataSource(
            serverUrl = root,
            loadLibrariesResult = listOf(LibrarySummary(id = root, name = "Library"))
        )
        val coordinator = AppCoordinator(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            bookCatalogModuleResolver = { module }
        )

        coordinator.loadBrowser()
        advanceUntilIdle()
        coordinator.openCatalogFeed(target.targetId, target.title)
        advanceUntilIdle()
        val initialRequestCount = module.requests.size

        coordinator.refreshBrowser()
        advanceUntilIdle()

        assertEquals(section to 0, module.requests.last())
        assertTrue(module.requests.size > initialRequestCount)
        assertEquals(section, (coordinator.screen.value as AppScreen.Browser).browserState.activeCatalogTargetId)
    }

    private class NavigationCatalogModule(
        private val pages: Map<String, List<LibraryBooksPage>>,
        override val catalogRootTargetId: String? = null
    ) : BookCatalogModule {
        val requests = mutableListOf<Pair<String, Int>>()

        override suspend fun loadBooks(libraryId: String) = pages[libraryId]?.firstOrNull()?.items.orEmpty()
        override suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter): LibraryBooksPage {
            requests += libraryId to page
            return pages[libraryId]?.getOrNull(page) ?: LibraryBooksPage(page = page, isComplete = true)
        }
        override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int) =
            loadBooksPage(libraryId, page, BookBrowseFilter())
        override suspend fun loadCachedLibraryCatalog(libraryId: String) = null
        override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?) =
            firstPage ?: pages[libraryId]?.firstOrNull() ?: LibraryBooksPage(isComplete = true)
        override suspend fun searchBooks(query: String) = emptyList<BookSummary>()
    }
}

private class FakeSavedLoginCredentialsStore : SavedLoginCredentialsRepository {
    val values = mutableMapOf<String, SavedLoginCredentials>()

    override fun read(profileId: String): SavedLoginCredentials? = values[profileId]

    override fun write(profileId: String, credentials: SavedLoginCredentials): Boolean {
        values[profileId] = credentials
        return true
    }

    override fun clear(profileId: String) {
        values.remove(profileId)
    }

    override fun clearAll() {
        values.clear()
    }
}

private class FakeProviderSessionModule(
    private val restoreResult: Boolean = false
) : ProviderSessionModule {
    override suspend fun saveCurrentProfileSession(): Boolean = true

    override suspend fun restoreCurrentProfileSession(): Boolean = restoreResult
}

private class FakeBookOrbitDataSource(
    var serverUrl: String? = "https://books.example.test",
    var sessionState: SessionState = SessionState.Authenticated,
    var sessionStateSequence: List<SessionState> = emptyList(),
    var sessionStateGate: CompletableDeferred<Unit>? = null,
    var cachedBrowserState: BrowserState? = null,
    var cachedBookDetailResult: BookDetailInfo? = null,
    var restoreActiveReaderLocalOnlyResult: ReaderState? = null,
    var restoreActiveReaderResult: ReaderState? = null,
    var buildReaderResult: ReaderState = ReaderState(
        book = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "Sample Book"
        )
    ),
    var buildReaderError: Throwable? = null,
    var buildReaderLocalOnlyResult: ReaderState? = null,
    var buildReaderLocalOnlyError: Throwable? = null,
    var bookDetailResult: BookDetailInfo? = null,
    var readerProgressResult: BookSummary? = null,
    var userRatingResult: BookDetailInfo? = null,
    var setBookUserRatingError: Throwable? = null,
    var downloadError: Throwable? = null,
    var downloadErrorsByFileId: Map<String, Throwable> = emptyMap(),
    var audiobookDownloadFilesResult: List<BookSummary>? = null,
    var downloadGate: CompletableDeferred<Unit>? = null,
    var loadLibrariesResult: List<LibrarySummary> = emptyList(),
    var loadBooksResult: List<BookSummary> = emptyList(),
    var readingActivityStore: ReadingActivityStore? = null,
    var homeShelvesResult: HomeShelfData = HomeShelfData(),
    var cachedLibraryCatalog: LibraryBooksPage? = null,
    var refreshLibraryCatalogResult: LibraryBooksPage? = null,
    var refreshLibraryCatalogResults: Map<String, LibraryBooksPage> = emptyMap(),
    var refreshLibraryCatalogErrors: Map<String, Throwable> = emptyMap(),
    var refreshLibraryCatalogError: Throwable? = null,
    var refreshLibraryCatalogGate: CompletableDeferred<Unit>? = null,
    var refreshLibraryCatalogGates: Map<String, CompletableDeferred<Unit>> = emptyMap(),
    var interruptedDownloads: List<DownloadRecord> = emptyList(),
    var loadLibrariesError: Throwable? = null,
    var loadBooksError: Throwable? = null,
    var searchBooksError: Throwable? = null,
    var loginError: Throwable? = null,
    var checkServerResult: ServerCheckResult = ServerCheckResult.Reachable,
    var resetBookReadingStateError: Throwable? = null,
    var pendingProgressCountResult: Int = 0,
    var syncPendingProgressResult: SyncAttemptResult = SyncAttemptResult.Success,
    var queueProgressError: Throwable? = null,
    var deleteLocalErrorsByBookId: Map<String, Throwable> = emptyMap(),
    var updateAnnotationError: Throwable? = null,
    var deleteAnnotationError: Throwable? = null,
    var restoreAnnotationError: Throwable? = null,
    var purgeAnnotationError: Throwable? = null
) : BookOrbitDataSource {
    override val supportsLocalReadingActivity: Boolean = true
    val readingActivity = mutableMapOf<String, MutableMap<ReadingActivityKey, Long>>()
    val readingActivityBaselines = mutableMapOf<String, MutableMap<ReadingActivityKey, Long>>()
    val readingShelfOrders = mutableMapOf<String, List<ReadingActivityKey>>()

    override suspend fun loadReadingShelfOrder(serverUrl: String): List<ReadingActivityKey> =
        readingShelfOrders[serverUrl].orEmpty()

    override suspend fun saveReadingShelfOrder(serverUrl: String, order: List<ReadingActivityKey>) {
        readingShelfOrders[serverUrl] = order.toList()
    }

    override suspend fun loadReadingActivity(serverUrl: String): Map<ReadingActivityKey, Long> =
        readingActivityStore?.read(serverUrl) ?: readingActivity[serverUrl].orEmpty().toMap()

    override suspend fun loadReadingActivityValues(serverUrl: String): Map<ReadingActivityKey, ReadingActivityValue> =
        readingActivityStore?.readValues(serverUrl) ?: readingActivity[serverUrl].orEmpty().mapValues { (key, timestamp) ->
            ReadingActivityValue(timestamp, readingActivityBaselines[serverUrl]?.get(key))
        }

    override suspend fun recordReadingActivity(serverUrl: String, key: ReadingActivityKey, timestamp: Long) {
        readingActivityStore?.let {
            it.record(serverUrl, key, timestamp)
            return
        }
        val entries = readingActivity.getOrPut(serverUrl) { mutableMapOf() }
        if (timestamp >= (entries[key] ?: timestamp)) {
            entries[key] = timestamp
            readingActivityBaselines[serverUrl]?.remove(key)
        }
    }

    override suspend fun recordRemoteReadingActivity(
        serverUrl: String,
        key: ReadingActivityKey,
        expectedTimestamp: Long,
        timestamp: Long
    ): ReadingActivityValue? {
        readingActivityStore?.let { return it.recordRemote(serverUrl, key, expectedTimestamp, timestamp) }
        val entries = readingActivity[serverUrl] ?: return null
        val current = entries[key] ?: return null
        val baselines = readingActivityBaselines.getOrPut(serverUrl) { mutableMapOf() }
        if (current != expectedTimestamp || timestamp <= current) return ReadingActivityValue(current, baselines[key])
        val baseline = baselines[key] ?: current
        entries[key] = timestamp
        baselines[key] = baseline
        return ReadingActivityValue(timestamp, baseline)
    }

    override suspend fun removeReadingActivity(serverUrl: String, key: ReadingActivityKey) {
        readingActivityStore?.let {
            it.remove(serverUrl, key)
            return
        }
        readingActivity[serverUrl]?.remove(key)
        readingActivityBaselines[serverUrl]?.remove(key)
    }

    val restoreActiveReaderCalls = mutableListOf<Boolean>()
    val buildReaderLocalOnlyCalls = mutableListOf<Boolean>()
    val buildReaderBooks = mutableListOf<BookSummary>()
    val readerProgressBooks = mutableListOf<BookSummary>()
    val savedActiveReaders = mutableListOf<BookSummary>()
    val downloadedBooks = mutableListOf<BookSummary>()
    var maxConcurrentDownloads = 0
    private var concurrentDownloads = 0
    val queuedProgress = mutableListOf<BookSummary>()
    val queuedProgressPages = mutableListOf<Int>()
    val markedReadBooks = mutableListOf<BookSummary>()
    val resetReadingStateBooks = mutableListOf<BookSummary>()
    val readingStatusUpdates = mutableListOf<Pair<BookSummary, BookReadStatus>>()
    val userRatingUpdates = mutableListOf<Pair<BookSummary, Double?>>()
    val deletedLocalBooks = mutableListOf<BookSummary>()
    val updateAnnotationCalls = mutableListOf<UpdateAnnotationCall>()
    val deleteAnnotationCalls = mutableListOf<Pair<String, String>>()
    val restoreAnnotationCalls = mutableListOf<String>()
    val purgeAnnotationCalls = mutableListOf<String>()
    var clearSessionCalls = 0
    var clearServerCalls = 0
    var clearActiveReaderCalls = 0
    var syncPendingProgressCalls = 0
    var syncPendingProgressStarted: CompletableDeferred<Unit>? = null
    var syncPendingProgressGate: CompletableDeferred<Unit>? = null
    var sessionStateRequested = false
    var cachedBrowserStateCalls = 0
    var sessionStateCalls = 0
    var loadHomeShelvesCalls = 0
    var onSessionState: (() -> Unit)? = null
    var selectedLibraryId: String? = null
    val loginCalls = mutableListOf<Pair<String, String>>()
    val refreshFirstPages = mutableListOf<LibraryBooksPage?>()
    val refreshedLibraryIds = mutableListOf<String>()
    var activeLibraryRefreshes = 0
    var maxConcurrentLibraryRefreshes = 0

    override suspend fun getServerUrl(): String? = serverUrl

    override suspend fun setServerUrl(serverUrl: String) {
        this.serverUrl = serverUrl
    }

    override suspend fun clearServer() {
        clearServerCalls += 1
        serverUrl = null
        selectedLibraryId = null
    }

    override suspend fun clearSession() {
        clearSessionCalls += 1
    }

    var discardPreviousAccountStateCalls = 0

    override suspend fun discardPreviousAccountState() {
        discardPreviousAccountStateCalls += 1
        cachedBrowserState = null
        queuedProgress.clear()
    }

    override suspend fun getSelectedLibraryId(): String? = selectedLibraryId

    override suspend fun setSelectedLibraryId(libraryId: String) {
        selectedLibraryId = libraryId
    }

    override suspend fun getSessionState(): SessionState {
        onSessionState?.invoke()
        sessionStateRequested = true
        sessionStateGate?.await()
        val result = sessionStateSequence.getOrNull(sessionStateCalls) ?: sessionState
        sessionStateCalls += 1
        return result
    }

    var loginGate: CompletableDeferred<Unit>? = null

    override suspend fun login(username: String, password: String) {
        loginCalls += username to password
        loginGate?.await()
        loginError?.let { throw it }
        sessionState = SessionState.Authenticated
    }

    override suspend fun loadLibraries(): List<LibrarySummary> {
        loadLibrariesError?.let { throw it }
        return loadLibrariesResult
    }

    override suspend fun loadBooks(libraryId: String): List<BookSummary> {
        loadBooksError?.let { throw it }
        return loadBooksResult
    }

    override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? = cachedLibraryCatalog

    override suspend fun loadCachedHomeBooks(): List<BookSummary> = cachedBrowserState?.homeBooks.orEmpty()

    override suspend fun loadHomeShelves(): HomeShelfData {
        loadHomeShelvesCalls += 1
        return homeShelvesResult
    }

    override suspend fun refreshLibraryCatalog(
        libraryId: String,
        firstPage: LibraryBooksPage?
    ): LibraryBooksPage {
        refreshedLibraryIds += libraryId
        refreshFirstPages += firstPage
        activeLibraryRefreshes += 1
        maxConcurrentLibraryRefreshes = maxOf(maxConcurrentLibraryRefreshes, activeLibraryRefreshes)
        return try {
            refreshLibraryCatalogGate?.await()
            refreshLibraryCatalogGates[libraryId]?.await()
            refreshLibraryCatalogErrors[libraryId]?.let { throw it }
            refreshLibraryCatalogError?.let { throw it }
            refreshLibraryCatalogResults[libraryId]
                ?: refreshLibraryCatalogResult
                ?: firstPage?.copy(isComplete = true)
                ?: cachedLibraryCatalog?.copy(isComplete = true)
                ?: LibraryBooksPage(isComplete = true)
        } finally {
            activeLibraryRefreshes -= 1
        }
    }

    override suspend fun searchBooks(query: String): List<BookSummary> {
        searchBooksError?.let { throw it }
        return emptyList()
    }

    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? {
        cachedBrowserStateCalls += 1
        return cachedBrowserState
    }

    override suspend fun loadInterruptedDownloads(): List<DownloadRecord> = interruptedDownloads

    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? = bookDetailResult

    override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = cachedBookDetailResult

    override suspend fun loadReaderProgress(
        book: BookSummary,
        availableFiles: List<BookFileOption>
    ): BookSummary {
        readerProgressBooks += book
        return readerProgressResult ?: book
    }

    override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo {
        userRatingUpdates += book to rating
        setBookUserRatingError?.let { throw it }
        return userRatingResult ?: BookDetailInfo(book = book, userRating = rating)
    }

    val buildReaderServerProgressFetched = mutableListOf<Boolean>()

    override suspend fun buildReaderState(
        book: BookSummary,
        localOnly: Boolean,
        serverProgressFetched: Boolean
    ): ReaderState {
        buildReaderServerProgressFetched += serverProgressFetched
        return buildReaderState(book, localOnly)
    }

    override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState {
        buildReaderBooks += book
        buildReaderLocalOnlyCalls += localOnly
        if (localOnly && (buildReaderLocalOnlyResult != null || buildReaderLocalOnlyError != null)) {
            buildReaderLocalOnlyError?.let { throw it }
            return requireNotNull(buildReaderLocalOnlyResult)
        }
        buildReaderError?.let { throw it }
        return buildReaderResult
    }

    override suspend fun saveActiveReader(
        book: BookSummary,
        launchMode: ReaderLaunchMode
    ) {
        savedActiveReaders += book
    }

    override suspend fun clearActiveReader() {
        clearActiveReaderCalls += 1
    }

    override suspend fun markBookAsRead(book: BookSummary) {
        markedReadBooks += book
    }

    override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) {
        readingStatusUpdates += book to status
    }

    override suspend fun resetBookReadingState(book: BookSummary) {
        resetReadingStateBooks += book
        resetBookReadingStateError?.let { throw it }
    }

    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? {
        restoreActiveReaderCalls += localOnly
        return if (localOnly) restoreActiveReaderLocalOnlyResult else restoreActiveReaderResult
    }

    override suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String?,
        onProgress: (Float?) -> Unit
    ): DownloadedBookFile {
        downloadedBooks += book
        concurrentDownloads += 1
        maxConcurrentDownloads = maxOf(maxConcurrentDownloads, concurrentDownloads)
        return try {
            onProgress(0.5f)
            downloadGate?.await()
            downloadErrorsByFileId[book.fileId]?.let { throw it }
            downloadError?.let { throw it }
            File("downloaded.bin").let { DownloadedBookFile(it.absolutePath, it) }
        } finally {
            concurrentDownloads -= 1
        }
    }

    override suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary> =
        audiobookDownloadFilesResult ?: listOf(book)

    override suspend fun deleteLocalCopy(book: BookSummary) {
        deleteLocalErrorsByBookId[book.id]?.let { throw it }
        deletedLocalBooks += book
    }

    override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) {
        queueProgressError?.let { throw it }
        queuedProgress += book
        queuedProgressPages += pageIndex
    }

    override suspend fun pendingProgressCount(): Int = pendingProgressCountResult

    override suspend fun syncPendingProgress(): SyncAttemptResult {
        syncPendingProgressCalls += 1
        syncPendingProgressStarted?.complete(Unit)
        syncPendingProgressGate?.await()
        return syncPendingProgressResult
    }

    override suspend fun canReachServer(serverUrl: String): Boolean = checkServerResult == ServerCheckResult.Reachable

    var checkServerCalls = 0

    override suspend fun checkServer(serverUrl: String): ServerCheckResult {
        checkServerCalls += 1
        return checkServerResult
    }

    override suspend fun updateAnnotation(bookId: String, annotationId: String, note: String?, color: String?, style: String?) {
        updateAnnotationError?.let { throw it }
        updateAnnotationCalls += UpdateAnnotationCall(bookId, annotationId, note, color, style)
    }

    override suspend fun deleteAnnotation(bookId: String, annotationId: String) {
        deleteAnnotationError?.let { throw it }
        deleteAnnotationCalls += bookId to annotationId
    }

    override suspend fun restoreAnnotation(annotationId: String) {
        restoreAnnotationError?.let { throw it }
        restoreAnnotationCalls += annotationId
    }

    override suspend fun purgeAnnotation(annotationId: String) {
        purgeAnnotationError?.let { throw it }
        purgeAnnotationCalls += annotationId
    }
}

private data class UpdateAnnotationCall(
    val bookId: String,
    val annotationId: String,
    val note: String?,
    val color: String?,
    val style: String?
)

private fun AppCoordinator.setScreenForTest(screen: AppScreen) {
    val field = AppCoordinator::class.java.getDeclaredField("_screen")
    field.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val state = field.get(this) as kotlinx.coroutines.flow.MutableStateFlow<AppScreen>
    state.value = screen
}

private fun AppCoordinator.lastBrowserStateForTest(): BrowserState? {
    val field = AppCoordinator::class.java.getDeclaredField("lastBrowserState")
    field.isAccessible = true
    return field.get(this) as BrowserState?
}

private fun AppCoordinator.setBooleanFieldForTest(name: String, value: Boolean) {
    val field = AppCoordinator::class.java.getDeclaredField(name)
    field.isAccessible = true
    field.setBoolean(this, value)
}

private fun AppCoordinator.bootstrapIntoBrowser(state: BrowserState) {
    val field = AppCoordinator::class.java.getDeclaredField("lastBrowserState")
    field.isAccessible = true
    field.set(this, state)

    val screenField = AppCoordinator::class.java.getDeclaredField("_screen")
    screenField.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    val screen = screenField.get(this) as kotlinx.coroutines.flow.MutableStateFlow<AppScreen>
    screen.value = AppScreen.Browser(state)
}
