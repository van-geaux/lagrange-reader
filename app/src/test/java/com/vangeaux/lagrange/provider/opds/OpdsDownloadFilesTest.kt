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
    fun workerRestoredGenericOpdsBookRecoversAcquisitionFromFileIdentity() {
        val feedUrl = "https://books.example/opds"
        val acquisitionUrl = "https://books.example/acquire/book.epub?key=opaque"
        val workerRestoredBook = BookSummary(
            libraryId = "opds-root",
            id = "book-1",
            fileId = acquisitionUrl,
            title = "Example book",
            mediaKind = MediaKind.EPUB
        )

        val acquisition = opdsAcquisitionUrlFor(workerRestoredBook, legacyCwa = false)

        assertEquals(acquisitionUrl, acquisition)
        assertEquals(acquisitionUrl, OpdsAtomParser.resolveTrustedUrl(feedUrl, acquisition.orEmpty(), feedUrl))
    }

    @Test
    fun workerRestoredLegacyCwaBookRecoversAcquisitionSuffixFromCompositeIdentity() {
        val acquisitionUrl = "https://books.example/get/42.epub?key=opaque"
        val workerRestoredBook = BookSummary(
            libraryId = "library",
            id = "book-42",
            fileId = "book-42:$acquisitionUrl",
            title = "Example book",
            mediaKind = MediaKind.EPUB
        )

        assertEquals(acquisitionUrl, opdsAcquisitionUrlFor(workerRestoredBook, legacyCwa = true))
    }

    @Test
    fun recoveredCrossOriginAcquisitionStillFailsOriginValidation() {
        val feedUrl = "https://books.example/opds"
        val outsideOrigin = "https://other.example/book.epub"
        val workerRestoredBook = BookSummary(
            libraryId = "opds-root",
            id = "book-1",
            fileId = outsideOrigin,
            title = "Example book",
            mediaKind = MediaKind.EPUB
        )

        val acquisition = opdsAcquisitionUrlFor(workerRestoredBook, legacyCwa = false)

        assertEquals(outsideOrigin, acquisition)
        assertEquals(null, OpdsAtomParser.resolveTrustedUrl(feedUrl, acquisition.orEmpty(), feedUrl))
    }

    @Test
    fun malformedWorkerRestoredIdentityIsNotTreatedAsAcquisitionUrl() {
        val workerRestoredBook = BookSummary(
            libraryId = "opds-root",
            id = "book-1",
            fileId = "book-1",
            title = "Example book",
            mediaKind = MediaKind.EPUB
        )

        assertEquals(null, opdsAcquisitionUrlFor(workerRestoredBook, legacyCwa = false))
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
