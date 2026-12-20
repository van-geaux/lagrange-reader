package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderFooterPresentationTest {
    @Test
    fun `preview always replaces the normal footer even when progress is hidden`() {
        assertEquals(
            ReaderFooterPresentation.PREVIEW_BANNER,
            readerFooterPresentation(
                isPreview = true,
                progressReady = false,
                showPageProgress = false,
                controlsVisible = false
            )
        )
    }

    @Test
    fun `EPUB footer presentation follows all independently renderable rows`() {
        listOf(false, true).forEach { pageProgress ->
            listOf(false, true).forEach { timeAndBattery ->
                listOf(false, true).forEach { chapterTitle ->
                    assertEquals(
                        if (pageProgress || timeAndBattery || chapterTitle) {
                            ReaderFooterPresentation.PAGE_PROGRESS
                        } else {
                            ReaderFooterPresentation.HIDDEN
                        },
                        epubReaderFooterPresentation(
                            isPreview = false,
                            progressReady = true,
                            showPageProgress = pageProgress,
                            showTimeAndBattery = timeAndBattery,
                            showChapterTitle = chapterTitle,
                            chapterTitleAvailable = chapterTitle,
                            availableWidthDp = 600
                        )
                    )
                }
            }
        }
    }

    @Test
    fun `EPUB footer keeps secondary rows when page progress is unavailable`() {
        assertEquals(
            ReaderFooterPresentation.PAGE_PROGRESS,
            epubReaderFooterPresentation(
                isPreview = false,
                progressReady = false,
                showPageProgress = true,
                showTimeAndBattery = true,
                showChapterTitle = true,
                chapterTitleAvailable = true,
                availableWidthDp = 600
            )
        )
        assertEquals(
            ReaderFooterPresentation.HIDDEN,
            epubReaderFooterPresentation(
                isPreview = false,
                progressReady = false,
                showPageProgress = true,
                showTimeAndBattery = false,
                showChapterTitle = true,
                chapterTitleAvailable = false,
                availableWidthDp = 600
            )
        )
    }

    @Test
    fun `preview still replaces all EPUB footer rows`() {
        assertEquals(
            ReaderFooterPresentation.PREVIEW_BANNER,
            epubReaderFooterPresentation(
                isPreview = true,
                progressReady = false,
                showPageProgress = false,
                showTimeAndBattery = false,
                showChapterTitle = false,
                chapterTitleAvailable = false,
                availableWidthDp = 600
            )
        )
    }

    @Test
    fun `normal reading preserves existing progress footer visibility rules`() {
        assertEquals(
            ReaderFooterPresentation.PAGE_PROGRESS,
            readerFooterPresentation(
                isPreview = false,
                progressReady = true,
                showPageProgress = false,
                controlsVisible = true
            )
        )
        assertEquals(
            ReaderFooterPresentation.HIDDEN,
            readerFooterPresentation(
                isPreview = false,
                progressReady = true,
                showPageProgress = false,
                controlsVisible = false
            )
        )
        assertEquals(
            ReaderFooterPresentation.HIDDEN,
            readerFooterPresentation(
                isPreview = false,
                progressReady = false,
                showPageProgress = true,
                controlsVisible = false
            )
        )
    }
}
