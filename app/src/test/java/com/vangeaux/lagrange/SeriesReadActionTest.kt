package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesReadActionTest {
    private fun book(
        id: String,
        index: Double,
        status: BookReadStatus? = null,
        isRead: Boolean = false,
        progressPercent: Float? = null,
        mediaKind: MediaKind = MediaKind.UNKNOWN
    ) = BookSummary(
        libraryId = "library",
        id = id,
        fileId = "file-$id",
        title = id,
        seriesIndex = index,
        readStatus = status,
        isRead = isRead,
        progressPercent = progressPercent,
        mediaKind = mediaKind
    )

    @Test
    fun `unread series starts first book in volume order`() {
        val books = listOf(book("two", 2.0), book("one", 1.0))

        val action = seriesReadAction(books)

        assertEquals(R.string.browse_start_reading, action?.label)
        assertEquals("one", action?.book?.id)
    }

    @Test
    fun `in-progress book is resumed`() {
        val books = listOf(book("one", 1.0), book("two", 2.0, progressPercent = 35f))

        val action = seriesReadAction(books)

        assertEquals(R.string.browse_resume_reading, action?.label)
        assertEquals("two", action?.book?.id)
    }

    @Test
    fun `in-progress audiobook resumes listening`() {
        val audio = book("audio", 2.0, progressPercent = 35f, mediaKind = MediaKind.AUDIO)

        val action = seriesReadAction(listOf(book("one", 1.0), audio))

        assertEquals(R.string.browse_resume_listening, action?.label)
        assertEquals("audio", action?.book?.id)
    }

    @Test
    fun `completed volume continues at next available volume`() {
        val books = listOf(
            book("three", 3.0),
            book("one", 1.0, status = BookReadStatus.READ),
            book("two", 2.0, status = BookReadStatus.READ)
        )

        val action = seriesReadAction(books)

        assertEquals(R.string.browse_continue_reading, action?.label)
        assertEquals("three", action?.book?.id)
    }

    @Test
    fun `completed final volume has no series action`() {
        assertNull(seriesReadAction(listOf(book("one", 1.0, isRead = true))))
    }
}
