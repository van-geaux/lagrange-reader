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
    fun directoryShowsBreadcrumbScopedFoldersAndBackRow() {
        val root = CatalogNavigationTarget("root", "Root")
        val libraries = CatalogNavigationEntry("libraries", "Libraries", "libraries-target")
        val recent = CatalogNavigationEntry("recent", "Recent", "recent-target")
        val lightNovel = CatalogNavigationEntry("light-novel", "Light Novel", "light-novel-target")
        val path = mutableStateOf(emptyList<CatalogNavigationTarget>())
        val children = mapOf(libraries.targetId to listOf(lightNovel))

        composeRule.setContent {
            BookOrbitTheme {
                CatalogDirectoryTree(
                    root = root,
                    rootEntries = listOf(libraries, recent),
                    entriesByTargetId = children,
                    activePath = path.value,
                    onNavigate = { path.value = it },
                    onNavigateBack = { path.value = path.value.dropLast(1) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-root").assertIsDisplayed()
        composeRule.onNodeWithText("Root").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog-feed-back").assertDoesNotExist()

        composeRule.onNodeWithTag("opds-catalog-node-libraries").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(CatalogNavigationTarget(libraries.targetId, libraries.title)), path.value)
        }
        composeRule.onNodeWithText("Libraries").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-node-light-novel").assertIsDisplayed()
        composeRule.onNodeWithText("Recent").assertDoesNotExist()
        composeRule.onNodeWithTag("catalog-feed-back").assertIsDisplayed()
        val backTop = composeRule.onNodeWithTag("catalog-feed-back").fetchSemanticsNode().boundsInRoot.top
        val firstFolderTop = composeRule.onNodeWithTag("opds-catalog-node-light-novel")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("Back row must precede the first folder", backTop < firstFolderTop)

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-root").performClick()
        composeRule.runOnIdle { assertTrue(path.value.isEmpty()) }
        composeRule.onNodeWithTag("opds-catalog-node-recent").assertIsDisplayed()

        composeRule.onNodeWithTag("opds-catalog-node-libraries").performClick()
        composeRule.onNodeWithTag("catalog-feed-back").performClick()
        composeRule.runOnIdle {
            assertEquals(emptyList<CatalogNavigationTarget>(), path.value)
        }

        composeRule.onNodeWithTag("opds-catalog-directory-toggle").performClick()
        composeRule.onNodeWithTag("opds-catalog-node-libraries").assertDoesNotExist()
        composeRule.onNodeWithTag("opds-catalog-breadcrumb-root").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").performClick()
        composeRule.onNodeWithTag("opds-catalog-node-libraries").assertIsDisplayed()
    }

    @Test
    fun directoryShowsRootBreadcrumbAndEmptyStateWhenFeedHasNoFolders() {
        composeRule.setContent {
            BookOrbitTheme {
                CatalogDirectoryTree(
                    root = CatalogNavigationTarget("root", "Root"),
                    rootEntries = emptyList(),
                    entriesByTargetId = emptyMap(),
                    activePath = emptyList(),
                    onNavigate = {},
                    onNavigateBack = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-root").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-empty").assertIsDisplayed()
    }

    @Test
    fun directoryUsesAtMostHalfItsHostHeightAndScrollsInternally() {
        val root = CatalogNavigationTarget("root", "Root")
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
                        onNavigateBack = {},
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
