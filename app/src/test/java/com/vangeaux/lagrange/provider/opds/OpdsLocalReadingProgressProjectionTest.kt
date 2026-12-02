package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.BookReadStatus
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.currentlyReadingBooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsLocalReadingProgressProjectionTest {
    private val downloadedBook = BookSummary(
        libraryId = "",
        id = "book-1",
        fileId = "acquire-1",
        title = "Downloaded book",
        mediaKind = MediaKind.EPUB,
        localPath = "/books/book-1.epub",
        readStatus = BookReadStatus.UNREAD
    )

    @Test
    fun savedProgressProjectsDownloadedBookIntoCurrentlyReading() {
        val projected = applyOpdsLocalReadingProgress(
            downloadedBook,
            OpdsLocalReadingProgress(
                position = 2_400L,
                pageIndex = 4,
                percent = 35f,
                lastReadAtMillis = 123_000L
            )
        )

        assertEquals(BookReadStatus.READING, projected.readStatus)
        assertEquals(123_000L, projected.lastReadAtMillis)
        assertEquals(35f, projected.progressPercent)
        assertEquals(listOf(projected), currentlyReadingBooks(listOf(projected), limit = null))
    }

    @Test
    fun completedProgressDoesNotRemainInCurrentlyReading() {
        val projected = applyOpdsLocalReadingProgress(
            downloadedBook,
            OpdsLocalReadingProgress(
                position = 9_000L,
                pageIndex = 18,
                percent = 100f,
                lastReadAtMillis = 456_000L
            )
        )

        assertEquals(BookReadStatus.READ, projected.readStatus)
        assertTrue(projected.isRead)
        assertTrue(currentlyReadingBooks(listOf(projected), limit = null).isEmpty())
    }

    @Test
    fun resetProgressDoesNotRemainInCurrentlyReading() {
        val projected = applyOpdsLocalReadingProgress(
            downloadedBook,
            OpdsLocalReadingProgress(
                position = 0L,
                pageIndex = 0,
                percent = 0f,
                lastReadAtMillis = 789_000L
            )
        )

        assertEquals(BookReadStatus.UNREAD, projected.readStatus)
        assertFalse(projected.isRead)
        assertTrue(currentlyReadingBooks(listOf(projected), limit = null).isEmpty())
    }
}
