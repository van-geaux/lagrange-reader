package com.vangeaux.lagrange

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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
                EpubReaderProgressFooter(
                    status = status,
                    theme = EpubReaderTheme.Sepia
                )
            }
        }

        composeRule
            .onNodeWithText("23% · Page 28/120 · Chapter 3/10")
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(
                "Book completion 23 percent; page 28 of 120; chapter 3 of 10"
            )
            .assertIsDisplayed()
        composeRule
            .onNodeWithText("Chapter Three")
            .assertIsDisplayed()
    }
}
