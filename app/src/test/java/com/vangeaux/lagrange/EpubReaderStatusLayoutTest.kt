package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubReaderStatusLayoutTest {
    @Test
    fun `width removes chapter before time and battery`() {
        val narrow = epubReaderStatusRows(
            availableWidthDp = EPUB_READER_STATUS_TIME_MIN_WIDTH_DP - 1,
            showTimeAndBattery = true,
            showChapterTitle = true
        )
        assertTrue(narrow.showPageProgress)
        assertFalse(narrow.showTimeAndBattery)
        assertFalse(narrow.showChapterTitle)

        val medium = epubReaderStatusRows(
            availableWidthDp = EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP - 1,
            showTimeAndBattery = true,
            showChapterTitle = true
        )
        assertTrue(medium.showPageProgress)
        assertTrue(medium.showTimeAndBattery)
        assertFalse(medium.showChapterTitle)

        val wide = epubReaderStatusRows(
            availableWidthDp = EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP,
            showTimeAndBattery = true,
            showChapterTitle = true
        )
        assertTrue(wide.showPageProgress)
        assertTrue(wide.showTimeAndBattery)
        assertTrue(wide.showChapterTitle)
    }

    @Test
    fun `explicitly disabled status items stay hidden at every width`() {
        val rows = epubReaderStatusRows(
            availableWidthDp = 600,
            showTimeAndBattery = false,
            showChapterTitle = false
        )

        assertTrue(rows.showPageProgress)
        assertFalse(rows.showTimeAndBattery)
        assertFalse(rows.showChapterTitle)
    }

    @Test
    fun `footer height includes only visible rows`() {
        assertEquals(
            30,
            epubReaderProgressFooterHeightDp(
                showTimeAndBattery = false,
                showChapterTitle = false,
                availableWidthDp = 360
            )
        )
        assertEquals(
            50,
            epubReaderProgressFooterHeightDp(
                showTimeAndBattery = true,
                showChapterTitle = false,
                availableWidthDp = 360
            )
        )
        assertEquals(
            70,
            epubReaderProgressFooterHeightDp(
                showTimeAndBattery = true,
                showChapterTitle = true,
                availableWidthDp = 360
            )
        )
        assertEquals(
            50,
            epubReaderProgressFooterHeightDp(
                showTimeAndBattery = true,
                showChapterTitle = true,
                availableWidthDp = EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP - 1
            )
        )
    }
}
