package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinueFormatSelectionTest {
    private fun book(
        formats: List<String>,
        downloaded: List<String> = emptyList(),
        current: String? = null,
        mediaKind: MediaKind = MediaKind.EPUB
    ) = BookSummary(
        libraryId = "library",
        id = "book",
        fileId = null,
        title = "Book",
        format = current,
        mediaKind = mediaKind,
        availableFormats = formats,
        downloadedFormats = downloaded
    )

    @Test
    fun `last opened format wins when still available`() {
        assertEquals(
            "AUDIO",
            continueFormatCandidate("bookorbit", book(listOf("EPUB", "AUDIO")), "AUDIO")
        )
    }

    @Test
    fun `bookorbit uses the only downloaded format when last format is unknown`() {
        assertEquals(
            "AUDIO",
            continueFormatCandidate("bookorbit", book(listOf("EPUB", "AUDIO"), downloaded = listOf("AUDIO")), null)
        )
    }

    @Test
    fun `bookorbit uses ranked available format for multiple downloads`() {
        assertEquals(
            "EPUB",
            continueFormatCandidate("bookorbit", book(listOf("EPUB", "AUDIO"), downloaded = listOf("EPUB", "AUDIO")), null)
        )
    }

    @Test
    fun `single format providers ignore multi format fallback`() {
        assertEquals(
            "PDF",
            continueFormatCandidate("komga", book(listOf("PDF", "EPUB"), current = "PDF", mediaKind = MediaKind.PDF), null)
        )
    }

    @Test
    fun `stale last format falls back without returning unavailable format`() {
        assertEquals(
            "EPUB",
            continueFormatCandidate("grimmory", book(listOf("EPUB", "AUDIO")), "PDF")
        )
    }

    @Test
    fun `no available format has no continuation target`() {
        assertNull(continueFormatCandidate("bookorbit", book(emptyList(), mediaKind = MediaKind.UNKNOWN), null))
    }
}
