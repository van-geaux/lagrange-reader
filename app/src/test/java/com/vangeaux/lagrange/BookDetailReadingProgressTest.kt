package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookDetailReadingProgressTest {
    @Test
    fun `opened zero progress is shown as reading`() {
        assertEquals(
            "Reading \u00B7 0%",
            label(progressPercent = 0f, lastReadAtMillis = 1L)
        )
    }

    @Test
    fun `partial progress preserves up to two decimal places`() {
        assertEquals(
            "Reading \u00B7 42.38%",
            label(progressPercent = 42.375f, lastReadAtMillis = 1L)
        )
    }

    @Test
    fun `completed progress is shown as read`() {
        assertEquals("Read \u00B7 100%", label(progressPercent = 100f))
        assertEquals("Read \u00B7 99.5%", label(progressPercent = 99.5f))
    }

    @Test
    fun `manual read status keeps known progress instead of fabricating completion`() {
        assertEquals("Read \u00B7 42.5%", label(progressPercent = 42.5f, isRead = true))
    }

    @Test
    fun `known unread reset zero is not treated as reading`() {
        assertNull(label(progressPercent = 0f))
    }

    @Test
    fun `unknown percentages are omitted for real reading states`() {
        assertEquals("Reading", label(progressPageIndex = 4))
        assertEquals("Read", label(isRead = true))
    }

    @Test
    fun `progress source stays independent of selected file when provider identifies owner`() {
        val epub = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            progressPercent = 53.53f,
            lastReadAtMillis = 1L,
            progressSourceFileId = "audio",
            progressSourceFormat = "Audiobook"
        )
        val audiobook = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "audio",
            title = "Book",
            format = "M4B",
            mediaKind = MediaKind.AUDIO,
            progressPercent = 53.53f,
            progressPositionMs = 1_234L,
            lastReadAtMillis = 1L
        )
        val availableFiles = listOf(BookFileOption(epub), BookFileOption(audiobook))

        val source = bookDetailProgressSourceBook(epub, availableFiles)

        assertEquals("audio", source?.fileId)
        assertEquals("Audiobook", bookDetailProgressFormatLabel(source!!))
        assertEquals("Audiobook", bookDetailProgressFormatLabel(epub))
        assertEquals("53.53", bookDetailProgressPercentText(source))
        assertEquals(53.53f, bookDetailCoverProgressPercent(epub, source)!!, 0.001f)
    }

    @Test
    fun `explicit latest progress file wins over the primary file timestamp`() {
        val epub = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            progressPercent = 8.0f,
            lastReadAtMillis = 2_000L,
            progressSourceFileId = "audio",
            progressSourceFormat = "Audiobook",
            progressSourcePercent = 53.53f
        )
        val audiobook = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "audio",
            title = "Book",
            format = "M4B",
            mediaKind = MediaKind.AUDIO,
            progressPercent = 53.54f,
            lastReadAtMillis = 1_000L
        )

        val source = bookDetailProgressSourceBook(epub, listOf(BookFileOption(epub), BookFileOption(audiobook)))

        assertEquals("audio", source?.fileId)
        assertEquals("Audiobook", bookDetailProgressFormatLabel(epub))
        assertEquals("53.53", bookDetailProgressPercentText(epub))
        assertEquals(53.53f, bookDetailCoverProgressPercent(epub, source)!!, 0.001f)
    }

    @Test
    fun `ebook position metadata does not make the progress owner an audiobook`() {
        val epub = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            progressPercent = 12.5f,
            progressPositionMs = 1_234L
        )

        assertEquals("EPUB", bookDetailProgressFormatLabel(epub))
    }

    @Test
    fun `ambiguous multi-file progress has no guessed format owner`() {
        val epub = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            availableFormats = listOf("EPUB", "AUDIO"),
            progressPercent = 53.54f,
            lastReadAtMillis = 2_000L
        )
        val audiobook = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "audio",
            title = "Book",
            format = "M4B",
            mediaKind = MediaKind.AUDIO,
            progressPercent = 53.54f,
            lastReadAtMillis = 1_000L
        )

        assertNull(bookDetailProgressSourceBook(epub, listOf(BookFileOption(epub), BookFileOption(audiobook))))
        assertEquals("", bookDetailProgressFormatLabel(epub))
    }

    @Test
    fun `cover progress keeps the resolved source when an alternate file is selected`() {
        val currentBook = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            progressPercent = 12.5f,
            progressSourceFileId = "audio",
            progressSourceFormat = "Audiobook",
            progressSourcePercent = 53.55f
        )
        val epubSelection = currentBook
        val audiobookSelection = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "audio",
            title = "Book",
            format = "M4B",
            mediaKind = MediaKind.AUDIO,
            progressPercent = null
        )
        val audioSource = audiobookSelection.copy(progressPercent = null)

        assertEquals(
            53.55f,
            bookDetailCoverProgressPercent(currentBook, epubSelection, audioSource) ?: Float.NaN,
            0.001f
        )
        assertEquals(
            53.55f,
            bookDetailCoverProgressPercent(currentBook, audiobookSelection, audioSource) ?: Float.NaN,
            0.001f
        )
    }

    @Test
    fun `book cover progress falls back to selected file only when no source override exists`() {
        val epub = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            progressPercent = 26.5f
        )

        assertEquals(26.5f, bookDetailCoverProgressPercent(epub, epub, null)!!, 0.001f)
    }

    @Test
    fun `progress source is absent when no file has a percentage`() {
        val selectedEpub = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "epub",
            title = "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB
        )

        assertNull(bookDetailProgressSourceBook(selectedEpub, listOf(BookFileOption(selectedEpub))))
    }

    private fun label(
        progressPercent: Float? = null,
        progressPageIndex: Int? = null,
        lastReadAtMillis: Long? = null,
        isRead: Boolean = false
    ): String? = bookDetailReadingProgressLabel(
        BookSummary(
            libraryId = "library",
            id = "book",
            fileId = "file",
            title = "Book",
            progressPercent = progressPercent,
            progressPageIndex = progressPageIndex,
            lastReadAtMillis = lastReadAtMillis,
            isRead = isRead
        )
    )
}
