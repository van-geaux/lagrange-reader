package com.vangeaux.lagrange

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookDetailSessionHistoryActionTest {
    @Test
    fun `history button is shown for supported book kinds with currently-reading statuses`() {
        listOf(MediaKind.AUDIO, MediaKind.EPUB, MediaKind.PDF, MediaKind.COMIC).forEach { kind ->
            assertTrue(showBookDetailSessionHistoryButton(book(BookReadStatus.READING, kind)))
            assertTrue(showBookDetailSessionHistoryButton(book(BookReadStatus.REREADING, kind)))
            assertFalse(showBookDetailSessionHistoryButton(book(BookReadStatus.UNREAD, kind)))
            assertFalse(showBookDetailSessionHistoryButton(book(BookReadStatus.READ, kind)))
        }
    }

    @Test
    fun `history button is hidden for unsupported and unknown media kinds`() {
        assertFalse(showBookDetailSessionHistoryButton(book(BookReadStatus.READING, MediaKind.UNKNOWN)))
    }

    @Test
    fun `action row reserves the leading history button`() {
        val withoutHistory = bookDetailActionRowLayout(
            availableWidth = 320f,
            readWidth = 82f,
            previewWidth = 94f,
            markWidth = 118f,
            hasInlineTransfer = false,
            hasFixedOverflow = false,
            hasSessionHistory = false
        )
        val withHistory = bookDetailActionRowLayout(
            availableWidth = 320f,
            readWidth = 82f,
            previewWidth = 94f,
            markWidth = 118f,
            hasInlineTransfer = false,
            hasFixedOverflow = false,
            hasSessionHistory = true,
            sessionHistoryWidth = 32f
        )

        assertTrue(withoutHistory.showInlineStatusAction)
        assertFalse(withHistory.showInlineStatusAction)
        assertTrue(withHistory.showMore)
    }

    private fun book(status: BookReadStatus, kind: MediaKind) = BookSummary(
        libraryId = "library-1",
        id = "book-1",
        fileId = "file-1",
        title = "Book",
        mediaKind = kind,
        readStatus = status
    )
}
