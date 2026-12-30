package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookCoverViewerOptionsTest {
    private val bookCover = "https://books.example.test/books/1/cover"
    private val audioCover = "https://books.example.test/books/1/cover?medium=audio"

    private val book = BookSummary(
        libraryId = "library",
        id = "book-1",
        fileId = "file-book",
        title = "A Book",
        format = "epub",
        mediaKind = MediaKind.EPUB,
        coverUrl = bookCover
    )

    private val audiobook = book.copy(
        fileId = "file-audio",
        format = "m4b",
        mediaKind = MediaKind.AUDIO,
        audiobookCoverUrl = audioCover,
        coverAspectRatio = CoverAspectRatio.SQUARE
    )

    @Test
    fun `current book is first and alternate audiobook cover is included`() {
        val options = bookCoverViewerOptions(book, listOf(audiobook))

        assertEquals(listOf("file-book", "file-audio"), options.map { it.fileId })
        assertEquals(
            listOf(bookCover, audioCover),
            options.map { option ->
                if (option.mediaKind == MediaKind.AUDIO) {
                    option.audiobookCoverUrl ?: option.coverUrl
                } else {
                    option.coverUrl ?: option.audiobookCoverUrl
                }
            }
        )
    }

    @Test
    fun `identical cover urls for the same media kind are shown once`() {
        val duplicate = book.copy(fileId = "file-book-duplicate")

        val options = bookCoverViewerOptions(book, listOf(duplicate))

        assertEquals(1, options.size)
        assertEquals(book.fileId, options.single().fileId)
    }

    @Test
    fun `shared generic cover url keeps book and audiobook choices`() {
        val sharedCoverAudiobook = audiobook.copy(
            coverUrl = bookCover,
            audiobookCoverUrl = null
        )

        val options = bookCoverViewerOptions(book, listOf(sharedCoverAudiobook))

        assertEquals(listOf(book.fileId, sharedCoverAudiobook.fileId), options.map { it.fileId })
    }

    @Test
    fun `candidates without a cover are excluded`() {
        val missingCover = book.copy(fileId = "file-missing", coverUrl = null)

        val options = bookCoverViewerOptions(book, listOf(missingCover))

        assertEquals(listOf(book.fileId), options.map { it.fileId })
    }

    @Test
    fun `current audiobook prefers its audiobook cover`() {
        val current = audiobook.copy(coverUrl = bookCover)

        val options = bookCoverViewerOptions(current, emptyList())

        assertTrue(options.single().audiobookCoverUrl == audioCover)
    }

    @Test
    fun `book and audiobook cache identities stay separate when generic cover urls match`() {
        val genericAudio = audiobook.copy(
            coverUrl = bookCover,
            audiobookCoverUrl = audioCover
        )

        assertTrue(coverBitmapSourceIdentity(book) != coverBitmapSourceIdentity(genericAudio))
        assertTrue(coverBitmapCacheKey(book) != coverBitmapCacheKey(genericAudio))
    }
}
