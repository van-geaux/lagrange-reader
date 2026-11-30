package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CatalogDirectoryTreeInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun directoryCanCollapseAndNavigateBetweenRootAndNestedFeeds() {
        val root = CatalogNavigationTarget("root", "OPDS catalog")
        val allBooks = CatalogNavigationEntry("all", "All books", "all-target")
        val recent = CatalogNavigationEntry("recent", "Recent books", "recent-target")
        val fiction = CatalogNavigationEntry("fiction", "Fiction", "fiction-target")
        val selectedPath = mutableStateOf(emptyList<CatalogNavigationTarget>())

        composeRule.setContent {
            BookOrbitTheme {
                CatalogDirectoryTree(
                    root = root,
                    rootEntries = listOf(allBooks, recent),
                    entriesByTargetId = mapOf(allBooks.targetId to listOf(fiction)),
                    activePath = selectedPath.value,
                    onNavigate = { selectedPath.value = it },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.onNodeWithTag("opds-catalog-directory-toggle").assertIsDisplayed()
        composeRule.onNodeWithText("All books").assertIsDisplayed()
        composeRule.onNodeWithText("Fiction").assertDoesNotExist()

        composeRule.onNodeWithText("All books").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(CatalogNavigationTarget(allBooks.targetId, allBooks.title)), selectedPath.value)
        }
        composeRule.onNodeWithText("Fiction").assertIsDisplayed()
        composeRule.onNodeWithText("Fiction").performClick()
        composeRule.runOnIdle {
            assertEquals(
                listOf(
                    CatalogNavigationTarget(allBooks.targetId, allBooks.title),
                    CatalogNavigationTarget(fiction.targetId, fiction.title)
                ),
                selectedPath.value
            )
        }

        composeRule.onNodeWithTag("opds-catalog-node-root").performClick()
        composeRule.runOnIdle { assertTrue(selectedPath.value.isEmpty()) }
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").performClick()
        composeRule.onNodeWithText("All books").assertDoesNotExist()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").performClick()
        composeRule.onNodeWithText("All books").assertIsDisplayed()
    }

    @Test
    fun directoryUsesAtMostHalfItsHostHeightAndScrollsInternally() {
        val root = CatalogNavigationTarget("root", "OPDS catalog")
        val entries = (1..30).map { index ->
            CatalogNavigationEntry("feed-$index", "Feed $index", "target-$index")
        }

        composeRule.setContent {
            BookOrbitTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(600.dp)
                        .testTag("opds-directory-host")
                ) {
                    CatalogDirectoryTree(
                        root = root,
                        rootEntries = entries,
                        entriesByTargetId = emptyMap(),
                        activePath = emptyList(),
                        onNavigate = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val hostHeight = composeRule.onNodeWithTag("opds-directory-host")
            .fetchSemanticsNode().boundsInRoot.height
        val directoryHeight = composeRule.onNodeWithTag("opds-catalog-directory")
            .fetchSemanticsNode().boundsInRoot.height
        assertTrue("directory exceeds half its viewport", directoryHeight <= hostHeight / 2f + 1f)

        composeRule.onNodeWithText("Feed 30").performScrollTo().assertIsDisplayed()
    }
}
