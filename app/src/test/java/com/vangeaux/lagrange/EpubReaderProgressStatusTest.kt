package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpubReaderProgressStatusTest {
    @Test
    fun `footer keeps canonical completion separate from rendered pages`() {
        val narrow = epubReaderProgressStatus(
            chapterIndex = 2,
            chapterCount = 10,
            pageIndex = 3,
            pageCount = 12,
            completionPercent = 22.689f,
            overallPositionNumber = 28,
            overallPositionCount = 120
        )
        val wide = epubReaderProgressStatus(
            chapterIndex = 2,
            chapterCount = 10,
            pageIndex = 1,
            pageCount = 5,
            completionPercent = 22.689f,
            overallPositionNumber = 28,
            overallPositionCount = 120
        )

        assertEquals(narrow.completionPercent, wide.completionPercent, 0f)
        assertEquals(narrow.overallPositionNumber, wide.overallPositionNumber)
        assertEquals(narrow.overallPositionCount, wide.overallPositionCount)
        assertEquals("23% · Page 28/120 · Chapter 3/10", narrow.displayText())
        assertEquals(
            "Book completion 23 percent; page 28 of 120; chapter 3 of 10",
            narrow.accessibilityText()
        )
    }

    @Test
    fun `restored footer chapter metadata is replaced by live toc data`() {
        val restored = epubReaderProgressStatus(
            chapterIndex = 14,
            chapterCount = 38,
            pageIndex = 2,
            pageCount = 13,
            completionPercent = 16f,
            overallPositionNumber = 10,
            overallPositionCount = 100,
            chapterTitle = "Old chapter"
        )

        val live = restored.withLiveChapterMetadata(
            chapterNumber = 3,
            chapterCount = 12,
            chapterTitle = "Chapter Three"
        )

        assertEquals(3, live.chapterNumber)
        assertEquals(12, live.chapterCount)
        assertEquals("Chapter Three", live.chapterTitle)
        assertEquals(10, live.overallPositionNumber)
    }

    @Test
    fun `footer carries a nonblank chapter title`() {
        val status = epubReaderProgressStatus(
            chapterIndex = 0,
            chapterCount = 1,
            pageIndex = 0,
            pageCount = 1,
            chapterTitle = "  Chapter One  "
        )

        assertEquals("Chapter One", status.chapterTitle)
    }

    @Test
    fun `continuous footer omits layout page`() {
        val status = epubReaderProgressStatus(
            chapterIndex = 1,
            chapterCount = 3,
            pageIndex = 8,
            pageCount = 20,
            completionPercent = 40f,
            overallPositionNumber = 4,
            overallPositionCount = 10,
            layoutMode = ReaderLayoutMode.CONTINUOUS
        )

        assertEquals("40% · Page 4/10 · Chapter 2/3", status.displayText())
        assertEquals(
            "Book completion 40 percent; page 4 of 10; chapter 2 of 3",
            status.accessibilityText()
        )
    }

    @Test
    fun `footer omits unavailable overall position`() {
        val status = epubReaderProgressStatus(
            chapterIndex = 0,
            chapterCount = 3,
            pageIndex = 0,
            pageCount = 2,
            completionPercent = 0f
        )

        assertNull(status.overallPositionNumber)
        assertNull(status.overallPositionCount)
        assertEquals("0% · Page 1/2 · Chapter 1/3", status.displayText())
    }

    @Test
    fun `overall page is clamped without changing completion`() {
        val status = epubReaderProgressStatus(
            chapterIndex = 0,
            chapterCount = 1,
            pageIndex = 0,
            pageCount = 1,
            completionPercent = 37f,
            overallPositionNumber = 99,
            overallPositionCount = 8
        )

        assertEquals(37f, status.completionPercent, 0f)
        assertEquals(8, status.overallPositionNumber)
        assertEquals(8, status.overallPositionCount)
    }
}
