package com.vangeaux.lagrange

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeLibraryArtworkInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun fallbackArtworkFillsTileWithoutACachedCover() {
        val library = LibrarySummary("fiction", "Fiction")
        compose.setContent {
            BookOrbitTheme {
                HomeLibraryShelf(
                    state = BrowserState(
                        serverUrl = "https://books.example.test",
                        libraries = listOf(library),
                        selectedLibraryId = library.id,
                        books = emptyList()
                    ),
                    cachedCoverLoader = { null },
                    onSelect = {}
                )
            }
        }
        val tile = compose.onNodeWithTag("home-library-fiction").assertIsDisplayed()
        val art = compose.onNodeWithTag("home-library-art-fiction", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(tile.fetchSemanticsNode().boundsInRoot, art.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithTag("home-library-cover-fiction", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun cachedCoverFillsTileAndTileStillSelectsTheLibrary() {
        val library = LibrarySummary("fiction", "Speculative Fiction and Other Worlds")
        val book = BookSummary(library.id, "a", null, "Test cover")
        val image = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888)
        image.eraseColor(android.graphics.Color.CYAN)
        val bytes = ByteArrayOutputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
        image.recycle()
        var selected: String? = null
        compose.setContent {
            BookOrbitTheme {
                HomeLibraryShelf(
                    state = BrowserState(
                        serverUrl = "https://books.example.test",
                        libraries = listOf(library),
                        selectedLibraryId = library.id,
                        books = listOf(book)
                    ),
                    cachedCoverLoader = { if (it.id == book.id) bytes else null },
                    onSelect = { selected = it }
                )
            }
        }
        val tile = compose.onNodeWithTag("home-library-fiction").assertIsDisplayed()
        val cover = compose.onNodeWithTag("home-library-cover-fiction", useUnmergedTree = true)
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag("home-library-cover-fiction"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(tile.fetchSemanticsNode().boundsInRoot, cover.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText(library.name).assertIsDisplayed()
        tile.performClick()
        compose.runOnIdle { assertEquals(library.id, selected) }
    }
}
