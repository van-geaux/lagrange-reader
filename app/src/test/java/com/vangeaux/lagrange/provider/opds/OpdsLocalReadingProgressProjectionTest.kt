package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.BookReadStatus
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.EpubReaderPosition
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
    fun previousEpubPositionMarksStartedWithoutChangingSavedResumeCoordinates() {
        val saved = OpdsLocalReadingProgress(
            position = 0L,
            pageIndex = 0,
            percent = 0f,
            lastReadAtMillis = 123_000L
        )
        val previousPosition = EpubReaderPosition(
            serverUrl = "https://feed.example/opds",
            bookId = "book-1",
            fileId = "acquire-1",
            chapterIndex = 0,
            pageIndex = 5,
            pageCount = 12,
            updatedAtMillis = 124_000L
        )

        val migrated = opdsLocalReadingProgressWithEpubPosition(saved, previousPosition)

        assertEquals(saved.copy(hasStarted = true, lastReadAtMillis = 124_000L), migrated)
        assertEquals(saved.position, migrated?.position)
        assertEquals(saved.pageIndex, migrated?.pageIndex)
        assertEquals(saved.percent, migrated?.percent)
        val projected = applyOpdsLocalReadingProgress(downloadedBook, requireNotNull(migrated))
        assertEquals(BookReadStatus.READING, projected.readStatus)
        assertEquals(listOf(projected), currentlyReadingBooks(listOf(projected), limit = null))
    }

    @Test
    fun savedEpubPositionRecoversStartedStateWhenLocalProgressRecordIsMissing() {
        val savedPosition = EpubReaderPosition(
            serverUrl = "https://feed.example/opds",
            bookId = "book-1",
            fileId = "acquire-1",
            chapterIndex = 0,
            pageIndex = 5,
            pageCount = 12,
            updatedAtMillis = 124_000L
        )

        val recovered = requireNotNull(opdsLocalReadingProgressWithEpubPosition(null, savedPosition))
        val projected = applyOpdsLocalReadingProgress(downloadedBook, recovered)

        assertTrue(recovered.hasStarted)
        assertEquals(0L, recovered.position)
        assertEquals(0, recovered.pageIndex)
        assertEquals(null, recovered.percent)
        assertEquals(124_000L, recovered.lastReadAtMillis)
        assertEquals(BookReadStatus.READING, projected.readStatus)
        assertEquals(listOf(projected), currentlyReadingBooks(listOf(projected), limit = null))
    }

    @Test
    fun readerPositionWithoutMovementDoesNotCreateStartedProgress() {
        val untouchedPosition = EpubReaderPosition(
            serverUrl = "https://feed.example/opds",
            bookId = "book-1",
            fileId = "acquire-1",
            chapterIndex = 0,
            pageIndex = 0,
            pageCount = 12,
            updatedAtMillis = 124_000L
        )

        assertEquals(null, opdsLocalReadingProgressWithEpubPosition(null, untouchedPosition))
    }

    @Test
    fun `explicit started progress remains currently reading when EPUB coordinates are zero`() {
        val projected = applyOpdsLocalReadingProgress(
            downloadedBook,
            OpdsLocalReadingProgress(
                position = 0L,
                pageIndex = 0,
                percent = 0f,
                lastReadAtMillis = 654_000L,
                hasStarted = true
            )
        )

        assertEquals(BookReadStatus.READING, projected.readStatus)
        assertFalse(projected.isRead)
        assertEquals(listOf(projected), currentlyReadingBooks(listOf(projected), limit = null))
    }

    @Test
    fun `EPUB movement within first chapter counts as started when chapter and percentage are zero`() {
        val movedWithinFirstChapter = downloadedBook.copy(readerPageIndex = 5)

        assertTrue(
            opdsLocalReadingProgressHasStarted(
                book = movedWithinFirstChapter,
                position = 0L,
                pageIndex = 0,
                percent = 0f
            )
        )
    }

    @Test
    fun `opening EPUB without movement does not count as started`() {
        val untouched = downloadedBook.copy(readerPageIndex = 0)

        assertFalse(
            opdsLocalReadingProgressHasStarted(
                book = untouched,
                position = 0L,
                pageIndex = 0,
                percent = 0f
            )
        )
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
