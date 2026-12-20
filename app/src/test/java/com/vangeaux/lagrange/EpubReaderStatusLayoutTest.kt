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
    fun `each footer preference independently controls its row and height`() {
        listOf(false, true).forEach { pageProgress ->
            listOf(false, true).forEach { timeAndBattery ->
                listOf(false, true).forEach { chapterTitle ->
                    val rows = epubReaderStatusRows(
                        availableWidthDp = 600,
                        showTimeAndBattery = timeAndBattery,
                        showChapterTitle = chapterTitle,
                        showPageProgress = pageProgress
                    )
                    assertEquals(pageProgress, rows.showPageProgress)
                    assertEquals(timeAndBattery, rows.showTimeAndBattery)
                    assertEquals(chapterTitle, rows.showChapterTitle)
                    assertEquals(
                        if (pageProgress || timeAndBattery || chapterTitle) 30 else 0,
                        epubReaderProgressFooterHeightDp(rows)
                    )
                    assertEquals(
                        if (pageProgress || timeAndBattery || chapterTitle) {
                            ReaderFooterPresentation.PAGE_PROGRESS
                        } else {
                            ReaderFooterPresentation.HIDDEN
                        },
                        epubReaderFooterPresentation(isPreview = false, rows = rows)
                    )
                }
            }
        }
    }

    @Test
    fun `secondary rows stay available while page progress is not ready`() {
        val rows = epubReaderStatusRows(
            availableWidthDp = 600,
            showTimeAndBattery = true,
            showChapterTitle = true,
            showPageProgress = true,
            progressReady = false,
            chapterTitleAvailable = true
        )

        assertFalse(rows.showPageProgress)
        assertTrue(rows.showTimeAndBattery)
        assertTrue(rows.showChapterTitle)
        assertEquals(
            30,
            epubReaderProgressFooterHeightDp(
                showTimeAndBattery = true,
                showChapterTitle = true,
                availableWidthDp = 600,
                showPageProgress = true,
                progressReady = false,
                chapterTitleAvailable = true
            )
        )
    }

    @Test
    fun `chapter row is omitted until chapter title data is available`() {
        val rows = epubReaderStatusRows(
            availableWidthDp = 600,
            showTimeAndBattery = false,
            showChapterTitle = true,
            showPageProgress = false,
            chapterTitleAvailable = false
        )

        assertFalse(rows.showPageProgress)
        assertFalse(rows.showTimeAndBattery)
        assertFalse(rows.showChapterTitle)
        assertEquals(
            0,
            epubReaderProgressFooterHeightDp(
                showTimeAndBattery = false,
                showChapterTitle = true,
                availableWidthDp = 600,
                showPageProgress = false,
                chapterTitleAvailable = false
            )
        )
    }

    @Test
    fun `wide tablets arrange all enabled items in one row`() {
        val tablet = epubReaderStatusRows(
            availableWidthDp = 600,
            showTimeAndBattery = true,
            showChapterTitle = true,
            showPageProgress = true
        )
        val phone = epubReaderStatusRows(
            availableWidthDp = 360,
            showTimeAndBattery = true,
            showChapterTitle = true,
            showPageProgress = true
        )

        assertTrue(tablet.isSingleRow)
        assertFalse(phone.isSingleRow)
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
