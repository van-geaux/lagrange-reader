package com.vangeaux.lagrange

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinuousComicReaderTest {
    @Test
    fun `manual book pulls are recognized only from the appropriate list boundary`() {
        assertEquals(
            -1,
            continuousComicBoundaryPullDirection(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                lastVisibleItemIndex = 2,
                totalItemsCount = 3,
                availableScrollY = 24f
            )
        )
        assertEquals(
            1,
            continuousComicBoundaryPullDirection(
                firstVisibleItemIndex = 2,
                firstVisibleItemScrollOffset = 0,
                lastVisibleItemIndex = 4,
                totalItemsCount = 5,
                availableScrollY = -24f
            )
        )
        assertEquals(
            null,
            continuousComicBoundaryPullDirection(
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 1,
                lastVisibleItemIndex = 2,
                totalItemsCount = 3,
                availableScrollY = 24f
            )
        )
        assertEquals(
            null,
            continuousComicBoundaryPullDirection(
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 0,
                lastVisibleItemIndex = 3,
                totalItemsCount = 5,
                availableScrollY = -24f
            )
        )
    }

    @Test
    fun cacheBudgetUsesHalfTheAppHeapWithoutTheLegacyCeiling() {
        val mebibyte = 1024L * 1024L

        assertEquals(256L * mebibyte, continuousComicCacheBudgetBytes(512L * mebibyte).toLong())
        assertEquals(512L * mebibyte, continuousComicCacheBudgetBytes(1024L * mebibyte).toLong())
    }

    @Test
    fun `LTR edge taps keep previous on left and next on right`() {
        assertEquals(
            ContinuousComicTapAction.PREVIOUS,
            continuousComicTapAction(10f, 100f, LibraryReadingDirection.LEFT_TO_RIGHT)
        )
        assertEquals(
            ContinuousComicTapAction.NEXT,
            continuousComicTapAction(90f, 100f, LibraryReadingDirection.LEFT_TO_RIGHT)
        )
        assertEquals(
            ContinuousComicTapAction.MENU,
            continuousComicTapAction(50f, 100f, LibraryReadingDirection.LEFT_TO_RIGHT)
        )
    }

    @Test
    fun `RTL edge taps reverse logical navigation`() {
        assertEquals(
            ContinuousComicTapAction.NEXT,
            continuousComicTapAction(10f, 100f, LibraryReadingDirection.RIGHT_TO_LEFT)
        )
        assertEquals(
            ContinuousComicTapAction.PREVIOUS,
            continuousComicTapAction(90f, 100f, LibraryReadingDirection.RIGHT_TO_LEFT)
        )
    }

    @Test
    fun `continuous taps share vertical layouts and inversion with other readers`() {
        assertEquals(
            ContinuousComicTapAction.MENU,
            continuousComicTapAction(
                x = 50f,
                y = 10f,
                width = 100f,
                height = 100f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                layout = ReaderTapZoneLayout.KINDLE,
                invertMode = ReaderTapZoneInvertMode.NONE
            )
        )
        assertEquals(
            ContinuousComicTapAction.PREVIOUS,
            continuousComicTapAction(
                x = 10f,
                y = 10f,
                width = 100f,
                height = 100f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                layout = ReaderTapZoneLayout.KINDLE,
                invertMode = ReaderTapZoneInvertMode.VERTICAL
            )
        )
    }

    @Test
    fun `continuous page tap preserves vertical coordinates from its visible page`() {
        assertEquals(
            ContinuousComicTapAction.NEXT,
            continuousComicTapAction(
                position = Offset(50f, 90f),
                size = IntSize(100, 100),
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                layout = ReaderTapZoneLayout.VERTICAL_THIRDS,
                invertMode = ReaderTapZoneInvertMode.NONE
            )
        )
    }

    @Test
    fun `continuous page sampling honors width and decoded pixel bounds`() {
        assertEquals(4, continuousComicSampleSize(4000, 6000, 1000))
        assertEquals(2, continuousComicSampleSize(1000, 40000, 1000))
        assertEquals(1, continuousComicSampleSize(0, 0, 1000))
    }

    @Test
    fun `continuous progress selects the page with the greatest visible area`() {
        assertEquals(
            2,
            continuousComicVisiblePageIndex(
                visibleItems = listOf(
                    ContinuousComicVisibleItem(index = 1, offset = -700, size = 1000),
                    ContinuousComicVisibleItem(index = 2, offset = 300, size = 1200)
                ),
                viewportStart = 0,
                viewportEnd = 1000
            )
        )
    }

    @Test
    fun `continuous progress falls back to no page when visible items do not intersect`() {
        assertEquals(
            null,
            continuousComicVisiblePageIndex(
                visibleItems = listOf(ContinuousComicVisibleItem(index = 4, offset = 1200, size = 300)),
                viewportStart = 0,
                viewportEnd = 1000
            )
        )
    }

    @Test
    fun `visible comic page selection ignores transition rows and returns stream page index`() {
        assertEquals(
            7,
            continuousComicVisiblePageIndex(
                visibleItems = listOf(
                    ContinuousComicVisibleItem(index = 4, offset = -100, size = 500, streamPageIndex = null),
                    ContinuousComicVisibleItem(index = 5, offset = 400, size = 900, streamPageIndex = 7)
                ),
                viewportStart = 0,
                viewportEnd = 1000
            )
        )
    }

    @Test
    fun `transition-only viewport does not report a page`() {
        assertEquals(
            null,
            continuousComicVisiblePageIndex(
                visibleItems = listOf(
                    ContinuousComicVisibleItem(index = 2, offset = 0, size = 1000, streamPageIndex = null)
                ),
                viewportStart = 0,
                viewportEnd = 1000
            )
        )
    }

    @Test
    fun `transition headings follow forward and backward scroll direction`() {
        assertEquals(
            listOf(
                ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.FINISHED, "Book A"),
                ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.NEXT, "Book B")
            ),
            continuousComicTransitionHeadings("Book A", "Book B", ContinuousComicScrollDirection.FORWARD)
        )
        assertEquals(
            listOf(
                ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.PREVIOUS, "Book A"),
                ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.CURRENT, "Book B")
            ),
            continuousComicTransitionHeadings("Book A", "Book B", ContinuousComicScrollDirection.BACKWARD)
        )
    }

    @Test
    fun `scroll direction follows row and offset movement`() {
        assertEquals(
            ContinuousComicScrollDirection.FORWARD,
            continuousComicScrollDirection(2, 200, 3, 0)
        )
        assertEquals(
            ContinuousComicScrollDirection.BACKWARD,
            continuousComicScrollDirection(3, 0, 2, 200)
        )
        assertEquals(
            ContinuousComicScrollDirection.FORWARD,
            continuousComicScrollDirection(2, 100, 2, 180)
        )
        assertEquals(
            ContinuousComicScrollDirection.BACKWARD,
            continuousComicScrollDirection(2, 180, 2, 100)
        )
    }

}
