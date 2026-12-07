package com.vangeaux.lagrange

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PublisherScriptBlockedNoticeInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun noticeIsVisibleAndDontShowAgainIsActionable() {
        var dismissed = false
        var dontShowAgain = false

        composeRule.setContent {
            EpubReaderMaterialTheme(EpubReaderTheme.Dark) {
                PublisherScriptBlockedNotice(
                    onDismiss = { dismissed = true },
                    onDontShowAgain = { dontShowAgain = true }
                )
            }
        }

        composeRule.onNodeWithTag("publisher-scripts-blocked-notice").assertIsDisplayed()
        composeRule.onNodeWithText("Publisher scripts blocked").assertIsDisplayed()
        composeRule.onNodeWithText("Don't show again").performClick()

        assertTrue(dontShowAgain)
        assertTrue(!dismissed)
    }
}
