package com.vangeaux.lagrange

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ContinuousComicTransitionLayoutInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun forwardTransitionKeepsHeadingGroupsTogether() {
        assertHeadingGroupsTogether(ContinuousComicScrollDirection.FORWARD)
    }

    @Test
    fun backwardTransitionKeepsHeadingGroupsTogether() {
        assertHeadingGroupsTogether(ContinuousComicScrollDirection.BACKWARD)
    }

    @Test
    fun bookChangeDialogMovesOnlyAfterExplicitConfirmation() {
        val request = mutableStateOf<ContinuousComicBookChangeRequest?>(
            ContinuousComicBookChangeRequest(direction = 1, sourceIndex = 2, title = "Next Volume")
        )
        var confirmed = 0
        var dismissed = 0
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicBookChangeDialog(
                    request = request.value,
                    onConfirm = {
                        confirmed++
                        request.value = null
                    },
                    onDismiss = {
                        dismissed++
                        request.value = null
                    }
                )
            }
        }

        composeRule.onNodeWithTag("comic-book-change-confirmation").assertIsDisplayed()
        composeRule.onNodeWithText("Next Volume", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Open book").performClick()
        composeRule.runOnIdle {
            assertEquals(1, confirmed)
            assertEquals(0, dismissed)
        }
    }

    @Test
    fun bookChangeDialogDismissalDoesNotConfirmNavigation() {
        val request = mutableStateOf<ContinuousComicBookChangeRequest?>(
            ContinuousComicBookChangeRequest(direction = -1, sourceIndex = 0, title = "Previous Volume")
        )
        var confirmed = false
        var dismissed = false
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicBookChangeDialog(
                    request = request.value,
                    onConfirm = { confirmed = true },
                    onDismiss = { dismissed = true; request.value = null }
                )
            }
        }

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle {
            assertFalse(confirmed)
            assertTrue(dismissed)
        }
    }

    @Test
    fun manualPreviousBookPullAtTopRequestsPrevious() {
        val requestedDirection = mutableStateOf(0)
        setManualReader(initialPage = 0) { requestedDirection.value = it }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manual-comic-reader").performTouchInput { swipeDown() }
        composeRule.runOnIdle { assertEquals(-1, requestedDirection.value) }
    }

    @Test
    fun manualNextBookPullAtBottomRequestsNext() {
        val requestedDirection = mutableStateOf(0)
        setManualReader(initialPage = 5) { requestedDirection.value = it }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manual-comic-reader").performTouchInput { swipeUp() }
        composeRule.runOnIdle { assertEquals(1, requestedDirection.value) }
    }

    @Test
    fun composeOwnedScrollCallbackAnimatesToRequestedPage() {
        val visiblePage = mutableStateOf(-1)
        var scrollToRow: ((Int, Boolean) -> Unit)? = null
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicReader(
                    readerItems = comicPageItems(pageCount = 12),
                    initialPage = 0,
                    pageGapDp = 0f,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    cachedPage = { _, _ -> null },
                    cachedPageAspectRatio = { _, _ -> null },
                    loadPage = { _, _ -> null },
                    onPageChanged = { visiblePage.value = it },
                    onTap = {},
                    onLongPress = { _, _ -> },
                    onListStateAvailable = {},
                    onScrollToRowAvailable = { scrollToRow = it },
                    modifier = Modifier.size(width = 360.dp, height = 600.dp)
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            val targetRow = requireNotNull(
                continuousComicReaderRowIndexForStreamPage(comicPageItems(pageCount = 12), 8)
            )
            scrollToRow?.invoke(targetRow, true)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { visiblePage.value == 8 }
    }

    @Test
    fun automaticNavigationDoublesVisiblePageToLabelGaps() {
        val automaticNavigation = mutableStateOf(true)
        val bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888)
        val readerItems = listOf(
            ContinuousComicReaderItem.Page(
                streamIndex = 0,
                page = ContinuousComicStreamPage("book-1", "file-1", pageIndex = 0, pageCount = 1)
            ),
            ContinuousComicReaderItem.Transition(
                previousBookId = "book-1",
                previousFileId = "file-1",
                nextBookId = "book-2",
                nextFileId = "file-2",
                previousTitle = "Chapter 1",
                nextTitle = "Chapter 2"
            ),
            ContinuousComicReaderItem.Page(
                streamIndex = 1,
                page = ContinuousComicStreamPage("book-2", "file-2", pageIndex = 1, pageCount = 2)
            )
        )
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicReader(
                    readerItems = readerItems,
                    initialPage = 0,
                    pageGapDp = 16f,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    cachedPage = { _, _ -> bitmap },
                    cachedPageAspectRatio = { _, _ -> 1.5f },
                    loadPage = { _, _ -> bitmap },
                    onPageChanged = {},
                    onTap = {},
                    onLongPress = { _, _ -> },
                    onListStateAvailable = {},
                    automaticNavigation = automaticNavigation.value,
                    modifier = Modifier.size(width = 360.dp, height = 1000.dp)
                )
            }
        }
        composeRule.waitForIdle()

        fun measureVisibleGaps(): Pair<Float, Float> {
            val firstPageBottom = composeRule.onNodeWithContentDescription("Page 1")
                .fetchSemanticsNode().boundsInRoot.bottom
            val firstLabelTop = composeRule.onNodeWithText("Finished")
                .fetchSemanticsNode().boundsInRoot.top
            val lastLabelBottom = composeRule.onNodeWithText("Chapter 2")
                .fetchSemanticsNode().boundsInRoot.bottom
            val nextPageTop = composeRule.onNodeWithContentDescription("Page 2")
                .fetchSemanticsNode().boundsInRoot.top
            return (firstLabelTop - firstPageBottom) to (nextPageTop - lastLabelBottom)
        }

        val automaticGaps = measureVisibleGaps()
        val firstPageBounds = composeRule.onNodeWithContentDescription("Page 1")
            .fetchSemanticsNode().boundsInRoot
        val transitionBounds = composeRule.onNodeWithTag("comic-transition-row")
            .fetchSemanticsNode().boundsInRoot
        val nextPageBounds = composeRule.onNodeWithContentDescription("Page 2")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(0f, transitionBounds.top - firstPageBounds.bottom, 1f)
        assertEquals(0f, nextPageBounds.top - transitionBounds.bottom, 1f)

        composeRule.runOnIdle { automaticNavigation.value = false }
        composeRule.waitForIdle()
        val manualGaps = measureVisibleGaps()

        assertTrue(
            "Automatic top page-to-label gap should be about twice the manual gap: " +
                "automatic=${automaticGaps.first}px manual=${manualGaps.first}px",
            automaticGaps.first >= manualGaps.first * 1.9f
        )
        assertTrue(
            "Automatic bottom label-to-page gap should be about twice the manual gap: " +
                "automatic=${automaticGaps.second}px manual=${manualGaps.second}px",
            automaticGaps.second >= manualGaps.second * 1.9f
        )
    }

    @Test
    fun automaticTransitionPaddingScalesWithMeasuredReaderViewport() {
        val automaticNavigation = mutableStateOf(true)
        val viewportHeight = mutableStateOf(1000.dp)
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicReader(
                    readerItems = listOf(
                        ContinuousComicReaderItem.Transition(
                            previousBookId = "book-1",
                            previousFileId = "file-1",
                            nextBookId = "book-2",
                            nextFileId = "file-2",
                            previousTitle = "Chapter 1",
                            nextTitle = "Chapter 2"
                        )
                    ),
                    initialPage = 0,
                    pageGapDp = 0f,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    cachedPage = { _, _ -> null },
                    cachedPageAspectRatio = { _, _ -> null },
                    loadPage = { _, _ -> null },
                    onPageChanged = {},
                    onTap = {},
                    onLongPress = { _, _ -> },
                    onListStateAvailable = {},
                    automaticNavigation = automaticNavigation.value,
                    modifier = Modifier.size(width = 360.dp, height = viewportHeight.value)
                        .testTag("responsive-transition-reader")
                )
            }
        }
        composeRule.waitForIdle()
        fun measuredRowHeight(): Float = composeRule.onNodeWithTag("comic-transition-row")
            .fetchSemanticsNode().boundsInRoot.height
        fun measuredViewportHeight(): androidx.compose.ui.unit.Dp = with(composeRule.density) {
            composeRule.onNodeWithTag("responsive-transition-reader")
                .fetchSemanticsNode().boundsInRoot.height.toDp()
        }

        val tallAutomaticHeight = measuredRowHeight()
        val tallViewportHeight = measuredViewportHeight()
        composeRule.runOnIdle { viewportHeight.value = 600.dp }
        composeRule.waitForIdle()
        val shorterAutomaticHeight = measuredRowHeight()
        val shorterViewportHeight = measuredViewportHeight()

        composeRule.runOnIdle { automaticNavigation.value = false }
        composeRule.waitForIdle()
        val manualHeight = measuredRowHeight()

        val expectedManualToAutomaticIncrease = with(composeRule.density) {
            ((continuousComicAutomaticTransitionPadding(shorterViewportHeight) - 16.dp) * 2f).toPx()
        }
        val expectedHeightReductionWhenViewportShrinks = with(composeRule.density) {
            ((continuousComicAutomaticTransitionPadding(tallViewportHeight) -
                continuousComicAutomaticTransitionPadding(shorterViewportHeight)) * 2f).toPx()
        }
        assertTrue("Fixture must provide distinct tall and shorter viewports", tallViewportHeight > shorterViewportHeight)
        assertTrue(
            "Automatic padding should grow between the measured viewports",
            continuousComicAutomaticTransitionPadding(tallViewportHeight) >
                continuousComicAutomaticTransitionPadding(shorterViewportHeight)
        )
        assertEquals(expectedManualToAutomaticIncrease, shorterAutomaticHeight - manualHeight, 1f)
        assertEquals(expectedHeightReductionWhenViewportShrinks, tallAutomaticHeight - shorterAutomaticHeight, 1f)
    }

    @Test
    fun configuredPageGapRemainsBetweenConsecutiveComicPages() {
        val bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888)
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicReader(
                    readerItems = comicPageItems(pageCount = 2),
                    initialPage = 0,
                    pageGapDp = 16f,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    cachedPage = { _, _ -> bitmap },
                    cachedPageAspectRatio = { _, _ -> 1.5f },
                    loadPage = { _, _ -> bitmap },
                    onPageChanged = {},
                    onTap = {},
                    onLongPress = { _, _ -> },
                    onListStateAvailable = {},
                    modifier = Modifier.size(width = 360.dp, height = 700.dp)
                )
            }
        }
        composeRule.waitForIdle()

        val firstPageBottom = composeRule.onNodeWithContentDescription("Page 1")
            .fetchSemanticsNode().boundsInRoot.bottom
        val secondPageTop = composeRule.onNodeWithContentDescription("Page 2")
            .fetchSemanticsNode().boundsInRoot.top
        val expectedGap = with(composeRule.density) { 16.dp.toPx() }

        assertEquals(expectedGap, secondPageTop - firstPageBottom, 1f)
    }

    @Test
    fun readerTransitionRowUsesContentHeightInsteadOfViewportHeight() {
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicReader(
                    readerItems = listOf(
                        ContinuousComicReaderItem.Transition(
                            previousBookId = "book-1",
                            previousFileId = "file-1",
                            nextBookId = "book-2",
                            nextFileId = "file-2",
                            previousTitle = "Chapter 1",
                            nextTitle = "Chapter 2"
                        )
                    ),
                    initialPage = 0,
                    pageGapDp = 0f,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    cachedPage = { _, _ -> null },
                    cachedPageAspectRatio = { _, _ -> null },
                    loadPage = { _, _ -> null },
                    onPageChanged = {},
                    onTap = {},
                    onLongPress = { _, _ -> },
                    onListStateAvailable = {},
                    modifier = Modifier.size(width = 360.dp, height = 1000.dp)
                        .testTag("comic-reader")
                )
            }
        }
        composeRule.waitForIdle()

        val viewport = composeRule.onNodeWithTag("comic-reader")
            .fetchSemanticsNode().boundsInRoot
        val transitionRow = composeRule.onNodeWithTag("comic-transition-row")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(
            "Transition row should wrap its headings instead of filling the reader viewport: " +
                "row=${transitionRow.height}px viewport=${viewport.height}px",
            transitionRow.height < viewport.height
        )
    }

    private fun setManualReader(initialPage: Int, onBookBoundaryPull: (Int) -> Unit) {
        val pages = comicPageItems(pageCount = 6)
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicReader(
                    readerItems = pages,
                    initialPage = initialPage,
                    pageGapDp = 0f,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    cachedPage = { _, _ -> null },
                    cachedPageAspectRatio = { _, _ -> null },
                    loadPage = { _, _ -> null },
                    onPageChanged = {},
                    onTap = {},
                    onLongPress = { _, _ -> },
                    onListStateAvailable = {},
                    automaticNavigation = false,
                    onBookBoundaryPull = onBookBoundaryPull,
                    modifier = Modifier.size(width = 360.dp, height = 600.dp).testTag("manual-comic-reader")
                )
            }
        }
    }

    private fun comicPageItems(pageCount: Int): List<ContinuousComicReaderItem> {
        val pages = continuousComicStreamPages(
            listOf(ContinuousComicStreamBook("book", "file", pageCount))
        )
        return continuousComicReaderItems(pages, mapOf(("book" to "file") to "Book"))
    }

    private fun assertHeadingGroupsTogether(direction: ContinuousComicScrollDirection) {
        composeRule.setContent {
            MaterialTheme {
                ContinuousComicTransitionPage(
                    previousTitle = "Chapter 1",
                    nextTitle = "Chapter 2",
                    direction = direction,
                    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                    tapZoneLayout = ReaderTapZoneLayout.CURRENT_EDGES,
                    tapZoneInvertMode = ReaderTapZoneInvertMode.NONE,
                    onTap = {},
                    readerViewportHeight = 1000.dp,
                    modifier = Modifier.size(width = 360.dp, height = 1000.dp)
                        .testTag("comic-transition-page")
                )
            }
        }
        composeRule.waitForIdle()

        val root = composeRule.onNodeWithTag("comic-transition-page")
            .fetchSemanticsNode().boundsInRoot
        val outgoingTitle = composeRule.onNodeWithText("Chapter 1")
            .fetchSemanticsNode().boundsInRoot
        val incomingTitle = composeRule.onNodeWithText("Chapter 2")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(
            "Outgoing and incoming title groups should be stacked close together",
            incomingTitle.top - outgoingTitle.bottom < root.height * 0.25f
        )
    }
}
