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
    fun unopenedLibraryLoadsAndRotatesWithoutSelectingIt() {
        val library = LibrarySummary("fiction", "Fiction")
        val books = (1..2).map { BookSummary(library.id, "$it", null, "Book $it") }
        val image = Bitmap.createBitmap(24, 36, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
        image.recycle()
        val requests = mutableListOf<String>()
        val cache = HomeBannerCache()
        val refresh = androidx.compose.runtime.mutableStateOf(false)
        val session = androidx.compose.runtime.mutableStateOf(HomeLibraryArtworkSession())
        compose.setContent {
            BookOrbitTheme {
                HomeLibraryShelf(
                    state = BrowserState("https://books.example.test", libraries = listOf(library),
                        selectedLibraryId = "other", books = emptyList()),
                    cachedCoverLoader = { null },
                    onSelect = { error("Library should not be selected") },
                    artworkBooksLoader = { id, online ->
                        check(id == library.id)
                        if (online) books else emptyList()
                    },
                    artworkCoverLoader = { book -> requests.add(book.id); bytes },
                    bannerCache = cache,
                    allowWarmNetwork = refresh.value,
                    artworkSession = session.value
                )
            }
        }
        compose.waitUntil(5_000) { requests.size == 1 }
        compose.waitForIdle()
        compose.onNodeWithTag("home-library-cover-fiction", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { session.value = HomeLibraryArtworkSession() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1, requests.size) }
        compose.runOnIdle {
            refresh.value = true
            session.value = HomeLibraryArtworkSession()
        }
        compose.waitUntil(5_000) { requests.size == 2 }
        compose.runOnIdle { assertEquals(setOf("1", "2"), requests.toSet()) }
    }

    @Test
    fun reducedMotionOrColourEinkUsesPlaceholderUntilBothAreDisabled() {
        val library = LibrarySummary("fiction", "Fiction")
        val reduceMotion = androidx.compose.runtime.mutableStateOf(true)
        val colorEink = androidx.compose.runtime.mutableStateOf(false)
        val image = Bitmap.createBitmap(24, 36, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
        image.recycle()
        var coverRequests = 0
        var selectedLibrary: String? = null
        compose.setContent {
            BookOrbitTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalReduceMotion provides reduceMotion.value,
                    LocalColorEinkTheme provides colorEink.value
                ) {
                    HomeLibraryShelf(
                        state = BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(library),
                            selectedLibraryId = library.id,
                            books = listOf(BookSummary(library.id, "a", null, "Cover"))
                        ),
                        cachedCoverLoader = { coverRequests++; bytes },
                        onSelect = { selectedLibrary = it },
                        artworkBooksLoader = { _, _ -> error("Cached artwork should resolve without loading books") },
                        artworkCoverLoader = { error("Cached artwork should not require a cover request") }
                    )
                }
            }
        }
        compose.onNodeWithTag("home-library-art-fiction", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home-library-cover-fiction", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("home-library-fiction").performClick()
        compose.runOnIdle { assertEquals("fiction", selectedLibrary) }
        compose.runOnIdle {
            reduceMotion.value = false
            colorEink.value = true
        }
        compose.onNodeWithTag("home-library-art-fiction", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home-library-cover-fiction", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle {
            colorEink.value = false
        }
        compose.waitUntil(5_000) { coverRequests > 0 }
        compose.runOnIdle { assertEquals(1, coverRequests) }
        compose.onNodeWithTag("home-library-cover-fiction", useUnmergedTree = true).assertIsDisplayed()
    }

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
                        books = emptyList(),
                        isOfflineSnapshot = true
                    ),
                    cachedCoverLoader = { null },
                    onSelect = {},
                    artworkBooksLoader = { _, online -> check(!online); emptyList() },
                    artworkCoverLoader = { error("Must not fetch a cover offline") }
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
