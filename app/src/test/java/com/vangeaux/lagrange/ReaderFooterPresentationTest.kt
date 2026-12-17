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
