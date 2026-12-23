package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PdfReaderProgressFooterInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun footerShowsBatteryPageAndClockOnOneRow() {
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    ComicReaderProgressFooter(
                        currentPage = 11,
                        pageCount = 240,
                        modifier = Modifier.fillMaxWidth().testTag("footer"),
                        showTimeAndBattery = true
                    )
                }
            }
        }

        composeRule.onNodeWithText("Page 12 of 240").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-footer-status-battery").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-footer-status-clock").assertIsDisplayed()

        val footer = composeRule.onNodeWithTag("footer").fetchSemanticsNode().boundsInRoot
        val battery = composeRule.onNodeWithTag("reader-footer-status-battery")
            .fetchSemanticsNode().boundsInRoot
        val page = composeRule.onNodeWithTag("reader-footer-status-page")
            .fetchSemanticsNode().boundsInRoot
        val clock = composeRule.onNodeWithTag("reader-footer-status-clock")
            .fetchSemanticsNode().boundsInRoot

        // Battery left, page text centred, clock right, with nothing overlapping.
        assertTrue(battery.right <= page.left)
        assertTrue(page.right <= clock.left)
        assertTrue(abs(page.center.x - footer.center.x) < 1.5f)
        // One row: every item crosses the footer's vertical middle.
        listOf(battery, page, clock).forEach { item ->
            assertTrue(item.top < footer.center.y && footer.center.y < item.bottom)
        }
    }

    @Test
    fun footerKeepsItsHeightAndPageTextWithoutTheDeviceStatus() {
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    ComicReaderProgressFooter(
                        currentPage = 11,
                        pageCount = 240,
                        modifier = Modifier.fillMaxWidth().testTag("footer")
                    )
                }
            }
        }

        composeRule.onNodeWithText("Page 12 of 240").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-footer-status-battery").assertDoesNotExist()
        composeRule.onNodeWithTag("reader-footer-status-clock").assertDoesNotExist()
        val footer = composeRule.onNodeWithTag("footer").fetchSemanticsNode()
        with(composeRule.density) {
            assertEquals(
                EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP.dp.toPx(),
                footer.boundsInRoot.height,
                1f
            )
        }
    }

    @Test
    fun pdfPagesAreAnnouncedAsPagesAndComicPagesAsComicPages() {
        var announceAsComic by mutableStateOf(false)
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    ComicReaderProgressFooter(
                        currentPage = 11,
                        pageCount = 240,
                        modifier = Modifier.fillMaxWidth(),
                        showTimeAndBattery = true,
                        announceAsComic = announceAsComic
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Page 12 of 240").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Comic page 12 of 240").assertDoesNotExist()

        announceAsComic = true
        composeRule.onNodeWithContentDescription("Comic page 12 of 240").assertIsDisplayed()
    }

    @Test
    fun deviceStatusDoesNotChangeTheFooterHeight() {
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    ComicReaderProgressFooter(
                        currentPage = 11,
                        pageCount = 240,
                        modifier = Modifier.fillMaxWidth().testTag("footer"),
                        showTimeAndBattery = true
                    )
                }
            }
        }

        val footer = composeRule.onNodeWithTag("footer").fetchSemanticsNode()
        with(composeRule.density) {
            assertEquals(
                EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP.dp.toPx(),
                footer.boundsInRoot.height,
                1f
            )
        }
    }

    @Test
    fun deviceStatusIsLeftOutWhenItDoesNotFitBesideThePageText() {
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(96.dp)) {
                    ComicReaderProgressFooter(
                        currentPage = 1233,
                        pageCount = 1234,
                        modifier = Modifier.fillMaxWidth().testTag("footer"),
                        showTimeAndBattery = true
                    )
                }
            }
        }

        composeRule.onNodeWithTag("reader-footer-status-page").assertIsDisplayed()
        val footer = composeRule.onNodeWithTag("footer").fetchSemanticsNode().boundsInRoot
        val page = composeRule.onNodeWithTag("reader-footer-status-page")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(footer.left <= page.left && page.right <= footer.right)

        // A cut-off clock or battery level would read as a wrong value, so neither is placed.
        listOf("reader-footer-status-battery", "reader-footer-status-clock").forEach { tag ->
            val nodes = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes()
            assertTrue(tag, nodes.none { it.layoutInfo.isPlaced })
        }
    }
}
