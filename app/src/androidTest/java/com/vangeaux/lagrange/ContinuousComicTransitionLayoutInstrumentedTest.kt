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
    fun forwardTransitionPlacesOutgoingAndIncomingTitlesAtOppositeEdges() {
        assertTitlesAtOppositeEdges(ContinuousComicScrollDirection.FORWARD)
    }

    @Test
    fun backwardTransitionPlacesOutgoingAndIncomingTitlesAtOppositeEdges() {
        assertTitlesAtOppositeEdges(ContinuousComicScrollDirection.BACKWARD)
    }

    private fun assertTitlesAtOppositeEdges(direction: ContinuousComicScrollDirection) {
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
                    contentEdgeInsetDp = 120f,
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
            "Outgoing title should stay near the preceding book",
            outgoingTitle.top < root.top + root.height * 0.25f
        )
        assertTrue(
            "Incoming title should stay near the following book",
            incomingTitle.top > root.top + root.height * 0.65f
        )
    }
}
