package com.vangeaux.lagrange

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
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
            "Transition row should wrap its headings instead of filling the reader viewport",
            transitionRow.height < viewport.height * 0.5f
        )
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
