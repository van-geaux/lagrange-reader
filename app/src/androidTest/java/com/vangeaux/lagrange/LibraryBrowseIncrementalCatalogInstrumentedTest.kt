package com.vangeaux.lagrange

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class LibraryBrowseIncrementalCatalogInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun incompleteCatalogShowsNoticeAndKeepsLoadMoreAction() {
        val loadMoreCalls = AtomicInteger()
        val state = BrowserState(
            serverUrl = "https://example.test",
            libraries = emptyList(),
            selectedLibraryId = null,
            books = emptyList(),
            booksTotal = 25,
            isCatalogComplete = false,
            isCatalogSyncing = false
        )

        composeRule.setContent {
            BookOrbitTheme {
                LibraryBrowseScreen(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    onLoadMoreLibraryBooks = { loadMoreCalls.incrementAndGet() },
                    onNavigateCatalogFeed = {},
                    onNavigateCatalogBack = {},
                    libraryCatalogNavigationAvailable = false,
                    coverLoader = { null },
                    onBookSelected = {},
                    onSeriesSelected = {},
                    onDeleteLocalCopy = {},
                    onMarkAsRead = {},
                    onMarkAsUnread = {},
                    appPreferences = AppPreferences(),
                    onAppPreferencesChange = {},
                    browseLibraryName = "Library",
                    onDownloadLibrary = null,
                    downloadLibraryEnabled = false,
                    onDeleteLibraryLocalCopies = null,
                    deleteLibraryLocalCopiesEnabled = false
                )
            }
        }

        composeRule.onNodeWithText(
            "More books are available. Load more to continue syncing this library."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Load more").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(1, loadMoreCalls.get()) }
    }
}
