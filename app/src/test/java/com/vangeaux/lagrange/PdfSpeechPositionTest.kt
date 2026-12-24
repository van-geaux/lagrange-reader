package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfSpeechPositionTest {
    private class Pages(private val pages: List<String?>) : PdfPageTextSource {
        override val pageCount = pages.size
        override fun pageText(pageIndex: Int): String? = pages.getOrNull(pageIndex)
    }

    @Test
    fun `a paragraph's progression leads back to that paragraph`() {
        val pageCount = 317
        for (page in listOf(0, 3, 150, 316)) {
            for (paragraphCount in listOf(1, 2, 7, 40)) {
                for (paragraph in 0 until paragraphCount) {
                    val progression = pdfSpeechProgression(
                        PdfSpeechPosition(page, paragraph),
                        paragraphCount,
                        pageCount
                    )

                    assertEquals(page, pdfSpeechStartPage(null, progression, pageCount))
                    assertEquals(
                        paragraph,
                        pdfSpeechStartParagraph(progression, page, pageCount, paragraphCount)
                    )
                }
            }
        }
    }

    @Test
    fun `the reader's page locator starts at the top of its page`() {
        // Page 4 of 10 as the reader gives it: position 4, progression 0.3.
        assertEquals(3, pdfSpeechStartPage(position = 4, progression = 0.3, pageCount = 10))
        assertEquals(0, pdfSpeechStartParagraph(0.3, pageIndex = 3, pageCount = 10, paragraphCount = 6))
        // The position decides the page when the two disagree.
        assertEquals(3, pdfSpeechStartPage(position = 4, progression = 0.9, pageCount = 10))
        assertEquals(0, pdfSpeechStartParagraph(0.9, pageIndex = 3, pageCount = 10, paragraphCount = 6))
        assertEquals(0, pdfSpeechStartParagraph(null, pageIndex = 3, pageCount = 10, paragraphCount = 6))
    }

    @Test
    fun `a locator outside the document starts at its nearest page`() {
        assertEquals(9, pdfSpeechStartPage(position = 99, progression = null, pageCount = 10))
        assertEquals(0, pdfSpeechStartPage(position = 0, progression = null, pageCount = 10))
        assertEquals(9, pdfSpeechStartPage(position = null, progression = 1.0, pageCount = 10))
        assertEquals(0, pdfSpeechStartPage(position = null, progression = null, pageCount = 10))
        assertEquals(0, pdfSpeechStartPage(position = 5, progression = 0.5, pageCount = 0))
        assertEquals(0, pdfSpeechStartParagraph(0.35, pageIndex = 3, pageCount = 10, paragraphCount = 0))
        assertEquals(0.0, pdfSpeechProgression(PdfSpeechPosition(2, 1), 4, 0), 0.0)
    }

    @Test
    fun `paragraphs are given in order and pages without any are passed over`() {
        val counts = listOf(2, 0, 3)
        val cursor = PdfSpeechCursor(counts.size, PdfSpeechPosition(0, 0))

        assertEquals(
            listOf(
                PdfSpeechPosition(0, 0),
                PdfSpeechPosition(0, 1),
                PdfSpeechPosition(2, 0),
                PdfSpeechPosition(2, 1),
                PdfSpeechPosition(2, 2),
                null,
                null
            ),
            List(7) { cursor.next(counts::get) }
        )
        // Back from the last paragraph, which the cursor still rests on.
        assertEquals(
            listOf(
                PdfSpeechPosition(2, 1),
                PdfSpeechPosition(2, 0),
                PdfSpeechPosition(0, 1),
                PdfSpeechPosition(0, 0),
                null,
                null
            ),
            List(6) { cursor.previous(counts::get) }
        )
        assertEquals(PdfSpeechPosition(0, 1), cursor.next(counts::get))
    }

    @Test
    fun `stepping back after stepping forward gives the paragraph before`() {
        val counts = listOf(3)
        val cursor = PdfSpeechCursor(counts.size, PdfSpeechPosition(0, 0))

        assertEquals(PdfSpeechPosition(0, 0), cursor.next(counts::get))
        assertEquals(PdfSpeechPosition(0, 1), cursor.next(counts::get))
        assertEquals(PdfSpeechPosition(0, 0), cursor.previous(counts::get))
        assertEquals(PdfSpeechPosition(0, 1), cursor.next(counts::get))
    }

    @Test
    fun `the start is the first paragraph forward and the one before it the first back`() {
        val counts = listOf(2, 0, 3)

        assertEquals(
            PdfSpeechPosition(2, 1),
            PdfSpeechCursor(counts.size, PdfSpeechPosition(2, 1)).next(counts::get)
        )
        assertEquals(
            PdfSpeechPosition(2, 0),
            PdfSpeechCursor(counts.size, PdfSpeechPosition(2, 1)).previous(counts::get)
        )
        assertEquals(
            PdfSpeechPosition(0, 1),
            PdfSpeechCursor(counts.size, PdfSpeechPosition(2, 0)).previous(counts::get)
        )
        // Starting on a page with nothing to speak.
        assertEquals(
            PdfSpeechPosition(2, 0),
            PdfSpeechCursor(counts.size, PdfSpeechPosition(1, 0)).next(counts::get)
        )
        assertEquals(
            PdfSpeechPosition(0, 1),
            PdfSpeechCursor(counts.size, PdfSpeechPosition(1, 0)).previous(counts::get)
        )
        assertNull(PdfSpeechCursor(0, PdfSpeechPosition(0, 0)).next { 0 })
        assertNull(PdfSpeechCursor(0, PdfSpeechPosition(0, 0)).previous { 0 })
    }

    @Test
    fun `a document of scans has no page with words`() {
        val scans = Pages(listOf("", null, " \r\n ", ""))
        val book = Pages(listOf("", null, "* * *", "Chapter One", "More words"))

        assertNull(scans.firstPageWithText(0))
        assertEquals(3, book.firstPageWithText(0))
        assertEquals(3, book.firstPageWithText(-5))
        assertEquals(4, book.firstPageWithText(4))
        assertNull(book.firstPageWithText(5))
        // Nobody is waiting for the answer any more.
        assertNull(book.firstPageWithText(0) { false })
    }
}
