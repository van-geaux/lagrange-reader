package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking

class BookDetailActionRowTest {
    @Test
    fun `audiobook Play starts playback without leaving Book Detail`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "audio-1",
            title = "Selected Audiobook",
            mediaKind = MediaKind.AUDIO
        )
        val events = mutableListOf<String>()

        routeBookDetailReadAction(
            book = book,
            onBookOpen = { events += "open:${it.fileId}" }
        )

        assertEquals(listOf("open:audio-1"), events)
    }

    @Test
    fun `non-audiobook Read opens the selected book`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "ebook-1",
            title = "Selected EPUB",
            mediaKind = MediaKind.EPUB
        )
        val events = mutableListOf<String>()

        routeBookDetailReadAction(
            book = book,
            onBookOpen = { events += "open:${it.fileId}" }
        )

        assertEquals(listOf("open:ebook-1"), events)
    }

    @Test
    fun groupedFileActionReflectsPhysicalTransferState() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Chamber of Secrets",
            mediaKind = MediaKind.AUDIO
        )
        val option = BookFileOption(book = book, filename = "Chapter 01.mp3")

        assertEquals(
            GroupedFileAction.DOWNLOAD,
            groupedFileAction(option, emptySet(), emptySet())
        )
        assertEquals(
            GroupedFileAction.DOWNLOADING,
            groupedFileAction(option, setOf("file-1"), emptySet())
        )
        assertEquals(
            GroupedFileAction.DOWNLOADING,
            groupedFileAction(option, emptySet(), setOf("file-1"))
        )
        assertEquals(
            GroupedFileAction.DELETE,
            groupedFileAction(option.copy(book = book.copy(localPath = "/downloads/part-1.mp3")), emptySet(), emptySet())
        )
    }

    @Test
    fun groupedFileDownloadPayloadRetainsPhysicalFilename() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-4",
            title = "Chamber of Secrets",
            mediaKind = MediaKind.AUDIO
        )
        val option = BookFileOption(book = book, filename = "Chapter 04.mp3")

        assertEquals("Chapter 04.mp3", singleFileDownloadBook(option).filename)
    }

    @Test
    fun localDeleteFileOptionsIncludesOnlyCompletedFilesWithStableIds() {
        val downloaded = BookFileOption(
            book = BookSummary(
                libraryId = "library-1",
                id = "book-1",
                fileId = "file-downloaded",
                title = "Downloaded",
                localPath = "/downloads/book.epub"
            ),
            filename = "book.epub"
        )
        val remote = downloaded.copy(
            book = downloaded.book.copy(fileId = "file-remote", localPath = null),
            filename = "remote.epub"
        )
        val missingId = downloaded.copy(
            book = downloaded.book.copy(fileId = null),
            filename = "missing-id.epub"
        )

        assertEquals(listOf("file-downloaded"), localDeleteFileOptions(listOf(downloaded, remote, missingId)).map { it.fileId })
    }

    @Test
    fun localDeleteFileOptionsExpandEachSelectedBookAndKeepOnlyCompletedFiles() = runBlocking {
        val first = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Book one",
            localPath = "/downloads/book.epub"
        )
        val second = first.copy(id = "book-2", fileId = "file-2", localPath = "/downloads/book.m4b")
        val expanded = first.copy(fileId = "file-3", filename = "book.m4b", localPath = "/downloads/book.m4b")
        val result = loadLocalDeleteFileOptions(listOf(first, second)) { book ->
            if (book.id == first.id) {
                BookDetailInfo(book = first, availableFiles = listOf(BookFileOption(expanded)))
            } else {
                BookDetailInfo(book = second, availableFiles = listOf(BookFileOption(book = second.copy(localPath = null))))
            }
        }

        assertEquals(listOf("file-3", "file-1", "file-2"), result.map { it.fileId })
        assertTrue(result.all { !it.book.localPath.isNullOrBlank() })
    }

    @Test
    fun pendingCellularSingleFileConfirmationRoutesOnlyToSingleFileDownload() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Chamber of Secrets",
            mediaKind = MediaKind.AUDIO
        )
        val normalDownloads = mutableListOf<BookSummary>()
        val singleFileDownloads = mutableListOf<BookSummary>()

        routePendingCellularDownload(
            pending = PendingCellularDownload(book, PendingCellularDownloadScope.SINGLE_FILE),
            onDownload = normalDownloads::add,
            onDownloadSingleFile = singleFileDownloads::add
        )

        assertTrue(normalDownloads.isEmpty())
        assertEquals(listOf(book), singleFileDownloads)
    }

    @Test
    fun pendingCellularGroupConfirmationRoutesOnlyToGroupDownload() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Chamber of Secrets",
            mediaKind = MediaKind.AUDIO
        )
        val normalDownloads = mutableListOf<BookSummary>()
        val singleFileDownloads = mutableListOf<BookSummary>()

        routePendingCellularDownload(
            pending = PendingCellularDownload(book, PendingCellularDownloadScope.GROUP),
            onDownload = normalDownloads::add,
            onDownloadSingleFile = singleFileDownloads::add
        )

        assertEquals(listOf(book), normalDownloads)
        assertTrue(singleFileDownloads.isEmpty())
    }

    @Test
    fun nonlocalTransferSlotMapsIdleRetryAndCancelStates() {
        assertEquals(
            BookDetailInlineTransfer.DOWNLOAD,
            state(isDownloaded = false).inlineTransfer
        )
        assertEquals(
            BookDetailInlineTransfer.RETRY_DOWNLOAD,
            state(isDownloaded = false, downloadFailed = true).inlineTransfer
        )
        assertEquals(
            BookDetailInlineTransfer.CANCEL_DOWNLOAD,
            state(isDownloaded = false, isDownloading = true).inlineTransfer
        )
    }

    @Test
    fun localUpdateAndCancelStayInMoreWhileStandaloneDeleteMovesDirectly() {
        val update = state(isDownloaded = true, hasDownloadUpdate = true)
        assertNull(update.inlineTransfer)
        assertEquals("Update local", update.overflowTransferLabel)
        assertTrue(update.showDeleteLocal)
        assertFalse(update.showDeleteLocalDirectly)
        assertTrue(update.hasFixedOverflow)

        val active = state(
            isDownloaded = true,
            isDownloading = true,
            hasDownloadUpdate = true
        )
        assertEquals("Cancel update", active.overflowTransferLabel)
        assertTrue(active.showDeleteLocal)
        assertFalse(active.showDeleteLocalDirectly)

        val offline = state(
            isDownloaded = true,
            hasDownloadUpdate = true,
            isOfflineSnapshot = true
        )
        assertNull(offline.overflowTransferLabel)
        assertTrue(offline.showDeleteLocal)
        assertTrue(offline.showDeleteLocalDirectly)
    }

    @Test
    fun downloadedBookWithDeleteAsOnlyOverflowActionShowsDirectDelete() {
        val downloaded = state(isDownloaded = true)

        assertNull(downloaded.overflowTransferLabel)
        assertTrue(downloaded.showDeleteLocal)
        assertTrue(downloaded.showDeleteLocalDirectly)
        assertTrue(downloaded.hasFixedOverflow)
    }

    @Test
    fun failedLocalUpdateOffersUpdateLocalAndKeepsDeleteLocal() {
        val failedUpdate = state(isDownloaded = true, downloadFailed = true)

        assertNull(failedUpdate.inlineTransfer)
        assertEquals("Update local", failedUpdate.overflowTransferLabel)
        assertTrue(failedUpdate.showDeleteLocal)
        assertFalse(failedUpdate.showDeleteLocalDirectly)
    }

    @Test
    fun permissionDeniedDownloadDoesNotOfferRetry() {
        val denied = state(isDownloaded = false, permissionDenied = true)

        assertNull(denied.inlineTransfer)
        assertNull(denied.overflowTransferLabel)
    }

    @Test
    fun partialGroupOffersDownloadRemaining() {
        val partial = state(isDownloaded = false, isPartial = true)

        assertEquals(BookDetailInlineTransfer.DOWNLOAD_REMAINING, partial.inlineTransfer)
    }
    @Test
    fun serverMissingBookHasNoFileActionsButCanCancelAnExistingTransfer() {
        val missing = state(isDownloaded = false, isServerMissing = true)
        assertNull(missing.inlineTransfer)
        assertNull(missing.overflowTransferLabel)
        assertFalse(missing.showDeleteLocal)

        val active = state(isDownloaded = true, isDownloading = true, isServerMissing = true)
        assertEquals(BookDetailInlineTransfer.CANCEL_DOWNLOAD, active.inlineTransfer)
        assertNull(active.overflowTransferLabel)
        assertTrue(active.showDeleteLocal)
        assertTrue(active.showDeleteLocalDirectly)
    }

    @Test
    fun wideNonlocalRowKeepsStatusInlineWithoutMore() {
        val layout = layout(
            availableWidth = 400f,
            hasInlineTransfer = true,
            hasFixedOverflow = false
        )

        assertTrue(layout.showInlineStatusAction)
        assertFalse(layout.showMore)
    }

    @Test
    fun narrowNonlocalRowMovesStatusIntoMoreWithoutWrapping() {
        val layout = layout(
            availableWidth = 300f,
            hasInlineTransfer = true,
            hasFixedOverflow = false
        )

        assertFalse(layout.showInlineStatusAction)
        assertTrue(layout.showMore)
        assertTrue(layout.showInlineTransferAction)
    }

    @Test
    fun extremelyNarrowRowMovesOptionalTransferIntoMoreWithoutStretchingRequiredActions() {
        val layout = layout(
            availableWidth = 260f,
            hasInlineTransfer = true,
            hasFixedOverflow = false
        )

        assertFalse(layout.showInlineStatusAction)
        assertTrue(layout.showMore)
        assertFalse(layout.showInlineTransferAction)
    }

    @Test
    fun largeTextMeasurementsStillMoveOptionalStatusBeforeCompactingRequiredActions() {
        val layout = bookDetailActionRowLayout(
            availableWidth = 360f,
            readWidth = 105f,
            previewWidth = 130f,
            markWidth = 180f,
            hasInlineTransfer = true,
            hasFixedOverflow = false
        )

        assertFalse(layout.showInlineStatusAction)
        assertTrue(layout.showMore)
    }

    @Test
    fun localRowAlwaysShowsMoreAndUsesRemainingWidthForStatus() {
        val wide = layout(
            availableWidth = 400f,
            hasInlineTransfer = false,
            hasFixedOverflow = true
        )
        assertTrue(wide.showInlineStatusAction)
        assertTrue(wide.showMore)
        assertEquals(40f, wide.moreSlotWidth, 0.01f)

        val narrow = layout(
            availableWidth = 260f,
            hasInlineTransfer = false,
            hasFixedOverflow = true
        )
        assertFalse(narrow.showInlineStatusAction)
        assertTrue(narrow.showMore)
    }

    @Test
    fun rowWithoutMoreDoesNotReserveTrailingSlot() {
        val layout = bookDetailActionRowLayout(
            availableWidth = 400f,
            readWidth = 72f,
            previewWidth = 84f,
            markWidth = 100f,
            hasInlineTransfer = false,
            hasFixedOverflow = false
        )

        assertFalse(layout.showMore)
        assertEquals(0f, layout.moreSlotWidth, 0.01f)
    }

    private fun state(
        isDownloaded: Boolean,
        isDownloading: Boolean = false,
        downloadFailed: Boolean = false,
        isPartial: Boolean = false,
        permissionDenied: Boolean = false,
        hasDownloadUpdate: Boolean = false,
        isOfflineSnapshot: Boolean = false,
        isServerMissing: Boolean = false
    ) = bookDetailActionState(
        isDownloaded = isDownloaded,
        isDownloading = isDownloading,
        downloadFailed = downloadFailed,
        isPartial = isPartial,
        permissionDenied = permissionDenied,
        hasDownloadUpdate = hasDownloadUpdate,
        isOfflineSnapshot = isOfflineSnapshot,
        isServerMissing = isServerMissing
    )

    private fun layout(
        availableWidth: Float,
        hasInlineTransfer: Boolean,
        hasFixedOverflow: Boolean
    ) = bookDetailActionRowLayout(
        availableWidth = availableWidth,
        readWidth = 82f,
        previewWidth = 94f,
        markWidth = 118f,
        hasInlineTransfer = hasInlineTransfer,
        hasFixedOverflow = hasFixedOverflow
    )
}
