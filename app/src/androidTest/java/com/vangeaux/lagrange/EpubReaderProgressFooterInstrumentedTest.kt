package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EpubReaderProgressFooterInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun footerShowsCompletionChapterPageAndStableOverallPosition() {
        val status = epubReaderProgressStatus(
            chapterIndex = 2,
            chapterCount = 10,
            pageIndex = 3,
            pageCount = 12,
            completionPercent = 22.689f,
            overallPositionNumber = 28,
            overallPositionCount = 120,
            chapterTitle = "Chapter Three"
        )

        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    EpubReaderProgressFooter(
                        status = status,
                        theme = EpubReaderTheme.Sepia,
                        modifier = Modifier.fillMaxWidth(),
                        showTimeAndBattery = true,
                        showChapterTitle = true
                    )
                }
            }
        }

        composeRule.onNodeWithText("23% · Page 28/120 · Chapter 3/10").assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(
                "Book completion 23 percent; page 28 of 120; chapter 3 of 10"
            )
            .assertIsDisplayed()
        composeRule.onNodeWithText("Chapter Three").assertIsDisplayed()

        val pageBounds = composeRule.onNodeWithTag("epub-reader-status-page-progress")
            .fetchSemanticsNode().boundsInRoot
        val timeBounds = composeRule.onNodeWithTag("epub-reader-status-time-battery")
            .fetchSemanticsNode().boundsInRoot
        val chapterBounds = composeRule.onNodeWithTag("epub-reader-status-chapter-title")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(pageBounds.top < timeBounds.top && timeBounds.top < chapterBounds.top)
        assertTrue(kotlin.math.abs(pageBounds.width - timeBounds.width) < 1f)
        assertTrue(chapterBounds.width < pageBounds.width)
    }

    @Test
    fun footerDropsChapterBeforeTimeOnNarrowWindows() {
        val status = epubReaderProgressStatus(
            chapterIndex = 2,
            chapterCount = 10,
            pageIndex = 3,
            pageCount = 12,
            completionPercent = 22.689f,
            overallPositionNumber = 28,
            overallPositionCount = 120,
            chapterTitle = "Chapter Three"
        )

        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(120.dp)) {
                    EpubReaderProgressFooter(
                        status = status,
                        theme = EpubReaderTheme.Sepia,
                        modifier = Modifier.fillMaxWidth(),
                        showTimeAndBattery = true,
                        showChapterTitle = true
                    )
                }
            }
        }

        composeRule.onNodeWithTag("epub-reader-status-page-progress").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-status-time-battery").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-status-chapter-title").assertDoesNotExist()
    }

    @Test
    fun footerRendersTimeWithoutPageProgressWhenThatOptionIsDisabled() {
        val status = epubReaderProgressStatus(
            chapterIndex = 0,
            chapterCount = 3,
            pageIndex = 0,
            pageCount = 5,
            chapterTitle = "Chapter One"
        )
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp).testTag("epub-time-only-footer-root")) {
                    EpubReaderProgressFooter(
                        status = status,
                        theme = EpubReaderTheme.Sepia,
                        modifier = Modifier.fillMaxWidth(),
                        showPageProgress = false,
                        showTimeAndBattery = true,
                        showChapterTitle = false
                    )
                }
            }
        }

        composeRule.onNodeWithTag("epub-reader-status-page-progress").assertDoesNotExist()
        composeRule.onNodeWithTag("epub-reader-status-time-battery").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-status-chapter-title").assertDoesNotExist()
        val height = composeRule.onNodeWithTag("epub-time-only-footer-root")
            .fetchSemanticsNode().boundsInRoot.height
        assertEquals(with(composeRule.density) { 30.dp.toPx() }, height, 1f)
    }

    @Test
    fun footerRendersAvailableChapterWithoutReadyPageProgress() {
        val status = epubReaderProgressStatus(
            chapterIndex = 1,
            chapterCount = 3,
            pageIndex = 0,
            pageCount = 5,
            chapterTitle = "Chapter Two"
        )
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp).testTag("epub-chapter-only-footer-root")) {
                    EpubReaderProgressFooter(
                        status = status,
                        theme = EpubReaderTheme.Sepia,
                        modifier = Modifier.fillMaxWidth(),
                        showPageProgress = true,
                        progressReady = false,
                        showTimeAndBattery = false,
                        showChapterTitle = true
                    )
                }
            }
        }

        composeRule.onNodeWithTag("epub-reader-status-page-progress").assertDoesNotExist()
        composeRule.onNodeWithTag("epub-reader-status-time-battery").assertDoesNotExist()
        composeRule.onNodeWithTag("epub-reader-status-chapter-title").assertIsDisplayed()
        composeRule.onNodeWithText("Chapter Two").assertIsDisplayed()
        val height = composeRule.onNodeWithTag("epub-chapter-only-footer-root")
            .fetchSemanticsNode().boundsInRoot.height
        assertEquals(with(composeRule.density) { 30.dp.toPx() }, height, 1f)
    }

    @Test
    fun wideTabletFooterPlacesAllEnabledItemsOnOneHorizontalRow() {
        val status = epubReaderProgressStatus(
            chapterIndex = 2,
            chapterCount = 10,
            pageIndex = 3,
            pageCount = 12,
            completionPercent = 22.689f,
            overallPositionNumber = 28,
            overallPositionCount = 120,
            chapterTitle = "Chapter Three"
        )
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(1280.dp).testTag("epub-wide-footer-root")) {
                    EpubReaderProgressFooter(
                        status = status,
                        theme = EpubReaderTheme.Sepia,
                        modifier = Modifier.fillMaxWidth(),
                        showTimeAndBattery = true,
                        showChapterTitle = true,
                        showPageProgress = true
                    )
                }
            }
        }

        val page = composeRule.onNodeWithTag("epub-reader-status-page-progress")
            .fetchSemanticsNode().boundsInRoot
        val time = composeRule.onNodeWithTag("epub-reader-status-time-battery")
            .fetchSemanticsNode().boundsInRoot
        val chapter = composeRule.onNodeWithTag("epub-reader-status-chapter-title")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(page.top < time.bottom && time.top < page.bottom)
        assertTrue(time.top < chapter.bottom && chapter.top < time.bottom)
        assertTrue(page.right < time.left)
        assertTrue(time.right < chapter.left)
    }

    @Test
    fun footerKeepsThePageSummaryWhenSecondaryItemsAreDisabled() {
        val status = epubReaderProgressStatus(
            chapterIndex = 0,
            chapterCount = 3,
            pageIndex = 0,
            pageCount = 5
        )
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(320.dp)) {
                    EpubReaderProgressFooter(
                        status = status,
                        theme = EpubReaderTheme.Sepia,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        composeRule.onNodeWithTag("epub-reader-status-page-progress").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-status-time-battery").assertDoesNotExist()
        composeRule.onNodeWithTag("epub-reader-status-chapter-title").assertDoesNotExist()
    }
}
