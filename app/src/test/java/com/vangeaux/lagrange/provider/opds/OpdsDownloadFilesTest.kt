package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.UserFacingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpdsDownloadFilesTest {
    @Test
    fun nonAudioPublicationRemainsInDownloadExpansion() {
        val book = BookSummary(
            libraryId = "library",
            id = "book-1",
            fileId = "book-1:epub",
            title = "Example book",
            mediaKind = MediaKind.EPUB
        )

        assertEquals(listOf(book), opdsDownloadFilesFor(book, legacyCwa = false))
    }

    @Test
    fun genericOpdsKeepsAudiobookDownloadableAsOneFile() {
        val book = BookSummary(
            libraryId = "library",
            id = "book-1",
            fileId = "book-1:audio",
            title = "Example audiobook",
            mediaKind = MediaKind.AUDIO
        )

        assertEquals(listOf(book), opdsDownloadFilesFor(book, legacyCwa = false))
    }

    @Test
    fun legacyCwaAudiobookDownloadRemainsExplicitlyUnsupported() {
        val book = BookSummary(
            libraryId = "library",
            id = "book-1",
            fileId = "book-1:audio",
            title = "Example audiobook",
            mediaKind = MediaKind.AUDIO
        )

        val error = assertThrows(UserFacingException::class.java) {
            opdsDownloadFilesFor(book, legacyCwa = true)
        }

        assertEquals("Calibre-Web Automated audiobook downloads are not supported.", error.message)
    }
}
