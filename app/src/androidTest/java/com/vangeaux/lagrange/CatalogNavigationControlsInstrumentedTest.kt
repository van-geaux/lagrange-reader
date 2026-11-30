package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CatalogNavigationControlsInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun flatCatalogLinksOpenFeedsAndBreadcrumbBackReturnsToParent() {
        val library = CatalogNavigationEntry("libraries", "Libraries", "libraries-target")
        val lightNovel = CatalogNavigationEntry("light-novel", "Light Novel", "light-novel-target")
        val path = mutableStateOf(emptyList<CatalogNavigationTarget>())
        val entries = mutableStateOf(listOf(library))

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                Column(Modifier.fillMaxSize()) {
                    CatalogPathBreadcrumb(
                        activePath = path.value,
                        onNavigate = { path.value = it },
                        onNavigateBack = { path.value = path.value.dropLast(1) }
                    )
                    CatalogNavigationLinks(
                        entries = entries.value,
                        activePath = path.value,
                        onNavigate = { newPath ->
                            path.value = newPath
                            entries.value = if (newPath.lastOrNull()?.targetId == library.targetId) {
                                listOf(lightNovel)
                            } else {
                                listOf(library)
                            }
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithText("Root").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog-feed-back").assertDoesNotExist()
        composeRule.onNodeWithTag("catalog-navigation-link-libraries").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(CatalogNavigationTarget(library.targetId, library.title)), path.value)
        }
        composeRule.onNodeWithText("Root").assertIsDisplayed()
        composeRule.onNodeWithText("Libraries").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog-feed-back").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog-navigation-link-light-novel").performClick()
        composeRule.runOnIdle {
            assertEquals(
                listOf(
                    CatalogNavigationTarget(library.targetId, library.title),
                    CatalogNavigationTarget(lightNovel.targetId, lightNovel.title)
                ),
                path.value
            )
        }
        composeRule.onNodeWithText("Light Novel").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog-feed-back").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(CatalogNavigationTarget(library.targetId, library.title)), path.value)
        }
        composeRule.onNodeWithTag("catalog-navigation-link-light-novel").performClick()
        composeRule.runOnIdle {
            assertEquals(2, path.value.size)
        }
        composeRule.onNodeWithTag("catalog-breadcrumb-1").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(CatalogNavigationTarget(library.targetId, library.title)), path.value)
        }
        composeRule.onNodeWithTag("catalog-breadcrumb-root").performClick()
        composeRule.runOnIdle { assertEquals(emptyList<CatalogNavigationTarget>(), path.value) }
    }
}
