package com.vangeaux.lagrange

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import android.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso.pressBack
import com.vangeaux.lagrange.core.HomeShelfModule
import com.vangeaux.lagrange.core.ProviderFeatureAvailability
import com.vangeaux.lagrange.core.SeriesCatalogModule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class BookOrbitAppInstrumentedTest {
    @Test
    fun libraryHeadingKeepsActionsInOverflowAndUsesAvailableWidth() {
        val layoutWidth = mutableStateOf(300.dp)
        val fontScale = mutableStateOf(1f)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale.value)) {
                MaterialTheme {
                    Box(Modifier.requiredWidth(layoutWidth.value)) {
                        LibraryBrowseHeadingRow(
                            libraryName = "Main Library",
                            filterActive = false,
                            onFilterClick = {},
                            onSortClick = {},
                            onDownloadLibrary = {},
                            downloadLibraryEnabled = true,
                            showSeriesCollapse = true,
                            seriesCollapsed = false,
                            onToggleSeriesCollapse = {},
                            onDeleteLibraryLocalCopies = {},
                            deleteLibraryLocalCopiesEnabled = true
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_browse_heading").assertIsDisplayed()
        composeRule.onNodeWithTag("library-filter").assertIsDisplayed()
        composeRule.onNodeWithTag("library-sort").assertIsDisplayed()
        composeRule.onAllNodesWithTag("library-filter-icon", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithTag("library-sort-icon", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("Filter").assertCountEquals(0)
        composeRule.onAllNodesWithText("Sort").assertCountEquals(0)
        composeRule.onAllNodesWithTag("download-library").assertCountEquals(0)
        val filterBounds = composeRule.onNodeWithTag("library-filter").fetchSemanticsNode().boundsInRoot
        val sortBounds = composeRule.onNodeWithTag("library-sort").fetchSemanticsNode().boundsInRoot
        val overflowBounds = composeRule.onNodeWithTag("library-browse-overflow").fetchSemanticsNode().boundsInRoot
        assertTrue(filterBounds.right <= sortBounds.left)
        assertTrue(sortBounds.right <= overflowBounds.left)
        composeRule.onNodeWithTag("library-browse-overflow").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("library-filter").assertIsDisplayed()
        composeRule.onNodeWithTag("library-sort").assertIsDisplayed()
        composeRule.onNodeWithTag("download-library").assertIsDisplayed()
        composeRule.onNodeWithTag("library-collapse-series").assertIsDisplayed()
        composeRule.onNodeWithTag("delete-library-local-copies").assertIsDisplayed()
        val menuContainerNode = composeRule.onNodeWithTag("library-browse-overflow-menu")
            .assertIsDisplayed().fetchSemanticsNode()
        val triggerNode = composeRule.onNodeWithTag("library-browse-overflow").fetchSemanticsNode()
        val menuPosition = menuContainerNode.layoutInfo.coordinates.positionOnScreen()
        val triggerPosition = triggerNode.layoutInfo.coordinates.positionOnScreen()
        val menuHeight = menuContainerNode.layoutInfo.coordinates.size.height
        val triggerHeight = triggerNode.layoutInfo.coordinates.size.height
        val horizontalTolerance = with(composeRule.density) { 8.dp.toPx() }
        val verticalTolerance = with(composeRule.density) { 16.dp.toPx() }
        val horizontalOffset = menuPosition.x - triggerPosition.x
        assertTrue(
            "Overflow menu is not horizontally anchored to its trigger",
            horizontalOffset >= -horizontalTolerance && horizontalOffset <= horizontalTolerance
        )
        val menuBottom = menuPosition.y + menuHeight
        val triggerBottom = triggerPosition.y + triggerHeight
        val verticalGap = when {
            menuPosition.y >= triggerBottom -> menuPosition.y - triggerBottom
            triggerPosition.y >= menuBottom -> triggerPosition.y - menuBottom
            else -> maxOf(menuPosition.y, triggerPosition.y) - minOf(menuBottom, triggerBottom)
        }
        assertTrue(
            "Overflow menu is not vertically anchored to its trigger",
            verticalGap >= -verticalTolerance && verticalGap <= verticalTolerance
        )
        composeRule.onNodeWithTag("download-library").performClick()
        composeRule.onAllNodesWithTag("download-library").assertCountEquals(0)

        val initialHeadingWidth = composeRule.onNodeWithTag("library_browse_heading")
            .fetchSemanticsNode().boundsInRoot.width
        composeRule.runOnIdle { layoutWidth.value = 350.dp }
        composeRule.waitForIdle()
        val expandedHeadingWidth = composeRule.onNodeWithTag("library_browse_heading")
            .fetchSemanticsNode().boundsInRoot.width
        assertTrue(expandedHeadingWidth > initialHeadingWidth)
        composeRule.onNodeWithTag("library-browse-overflow").assertIsDisplayed()
        composeRule.onNodeWithTag("library-browse-overflow").performClick()
        composeRule.onNodeWithTag("download-library").assertIsDisplayed()
        composeRule.onNodeWithTag("library-collapse-series").assertIsDisplayed()
        composeRule.onNodeWithTag("delete-library-local-copies").assertIsDisplayed()
        composeRule.onNodeWithTag("download-library").performClick()

        composeRule.runOnIdle {
            layoutWidth.value = 480.dp
            fontScale.value = 1.4f
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("library-filter-icon", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithTag("library-sort-icon", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("Filter").assertCountEquals(0)
        composeRule.onAllNodesWithText("Sort").assertCountEquals(0)

        composeRule.runOnIdle {
            layoutWidth.value = 600.dp
            fontScale.value = 1f
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Filter").assertIsDisplayed()
        composeRule.onNodeWithText("Sort").assertIsDisplayed()
        composeRule.onAllNodesWithTag("library-filter-icon", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("library-sort-icon", useUnmergedTree = true).assertCountEquals(0)
        val wideFilterBounds = composeRule.onNodeWithTag("library-filter").fetchSemanticsNode().boundsInRoot
        val wideSortBounds = composeRule.onNodeWithTag("library-sort").fetchSemanticsNode().boundsInRoot
        val wideOverflowBounds = composeRule.onNodeWithTag("library-browse-overflow").fetchSemanticsNode().boundsInRoot
        assertTrue(wideFilterBounds.right <= wideSortBounds.left)
        assertTrue(wideSortBounds.right <= wideOverflowBounds.left)
    }

    @Test
    fun libraryCountMovesBesideTabsWhenWideAndStaysBelowWhenNarrow() {
        val layoutWidth = mutableStateOf(360.dp)
        val fontScale = mutableStateOf(1f)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale.value)) {
                BookOrbitTheme {
                    Box(Modifier.requiredWidth(layoutWidth.value)) {
                        LibraryTabsAndCountRow(
                            selected = LibraryTab.BROWSE,
                            bookCount = 5418,
                            seriesCount = 838,
                            onSelected = {}
                        )
                    }
                }
            }
        }

        val narrowTabBounds = composeRule.onNodeWithTag("library_tabs").fetchSemanticsNode().boundsInRoot
        val narrowCountBounds = composeRule.onNodeWithTag("library_tab_count").fetchSemanticsNode().boundsInRoot
        assertTrue(narrowCountBounds.top >= narrowTabBounds.bottom)

        composeRule.runOnIdle { layoutWidth.value = 480.dp }
        composeRule.waitForIdle()
        val breakpointTabBounds = composeRule.onNodeWithTag("library_tabs").fetchSemanticsNode().boundsInRoot
        val breakpointCountBounds = composeRule.onNodeWithTag("library_tab_count").fetchSemanticsNode().boundsInRoot
        val breakpointBrowseBounds = composeRule.onNodeWithTag("library_tab_browse").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Count overlaps the Browse tab at the former breakpoint",
            breakpointCountBounds.top >= breakpointTabBounds.bottom || breakpointCountBounds.left >= breakpointBrowseBounds.right
        )

        composeRule.runOnIdle { layoutWidth.value = 600.dp }
        composeRule.waitForIdle()
        val wideTabBounds = composeRule.onNodeWithTag("library_tabs").fetchSemanticsNode().boundsInRoot
        val wideCountBounds = composeRule.onNodeWithTag("library_tab_count").fetchSemanticsNode().boundsInRoot
        assertTrue(wideCountBounds.top < wideTabBounds.bottom)
        assertTrue(wideCountBounds.center.y in wideTabBounds.top..wideTabBounds.bottom)
        assertTrue(
            "Wide count right edge is not aligned with the tab row",
            wideTabBounds.right - wideCountBounds.right <= with(composeRule.density) { 20.dp.toPx() }
        )
        val wideBrowseBounds = composeRule.onNodeWithTag("library_tab_browse").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Count overlaps the Browse tab at wide width",
            wideCountBounds.top >= wideTabBounds.bottom || wideCountBounds.left >= wideBrowseBounds.right
        )

        composeRule.runOnIdle { fontScale.value = 2f }
        composeRule.waitForIdle()
        val largeFontTabBounds = composeRule.onNodeWithTag("library_tabs").fetchSemanticsNode().boundsInRoot
        val largeFontCountBounds = composeRule.onNodeWithTag("library_tab_count").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Count stayed inline and crowds the tabs at large font scale",
            largeFontCountBounds.top >= largeFontTabBounds.bottom
        )
    }

    @Test
    fun libraryBrowseHeadingSitsCloseToTheCountRow() {
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.requiredWidth(360.dp)) {
                    Column {
                        LibraryTabsAndCountRow(
                            selected = LibraryTab.BROWSE,
                            bookCount = 5418,
                            seriesCount = 838,
                            onSelected = {}
                        )
                        LibraryBooksToolbar(
                            selectedBooks = emptyList(),
                            onMarkAsRead = null,
                            onMarkAsUnread = null,
                            onDeleteLocalCopies = null,
                            onClearSelection = {},
                            bookCount = 5418,
                            seriesCount = 838,
                            filter = null,
                            onFilterClick = {},
                            onSortClick = {},
                            showSeriesCollapse = false,
                            seriesCollapsed = false,
                            browseLibraryName = "Main",
                            onDownloadLibrary = {},
                            downloadLibraryEnabled = true,
                            onDeleteLibraryLocalCopies = null,
                            deleteLibraryLocalCopiesEnabled = true,
                            onToggleSeriesCollapse = {}
                        )
                    }
                }
            }
        }

        val countBounds = composeRule.onNodeWithTag("library_tab_count").fetchSemanticsNode().boundsInRoot
        val headingBounds = composeRule.onNodeWithTag("library_browse_heading").fetchSemanticsNode().boundsInRoot
        val gap = headingBounds.top - countBounds.bottom
        assertTrue(
            "Count-to-Browse-heading gap was ${with(composeRule.density) { gap.toDp() }}",
            gap <= with(composeRule.density) { 21.dp.toPx() }
        )
    }

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun forgetLastLocalBooksShelf() {
        // The shelf cache lives for the whole process, and several tests use the same account.
        localBooksShelfCache.clear()
    }

    @Test
    fun searchShowsRecentHistoryOnlyForBlankQueryAndSupportsActions() {
        val query = mutableStateOf("")
        val searches = mutableStateOf(listOf("Dune", "Foundation"))
        val selected = mutableStateOf<String?>(null)
        val submitted = mutableStateOf<String?>(null)
        composeRule.setContent {
            BookOrbitTheme {
                SearchLayerContent(
                    query = query.value,
                    onQueryChange = { query.value = it },
                    recentSearches = searches.value,
                    onRecentSearchSelected = {
                        selected.value = it
                        submitted.value = it
                        query.value = it
                    },
                    onSearchSubmitted = { submitted.value = it },
                    onRecentSearchRemoved = { searches.value = removeRecentSearch(searches.value, it) },
                    onClearRecentSearches = { searches.value = emptyList() },
                    books = emptyList(),
                    isSearching = false,
                    state = BrowserState(
                        serverUrl = "https://books.example.test",
                        libraries = emptyList(),
                        selectedLibraryId = null,
                        books = emptyList()
                    ),
                    modifier = Modifier.fillMaxSize(),
                    coverLoader = { null },
                    onBookSelected = {},
                    onDownload = {},
                    onCancelDownload = {},
                    onDeleteLocalCopy = {},
                    onMarkAsRead = {},
                    onMarkAsUnread = {},
                    onMarkAsStatus = null
                )
            }
        }
        composeRule.onNodeWithText("Recent searches").assertIsDisplayed()
        composeRule.onNodeWithText("Dune").assertIsDisplayed()
        composeRule.onNodeWithText("Foundation").assertIsDisplayed()
        composeRule.onNodeWithTag("remove-recent-search-Dune").performClick()
        composeRule.onAllNodesWithText("Dune").assertCountEquals(0)
        composeRule.onNodeWithText("Foundation").assertIsDisplayed()
        composeRule.onNodeWithText("Foundation").performClick()
        assertEquals("Foundation", selected.value)
        composeRule.onNodeWithText("Search results").assertIsDisplayed()
        composeRule.onAllNodesWithText("Recent searches").assertCountEquals(0)

        composeRule.runOnIdle {
            query.value = ""
            searches.value = listOf("Foundation")
        }
        composeRule.onNodeWithTag("clear-recent-searches").performClick()
        composeRule.onAllNodesWithText("Recent searches").assertCountEquals(0)
        composeRule.onNodeWithText("Search across all accessible books.").assertIsDisplayed()
        composeRule.onNodeWithTag("catalog-search-field").performTextInput("Earthsea")
        composeRule.onNodeWithTag("catalog-search-field").performImeAction()
        assertEquals("Earthsea", submitted.value)
    }

    private fun openMyPage() {
        composeRule.onNodeWithTag("browser_navigation_my").performClick()
        composeRule.mainClock.advanceTimeBy(250)
        composeRule.onNodeWithTag("my-page").assertIsDisplayed()
    }

    private fun scrollMyPageTo(testTag: String) {
        composeRule.onNodeWithTag("my-page")
            .performScrollToNode(hasTestTag(testTag))
    }

    private fun clickMyPageItem(testTag: String) {
        scrollMyPageTo(testTag)
        composeRule.onNodeWithTag(testTag).performClick()
    }

    private fun setBookDetailsContent(
        book: BookSummary,
        cachedDetailLoader: suspend (BookSummary) -> BookDetailInfo?,
        detailLoader: suspend (BookSummary) -> BookDetailInfo?,
        activeDownloadProgress: Float? = null,
        localReadingHistoryLoader: suspend (BookSummary) -> List<LocalReadingSessionEvent> = { emptyList() }
    ) {
        composeRule.setContent {
            BookOrbitTheme {
                BookDetails(
                    book = book,
                    openSessionHistory = false,
                    state = BrowserState(
                        serverUrl = "https://books.example.test",
                        libraries = listOf(LibrarySummary("library", "Library")),
                        selectedLibraryId = "library",
                        books = listOf(book),
                        downloadingFileIds = if (activeDownloadProgress != null) {
                            setOfNotNull(book.fileId)
                        } else {
                            emptySet()
                        },
                        downloadProgressByFileId = if (activeDownloadProgress != null) {
                            book.fileId?.let { mapOf(it to activeDownloadProgress) }.orEmpty()
                        } else {
                            emptyMap()
                        }
                    ),
                    modifier = Modifier.fillMaxSize(),
                    coverLoader = { null },
                    detailLoader = detailLoader,
                    cachedDetailLoader = cachedDetailLoader,
                    epubImageLibrarySourceLoader = { _, _ -> EpubImageLibrarySourceResult.Unavailable("") },
                    onDownloadForEpubImageLibrary = { _, _ -> },
                    appPreferences = AppPreferences(),
                    sessionHistoryLoader = { emptyList() },
                    onSessionHistoryEntryClick = { _, _ -> },
                    onClearSessionHistory = {},
                    serverReadingSessionsLoader = { BookReadingSessionsResult() },
                    localReadingSessionHistoryLoader = localReadingHistoryLoader,
                    serverReadingAttemptsLoader = { ReadingAttemptsResult() },
                    onBookUserRatingChange = { _, _ -> null },
                    seriesDetailLoader = { null },
                    onRead = {},
                    onPreview = {},
                    onDownload = {},
                    onCancelDownload = {},
                    onDeleteLocalCopy = {},
                    onMarkAsStatus = null,
                    onSeriesSelected = {},
                    onAuthorSelected = {},
                    onBookSelected = {},
                    onGenreSelected = {}
                )
            }
        }
    }

    @Test
    fun homeTitleAndReadingKickerStayCloseTogether() {
        val screenState = BrowserState(
            serverUrl = "https://books.example.test",
            libraries = emptyList(),
            selectedLibraryId = null,
            books = emptyList()
        )
        composeRule.setContent {
            BookOrbitTheme {
                Column(
                    modifier = Modifier.requiredWidth(360.dp).fillMaxHeight()
                ) {
                    BookOrbitTopBar(title = "Home")
                    ReadingHomeScreen(
                        state = screenState,
                        listState = rememberLazyListState(),
                        modifier = Modifier.weight(1f),
                        onRefresh = {},
                        cachedCoverLoader = { null },
                        artworkBooksLoader = { _, _ -> emptyList() },
                        artworkCoverLoader = { null },
                        bannerCache = remember { HomeBannerCache() },
                        onSeeAllLibraries = {},
                        coverLoader = { null },
                        onOpenLibrary = {},
                        onLibraryTileSelected = {},
                        onBookSelected = {},
                        onContinueBook = {},
                        localOnDeckEnabled = false,
                        onHomeSectionSelected = {},
                        onSeriesSelected = {},
                        onDownload = {},
                        onCancelDownload = {},
                        onClearFailedDownload = {},
                        onDeleteLocalCopy = {},
                        onMarkAsRead = {},
                        onMarkAsUnread = {},
                        onMarkAsStatus = null,
                        onRemoveFromCurrentlyReading = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("book_orbit_top_bar_title").assertIsDisplayed()
        composeRule.onNodeWithText("Your reading room").assertIsDisplayed()
        val titleBounds = composeRule.onNodeWithTag("book_orbit_top_bar_title")
            .fetchSemanticsNode().boundsInRoot
        val kickerBounds = composeRule.onNodeWithText("Your reading room")
            .fetchSemanticsNode().boundsInRoot
        val gap = kickerBounds.top - titleBounds.bottom
        assertTrue(
            "Home-title-to-reading-kicker gap was ${with(composeRule.density) { gap.toDp() }}",
            gap <= with(composeRule.density) { 24.dp.toPx() }
        )
    }

    @Test
    fun libraryTitleAndTabsStayCloseTogether() {
        val screen = AppScreen.Browser(
            BrowserState(
                serverUrl = "https://books.example.test",
                libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                selectedLibraryId = "lib-1",
                books = emptyList()
            )
        )
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = screen,
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithTag("library-title-picker").assertIsDisplayed()
        composeRule.onNodeWithTag("library_tabs").assertIsDisplayed()
        val titleBounds = composeRule.onNodeWithTag("library-title-picker")
            .fetchSemanticsNode().boundsInRoot
        val tabsBounds = composeRule.onNodeWithTag("library_tabs")
            .fetchSemanticsNode().boundsInRoot
        val gap = tabsBounds.top - titleBounds.bottom
        assertTrue(
            "Library-title-to-tabs gap was ${with(composeRule.density) { gap.toDp() }}",
            gap <= with(composeRule.density) { 16.dp.toPx() }
        )
    }

    @Test
    fun homeButtonClosesSeeAllLibrariesPickerAndReturnsToHome() {
        val screen = AppScreen.Browser(
            BrowserState(
                serverUrl = "https://books.example.test",
                libraries = (1..5).map { index ->
                    LibrarySummary(id = "lib-$index", name = "Library $index")
                },
                selectedLibraryId = "lib-1",
                books = emptyList()
            )
        )
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = screen,
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("home-libraries-see-all").performClick()
        composeRule.onNodeWithText("Choose a library").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithTag("library_tab_browse").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_navigation_home").performClick()

        composeRule.onNodeWithTag("home-libraries-see-all").assertIsDisplayed()
        composeRule.onAllNodesWithText("Choose a library").assertCountEquals(0)
    }

    @Test
    fun libraryNavigationButtonOpensBrowseAtAFreshRoot() {
        val screen = AppScreen.Browser(
            BrowserState(
                serverUrl = "https://books.example.test",
                libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                selectedLibraryId = "lib-1",
                books = emptyList()
            )
        )
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = screen,
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithTag("library_tab_browse").assertIsSelected()
        composeRule.onNodeWithTag("library_tab_recommended").assertIsDisplayed()
        composeRule.onNodeWithTag("library_tab_recommended").performClick()
        composeRule.onNodeWithTag("library_tab_recommended").assertIsSelected()
        composeRule.onNodeWithTag("browser_navigation_home").performClick()
        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithTag("library_tab_browse").assertIsSelected()
    }

    @Test
    fun topBarShowsLibrarySelectorAlongsideNestedPathBackArrow() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitTopBar(
                    title = "Library",
                    backAction = {},
                    breadcrumb = "Library › test",
                    titleContent = {
                        Text(
                            "Library test",
                            modifier = Modifier.testTag("library-title-picker-test-content")
                        )
                    }
                )
            }
        }

        composeRule.onNodeWithTag("book_orbit_top_bar_back").assertIsDisplayed()
        composeRule.onNodeWithTag("library-title-picker-test-content").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb").assertIsDisplayed()
    }

    @Test
    fun topBarBackArrowReplacesTitleAtTheSameHorizontalPosition() {
        val showBack = mutableStateOf(false)
        val showBreadcrumb = mutableStateOf(false)
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitTopBar(
                    title = "Page title",
                    backAction = if (showBack.value) ({}) else null,
                    breadcrumb = if (showBreadcrumb.value) "Parent › Page title" else null
                )
            }
        }

        val titleWithoutBreadcrumb = composeRule.onNodeWithTag("book_orbit_top_bar_title")
            .fetchSemanticsNode().boundsInRoot
        composeRule.runOnIdle { showBreadcrumb.value = true }
        val titleWithBreadcrumb = composeRule.onNodeWithTag("book_orbit_top_bar_title")
            .fetchSemanticsNode().boundsInRoot
        val breadcrumbWithoutBack = composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .fetchSemanticsNode().boundsInRoot

        assertEquals(titleWithoutBreadcrumb.top, titleWithBreadcrumb.top, 0.5f)
        assertEquals(titleWithBreadcrumb.left, breadcrumbWithoutBack.left, 1f)

        composeRule.runOnIdle { showBack.value = true }
        val breadcrumbWithBack = composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .fetchSemanticsNode().boundsInRoot

        assertEquals(
            titleWithBreadcrumb.left + with(composeRule.density) { 17.dp.toPx() },
            breadcrumbWithBack.left,
            1f
        )
        assertEquals(breadcrumbWithoutBack.top, breadcrumbWithBack.top, 0.5f)
        composeRule.onAllNodesWithTag("book_orbit_top_bar_title").assertCountEquals(0)
        composeRule.onNodeWithTag("book_orbit_top_bar_back").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_back_icon", useUnmergedTree = true)
            .assertWidthIsEqualTo(34.dp)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertIsDisplayed()
            .assertTextEquals("Parent › Page title")
    }

    @Test
    fun openOnDeckSectionUpdatesWhenDelayedPreferenceArrives() {
        val read = BookSummary(
            libraryId = "library",
            id = "read",
            fileId = "read-file",
            title = "Already read",
            seriesId = "series",
            seriesName = "Series",
            seriesIndex = 1.0,
            readStatus = BookReadStatus.READ,
            isRead = true
        )
        val next = BookSummary(
            libraryId = "library",
            id = "next",
            fileId = "next-file",
            title = "Next on deck",
            seriesId = "series",
            seriesName = "Series",
            seriesIndex = 2.0,
            readStatus = BookReadStatus.UNREAD
        )
        val screenState = mutableStateOf(
            BrowserState(
                serverUrl = "https://books.example.test",
                libraries = listOf(LibrarySummary("library", "Library")),
                selectedLibraryId = "library",
                books = listOf(read, next),
                homeShelfPreferences = HomeShelfPreferences(
                    onDeckEnabled = false,
                    source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
                )
            )
        )

        composeRule.setContent {
            BookOrbitTheme {
                HomeSectionScreen(
                    section = HomeSection.ON_DECK,
                    books = screenState.value.books,
                    state = screenState.value,
                    serverWide = true,
                    recentBooksPageLoader = { _, _, _ -> LibraryBooksPage() },
                    modifier = Modifier.fillMaxSize(),
                    coverLoader = { null },
                    onBookSelected = {},
                    onDownload = {},
                    onCancelDownload = {},
                    onClearFailedDownload = {},
                    onDeleteLocalCopy = {},
                    onMarkAsRead = {},
                    onMarkAsUnread = {},
                    onMarkAsStatus = null
                )
            }
        }

        composeRule.onNodeWithText("No on deck books found.").assertIsDisplayed()
        composeRule.runOnIdle {
            screenState.value = screenState.value.copy(
                homeShelfPreferences = HomeShelfPreferences(
                    onDeckEnabled = true,
                    source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
                )
            )
        }

        composeRule.onNodeWithText("Next on deck").assertIsDisplayed()
        composeRule.onAllNodesWithText("No on deck books found.").assertCountEquals(0)

        composeRule.runOnIdle {
            screenState.value = screenState.value.copy(
                homeShelfPreferences = HomeShelfPreferences(
                    onDeckEnabled = false,
                    source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
                )
            )
        }
        composeRule.onNodeWithText("No on deck books found.").assertIsDisplayed()

        composeRule.runOnIdle {
            screenState.value = screenState.value.copy(
                homeShelfPreferences = HomeShelfPreferences(
                    onDeckEnabled = true,
                    source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
                ),
                homeShelves = HomeShelfData(
                    booksBySection = mapOf(HomeSection.ON_DECK to listOf(next))
                )
            )
        }
        composeRule.onNodeWithText("Next on deck").assertIsDisplayed()
        composeRule.onAllNodesWithText("No on deck books found.").assertCountEquals(0)
    }

    @Test
    fun unsynchronizedBookOrbitShelfOffersLocalOnDeckSetting() {
        val preferences = mutableStateOf(AppPreferences())
        composeRule.setContent {
            BookOrbitTheme {
                OptionsScreen(
                    preferences = preferences.value,
                    homeShelfPreferences = HomeShelfPreferences(
                        source = HomeShelfPreferenceSource.LOCAL_FALLBACK
                    ),
                    onPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithText("General").performClick()
        composeRule.onNodeWithTag("options-show-local-on-deck").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(false, preferences.value.showOnDeckWhenShelfSyncDisabled)
        }
    }

    @Test
    fun synchronizedBookOrbitShelfDoesNotOfferLocalOnDeckOverride() {
        composeRule.setContent {
            BookOrbitTheme {
                OptionsScreen(
                    preferences = AppPreferences(),
                    homeShelfPreferences = HomeShelfPreferences(
                        source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
                    ),
                    onPreferencesChange = {}
                )
            }
        }

        composeRule.onNodeWithText("General").performClick()
        composeRule.onAllNodesWithTag("options-show-local-on-deck").assertCountEquals(0)
    }

    @Test
    fun serverSetupRejectsUnsupportedScheme() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.ServerSetup(),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Server URL").performTextInput("httpx://books.example.test")
        composeRule.onNodeWithText("Select connection type").performClick()
        composeRule.onNodeWithText("BookOrbit").performClick()
        composeRule.onNodeWithText("Continue").performClick()

        composeRule.onNodeWithText(invalidServerUrlMessage()).assertIsDisplayed()
    }

    @Test
    fun serverSetupAcceptsExplicitRemoteHttpUrl() {
        val dataSource = InstrumentedFakeDataSource()
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.ServerSetup(),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Server URL").performTextInput("http://books.example.test:8080")
        composeRule.onNodeWithText("Select connection type").performClick()
        composeRule.onNodeWithText("BookOrbit").performClick()
        composeRule.onNodeWithText("Continue").performClick()

        composeRule.waitUntil { dataSource.savedServerUrls == listOf("http://books.example.test:8080") }
    }

    @Test
    fun serverSetupRequiresProviderSelection() {
        val dataSource = InstrumentedFakeDataSource()
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.ServerSetup(),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Server URL").performTextInput("https://books.example.test")
        composeRule.onNodeWithText("Continue").performClick()

        composeRule.onNodeWithText("Select a connection type.").assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(dataSource.savedServerUrls.isEmpty()) }
    }

    @Test
    fun serverSetupProviderSheetShowsAndSelectsProviders() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.ServerSetup(),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Select connection type").performClick()
        composeRule.onNodeWithText("Choose a connection type").assertIsDisplayed()
        composeRule.onAllNodesWithText("Local-only progress").assertCountEquals(3)
        val sheetBoundsBeforeReverseSwipe = composeRule
            .onNodeWithTag("connection-type-options-sheet")
            .fetchSemanticsNode()
            .boundsInRoot
        composeRule.onNodeWithTag("connection-type-options-list")
            .performScrollToNode(hasText("WebDAV"))
        composeRule.onNodeWithText("WebDAV").assertIsDisplayed()
        composeRule.onNodeWithTag("connection-type-options-list")
            .performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("BookOrbit").assertIsDisplayed()
        val sheetBoundsAfterReverseSwipe = composeRule
            .onNodeWithTag("connection-type-options-sheet")
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals(
            "Reverse list swipe must not move the bottom sheet",
            sheetBoundsBeforeReverseSwipe.top,
            sheetBoundsAfterReverseSwipe.top
        )
        val chooserWidth = composeRule
            .onNodeWithTag("server-setup-provider-option-$PROVIDER_KOMGA")
            .fetchSemanticsNode()
            .boundsInRoot
            .width
        val rootWidth = composeRule
            .onNode(isRoot())
            .fetchSemanticsNode()
            .boundsInRoot
            .width
        assertTrue("Provider options should not span the full sheet width", chooserWidth < rootWidth * 0.9f)
        composeRule.onNodeWithText("Komga").performClick()
        composeRule.onNodeWithText("Komga").assertIsDisplayed()
    }

    @Test
    fun serverSetupCancelReturnsToExistingProvider() {
        var cancelled = false
        composeRule.setContent {
            BookOrbitTheme {
                ServerSetupScreen(
                    initialServerUrl = "",
                    initialServerName = "",
                    initialProviderId = "",
                    configuredServerProfiles = emptyList(),
                    message = null,
                    onSwitchServer = {},
                    onContinue = { _, _, _, _ -> },
                    onAddLibrarySource = { _, _, _ -> },
                    onCancel = { cancelled = true }
                )
            }
        }

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertTrue(cancelled) }
    }

    @Test
    fun serverSetupConfirmsBeforeRemovingConfiguredProvider() {
        var removedProfileId: String? = null
        var cancelled = false
        composeRule.setContent {
            BookOrbitTheme {
                ServerSetupScreen(
                    initialServerUrl = "",
                    initialServerName = "",
                    initialProviderId = "",
                    configuredServerProfiles = listOf(
                        ServerProfile(
                            id = "saved-komga",
                            serverUrl = "https://books.example.test",
                            providerId = PROVIDER_KOMGA,
                            displayName = "My Komga"
                        )
                    ),
                    message = null,
                    onSwitchServer = {},
                    onContinue = { _, _, _, _ -> },
                    onAddLibrarySource = { _, _, _ -> },
                    onRemoveServer = { removedProfileId = it },
                    onCancel = { cancelled = true },
                    returnProfileId = "saved-komga"
                )
            }
        }

        composeRule.onNodeWithContentDescription("Remove My Komga").performClick()
        composeRule.onNodeWithText("Remove server?").assertIsDisplayed()
        composeRule.runOnIdle { assertNull(removedProfileId) }
        composeRule.onNodeWithText("Remove").performClick()
        composeRule.runOnIdle {
            assertEquals("saved-komga", removedProfileId)
            assertTrue(!cancelled)
        }
        composeRule.onAllNodesWithText("Cancel").assertCountEquals(0)
    }

    @Test
    fun serverSetupOffersOpdsWithoutCalibreWebAutomatedAndShowsFeedHint() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.ServerSetup(),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Select connection type").performClick()
        composeRule.onNodeWithText("OPDS").performClick()
        composeRule.onNodeWithText("Paste the exact OPDS 1 feed URL. If it requires HTTP Basic authentication, Lagrange will prompt for the OPDS account credentials.")
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("Calibre-Web Automated").assertCountEquals(0)

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Login(
                        serverUrl = "https://books.example.test/catalog?feed=fiction",
                        providerId = PROVIDER_OPDS
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }
        composeRule.onNodeWithText("Use the OPDS account username and password, not your BookOrbit login.")
            .assertIsDisplayed()
    }

    @Test
    fun startupLoadingStateUsesBrandedMarkInsteadOfSpinner() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Loading,
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Lagrange logo").assertIsDisplayed()
        composeRule.onNodeWithText("Loading your library…").assertIsDisplayed()
    }

    @Test
    fun offlineBrowserShowsProfileSignInAndLibraryPicker() {
        val unavailableBook = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "Remote Only",
            mediaKind = MediaKind.EPUB
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(unavailableBook),
                            isOfflineSnapshot = true
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        openMyPage()
        scrollMyPageTo("my-page-session-action")
        composeRule.onNodeWithTag("my-page-session-action").assertIsEnabled()
        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Main").assertIsDisplayed()
        composeRule.onNodeWithText("Recommended").assertIsDisplayed()
    }

    @Test
    fun loginScreenShowsRecoveryMessageAndCanChangeServer() {
        val dataSource = InstrumentedFakeDataSource()

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Login(
                        serverUrl = "about:blank",
                        message = "Sign in again to continue browsing."
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Sign in").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in again to continue browsing.").assertIsDisplayed()
        composeRule.onNodeWithText("Change server").performClick()
        composeRule.waitUntil { dataSource.clearServerCalls == 1 }
    }

    @Test
    fun profileChangeServerItemIsAvailableInMyPage() {
        val currentServer = "https://books.example.test"
        val dataSource = InstrumentedFakeDataSource().apply { serverUrl = currentServer }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = currentServer,
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        scrollMyPageTo("my-page-change-server")
        val changeServerBounds = composeRule.onNodeWithTag("my-page-change-server")
            .fetchSemanticsNode().boundsInRoot
        val logoutBounds = composeRule.onNodeWithTag("my-page-session-action")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(changeServerBounds.top < logoutBounds.top)
        composeRule.onNodeWithTag("my-page-change-server").assertIsEnabled()
        composeRule.onNodeWithTag("my-page-session-action").assertIsEnabled()
    }

    @Test
    fun changeServerDialogKeepsActionsVisibleAndScrollsSavedServers() {
        val currentServer = "https://current.example.test"
        val profileStore = ServerProfileStore(ApplicationProvider.getApplicationContext<Context>())
        val profiles = (0..14).map { index ->
            ServerProfile(
                id = "scroll-test-profile-$index",
                serverUrl = if (index == 0) currentServer else "https://server-$index.example.test",
                displayName = "Scroll test server $index"
            )
        }
        profiles.forEach { profile -> profileStore.upsert(profile, makeActive = profile.id == profiles.first().id) }
        val dataSource = InstrumentedFakeDataSource().apply { serverUrl = currentServer }
        val coordinator = AppCoordinator(
            dataSource,
            Dispatchers.Main,
            serverProfileStore = profileStore
        )

        try {
            composeRule.setContent {
                BookOrbitTheme {
                    BookOrbitApp(
                        screen = AppScreen.Browser(
                            BrowserState(
                                serverUrl = currentServer,
                                profileId = profiles.first().id,
                                libraries = emptyList(),
                                selectedLibraryId = null,
                                books = emptyList()
                            )
                        ),
                        coordinator = coordinator
                    )
                }
            }

            openMyPage()
            scrollMyPageTo("my-page-change-server")
            composeRule.onNodeWithTag("my-page-change-server").performClick()
            composeRule.onNodeWithText("New server").assertIsDisplayed()
            composeRule.onNodeWithText("Cancel").assertIsDisplayed()
            composeRule.onNodeWithText("Scroll test server 0").assertIsDisplayed()
            composeRule.onAllNodesWithText("Scroll test server 14").assertCountEquals(0)
            composeRule.onAllNodesWithContentDescription("Edit Scroll test server 0")
                .assertCountEquals(0)
            composeRule.onAllNodesWithContentDescription("Remove Scroll test server 0")
                .assertCountEquals(0)
            composeRule.onAllNodesWithText("Current").assertCountEquals(0)
            composeRule.onNodeWithContentDescription("Remove Scroll test server 1")
                .performScrollTo()
                .assertIsEnabled()
                .performClick()
            composeRule.onNodeWithText("Remove server?").assertIsDisplayed()
            composeRule.onNodeWithText("Remove").performClick()
            assertFalse(profileStore.readAll().any { it.id == profiles[1].id })

            composeRule.onNodeWithTag("change-server-list").performTouchInput { swipeUp() }
            composeRule.onNodeWithText("Scroll test server 14").assertIsDisplayed()
            composeRule.onNodeWithText("New server").assertIsDisplayed()
            composeRule.onNodeWithText("Cancel").assertIsDisplayed()

            composeRule.onNodeWithContentDescription("Edit Scroll test server 0")
                .performScrollTo()
                .performClick()
            assertEquals(
                AppScreen.ServerSetup(
                    serverUrl = currentServer,
                    serverName = "Scroll test server 0",
                    providerId = PROVIDER_BOOKORBIT,
                    returnProfileId = profiles.first().id,
                    editingProfileId = profiles.first().id
                ),
                coordinator.screen.value
            )
        } finally {
            profiles.forEach { profileStore.remove(it.id) }
        }
    }

    @Test
    fun configuredServerRowExposesEditAndKeepsDeleteConfirmation() {
        val profile = ServerProfile(
            id = "edit-test-profile",
            serverUrl = "https://books.example.test",
            displayName = "Editable server"
        )
        val profileStore = ServerProfileStore(ApplicationProvider.getApplicationContext())
        profileStore.upsert(profile)
        val coordinator = AppCoordinator(
            InstrumentedFakeDataSource(),
            Dispatchers.Main,
            serverProfileStore = profileStore
        )
        try {
            composeRule.setContent {
                BookOrbitTheme {
                    ServerSetupScreen(
                        initialServerUrl = "",
                        initialServerName = "",
                        initialProviderId = PROVIDER_BOOKORBIT,
                        configuredServerProfiles = listOf(profile),
                        message = null,
                        onSwitchServer = {},
                        onContinue = { _, _, _, _ -> },
                        onAddLibrarySource = { _, _, _ -> },
                        onRemoveServer = coordinator::removeServerProfile,
                        onEditServer = coordinator::editServerProfile
                    )
                }
            }

            composeRule.onNodeWithContentDescription("Edit Editable server").performClick()
            assertEquals(
                AppScreen.ServerSetup(
                    serverUrl = profile.serverUrl,
                    serverName = profile.displayName,
                    providerId = profile.providerId,
                    returnProfileId = profile.id,
                    editingProfileId = profile.id
                ),
                coordinator.screen.value
            )
            coordinator.saveServer(
                "https://books-renamed.example.test",
                "Renamed server",
                profile.providerId,
                profile.id
            )
            composeRule.waitUntil {
                profileStore.readAll().firstOrNull { it.id == profile.id }?.displayName == "Renamed server"
            }
            val profilesAfterEdit = profileStore.readAll()
            val updatedProfile = profilesAfterEdit.first { it.id == profile.id }
            assertEquals(1, profilesAfterEdit.count { it.id == profile.id })
            assertEquals(profile.id, updatedProfile.id)
            assertEquals("https://books-renamed.example.test", updatedProfile.serverUrl)

            composeRule.onNodeWithContentDescription("Remove Editable server").performClick()
            composeRule.onNodeWithText("Remove server?").assertIsDisplayed()
            composeRule.onNodeWithText("Remove").performClick()
            assertFalse(profileStore.readAll().any { it.id == profile.id })
        } finally {
            profileStore.remove(profile.id)
        }
    }

    @Test
    fun profileAchievementsShowsUnlockedAndLockedCardsWithServerProgress() {
        val dataSource = InstrumentedFakeDataSource().apply {
            achievementsResult = AchievementCatalogue(
                items = listOf(
                    AchievementItem(
                        key = "first-finish",
                        category = "reading",
                        categoryLabel = "Reading",
                        name = "First Finish",
                        description = "Finish a book",
                        iconName = "book-open",
                        rarity = "common",
                        threshold = 1,
                        earned = true,
                        awardedAt = "2026-07-17T12:30:00.000Z",
                        currentProgress = 1
                    ),
                    AchievementItem(
                        key = "page-turner",
                        category = "reading",
                        categoryLabel = "Reading",
                        name = "Page Turner",
                        description = "Finish ten books",
                        iconName = "library",
                        rarity = "rare",
                        threshold = 10,
                        currentProgress = 4
                    )
                ),
                totalEarned = 1,
                totalAvailable = 2
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = emptyList(),
                            selectedLibraryId = null,
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-achievements")
        composeRule.waitUntil { composeRule.onAllNodesWithText("First Finish").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("1 of 2 unlocked").assertIsDisplayed()
        composeRule.onNodeWithText("Unlocked").assertIsDisplayed()
        composeRule.onNodeWithText("First Finish").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("First Finish achievement symbol").assertIsDisplayed()
        composeRule.onNodeWithText("Page Turner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Page Turner achievement symbol").assertIsDisplayed()
        composeRule.onNodeWithText("4 / 10").assertIsDisplayed()
    }

    @Test
    fun incrementalLibraryLoadMoreActionSitsBesideAvailabilityLabel() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "The Test Book",
            mediaKind = MediaKind.EPUB
        )
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book),
                            booksTotal = 1,
                            isCatalogComplete = false,
                            catalogFeedTitle = "Recent Books",
                            activeCatalogTargetId = "https://books.example.test/opds/recent",
                            catalogNavigationStack = listOf(
                                CatalogNavigationTarget("https://books.example.test/opds", "Root"),
                                CatalogNavigationTarget("https://books.example.test/opds/recent", "Recent Books")
                            )
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithText("Main").performClick()
        composeRule.onNodeWithTag("library_tab_pager").performTouchInput {
            swipeLeft(startX = right * 0.7f, endX = right * 0.45f)
        }
        val availabilityLabel = composeRule.onNodeWithText(
            "More books are available. Load more to continue syncing this library."
        )
        availabilityLabel.assertIsDisplayed()
        val labelBounds = availabilityLabel.fetchSemanticsNode().boundsInRoot
        val loadMoreButton = composeRule.onNodeWithTag("library-load-more")
        loadMoreButton.assertIsDisplayed()
        val buttonBounds = loadMoreButton.fetchSemanticsNode().boundsInRoot
        assertTrue(buttonBounds.left > labelBounds.left)
        assertTrue(buttonBounds.top < labelBounds.bottom)
        assertTrue(buttonBounds.bottom > labelBounds.top)
        val filterToolbarBounds = composeRule.onNodeWithTag("library_books_toolbar")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(buttonBounds.top >= filterToolbarBounds.bottom)
        composeRule.onNodeWithTag("library-filter").assertIsDisplayed()
        composeRule.onNodeWithTag("library-sort").assertIsDisplayed()
    }

    @Test
    fun liveBrowserShowsLibrariesBooksAndAvailableActions() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "The Test Book",
            author = "Test Author",
            seriesId = "series-1",
            seriesName = "Test Series",
            seriesIndex = 1.0,
            progressPercent = 42.5f,
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(book)
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book),
                            booksTotal = 1,
                            booksSeriesTotal = 1,
                            isCatalogComplete = true
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Recently added books").assertIsDisplayed()
        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Main").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book_orbit_top_bar_breadcrumb").assertCountEquals(0)
        composeRule.onAllNodesWithTag("library-selector").assertCountEquals(0)
        composeRule.onAllNodesWithTag("library_books_toolbar").assertCountEquals(1)
        composeRule.onAllNodesWithTag("library_tab_count").assertCountEquals(1)
        composeRule.onNodeWithTag("library_tabs").assertIsDisplayed()
        val libraryTitleBounds = composeRule.onNodeWithTag(
            "book_orbit_top_bar_title",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val selectedLibraryNameBounds = composeRule.onNodeWithTag(
            "library-title-selected-name",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val libraryChevronBounds = composeRule.onNodeWithTag(
            "library-title-chevron",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val recommendedTabLeft = composeRule.onNodeWithTag("library_tab_recommended")
            .fetchSemanticsNode().boundsInRoot.left
        assertEquals(libraryTitleBounds.bottom, selectedLibraryNameBounds.bottom, 2f)
        assertTrue(
            selectedLibraryNameBounds.height <= libraryTitleBounds.height / 2f + 1f
        )
        assertTrue(selectedLibraryNameBounds.left > libraryTitleBounds.right)
        assertTrue(libraryChevronBounds.left >= selectedLibraryNameBounds.right)
        assertEquals(libraryTitleBounds.left, recommendedTabLeft, 1f)
        val recommendedHeadingBounds = composeRule.onAllNodesWithTag(
            "shelf_section_title"
        ).fetchSemanticsNodes().first().boundsInRoot
        val recommendedBookTop = composeRule.onNode(
            hasTestTag("book_card_book-1") and
                hasAnyAncestor(hasTestTag("library_page_recommended"))
        ).fetchSemanticsNode().boundsInRoot.top
        val tabRowBounds = composeRule.onNodeWithTag("library_tabs")
            .fetchSemanticsNode().boundsInRoot
        val tabCountBounds = composeRule.onNodeWithTag("library_tab_count")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(tabCountBounds.top >= tabRowBounds.bottom)
        composeRule.onAllNodesWithContentDescription("Refresh").assertCountEquals(0)
        composeRule.onNodeWithTag("library-title-picker").performClick()
        composeRule.onNodeWithTag("library-picker-item-lib-1").performClick()
        composeRule.onNodeWithTag("library_tab_pager").performTouchInput {
            swipeLeft(startX = right * 0.7f, endX = right * 0.45f)
        }
        composeRule.onNodeWithTag("library_tab_browse").assertIsSelected()
        composeRule.onNodeWithTag("library_browse_heading").assertIsDisplayed()
        composeRule.onAllNodesWithTag("library_books_toolbar").assertCountEquals(1)
        composeRule.onAllNodesWithTag("library_browse_heading").assertCountEquals(1)
        composeRule.onNodeWithTag("library-filter").assertIsDisplayed()
        composeRule.onNodeWithTag("library-sort").assertIsDisplayed()
        if (composeRule.onAllNodesWithTag("library-browse-overflow").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("library-browse-overflow").performClick()
            composeRule.onNodeWithTag("download-library").assertIsDisplayed()
            composeRule.onNodeWithTag("library-collapse-series").assertIsDisplayed()
            composeRule.onNodeWithTag("download-library").performClick()
            composeRule.onNodeWithText("Browse all books in Main").assertIsDisplayed()
        } else {
            composeRule.onNodeWithTag("download-library").assertIsDisplayed()
            composeRule.onNodeWithTag("library-collapse-series").assertIsDisplayed()
        }
        val browseHeadingBounds = composeRule.onNodeWithTag("library_browse_heading")
            .fetchSemanticsNode().boundsInRoot
        val browseBookTop = composeRule.onNode(
            hasTestTag("book_card_book-1") and
                hasAnyAncestor(hasTestTag("library_page_browse"))
        ).fetchSemanticsNode().boundsInRoot.top
        assertEquals(recommendedHeadingBounds.top, browseHeadingBounds.top, 1f)
        assertEquals(recommendedHeadingBounds.height, browseHeadingBounds.height, 1f)
        assertEquals(recommendedBookTop, browseBookTop, 1f)
        composeRule.onNode(
            hasText("The Test Book") and
                hasAnyAncestor(hasTestTag("library_page_browse"))
        ).assertIsDisplayed()
        composeRule.onNode(
            hasTestTag("book_card_book-1") and
                hasAnyAncestor(hasTestTag("library_page_browse"))
        ).performClick()
        composeRule.onNodeWithContentDescription("Read").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Download").assertIsEnabled()
        openMyPage()
        scrollMyPageTo("my-page-session-action")
        composeRule.onNodeWithTag("my-page-session-action").assertIsEnabled()
    }

    @Test
    fun collectionsPageShowsCollectionsAndSmartScopesAndOpensTheirBooks() {
        val collectionBook = BookSummary(
            libraryId = "lib-1",
            id = "collection-book",
            fileId = "collection-file",
            title = "Collection Test Book",
            mediaKind = MediaKind.EPUB
        )
        val scopeBook = collectionBook.copy(id = "scope-book", fileId = "scope-file", title = "Scope Test Book")
        val dataSource = InstrumentedFakeDataSource().apply {
            collectionsResult = listOf(
                BookCollection(
                    id = "favorites",
                    name = "Favorites",
                    bookCount = 1,
                    description = "Selected reads"
                )
            )
            smartScopesResult = listOf(SmartScope(42, "Unread", bookCount = 1))
            collectionBookPages["favorites:0"] = LibraryBooksPage(
                items = listOf(collectionBook),
                total = 1,
                page = 0,
                size = 1,
                isComplete = true
            )
            smartScopeBookPages["42:0"] = LibraryBooksPage(
                items = listOf(scopeBook),
                total = 1,
                page = 0,
                size = 1,
                isComplete = true
            )
        }
        val browserScreen = mutableStateOf<AppScreen>(
            AppScreen.Browser(
                BrowserState(
                    serverUrl = "https://books.example.test",
                    profileId = "profile-one",
                    libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                    selectedLibraryId = "lib-1",
                    books = emptyList()
                )
            )
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = browserScreen.value,
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-collections")
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithText("Choose a collection").assertIsDisplayed()
        composeRule.onNodeWithText("Select a collection to browse.").assertIsDisplayed()
        composeRule.waitUntil {
            dataSource.loadCollectionsCalls == 1 && dataSource.loadSmartScopesCalls == 1
        }
        composeRule.onNodeWithText("Favorites").performScrollTo()
        composeRule.onNodeWithText("Selected reads").performScrollTo()
        composeRule.onAllNodesWithText("1 book").assertCountEquals(2)
        composeRule.onNodeWithText("Unread").performScrollTo()
        composeRule.onNodeWithText("Smart scope").performScrollTo()
        composeRule.onNodeWithText("Favorites").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithText("Collection Test Book").assertIsDisplayed()
        composeRule.onAllNodesWithTag("collections-title-selector").assertCountEquals(0)
        composeRule.onNodeWithTag("book_orbit_top_bar_back").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.runOnIdle {
            assertEquals(1, dataSource.loadCollectionsCalls)
            assertEquals(1, dataSource.loadSmartScopesCalls)
        }

        composeRule.onNodeWithTag("collections_catalog_screen").performTouchInput { swipeDown() }
        composeRule.waitUntil {
            dataSource.loadCollectionsCalls == 2 && dataSource.loadSmartScopesCalls == 2
        }
        composeRule.onNodeWithText("Unread").performClick()
        composeRule.onNodeWithText("Scope Test Book").assertIsDisplayed()

        dataSource.collectionsResult = listOf(BookCollection(id = "new-favorites", name = "New Profile Reads"))
        dataSource.smartScopesResult = listOf(SmartScope(43, "New Profile Scope", bookCount = 1))
        composeRule.runOnIdle {
            val current = browserScreen.value as AppScreen.Browser
            browserScreen.value = AppScreen.Browser(
                current.browserState.copy(
                    serverUrl = "https://other-books.example.test",
                    profileId = "profile-two"
                )
            )
        }
        composeRule.waitUntil {
            dataSource.loadCollectionsCalls == 3 && dataSource.loadSmartScopesCalls == 3
        }
        composeRule.onNodeWithText("New Profile Reads").assertIsDisplayed()
        composeRule.onNodeWithText("New Profile Scope").assertIsDisplayed()
        composeRule.onNodeWithText("Favorites").assertDoesNotExist()
        composeRule.onNodeWithText("Unread").assertDoesNotExist()
        composeRule.onNodeWithText("Scope Test Book").assertDoesNotExist()
    }

    @Test
    fun tabletNavigationMergesMoreAndProfileIntoCategorizedMyPage() {
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = emptyList()
        }

        composeRule.setContent {
            BookOrbitTheme {
                ProvideTabletLayout(TabletLayoutMode.ALWAYS) {
                    BookOrbitApp(
                        screen = AppScreen.Browser(
                            BrowserState(
                                serverUrl = "https://books.example.test",
                                libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                                selectedLibraryId = "lib-1",
                                books = emptyList()
                            )
                        ),
                        coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("browser_tablet_navigation").assertIsDisplayed()
        composeRule.onAllNodesWithTag("tablet_navigation_more").assertCountEquals(0)
        composeRule.onAllNodesWithTag("tablet_navigation_profile").assertCountEquals(0)
        composeRule.onNodeWithTag("tablet_navigation_search").assertIsDisplayed()

        val railBounds = composeRule.onNodeWithTag("browser_tablet_navigation")
            .fetchSemanticsNode().boundsInRoot
        val homeRailBounds = composeRule.onNodeWithTag("tablet_navigation_home")
            .fetchSemanticsNode().boundsInRoot
        val myBounds = composeRule.onNodeWithTag("tablet_navigation_my")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(homeRailBounds.top < myBounds.top)
        assertEquals(
            (railBounds.top + railBounds.bottom) / 2f,
            (homeRailBounds.top + myBounds.bottom) / 2f,
            8f
        )

        val searchBounds = composeRule.onNodeWithTag("tablet_navigation_search")
            .fetchSemanticsNode().boundsInRoot
        val homeTitleBounds = composeRule.onNodeWithTag("book_orbit_top_bar_title")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(searchBounds.bottom < homeRailBounds.top)
        assertTrue(kotlin.math.abs(searchBounds.top - homeTitleBounds.top) <= 24f)

        composeRule.onNodeWithTag("tablet_navigation_search").performClick()
        composeRule.onNodeWithText("Search your library").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_navigation_home").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_navigation_libraries").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_navigation_my").assertIsDisplayed()

        composeRule.onNodeWithTag("tablet_navigation_my").performClick()
        composeRule.onNodeWithTag("my-page").assertIsDisplayed()
        composeRule.onNodeWithTag("tablet_navigation_search").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-section-content").assertIsDisplayed()
        val pageBounds = composeRule.onNodeWithTag("my-page")
            .fetchSemanticsNode().boundsInRoot
        val contentSectionBounds = composeRule.onNodeWithTag("my-page-section-content")
            .fetchSemanticsNode().boundsInRoot
        val titleBounds = composeRule.onNodeWithTag("book_orbit_top_bar_title")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(titleBounds.left, contentSectionBounds.left, 1f)
        assertTrue(contentSectionBounds.right - contentSectionBounds.left < pageBounds.right - pageBounds.left)
        composeRule.onNodeWithTag("my-page-downloads").assertIsDisplayed()
        composeRule.onNodeWithText("Downloads").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-collections").assertIsDisplayed()
        val downloadsBounds = composeRule.onNodeWithTag("my-page-downloads")
            .fetchSemanticsNode().boundsInRoot
        val collectionsBounds = composeRule.onNodeWithTag("my-page-collections")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(downloadsBounds.top, collectionsBounds.top, 1f)
        assertEquals(downloadsBounds.width, collectionsBounds.width, 1f)
        assertTrue(downloadsBounds.width >= 104f)
        assertTrue(
            downloadsBounds.right <
                composeRule.onNodeWithTag("my-page-section-content")
                    .fetchSemanticsNode().boundsInRoot.right
        )
        assertTrue(
            composeRule.onNodeWithTag("my-page-downloads")
                .fetchSemanticsNode().boundsInRoot.top <
                composeRule.onNodeWithTag("my-page-collections")
                    .fetchSemanticsNode().boundsInRoot.bottom
        )
        composeRule.onNodeWithTag("my-page")
            .performScrollToNode(hasTestTag("my-page-section-app"))
        composeRule.onNodeWithTag("my-page-section-app").assertIsDisplayed()
        scrollMyPageTo("my-page-options")
        composeRule.onNodeWithTag("my-page-options").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page")
            .performScrollToNode(hasTestTag("my-page-section-account"))
        composeRule.onNodeWithTag("my-page-section-account").assertIsDisplayed()
        scrollMyPageTo("my-page-change-server")
        composeRule.onNodeWithTag("my-page-change-server").assertIsDisplayed()
        scrollMyPageTo("my-page-delete-saved-passwords")
        composeRule.onNodeWithText("Delete saved passwords").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-delete-saved-passwords")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("Delete saved passwords?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        scrollMyPageTo("my-page-session-action")
        composeRule.onNodeWithTag("my-page-session-action").assertIsDisplayed()

        clickMyPageItem("my-page-options")
        composeRule.onNodeWithTag("book_orbit_top_bar_back").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertIsDisplayed()
            .assertTextEquals("Me › Options")
        composeRule.onAllNodesWithText("Back").assertCountEquals(0)
        composeRule.onAllNodesWithText("Options").assertCountEquals(0)
        composeRule.onAllNodesWithText("Settings").assertCountEquals(0)

        composeRule.onNodeWithTag("options-category-general").performClick()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Options › General")
        pressBack()
        composeRule.onNodeWithTag("options-category-general").assertIsDisplayed()

        composeRule.onNodeWithTag("options-category-general").performClick()
        composeRule.onNodeWithTag("book_orbit_top_bar_back").performClick()
        composeRule.onNodeWithTag("options-category-general").assertIsDisplayed()

        composeRule.onNodeWithTag("book_orbit_top_bar_back").performClick()
        composeRule.onNodeWithTag("my-page").assertIsDisplayed()
    }

    @Test
    fun phoneBottomNavigationUsesTheSameCategorizedMyPage() {
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = emptyList()
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("browser_bottom_navigation").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("User profile").assertCountEquals(0)
        composeRule.onNodeWithTag("browser_navigation_search")
            .assertIsDisplayed()
            .performClick()
            .assertIsSelected()
        composeRule.onNodeWithText("Search your library").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_navigation_my")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("my-page").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_navigation_search").assertIsNotSelected()
        composeRule.onNodeWithTag("my-page-section-content").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-collections").assertIsDisplayed()
    }

    @Test
    fun myChildPagesReturnToMyFromTopBarAndSystemBack() {
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = emptyList()
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-options")
        composeRule.onNodeWithTag("book_orbit_top_bar_back").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("my-page").assertIsDisplayed()

        clickMyPageItem("my-page-options")
        pressBack()
        composeRule.onNodeWithTag("my-page").assertIsDisplayed()
    }

    @Test
    fun paginatedHomeShowsFourSectionTabsWithoutSeeAll() {
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = emptyList()
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = AppPreferences(paginatedHomeFeeds = true)
                )
            }
        }

        composeRule.onNodeWithTag("home_paged_tabs").assertIsDisplayed()
        composeRule.onNodeWithTag("home_paged_tab_currently_reading").assertIsSelected()
        composeRule.onNodeWithTag("home_paged_tab_recently_added").performClick()
        composeRule.onNodeWithTag("home_paged_tab_recently_added").assertIsSelected()
        composeRule.onNodeWithTag("home_paged_pager").performTouchInput {
            swipeLeft(startX = right * 0.7f, endX = right * 0.45f)
        }
        composeRule.onNodeWithTag("home_paged_tab_recently_updated").assertIsSelected()
        composeRule.onNodeWithTag("home_paged_tab_recently_updated").assertIsDisplayed()
        composeRule.onNodeWithTag("home_paged_tab_recently_read").assertIsDisplayed()
        composeRule.onAllNodesWithText("See all").assertCountEquals(0)

        val homeTabBounds = composeRule.onNodeWithTag("home_paged_tab_currently_reading")
            .fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        val libraryTabBounds = composeRule.onNodeWithTag("library_tab_recommended")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(homeTabBounds.height, libraryTabBounds.height, 0.5f)
        assertEquals(homeTabBounds.top, libraryTabBounds.top, 0.5f)
    }

    @Test
    fun topBarTitlePositionIsStableAcrossDestinations() {
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = emptyList()
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        val homeBounds = composeRule.onNodeWithTag(
            "book_orbit_top_bar_title",
            useUnmergedTree = true
        )
            .fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        val libraryBounds = composeRule.onNodeWithTag(
            "book_orbit_top_bar_title",
            useUnmergedTree = true
        )
            .fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("browser_navigation_my").performClick()
        val myBounds = composeRule.onNodeWithTag(
            "book_orbit_top_bar_title",
            useUnmergedTree = true
        )
            .fetchSemanticsNode().boundsInRoot

        assertEquals(homeBounds.left, libraryBounds.left, 0.5f)
        assertEquals(homeBounds.left, myBounds.left, 0.5f)
        assertEquals(homeBounds.top, libraryBounds.top, 0.5f)
        assertEquals(homeBounds.top, myBounds.top, 0.5f)
    }

    @Test
    fun bookDetailsRemainOpenAfterSavedInstanceStateRestore() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-orientation",
            fileId = "file-orientation",
            title = "Orientation Book",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(book)
            bookDetailResult = BookDetailInfo(book = book, libraryName = "Main")
        }
        val restorationTester = StateRestorationTester(composeRule)

        restorationTester.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("book_card_book-orientation").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithText("Book details").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("Book details").assertIsDisplayed()
        composeRule.onNodeWithText("Orientation Book").assertIsDisplayed()
    }

    @Test
    fun cawpileRatingActionLabelShowsSavedScoreOnlyWhenAvailable() {
        val savedRating = CawpileRating(
            variant = CawpileVariant.FICTION,
            scores = CawpileScores(c = 8, a = 8, w = 8, p = 8, i = 9, l = 9, e = 9)
        )
        composeRule.setContent {
            BookOrbitTheme {
                Column {
                    CawpileRatingButtonLabel(rating = savedRating)
                    CawpileRatingButtonLabel(rating = null)
                }
            }
        }

        composeRule.onNodeWithText("CAWPILE · 8.4/10").assertIsDisplayed()
        composeRule.onNodeWithText("CAWPILE", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun cawpileClearButtonIsAvailableForSavedRatingsAndConfirmsDeletion() {
        composeRule.setContent {
            BookOrbitTheme {
                CawpileRatingEditor(
                    current = CawpileRating(
                        variant = CawpileVariant.FICTION,
                        scores = CawpileScores(c = 7, a = 7, w = 7, p = 7, i = 7, l = 7, e = 7)
                    ),
                    supportsHalfStarConversion = true,
                    enabled = true,
                    onSave = {},
                    onClear = {}
                )
            }
        }

        composeRule.onNodeWithTag("book-detail-cawpile-clear").assertIsDisplayed().assertIsEnabled().performClick()
        composeRule.onNodeWithTag("book-detail-cawpile-clear-confirm").assertIsDisplayed()
    }

    @Test
    fun bookDetailsExposeCompactActionsCoverViewerMetadataAndSeriesNavigation() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-series",
            fileId = "file-series",
            title = "Orbit Rising",
            author = "Test Author",
            seriesId = "series-orbit",
            seriesName = "Orbit Saga",
            seriesIndex = 2.0,
            format = "epub",
            mediaKind = MediaKind.EPUB,
            progressPercent = 42.5f,
            lastReadAtMillis = 1L
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(book)
            bookDetailResult = BookDetailInfo(
                book = book,
                libraryName = "Main",
                publisher = "Test Press",
                publishedDate = "2026",
                language = "English",
                pageCount = 320,
                isbn13 = "9781234567890",
                genres = listOf("Science fiction"),
                tags = listOf("Space opera"),
                userRating = 4.0,
                userRatingSupportsHalfStars = true,
                cawpileRatingAvailable = true,
                cawpileSupportsHalfStarConversion = true
            )
            seriesDetailResult = SeriesDetailInfo(
                id = "series-orbit",
                name = "Orbit Saga",
                bookCount = 2,
                readCount = 0,
                books = listOf(
                    book,
                    book.copy(
                        id = "book-series-second",
                        fileId = "file-series-second",
                        title = "Orbit Falling",
                        seriesIndex = 3.0
                    )
                )
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Orbit Rising")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Orbit Rising").performClick()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Libraries").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_navigation_my").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-rating-stars").assertIsDisplayed().assertHasClickAction()
        (1..5).forEach { star ->
            composeRule.onNodeWithTag("book-detail-rating-preview-star-$star", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertHasNoClickAction()
        }
        composeRule.onAllNodesWithTag("book-detail-cawpile-button").assertCountEquals(0)

        composeRule.onNodeWithTag("book-detail-rating-stars").performClick()
        composeRule.onNodeWithTag("book-detail-rating-dialog").assertIsDisplayed()
        (1..5).forEach { rating ->
            composeRule.onNodeWithTag("book-detail-rating-star-$rating").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("book-detail-rating-star-4").performClick()
        composeRule.onNodeWithContentDescription("Set rating to 3.5 stars").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-rating-done").performClick()
        composeRule.waitUntil { dataSource.userRatingUpdates == listOf(null) }

        composeRule.onNodeWithTag("book-detail-rating-stars").performClick()
        composeRule.onNodeWithTag("book-detail-rating-star-4").performClick()
        composeRule.onNodeWithContentDescription("Set rating to 4 stars").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-rating-done").performClick()
        composeRule.waitUntil { dataSource.userRatingUpdates == listOf(null, 3.5) }

        composeRule.onNodeWithTag("book-detail-rating-stars").performClick()
        composeRule.onNodeWithTag("book-detail-rating-star-4").performClick()
        composeRule.onNodeWithContentDescription("Clear 4-star rating").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-rating-done").performClick()
        composeRule.waitUntil { dataSource.userRatingUpdates == listOf(null, 3.5, 4.0) }

        composeRule.onNodeWithTag("book-detail-rating-stars").performClick()
        composeRule.onNodeWithTag("book-detail-rating-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-button").assertIsDisplayed().assertHasClickAction()
        composeRule.onNodeWithTag("book-detail-cawpile-button").performClick()
        composeRule.onNodeWithTag("book-detail-cawpile-sheet").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book-detail-rating-dialog").assertCountEquals(0)
        composeRule.onNodeWithTag("book-detail-cawpile-clear").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithTag("book-detail-cawpile-back").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("book-detail-rating-dialog").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book-detail-cawpile-sheet").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Clear 4-star rating").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-button").performClick()
        composeRule.onNodeWithTag("book-detail-cawpile-sheet").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book-detail-rating-dialog").assertCountEquals(0)
        val sheetHeight = composeRule.onNodeWithTag("book-detail-cawpile-sheet")
            .fetchSemanticsNode().boundsInRoot.height
        val windowHeight = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.height
        assertTrue("CAWPILE sheet should leave room around its compact content", sheetHeight < windowHeight * 0.9f)
        composeRule.onNodeWithTag("book-detail-cawpile-editor").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-save").assertIsDisplayed()
        composeRule.onNodeWithText("0 of 7 scored").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-save").assertIsNotEnabled()
        composeRule.onNodeWithTag("book-detail-cawpile-fiction").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-nonfiction").performClick()
        (0..6).forEach { category ->
            val selectorTag = "book-detail-cawpile-select-$category"
            composeRule.onNodeWithTag(selectorTag).performClick()
            composeRule.onNodeWithTag("book-detail-cawpile-option-$category-6")
                .assertIsDisplayed().performClick()
            composeRule.onNodeWithTag(selectorTag).assertTextEquals("6")
        }
        composeRule.onNodeWithText("7 of 7 scored").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-save").assertIsEnabled()

        composeRule.onNodeWithTag("book-detail-cawpile-select-3").performClick()
        composeRule.onNodeWithTag("book-detail-cawpile-option-3-0").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("book-detail-cawpile-select-3").assertTextEquals("0")
        composeRule.onNodeWithText("6 of 7 scored").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-select-2").assertTextEquals("6")
        composeRule.onNodeWithTag("book-detail-cawpile-save").assertIsNotEnabled()

        composeRule.onNodeWithTag("book-detail-cawpile-select-3").performClick()
        composeRule.onNodeWithTag("book-detail-cawpile-option-3-6").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("7 of 7 scored").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-cawpile-save").assertIsEnabled()
        composeRule.onNodeWithTag("book-detail-cawpile-save").performClick()
        composeRule.onNodeWithText("Reading \\u00B7 42.5%").assertIsDisplayed()
        val progressBounds = composeRule.onNodeWithTag("book-detail-reading-progress")
            .fetchSemanticsNode().boundsInRoot
        val coverBounds = composeRule.onNodeWithContentDescription("Open full-screen cover for Orbit Rising")
            .fetchSemanticsNode().boundsInRoot
        val ratingBounds = composeRule.onNodeWithTag("book-detail-rating-stars")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(coverBounds.bottom <= progressBounds.top)
        assertTrue(progressBounds.bottom <= ratingBounds.top)
        val actionBounds = composeRule.onNodeWithTag("book-detail-actions")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(progressBounds.bottom <= actionBounds.top)
        composeRule.onNodeWithTag("book-detail-actions").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-action-row").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-primary-action").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-preview").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-download").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-mark-as").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book-detail-more").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Read").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Preview").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Download").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Mark as...").assertIsEnabled()
        val actionRowBounds = composeRule.onNodeWithTag("book-detail-action-row").fetchSemanticsNode().boundsInRoot
        val primaryActionBounds = composeRule.onNodeWithTag("book-detail-primary-action").fetchSemanticsNode().boundsInRoot
        val previewActionBounds = composeRule.onNodeWithTag("book-detail-preview").fetchSemanticsNode().boundsInRoot
        val downloadActionBounds = composeRule.onNodeWithTag("book-detail-download").fetchSemanticsNode().boundsInRoot
        val markActionBounds = composeRule.onNodeWithTag("book-detail-mark-as").fetchSemanticsNode().boundsInRoot
        assertTrue(primaryActionBounds.top >= actionRowBounds.top && primaryActionBounds.bottom <= actionRowBounds.bottom)
        assertTrue(previewActionBounds.top >= actionRowBounds.top && previewActionBounds.bottom <= actionRowBounds.bottom)
        assertTrue(downloadActionBounds.top >= actionRowBounds.top && downloadActionBounds.bottom <= actionRowBounds.bottom)
        assertTrue(markActionBounds.top >= actionRowBounds.top && markActionBounds.bottom <= actionRowBounds.bottom)
        composeRule.onNodeWithText("Read").assertIsDisplayed()
        composeRule.onNodeWithText("Preview").assertDoesNotExist()
        composeRule.onNodeWithText("Mark as...").assertDoesNotExist()
        composeRule.onAllNodesWithText("Download").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Mark as...").performClick()
        listOf("unread", "want_to_read", "reading", "rereading", "on_hold", "abandoned", "read", "skimmed")
            .forEach { status -> composeRule.onNodeWithTag("book-detail-status-$status").assertIsDisplayed() }
        composeRule.onNodeWithTag("book-detail-status-on_hold").performClick()
        composeRule.waitUntil { dataSource.readingStatusUpdates.any { it.second == BookReadStatus.ON_HOLD } }
        composeRule.onNodeWithText("Reading \u00B7 42.5%").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark as...").performClick()
        composeRule.onNodeWithTag("book-detail-status-read").performClick()
        composeRule.waitUntil { dataSource.markedReadBooks.any { it.id == book.id } }
        composeRule.onNodeWithText("Read \u00B7 42.5%").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark as...").performClick()
        composeRule.onNodeWithTag("book-detail-status-unread").performClick()
        composeRule.waitUntil { dataSource.resetReadingStateBooks.any { it.id == book.id } }
        composeRule.onAllNodesWithTag("book-detail-reading-progress").assertCountEquals(0)
        composeRule.onNodeWithText("Genres").assertIsDisplayed()
        composeRule.onNodeWithText("Science fiction").assertIsDisplayed()
        composeRule.onNodeWithText("Tags").assertIsDisplayed()
        composeRule.onNodeWithText("Space opera").assertIsDisplayed().assertHasNoClickAction()

        composeRule.onNodeWithContentDescription("Open full-screen cover for Orbit Rising").performClick()
        val coverViewerDescription =
            "Full-screen cover for Orbit Rising. Pinch or double-tap to zoom. Tap the cover to reset zoom. Tap outside the cover or use back to close. Long-press the cover for options"
        composeRule.onNodeWithContentDescription(coverViewerDescription)
            .assertIsDisplayed()
            .performTouchInput { longClick() }
        composeRule.onNodeWithText("Download").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithContentDescription(coverViewerDescription)
            .assertIsDisplayed()
            .performTouchInput { click(Offset(1f, 1f)) }
        composeRule.onAllNodesWithContentDescription(coverViewerDescription).assertCountEquals(0)

        composeRule.onNodeWithContentDescription("Open full-screen cover for Orbit Rising").performClick()
        composeRule.onNodeWithContentDescription(coverViewerDescription).assertIsDisplayed()
        pressBack()
        composeRule.onAllNodesWithContentDescription(coverViewerDescription).assertCountEquals(0)

        composeRule.onNodeWithContentDescription("Filter Genres by Science fiction").performClick()
        composeRule.onNodeWithText("Books · Science fiction").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_back").performClick()

        composeRule.onNodeWithContentDescription("Open series Orbit Saga").performClick()
        composeRule.onNodeWithText("Orbit Saga").assertIsDisplayed()
        composeRule.onNodeWithText("Orbit Rising").assertIsDisplayed()
        composeRule.onNodeWithText("Orbit Falling").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book_card_book-series")[0]
            .performTouchInput { longClick() }
        composeRule.onNodeWithTag("series_selection_toolbar").assertIsDisplayed()
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeRule.onNodeWithTag("series-books-header-label").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book_card_book-series-second")[0].performClick()
        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeRule.onNodeWithTag("series_detail_pull_to_refresh").performTouchInput {
            swipeUp()
            swipeUp()
        }
        composeRule.onNodeWithTag("series-books-header-label").assertIsDisplayed()
        composeRule.onNodeWithTag("series_selection_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_bottom_navigation").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Libraries").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_navigation_my").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, dataSource.seriesDetailLoadCalls) }
        composeRule.onNodeWithTag("series_detail_pull_to_refresh")
            .performTouchInput { swipeDown() }
        composeRule.waitUntil { dataSource.seriesDetailLoadCalls >= 2 }
        composeRule.runOnIdle { assertEquals(2, dataSource.seriesDetailLoadCalls) }
    }


    @Test
    fun bookDetailsOpenSeriesInItsLibraryWhenSeriesCatalogIsUnavailable() {
        val seriesLibraryId = "lib-series"
        fun seriesBook(id: String, title: String, index: Double) = BookSummary(
            libraryId = seriesLibraryId,
            id = id,
            fileId = "file-$id",
            title = title,
            seriesId = "series-1",
            seriesName = "Test Series",
            seriesIndex = index,
            mediaKind = MediaKind.EPUB
        )
        val first = seriesBook("first", "First Book", 1.0)
        val current = seriesBook("current", "Current Book", 2.0)
        val next = seriesBook("next", "Next Book", 3.0)
        val dataSource = InstrumentedFakeDataSource().apply {
            bookDetailResult = BookDetailInfo(book = current)
            seriesDetailResult = SeriesDetailInfo(
                id = "series-1",
                name = "Test Series",
                bookCount = 3,
                readCount = 0,
                books = listOf(first, current, next)
            )
        }
        val requestedLibraryId = AtomicReference<String?>(null)
        val seriesModule = object : SeriesCatalogModule {
            override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int) =
                SeriesCatalogPage()

            override suspend fun loadSeriesDetail(seriesId: String) = dataSource.seriesDetailResult

            override suspend fun loadSeriesDetail(seriesId: String, libraryId: String?) =
                dataSource.seriesDetailResult.also { requestedLibraryId.set(libraryId) }
        }
        val coordinator = AppCoordinator(
            repository = dataSource,
            dispatcher = Dispatchers.Main,
            seriesCatalogModuleResolver = { seriesModule },
            featureAvailabilityResolver = {
                ProviderFeatureAvailability(seriesCatalog = false, seriesDetail = true)
            }
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = seriesLibraryId, name = "Series library")),
                            selectedLibraryId = seriesLibraryId,
                            books = listOf(current)
                        )
                    ),
                    coordinator = coordinator
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithContentDescription("Current Book").performClick()
        composeRule.onNodeWithContentDescription("Open series Test Series").performClick()
        composeRule.waitUntil { requestedLibraryId.get() == seriesLibraryId }
        composeRule.waitUntil { composeRule.onAllNodesWithText("First Book").fetchSemanticsNodes().isNotEmpty() }

        composeRule.onNodeWithText("Test Series").assertIsDisplayed()
        composeRule.onNodeWithText("First Book").assertIsDisplayed()
        composeRule.onNodeWithText("Next Book").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(seriesLibraryId, requestedLibraryId.get()) }
    }

    @Test
    fun bookDetailsReloadSeriesMembersWhenSameSeriesChangesLibrary() {
        fun seriesBook(libraryId: String, id: String, title: String, index: Double) = BookSummary(
            libraryId = libraryId,
            id = id,
            fileId = "file-$id",
            title = title,
            seriesId = "shared-series-id",
            seriesName = "Shared Series",
            seriesIndex = index,
            mediaKind = MediaKind.EPUB
        )
        val firstLibraryBook = seriesBook("library-a", "first", "First Book", 1.0)
        val secondLibraryBook = seriesBook("library-b", "second", "Second Book", 2.0)
        val dataSource = InstrumentedFakeDataSource().apply {
            bookDetailResultsByBookId = mapOf(
                firstLibraryBook.id to BookDetailInfo(book = firstLibraryBook),
                secondLibraryBook.id to BookDetailInfo(book = secondLibraryBook)
            )
        }
        val resultsByLibrary = mapOf(
            "library-a" to SeriesDetailInfo(
                id = "shared-series-id",
                name = "Shared Series",
                bookCount = 1,
                readCount = 0,
                books = listOf(firstLibraryBook)
            ),
            "library-b" to SeriesDetailInfo(
                id = "shared-series-id",
                name = "Shared Series",
                bookCount = 1,
                readCount = 0,
                books = listOf(secondLibraryBook)
            )
        )
        val requestedLibraries = java.util.concurrent.CopyOnWriteArrayList<String?>()
        val seriesModule = object : SeriesCatalogModule {
            override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int) =
                SeriesCatalogPage()

            override suspend fun loadSeriesDetail(seriesId: String) = resultsByLibrary["library-a"]

            override suspend fun loadSeriesDetail(seriesId: String, libraryId: String?) =
                resultsByLibrary[libraryId].also { requestedLibraries += libraryId }
        }
        val coordinator = AppCoordinator(
            repository = dataSource,
            dispatcher = Dispatchers.Main,
            seriesCatalogModuleResolver = { seriesModule },
            featureAvailabilityResolver = {
                ProviderFeatureAvailability(seriesCatalog = false, seriesDetail = true)
            }
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(
                                LibrarySummary(id = "library-a", name = "Library A"),
                                LibrarySummary(id = "library-b", name = "Library B")
                            ),
                            selectedLibraryId = "library-a",
                            books = listOf(firstLibraryBook),
                            homeBooks = listOf(secondLibraryBook)
                        )
                    ),
                    coordinator = coordinator
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithContentDescription("First Book").performClick()
        composeRule.waitUntil { requestedLibraries.contains("library-a") }
        composeRule.onNodeWithContentDescription("Next book in Shared Series: #2 · Second Book")
            .assertIsEnabled()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { requestedLibraries.contains("library-b") }
        composeRule.onNodeWithContentDescription("Open full-screen cover for Second Book").assertIsDisplayed()
    }

    @Test
    fun homeSeriesCardsAreNotClickableWhenSeriesDetailIsUnavailable() {
        val seriesBook = BookSummary(
            libraryId = "lib-series",
            id = "book-1",
            fileId = "file-1",
            title = "Series Book",
            seriesId = "series-1",
            seriesName = "Test Series",
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource()
        val coordinator = AppCoordinator(
            repository = dataSource,
            dispatcher = Dispatchers.Main,
            featureAvailabilityResolver = {
                ProviderFeatureAvailability(seriesCatalog = false, seriesDetail = false)
            }
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = emptyList(),
                            selectedLibraryId = null,
                            books = emptyList(),
                            homeBooks = listOf(seriesBook),
                            homeShelves = HomeShelfData(
                                seriesBySection = mapOf(HomeSection.ON_DECK to listOf(seriesBook)),
                                isServerProvided = true
                            ),
                            homeShelfPreferences = HomeShelfPreferences(
                                onDeckEnabled = true,
                                source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
                            )
                        )
                    ),
                    coordinator = coordinator
                )
            }
        }

        composeRule.onNodeWithText("Test Series").assertIsDisplayed()
        composeRule.onNodeWithTag("book_card_book-1").assertHasNoClickAction()
    }

    @Test
    fun bookDetailHidesUnavailableSeriesEntryAndDoesNotLoadSeriesDetail() {
        val current = BookSummary(
            libraryId = "lib-series",
            id = "current",
            fileId = "file-current",
            title = "Current Book",
            seriesId = "series-1",
            seriesName = "Test Series",
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            bookDetailResult = BookDetailInfo(book = current)
        }
        val coordinator = AppCoordinator(
            repository = dataSource,
            dispatcher = Dispatchers.Main,
            featureAvailabilityResolver = {
                ProviderFeatureAvailability(seriesCatalog = false, seriesDetail = false)
            }
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-series", name = "Series library")),
                            selectedLibraryId = "lib-series",
                            books = listOf(current)
                        )
                    ),
                    coordinator = coordinator
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithContentDescription("Current Book").performClick()
        composeRule.onNodeWithContentDescription("Open full-screen cover for Current Book").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Open series Test Series").assertCountEquals(0)
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(0, dataSource.seriesDetailLoadCalls) }
    }

    @Test
    fun bookDetailsNavigateToSeriesNeighborsInIndexOrder() {
        fun seriesBook(id: String, title: String, index: Double) = BookSummary(
            libraryId = "lib-1",
            id = id,
            fileId = "file-$id",
            title = title,
            seriesId = "series-1",
            seriesName = "Test Series",
            seriesIndex = index,
            mediaKind = MediaKind.EPUB
        )
        val first = seriesBook("first", "First Book", 1.0)
        val current = seriesBook("current", "Current Book", 2.0)
        val staleCurrent = current.copy(seriesIndex = null)
        val next = seriesBook("next", "Next Book", 3.0)
        val dataSource = InstrumentedFakeDataSource().apply {
            bookDetailResult = BookDetailInfo(book = current)
            seriesDetailResult = SeriesDetailInfo(
                id = "series-1",
                name = "Test Series",
                bookCount = 3,
                readCount = 0,
                books = listOf(next, first, current)
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(staleCurrent)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_libraries").performClick()
        composeRule.onNodeWithContentDescription("Current Book").performClick()
        composeRule.onNodeWithTag("series-neighbor-navigation").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous book in Test Series: #1 \u00B7 First Book")
            .assertIsEnabled()
        composeRule.onNodeWithContentDescription("Next book in Test Series: #3 \u00B7 Next Book")
            .assertIsEnabled()
            .performClick()

        composeRule.onNodeWithContentDescription("Open full-screen cover for Next Book").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("No Next book in Test Series").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Previous book in Test Series: #2 \u00B7 Current Book")
            .assertIsEnabled()
        composeRule.runOnIdle { assertTrue(dataSource.seriesDetailLoadCalls >= 1) }
    }


    @Test
    fun bookDetailsShowSameIndexSeriesBooksAsOtherVersionsBelowSynopsis() {
        fun seriesBook(
            id: String,
            title: String,
            index: Double,
            libraryId: String = "lib-1",
            format: String = "epub",
            mediaKind: MediaKind = MediaKind.EPUB
        ) = BookSummary(
            libraryId = libraryId,
            id = id,
            fileId = "file-$id",
            title = title,
            seriesId = "series-1",
            seriesName = "Test Series",
            seriesIndex = index,
            format = format,
            mediaKind = mediaKind
        )
        val first = seriesBook("first", "First Book", 1.0)
        val current = seriesBook("current", "Current Book", 2.0)
        val audioVersion = seriesBook(
            id = "current-audio",
            title = "Current Book Audio",
            index = 2.0,
            libraryId = "lib-audio",
            format = "m4b",
            mediaKind = MediaKind.AUDIO
        )
        val next = seriesBook("next", "Next Book", 3.0)
        val dataSource = InstrumentedFakeDataSource().apply {
            bookDetailResultsByBookId = mapOf(
                current.id to BookDetailInfo(book = current, synopsis = "Current synopsis"),
                audioVersion.id to BookDetailInfo(book = audioVersion, synopsis = "Audio synopsis")
            )
            seriesDetailResult = SeriesDetailInfo(
                id = "series-1",
                name = "Test Series",
                bookCount = 4,
                readCount = 0,
                books = listOf(audioVersion, next, current, first)
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(
                                LibrarySummary(id = "lib-1", name = "Main"),
                                LibrarySummary(id = "lib-audio", name = "Audio")
                            ),
                            selectedLibraryId = "lib-1",
                            books = listOf(current)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Current Book").performClick()
        composeRule.onNodeWithTag("book-detail-other-versions").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Other versions").assertIsDisplayed()
        composeRule.onNodeWithText("M4B · Audio").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next book in Test Series: #3 · Next Book")
            .assertIsEnabled()
        composeRule.onNodeWithTag("book-detail-other-version-current-audio").performClick()
        composeRule.onNodeWithContentDescription("Open full-screen cover for Current Book Audio").assertIsDisplayed()
        composeRule.onNodeWithText("Audio synopsis").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, dataSource.seriesDetailLoadCalls) }
    }

    @Test
    fun seriesDetailsGroupByPersistentLibraryFormatOrNeither() {
        val first = BookSummary(
            libraryId = "lib-books",
            id = "first",
            fileId = "file-first",
            title = "First Volume",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            seriesId = "series-grouped",
            seriesName = "Grouped Series",
            seriesIndex = 1.0
        )
        val second = first.copy(
            libraryId = "lib-comics",
            id = "second",
            fileId = "file-second",
            title = "Second Volume",
            format = "cbz",
            mediaKind = MediaKind.COMIC,
            seriesIndex = 2.0
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(first, second)
            bookDetailResult = BookDetailInfo(book = first)
            seriesDetailResult = SeriesDetailInfo(
                id = "series-grouped",
                name = "Grouped Series",
                bookCount = 2,
                readCount = 0,
                books = listOf(first, second),
                firstBook = BookDetailInfo(book = first, genres = listOf("Adventure"))
            )
        }
        val preferences = mutableStateOf(AppPreferences())

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(
                                LibrarySummary(id = "lib-books", name = "Books"),
                                LibrarySummary(id = "lib-comics", name = "Comics")
                            ),
                            selectedLibraryId = "lib-books",
                            books = listOf(first, second)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = preferences.value,
                    onAppPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithText("First Volume").performClick()
        composeRule.onNodeWithContentDescription("Open series Grouped Series").performClick()
        composeRule.onNodeWithTag("series-group-by-library").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("series-group-by-format").assertIsNotSelected()

        composeRule.onNodeWithTag("series-group-by-format").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(SeriesGroupingMode.FORMAT, preferences.value.seriesGroupingMode)
        }
        composeRule.onNodeWithTag("series-group-by-library").assertIsNotSelected()
        composeRule.onNodeWithTag("series-group-by-format").assertIsSelected()

        composeRule.onNodeWithTag("series-group-by-format").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(SeriesGroupingMode.NONE, preferences.value.seriesGroupingMode)
        }
    }

    @Test
    fun bookDetailShowsCachedFilesWhileBackgroundRefreshIsPending() {
        val book = BookSummary(
            libraryId = "library",
            id = "cached-detail-book",
            fileId = "cached-detail-file",
            title = "Cached detail book",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )
        val refreshGate = CompletableDeferred<Unit>()
        val cachedDetail = BookDetailInfo(
            book = book,
            availableFiles = listOf(
                BookFileOption(book = book, filename = "cached-copy.epub", sizeBytes = 1024)
            )
        )
        val refreshedDetail = cachedDetail.copy(
            availableFiles = listOf(
                BookFileOption(book = book, filename = "server-copy.epub", sizeBytes = 2048)
            )
        )

        setBookDetailsContent(
            book = book,
            cachedDetailLoader = { cachedDetail },
            detailLoader = {
                refreshGate.await()
                refreshedDetail
            }
        )

        composeRule.onNodeWithTag("book-detail-available-file").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-available-file-name")
            .assertTextEquals("cached-copy.epub")
        val summaryBounds = composeRule.onNodeWithTag("book-detail-available-file")
            .fetchSemanticsNode().boundsInRoot
        val formatBounds = composeRule.onNodeWithTag("book-detail-available-file-format")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(
            summaryBounds.center.y,
            formatBounds.center.y,
            1f
        )

        refreshGate.complete(Unit)
        composeRule.waitUntil {
            composeRule.onAllNodesWithText("server-copy.epub")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("book-detail-available-file-name")
            .assertTextEquals("server-copy.epub")
    }

    @Test
    fun bookDetailReservesFileSummarySlotUntilFirstLoadCompletes() {
        val book = BookSummary(
            libraryId = "library",
            id = "uncached-detail-book",
            fileId = "uncached-detail-file",
            title = "Uncached detail book",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )
        val refreshGate = CompletableDeferred<Unit>()

        setBookDetailsContent(
            book = book,
            cachedDetailLoader = { null },
            detailLoader = {
                refreshGate.await()
                BookDetailInfo(book)
            }
        )

        composeRule.onNodeWithTag("book-detail-available-file-loading").assertIsDisplayed()
        composeRule.onNodeWithText("Loading file details…").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-actions").assertIsDisplayed()
        refreshGate.complete(Unit)
        composeRule.waitUntil {
            composeRule.onAllNodesWithTag("book-detail-available-file-loading")
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun bookDetailShowsStableUnavailableSlotWhenFileDetailsFail() {
        val book = BookSummary(
            libraryId = "library",
            id = "failed-detail-book",
            fileId = "failed-detail-file",
            title = "Failed detail book",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )

        setBookDetailsContent(
            book = book,
            cachedDetailLoader = { null },
            detailLoader = { error("detail unavailable") }
        )

        composeRule.onNodeWithTag("book-detail-available-file-unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("File details unavailable. Pull to refresh.").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-actions").assertIsDisplayed()
    }

    @Test
    fun audiobookSessionHistoryIsIconActionOutsideMoreMenu() {
        val book = BookSummary(
            libraryId = "library",
            id = "history-detail-book",
            fileId = "history-detail-file",
            title = "History detail book",
            format = "m4b",
            mediaKind = MediaKind.AUDIO,
            readStatus = BookReadStatus.READING
        )
        val detail = BookDetailInfo(book)

        setBookDetailsContent(
            book = book,
            cachedDetailLoader = { detail },
            detailLoader = { detail }
        )

        composeRule.onNodeWithTag("book-detail-session-history").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open session history").assertIsDisplayed()
        composeRule.onNodeWithText("Open session history").assertDoesNotExist()
        composeRule.onAllNodesWithTag("book-detail-more").assertCountEquals(0)
        val actionRowBounds = composeRule.onNodeWithTag("book-detail-action-row")
            .fetchSemanticsNode().boundsInRoot
        val historyBounds = composeRule.onNodeWithTag("book-detail-session-history")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(historyBounds.top >= actionRowBounds.top && historyBounds.bottom <= actionRowBounds.bottom)
    }

    @Test
    fun epubSessionHistoryOpensLocalAndServerSections() {
        val book = BookSummary(
            libraryId = "library",
            id = "reading-history-book",
            fileId = "reading-history-file",
            title = "Reading history book",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            readStatus = BookReadStatus.READING
        )
        val detail = BookDetailInfo(book)

        setBookDetailsContent(
            book = book,
            cachedDetailLoader = { detail },
            detailLoader = { detail }
        )

        composeRule.onNodeWithTag("book-detail-session-history").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("book-reading-session-history").assertIsDisplayed()
        composeRule.onNodeWithTag("local-reading-history").assertIsDisplayed()
        composeRule.onNodeWithTag("server-reading-history").assertIsDisplayed()
        composeRule.onNodeWithText("No local reading sessions recorded.").assertIsDisplayed()
        composeRule.onNodeWithTag("book-reading-session-history-close").performClick()
        composeRule.onNodeWithTag("book-detail-session-history").assertIsDisplayed()
    }

    @Test
    fun bookDetailDownloadProgressAppearsDirectlyBelowPrimaryActionRow() {
        val book = BookSummary(
            libraryId = "library",
            id = "progress-detail-book",
            fileId = "progress-detail-file",
            title = "Progress detail book",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )
        val detail = BookDetailInfo(
            book = book,
            availableFiles = listOf(BookFileOption(book = book, filename = "progress.epub"))
        )

        setBookDetailsContent(
            book = book,
            cachedDetailLoader = { detail },
            detailLoader = { detail },
            activeDownloadProgress = 0.42f
        )

        composeRule.onNodeWithTag("book-detail-action-row").assertIsDisplayed()
        composeRule.onNodeWithTag("book-download-status").assertIsDisplayed()
        val actionRowBounds = composeRule.onNodeWithTag("book-detail-action-row")
            .fetchSemanticsNode().boundsInRoot
        val downloadStatusBounds = composeRule.onNodeWithTag("book-download-status")
            .fetchSemanticsNode().boundsInRoot
        val gap = downloadStatusBounds.top - actionRowBounds.bottom
        assertTrue("Download progress should follow the action row, gap=$gap px", gap >= 0f)
        assertTrue(
            "Download progress gap should stay within the action group",
            gap <= with(composeRule.density) { 8.dp.toPx() }
        )
    }

    @Test
    fun bookDetailTagsStartCollapsedAndExpandToShowEveryTag() {
        val book = BookSummary(
            libraryId = "library",
            id = "tagged-book",
            fileId = "tagged-file",
            title = "Tagged book",
            format = "epub",
            mediaKind = MediaKind.EPUB
        )
        val tags = listOf("First tag", "Second tag", "Third tag", "Fourth tag", "Fifth tag")
        composeRule.setContent {
            BookOrbitTheme {
                BookDetails(
                    book = book,
                    openSessionHistory = false,
                    state = BrowserState(
                        serverUrl = "https://books.example.test",
                        libraries = listOf(LibrarySummary("library", "Library")),
                        selectedLibraryId = "library",
                        books = listOf(book)
                    ),
                    modifier = Modifier.fillMaxSize(),
                    coverLoader = { null },
                    detailLoader = { BookDetailInfo(book, tags = tags) },
                    epubImageLibrarySourceLoader = { _, _ -> EpubImageLibrarySourceResult.Unavailable("") },
                    onDownloadForEpubImageLibrary = { _, _ -> },
                    appPreferences = AppPreferences(),
                    sessionHistoryLoader = { emptyList() },
                    onSessionHistoryEntryClick = { _, _ -> },
                    onClearSessionHistory = {},
                    serverReadingSessionsLoader = { BookReadingSessionsResult() },
                    serverReadingAttemptsLoader = { ReadingAttemptsResult() },
                    onBookUserRatingChange = { _, _ -> null },
                    seriesDetailLoader = { null },
                    onRead = {},
                    onPreview = {},
                    onDownload = {},
                    onCancelDownload = {},
                    onDeleteLocalCopy = {},
                    onMarkAsStatus = null,
                    onSeriesSelected = {},
                    onAuthorSelected = {},
                    onBookSelected = {},
                    onGenreSelected = {}
                )
            }
        }

        composeRule.onNodeWithText("Tags").performScrollTo().assertIsDisplayed()
        tags.forEach { tag -> composeRule.onAllNodesWithText(tag).assertCountEquals(0) }
        composeRule.onNodeWithContentDescription("Expand Tags").performClick()
        tags.forEach { tag -> composeRule.onNodeWithText(tag).assertIsDisplayed() }
        composeRule.onNodeWithContentDescription("Collapse Tags").performClick()
        tags.forEach { tag -> composeRule.onAllNodesWithText(tag).assertCountEquals(0) }
    }

    @Test
    fun collapsibleTagGroupStartsClosedAndTogglesAllTags() {
        val tags = listOf("First tag", "Second tag", "Third tag", "Fourth tag", "Fifth tag")
        composeRule.setContent {
            BookOrbitTheme {
                DetailLabelGroup(
                    title = "Tags",
                    labels = tags,
                    collapsible = true,
                    initiallyCollapsed = true
                )
            }
        }

        composeRule.onNodeWithText("Tags").assertIsDisplayed()
        tags.forEach { tag -> composeRule.onAllNodesWithText(tag).assertCountEquals(0) }
        composeRule.onNodeWithContentDescription("Expand Tags").performClick()
        tags.forEach { tag -> composeRule.onNodeWithText(tag).assertIsDisplayed() }
        composeRule.onNodeWithContentDescription("Collapse Tags").performClick()
        tags.forEach { tag -> composeRule.onAllNodesWithText(tag).assertCountEquals(0) }
    }

    @Test
    fun nonCollapsibleLabelGroupRemainsVisibleAndClickable() {
        var selectedLabel: String? = null
        composeRule.setContent {
            BookOrbitTheme {
                DetailLabelGroup(
                    title = "Genres",
                    labels = listOf("Science fiction"),
                    onLabelClick = { selectedLabel = it }
                )
            }
        }

        composeRule.onNodeWithText("Science fiction").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals("Science fiction", selectedLabel) }
        composeRule.onAllNodesWithContentDescription("Expand Genres").assertCountEquals(0)
    }

    @Test
    fun seriesSectionHeadersToggleIndependentlyAndStayVisible() {
        val sections = listOf("books", "comics")
        val collapsedKeys = mutableStateOf(emptySet<String>())

        composeRule.setContent {
            BookOrbitTheme {
                Column {
                    sections.forEach { key ->
                        val collapsed = key in collapsedKeys.value
                        SeriesBookSectionHeader(
                            sectionKey = key,
                            label = key,
                            collapsible = true,
                            collapsed = collapsed,
                            onToggle = {
                                collapsedKeys.value = toggledSeriesSectionKeys(collapsedKeys.value, key)
                            }
                        )
                        if (!collapsed) Text("$key contents", modifier = Modifier.testTag("$key-contents"))
                    }
                    SeriesBookSectionHeader(
                        sectionKey = "single",
                        label = "single",
                        collapsible = false,
                        collapsed = false,
                        onToggle = {}
                    )
                    Text("single contents", modifier = Modifier.testTag("single-contents"))
                }
            }
        }

        composeRule.onNodeWithTag("books-contents").assertIsDisplayed()
        composeRule.onNodeWithTag("comics-contents").assertIsDisplayed()
        composeRule.onNodeWithTag("single-contents").assertIsDisplayed()
        composeRule.onAllNodesWithTag("series-section-toggle-single").assertCountEquals(0)

        composeRule.onNodeWithContentDescription("Collapse books").assertHasClickAction().performClick()
        composeRule.onNodeWithTag("series-section-books").assertIsDisplayed()
        composeRule.onNodeWithTag("books-contents").assertDoesNotExist()
        composeRule.onNodeWithTag("comics-contents").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Expand books").assertHasClickAction().performClick()
        composeRule.onNodeWithTag("books-contents").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Collapse comics").performClick()
        composeRule.onNodeWithTag("books-contents").assertIsDisplayed()
        composeRule.onNodeWithTag("comics-contents").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Expand comics").performClick()
        composeRule.onNodeWithTag("comics-contents").assertIsDisplayed()
    }

    @Test
    fun singleSeriesSectionIsNotCollapsibleForLibraryOrFormatGrouping() {
        val first = BookSummary(
            libraryId = "lib-only",
            id = "single-first",
            fileId = "file-single-first",
            title = "Single Section One",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            seriesId = "series-single-section",
            seriesName = "Single Section Series",
            seriesIndex = 1.0
        )
        val second = first.copy(
            id = "single-second",
            fileId = "file-single-second",
            title = "Single Section Two",
            seriesIndex = 2.0
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(first, second)
            bookDetailResult = BookDetailInfo(book = first)
            seriesDetailResult = SeriesDetailInfo(
                id = "series-single-section",
                name = "Single Section Series",
                bookCount = 2,
                readCount = 0,
                books = listOf(first, second),
                firstBook = BookDetailInfo(
                    book = first,
                    tags = listOf("Series tag one", "Series tag two", "Series tag three", "Series tag four", "Series tag five")
                )
            )
        }
        val preferences = mutableStateOf(AppPreferences())

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-only", name = "Only Library")),
                            selectedLibraryId = "lib-only",
                            books = listOf(first, second)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = preferences.value,
                    onAppPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithText("Single Section One").performClick()
        composeRule.onNodeWithContentDescription("Open series Single Section Series").performClick()
        composeRule.onNodeWithText("Single Section One").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("series-section-lib-only").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("series-section-toggle-lib-only").assertCountEquals(0)
        composeRule.onNodeWithTag("series-group-by-format").performScrollTo().performClick()
        composeRule.onNodeWithTag("series-section-epub").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("series-section-toggle-epub").assertCountEquals(0)
        composeRule.onNodeWithText("Single Section Two").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tags").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Series tag one").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Expand Tags").performClick()
        listOf("Series tag one", "Series tag two", "Series tag three", "Series tag four", "Series tag five")
            .forEach { tag -> composeRule.onNodeWithText(tag).assertIsDisplayed() }
        composeRule.onNodeWithContentDescription("Collapse Tags").performClick()
        composeRule.onAllNodesWithText("Series tag one").assertCountEquals(0)
    }

    @Test
    fun offlineSeriesOpenedFromSecondaryBookUsesCachedBooksFromEveryLibrary() {
        val primary = BookSummary(
            libraryId = "lib-primary",
            id = "primary-volume",
            fileId = "file-primary-volume",
            title = "Primary Volume",
            seriesId = "series-shared",
            seriesName = "Shared Series",
            seriesIndex = 1.0,
            format = "epub",
            mediaKind = MediaKind.EPUB,
            localPath = "/downloads/primary-volume.epub"
        )
        val secondary = BookSummary(
            libraryId = "lib-secondary",
            id = "secondary-volume",
            fileId = "file-secondary-volume",
            title = "Secondary Volume",
            seriesId = "series-shared",
            seriesName = "Shared Series",
            seriesIndex = 2.0,
            format = "cbz",
            mediaKind = MediaKind.COMIC,
            localPath = "/downloads/secondary-volume.cbz"
        )
        val dataSource = InstrumentedFakeDataSource()

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(
                                LibrarySummary(id = "lib-primary", name = "Primary"),
                                LibrarySummary(id = "lib-secondary", name = "Secondary")
                            ),
                            selectedLibraryId = "lib-primary",
                            books = listOf(primary),
                            homeBooks = listOf(primary, secondary),
                            isOfflineSnapshot = true
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Secondary Volume")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithContentDescription("Open series Shared Series").performClick()

        composeRule.onNodeWithTag("series-section-lib-primary").assertIsDisplayed()
        composeRule.onNodeWithTag("series-section-lib-secondary").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Primary Volume").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Secondary Volume").assertIsDisplayed()
    }

    @Test
    fun downloadedBookDetailsShowDirectDeleteWhenItIsTheOnlyOverflowAction() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-downloaded",
            fileId = "file-downloaded",
            title = "Downloaded Book",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            localPath = "/downloads/downloaded.epub"
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(book)
            bookDetailResult = BookDetailInfo(
                book = book,
                availableFiles = listOf(
                    BookFileOption(book = book, filename = "downloaded.epub")
                )
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Downloaded Book").performClick()
        composeRule.onAllNodesWithTag("book-detail-more").assertCountEquals(0)
        composeRule.onNodeWithTag("book-detail-delete-local").assertIsDisplayed()
        val actionBounds = composeRule.onNodeWithTag("book-detail-actions")
            .fetchSemanticsNode().boundsInRoot
        val deleteBounds = composeRule.onNodeWithTag("book-detail-delete-local")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(actionBounds.right, deleteBounds.right, 1f)
        composeRule.onNodeWithContentDescription("Delete local").performClick()
        composeRule.onNodeWithTag("book-detail-delete-file-picker").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-delete-file-picker-confirm").performClick()
        composeRule.onNodeWithText("Delete local copy?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun outdatedDownloadedBookDetailsKeepUpdateAndDeleteInMore() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-outdated-download",
            fileId = "file-outdated-download",
            title = "Updated Book",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            localPath = "/downloads/updated-book.epub",
            downloadedSourceUpdatedAtMillis = 100L,
            updatedAtMillis = 200L
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(book)
            bookDetailResult = BookDetailInfo(book)
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Updated Book").performClick()
        composeRule.onAllNodesWithTag("book-detail-delete-local").assertCountEquals(0)
        composeRule.onAllNodesWithText("Update local").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("More book actions").performClick()
        composeRule.onNodeWithText("Update local").assertIsDisplayed()
        composeRule.onNodeWithText("Delete local").assertIsDisplayed()
        composeRule.onNodeWithText("Update local").performClick()
        composeRule.waitUntil { dataSource.downloadedBooks == listOf(book) }
    }

    @Test
    fun currentlyReadingCardExposesRemoveAction() {
        val dataSource = InstrumentedFakeDataSource()
        val current = BookSummary(
            libraryId = "lib-1",
            id = "book-current",
            fileId = "file-current",
            title = "Current Book",
            mediaKind = MediaKind.EPUB,
            readStatus = BookReadStatus.READING,
            progressPercent = 35f,
            lastReadAtMillis = 100L
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(current)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Currently reading").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("More options for Current Book")[0].performClick()
        composeRule.onNodeWithText("Mark as...").assertIsDisplayed()
        composeRule.onAllNodesWithText("Mark as read").assertCountEquals(0)
        composeRule.onAllNodesWithText("Mark as unread").assertCountEquals(0)
        composeRule.onNodeWithText("Mark as...").performClick()
        listOf("Unread", "Want to read", "Reading", "Rereading", "On hold", "Abandoned", "Read", "Skimmed")
            .forEach { status -> composeRule.onNodeWithText(status).assertIsDisplayed() }
        composeRule.onNodeWithTag("book-detail-status-on_hold").performClick()
        composeRule.waitUntil { dataSource.readingStatusUpdates == listOf(current to BookReadStatus.ON_HOLD) }

        composeRule.onAllNodesWithContentDescription("More options for Current Book")[0].performClick()
        composeRule.onNodeWithText("Mark as...").performClick()
        composeRule.onNodeWithTag("book-detail-status-read").performClick()
        composeRule.waitUntil { dataSource.markedReadBooks == listOf(current) }

        composeRule.onAllNodesWithTag("book_card_${current.id}")[0].performTouchInput { longClick() }
        composeRule.onNodeWithText("Mark as...").assertIsDisplayed()
        composeRule.onAllNodesWithText("Mark as read").assertCountEquals(0)

    }

    @Test
    fun librarySelectionModeUsesNormalTapToAddAndRemoveBooks() {
        val first = BookSummary(
            libraryId = "lib-1",
            id = "selection-first",
            fileId = "file-selection-first",
            title = "Selection First",
            mediaKind = MediaKind.EPUB
        )
        val second = first.copy(
            id = "selection-second",
            fileId = "file-selection-second",
            title = "Selection Second"
        )
        val dataSource = InstrumentedFakeDataSource()

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(first, second),
                            booksTotal = 2,
                            isCatalogComplete = true
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Main").performClick()
        composeRule.onNodeWithText("Browse").performClick()

        val firstCard = composeRule.onNode(
            hasTestTag("book_card_${first.id}") and hasAnyAncestor(hasTestTag("library_page_browse"))
        )
        val secondCard = composeRule.onNode(
            hasTestTag("book_card_${second.id}") and hasAnyAncestor(hasTestTag("library_page_browse"))
        )
        firstCard.performTouchInput { longClick() }
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        secondCard.performClick()
        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
        secondCard.performClick()
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
    }

    @Test
    fun homePullDownTriggersBrowserRefresh() {
        val dataSource = InstrumentedFakeDataSource()

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("home_pull_to_refresh").performTouchInput { swipeDown() }

        composeRule.waitUntil { dataSource.loadLibrariesCalls == 1 }
    }

    @Test
    fun pullToRefreshIndicatorRemainsVisibleUntilRefreshCompletes() {
        val isRefreshing = mutableStateOf(false)

        composeRule.setContent {
            BookOrbitTheme {
                PullToRefreshLayout(
                    isRefreshing = isRefreshing.value,
                    onRefresh = { isRefreshing.value = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("test_pull_to_refresh")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {}
                }
            }
        }

        composeRule.onNodeWithTag("test_pull_to_refresh").performTouchInput { swipeDown() }

        composeRule.waitUntil { isRefreshing.value }
        composeRule.onNodeWithTag("pull_to_refresh_indicator").assertIsDisplayed()

        composeRule.runOnIdle { isRefreshing.value = false }
        composeRule.onNodeWithTag("pull_to_refresh_indicator").assertIsNotDisplayed()
    }

    @Test
    fun genericOpdsHomeUsesUnscopedLocalBooksAndShowsCurrentlyReading() {
        val downloaded = BookSummary(
            libraryId = "",
            id = "opds-feed-download",
            fileId = "opds-feed-download",
            title = "OPDS Local Download",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            readStatus = BookReadStatus.READING,
            progressPercent = 35f,
            lastReadAtMillis = 100L,
            localPath = "/downloads/opds-local.epub"
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            localBooksResult = listOf(downloaded)
        }
        val homeModule = object : HomeShelfModule {
            override val usesLocalBooksAsHome = true
            override suspend fun loadCachedHomeBooks() = emptyList<BookSummary>()
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://opds.example.test/feed",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Library")),
                            selectedLibraryId = "lib-1",
                            books = emptyList(),
                            homeShelves = HomeShelfData(
                                isServerProvided = true,
                                booksBySection = mapOf(
                                    HomeSection.ON_DECK to listOf(downloaded.copy(id = "hidden-on-deck", title = "Hidden on deck")),
                                    HomeSection.WANT_TO_READ to listOf(downloaded.copy(id = "hidden-want-to-read", title = "Hidden want to read")),
                                    HomeSection.RECENTLY_ADDED_BOOKS to listOf(downloaded.copy(id = "hidden-recently-added", title = "Hidden recently added")),
                                    HomeSection.RECENTLY_RELEASED_BOOKS to listOf(downloaded.copy(id = "hidden-recently-released", title = "Hidden recently released")),
                                    HomeSection.RECENTLY_READ to listOf(downloaded.copy(id = "hidden-recently-read", title = "Hidden recently read"))
                                ),
                                seriesBySection = mapOf(
                                    HomeSection.RECENTLY_UPDATED_SERIES to listOf(
                                        downloaded.copy(id = "hidden-recently-updated-series", seriesId = "hidden-series", seriesName = "Hidden updated series")
                                    )
                                )
                            )
                        )
                    ),
                    coordinator = AppCoordinator(
                        dataSource,
                        Dispatchers.Main,
                        homeShelfModuleResolver = { homeModule }
                    )
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("OPDS Local Download").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Continue reading").assertIsDisplayed()
        composeRule.onNodeWithText("Local books").assertIsDisplayed()
        composeRule.onAllNodesWithText("Currently reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("On deck").assertCountEquals(0)
        composeRule.onAllNodesWithText("Want to read").assertCountEquals(0)
        composeRule.onAllNodesWithText("Recently added books").assertCountEquals(0)
        composeRule.onAllNodesWithText("Recently released books").assertCountEquals(0)
        composeRule.onAllNodesWithText("Recently updated series").assertCountEquals(0)
        composeRule.onAllNodesWithText("Recently read books").assertCountEquals(0)
        composeRule.onAllNodesWithText("Home").assertCountEquals(2)
        composeRule.onAllNodesWithText("No books found in this library.").assertCountEquals(0)

        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithTag("more-menu-last-item").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("local_books_pull_to_refresh").assertIsDisplayed()
        composeRule.onAllNodesWithText("No books found in this library.").assertCountEquals(0)
    }

    @Test
    fun genericOpdsHomeLocalBooksGridFitsWithinTwoRowsWithoutHorizontalScrolling() {
        val localBooks = (0 until 12).map { index ->
            BookSummary(
                libraryId = "",
                id = "opds-grid-$index",
                fileId = "opds-grid-file-$index",
                title = "Grid Book ${index.toString().padStart(2, '0')}",
                format = "epub",
                mediaKind = MediaKind.EPUB,
                readStatus = BookReadStatus.UNREAD,
                localPath = "/downloads/grid-$index.epub"
            )
        }
        val dataSource = InstrumentedFakeDataSource().apply {
            localBooksResult = localBooks
        }
        val homeModule = object : HomeShelfModule {
            override val usesLocalBooksAsHome = true
            override suspend fun loadCachedHomeBooks() = emptyList<BookSummary>()
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://opds.example.test/feed",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Library")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(
                        dataSource,
                        Dispatchers.Main,
                        homeShelfModuleResolver = { homeModule }
                    )
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("home_local_books_grid").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home_local_books_grid").performScrollTo().assertIsDisplayed()
        val gridBounds = composeRule.onNodeWithTag("home_local_books_grid").fetchSemanticsNode().boundsInRoot
        val displayedCards = (0 until 12).mapNotNull { index ->
            composeRule.onAllNodesWithTag("book_card_opds-grid-$index")
                .fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        }
        assertTrue(displayedCards.isNotEmpty())
        assertTrue(displayedCards.map { it.top }.distinct().size in 1..2)
        displayedCards.forEach { bounds ->
            assertTrue(bounds.right <= gridBounds.right + 1f)
        }
    }

    @Test
    fun genericOpdsHomeShowsLocalBooksEmptyStateInsteadOfLibraryEmptyState() {
        val dataSource = InstrumentedFakeDataSource()
        val homeModule = object : HomeShelfModule {
            override val usesLocalBooksAsHome = true
            override suspend fun loadCachedHomeBooks() = emptyList<BookSummary>()
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://opds.example.test/feed",
                            libraries = emptyList(),
                            selectedLibraryId = null,
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(
                        dataSource,
                        Dispatchers.Main,
                        homeShelfModuleResolver = { homeModule }
                    )
                )
            }
        }

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("No local books found.").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Local books").assertIsDisplayed()
        composeRule.onAllNodesWithText("No books found in this library.").assertCountEquals(0)
        composeRule.onAllNodesWithText("Home").assertCountEquals(2)
    }

    @Test
    fun homeLocalShelfAggregatesServerAndLibraryShelfScopesDownloads() {
        val mainLocal = BookSummary(
            libraryId = "lib-1",
            id = "local-main",
            fileId = "file-main",
            title = "Main Local",
            localPath = "/local/main.epub",
            mediaKind = MediaKind.EPUB,
            readStatus = BookReadStatus.READING
        )
        val mangaLocal = BookSummary(
            libraryId = "lib-2",
            id = "local-manga",
            fileId = "file-manga",
            title = "Manga Local",
            localPath = "/local/manga.cbz",
            mediaKind = MediaKind.COMIC
        )
        val unreadLocal = mainLocal.copy(
            id = "local-unread",
            fileId = "file-unread",
            title = "Unread Local",
            localPath = "/local/unread.epub",
            readStatus = BookReadStatus.UNREAD
        )
        val finishedLocal = mainLocal.copy(
            id = "local-finished",
            fileId = "file-finished",
            title = "Finished Local",
            localPath = "/local/finished.epub",
            readStatus = BookReadStatus.READ,
            isRead = true
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            localBooksResult = listOf(mainLocal, mangaLocal, unreadLocal, finishedLocal)
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(
                                LibrarySummary(id = "lib-1", name = "Main"),
                                LibrarySummary(id = "lib-2", name = "Manga")
                            ),
                            selectedLibraryId = "lib-1",
                            books = listOf(mainLocal),
                            homeBooks = listOf(mainLocal)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Local books").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cover for Main Local").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cover for Manga Local").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cover for Unread Local").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cover for Finished Local").assertIsDisplayed()
        composeRule.onNodeWithText("Currently reading").assertIsDisplayed()
        composeRule.onNodeWithText("See all").performClick()
        composeRule.onNodeWithContentDescription("Main Local").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Manga Local").assertIsDisplayed()

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Local books").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cover for Main Local").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Cover for Manga Local").assertCountEquals(0)
    }

    @Test
    fun localBooksShowsActiveAndFailedDownloadRows() {
        val active = BookSummary(
            libraryId = "lib-1",
            id = "download-active",
            fileId = "download-active",
            title = "Active Download",
            filename = "Chapter 02.mp3",
            mediaKind = MediaKind.EPUB
        )
        val failed = BookSummary(
            libraryId = "lib-1",
            id = "download-failed",
            fileId = "download-failed",
            title = "Failed Download",
            mediaKind = MediaKind.EPUB
        )
        val secondActive = active.copy(
            id = "download-active-2",
            fileId = "download-active-2",
            title = "Second Active Download",
            filename = "Chapter 03.mp3"
        )
        val dataSource = InstrumentedFakeDataSource()
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(active, secondActive, failed),
                            homeBooks = listOf(active, secondActive, failed),
                            downloadingFileIds = setOf("download-active", "download-active-2"),
                            downloadProgressByFileId = mapOf("download-active" to 0.5f),
                            failedDownloadFileIds = setOf("download-failed")
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        composeRule.onNodeWithTag("browser_navigation_my").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                "2 downloading · 1 failed"
            )
        )
        composeRule.onNodeWithText("2 downloading · 1 failed").assertIsDisplayed()
        clickMyPageItem("my-page-downloads")
        composeRule.onNodeWithTag("local-downloads-section").assertIsDisplayed()
        composeRule.onNodeWithText("2 downloading").assertIsDisplayed()
        composeRule.onNodeWithText("Active Download").assertIsDisplayed()
        composeRule.onNodeWithText("Chapter 02.mp3").assertIsDisplayed()
        composeRule.onNodeWithText("Downloading · 50%").assertIsDisplayed()
        composeRule.onAllNodesWithText("Cancel").assertCountEquals(2)
        composeRule.onNodeWithText("Clear all").assertIsDisplayed()
        composeRule.onNodeWithTag("download-row-download-active-title").assertIsDisplayed()
        composeRule.onNodeWithTag("download-row-download-active-progress").assertIsDisplayed()
        composeRule.onNodeWithTag("download-row-download-active-action").assertIsDisplayed()
        val progressBounds = composeRule.onNodeWithTag("download-row-download-active-progress")
            .fetchSemanticsNode().boundsInRoot
        val actionBounds = composeRule.onNodeWithTag("download-row-download-active-action")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(actionBounds.left >= progressBounds.right - 1f)
        composeRule.onNodeWithTag("local-downloads-list")
            .performScrollToNode(hasTestTag("download-row-download-failed-title"))
        composeRule.onNodeWithText("Failed Download").assertIsDisplayed()
        composeRule.onNodeWithText("Download failed").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Collapse downloads").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Active Download").assertIsNotDisplayed()
        composeRule.onNodeWithContentDescription("Expand downloads").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("local-downloads-list")
            .performScrollToNode(hasTestTag("download-row-download-active-title"))
        composeRule.onNodeWithText("Active Download").assertIsDisplayed()
    }

    @Test
    fun localBooksHidesDownloadSectionWhenNoTransfersExist() {
        val dataSource = InstrumentedFakeDataSource()
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList(),
                            homeBooks = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-downloads")
        composeRule.onAllNodesWithTag("local-downloads-section").assertCountEquals(0)
    }

    @Test
    fun localBooksMultiSelectConfirmsAndReconcilesPartialFailure() {
        val first = BookSummary(
            libraryId = "lib-1",
            id = "local-delete-1",
            fileId = "file-delete-1",
            title = "Local Delete One",
            localPath = "/local/delete-one.epub",
            mediaKind = MediaKind.EPUB
        )
        val second = BookSummary(
            libraryId = "lib-1",
            id = "local-delete-2",
            fileId = "file-delete-2",
            title = "Local Delete Two",
            localPath = "/local/delete-two.epub",
            mediaKind = MediaKind.EPUB
        )
        val third = BookSummary(
            libraryId = "lib-1",
            id = "local-delete-3",
            fileId = "file-delete-3",
            title = "Local Delete Three",
            localPath = "/local/delete-three.epub",
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            localBooksResult = listOf(first, second, third)
            deleteLocalErrorsByBookId = mapOf(
                third.id to IllegalStateException("File is locked.")
            )
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = AppPreferences(confirmDeleteLocalCopy = true)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-downloads")
        composeRule.onNodeWithContentDescription("More options for Local Delete One").performClick()
        composeRule.onNodeWithText("Delete local").assertIsDisplayed()
        composeRule.onNodeWithText("Delete local").performClick()
        composeRule.onNodeWithText("Delete local copy?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithContentDescription("Local Delete One", substring = true)
            .performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription("Local Delete Two", substring = true)
            .performClick()
        composeRule.onNodeWithContentDescription("Local Delete Three", substring = true)
            .performClick()
        composeRule.onNodeWithText("3 selected").assertIsDisplayed()

        composeRule.onNodeWithText("Delete local").performClick()
        composeRule.onNodeWithText("Delete 3 local copies?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("3 selected").assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(dataSource.deletedLocalBooks.isEmpty()) }

        composeRule.onNodeWithText("Delete local").performClick()
        composeRule.onNodeWithTag("confirm-delete-local-copies").performClick()
        composeRule.waitUntil { dataSource.deletedLocalBooks == listOf(first, second) }
        composeRule.onAllNodesWithContentDescription("Local Delete One", substring = true)
            .assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Local Delete Two", substring = true)
            .assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Local Delete Three", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Removed 2 of 3 local copies. 1 could not be removed.")
            .assertIsDisplayed()
    }

    @Test
    fun dismissibleMessageSupportsCloseButtonAndHorizontalSwipe() {
        val showCloseMessage = mutableStateOf(true)
        val showSwipeMessage = mutableStateOf(true)
        composeRule.setContent {
            BookOrbitTheme {
                Column {
                    if (showCloseMessage.value) {
                        OrbitMessage("Close this message", onDismiss = { showCloseMessage.value = false })
                    }
                    if (showSwipeMessage.value) {
                        OrbitMessage("Swipe this message", onDismiss = { showSwipeMessage.value = false })
                    }
                }
            }
        }

        composeRule.onAllNodesWithContentDescription("Dismiss message")[0].performClick()
        composeRule.onAllNodesWithText("Close this message").assertCountEquals(0)
        composeRule.onNodeWithText("Swipe this message").performTouchInput { swipeLeft() }
        composeRule.waitUntil { !showSwipeMessage.value }
        composeRule.onAllNodesWithText("Swipe this message").assertCountEquals(0)
    }

    @Test
    fun bookDetailAuthorOpensAuthorDestination() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-author",
            fileId = "file-author",
            title = "Author's Book",
            author = "Test Author",
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(book)
            authorCatalogPages[0] = AuthorCatalogPage(
                items = listOf(AuthorSummary(id = "author-test", name = "Test Author")),
                total = 1,
                page = 0,
                size = 1
            )
            authorBooksResult = AuthorBooksPage(
                author = AuthorSummary(id = "author-test", name = ""),
                total = 1,
                page = 0,
                size = 1
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Author's Book").performClick()
        composeRule.onNodeWithContentDescription("Open author Test Author").performClick()
        composeRule.waitUntil {
            composeRule.onAllNodesWithText("Author").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Test Author").assertIsDisplayed()
        composeRule.onNodeWithText("1 books").assertIsDisplayed()
    }

    @Test
    fun homeSearchAndMyActionsOpenNativePages() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_search").performClick()
        composeRule.onNodeWithText("Search your library").assertIsDisplayed()
        composeRule.onAllNodesWithTag("book_orbit_top_bar_back").assertCountEquals(0)
        composeRule.onNodeWithTag("browser_navigation_home").performClick()
        composeRule.onAllNodesWithText("Search your library").assertCountEquals(0)
        openMyPage()
        composeRule.onNodeWithTag("my-page-section-activity").assertIsDisplayed()
        scrollMyPageTo("my-page-achievements")
        composeRule.onNodeWithTag("my-page-achievements").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page")
            .performScrollToNode(hasTestTag("my-page-section-app"))
        composeRule.onNodeWithTag("my-page-options").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-faq").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-about").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page")
            .performScrollToNode(hasTestTag("my-page-section-account"))
        composeRule.onNodeWithTag("my-page-change-server").assertIsDisplayed()
        composeRule.onNodeWithTag("my-page-session-action").assertIsDisplayed()
        clickMyPageItem("my-page-about")
        composeRule.onNodeWithText("Lagrange Reader").assertIsDisplayed()
        composeRule.onNodeWithText(
            "An independent Android app for reading and listening to books hosted on BookOrbit."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Not an official BookOrbit application")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("about-screen")
            .performScrollToNode(hasText("Acknowledgements"))
        composeRule.onNodeWithText("Acknowledgements").assertIsDisplayed()
        composeRule.onNodeWithTag("about-screen")
            .performScrollToNode(hasText("Project links"))
        composeRule.onNodeWithText("Project links").assertIsDisplayed()

        composeRule.onNodeWithTag("browser_navigation_libraries").assertIsDisplayed()
        openMyPage()
        scrollMyPageTo("my-page-downloads")
        composeRule.onNodeWithTag("my-page-downloads").assertIsDisplayed()
        scrollMyPageTo("my-page-collections")
        composeRule.onNodeWithTag("my-page-collections").assertIsDisplayed()
        scrollMyPageTo("my-page-series")
        composeRule.onNodeWithTag("my-page-series").assertIsDisplayed()
        scrollMyPageTo("my-page-authors")
        composeRule.onNodeWithTag("my-page-authors").assertIsDisplayed()
        composeRule.onAllNodesWithText("Smart scopes").assertCountEquals(0)
        clickMyPageItem("my-page-collections")
        composeRule.onNodeWithTag("collections_catalog_screen").assertIsDisplayed()
    }

    @Test
    fun optionsPresentApplicationSettingCategories() {
        composeRule.setContent {
            BookOrbitTheme {
                OptionsScreen(
                    preferences = AppPreferences(),
                    onPreferencesChange = {}
                )
            }
        }

        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithText("General").assertIsDisplayed()
        composeRule.onNodeWithText("Library").assertIsDisplayed()
        composeRule.onNodeWithText("Reader").assertIsDisplayed()
        composeRule.onNodeWithText("Downloads & Offline").assertIsDisplayed()
        composeRule.onNodeWithText("Network & Sync").assertIsDisplayed()
    }

    @Test
    fun automaticDownloadsRemainDisabledUntilBothConfirmationsComplete() {
        val policy = mutableStateOf(
            AutomaticDownloadPolicy(
                profileId = "profile",
                serverUrl = "https://books.example.test",
                storageScopeId = "account",
                scope = AutomaticDownloadScope.ALL_LIBRARIES
            )
        )
        var saves = 0
        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AutomaticBookDownloadConfiguration(
                        policy = policy.value,
                        libraries = listOf(LibrarySummary("books", "Books")),
                        status = AutomaticDownloadStatus(),
                        onPolicyChange = {
                            saves += 1
                            policy.value = it
                        },
                        onSyncNow = {},
                        onCancel = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("automatic-download-reserve")
            .performScrollTo().performTextReplacement("0.5")
        composeRule.onNodeWithTag("automatic-download-maximum")
            .performScrollTo().performTextReplacement("0")
        composeRule.onNodeWithTag("automatic-download-enabled").performScrollTo().performClick()
        composeRule.onNodeWithTag("automatic-download-review-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Reserved minimum free space: 0.5 GB").assertIsDisplayed()
        composeRule.onNodeWithText("Maximum local-book storage: No limit").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(0, saves)
            assertEquals(false, policy.value.enabled)
        }

        composeRule.onNodeWithTag("automatic-download-review-continue").performClick()
        composeRule.onNodeWithTag("automatic-download-consent-dialog").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, saves) }
        composeRule.onNodeWithTag("automatic-download-confirm-enable").performClick()
        composeRule.runOnIdle {
            assertEquals(1, saves)
            assertEquals(true, policy.value.enabled)
            assertEquals(512L * 1024L * 1024L, policy.value.reserveBytes)
            assertEquals(0L, policy.value.maximumBytes)
        }
    }

    @Test
    fun cancellingAutomaticDownloadConfirmationIsInertAndEmptyScopeIsBlocked() {
        val policy = mutableStateOf(
            AutomaticDownloadPolicy(
                profileId = "profile",
                serverUrl = "https://books.example.test",
                storageScopeId = "account"
            )
        )
        var saves = 0
        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AutomaticBookDownloadConfiguration(
                        policy = policy.value,
                        libraries = emptyList(),
                        status = AutomaticDownloadStatus(),
                        onPolicyChange = { saves += 1; policy.value = it },
                        onSyncNow = {},
                        onCancel = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("automatic-download-enabled").performScrollTo().performClick()
        composeRule.onNodeWithTag("automatic-download-activation-error").assertIsDisplayed()
        composeRule.onAllNodesWithTag("automatic-download-review-dialog").assertCountEquals(0)
        composeRule.runOnIdle { assertEquals(0, saves) }

        composeRule.onNodeWithTag("automatic-download-scope-all").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, saves) }
        saves = 0
        composeRule.onNodeWithTag("automatic-download-enabled").performScrollTo().performClick()
        composeRule.onNodeWithTag("automatic-download-review-continue").performClick()
        pressBack()
        composeRule.onAllNodesWithTag("automatic-download-consent-dialog").assertCountEquals(0)
        composeRule.runOnIdle {
            assertEquals(0, saves)
            assertEquals(false, policy.value.enabled)
        }
    }

    @Test
    fun automaticCleanupRequiresConfirmationEvenWhenDownloadsAreDisabled() {
        val policy = mutableStateOf(
            AutomaticDownloadPolicy(
                profileId = "profile",
                serverUrl = "https://books.example.test",
                storageScopeId = "account"
            )
        )
        var saves = 0
        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AutomaticBookDownloadConfiguration(
                        policy = policy.value,
                        libraries = emptyList(),
                        status = AutomaticDownloadStatus(),
                        onPolicyChange = { saves += 1; policy.value = it },
                        onSyncNow = {},
                        onCancel = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("automatic-download-removal").performScrollTo().performClick()
        composeRule.onNodeWithTag("automatic-download-risk-dialog").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, saves) }
        composeRule.onNodeWithTag("automatic-download-confirm-risky-change").performClick()
        composeRule.runOnIdle {
            assertEquals(1, saves)
            assertEquals(true, policy.value.automaticRemovalEnabled)
        }
    }

    @Test
    fun automaticDownloadEnableConfirmationRejectsChangedAccountOwner() {
        val policy = mutableStateOf(
            AutomaticDownloadPolicy(
                profileId = "profile",
                serverUrl = "https://books.example.test",
                storageScopeId = "account-a",
                scope = AutomaticDownloadScope.ALL_LIBRARIES
            )
        )
        val liveOwner = mutableStateOf(policy.value.ownerKey())
        var saves = 0
        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AutomaticBookDownloadConfiguration(
                        policy = policy.value,
                        libraries = listOf(LibrarySummary("books", "Books")),
                        status = AutomaticDownloadStatus(),
                        onPolicyChange = { saves += 1; policy.value = it },
                        ownerIsCurrent = {
                            automaticDownloadOwnersMatch(it, liveOwner.value)
                        },
                        onSyncNow = {},
                        onCancel = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("automatic-download-enabled").performScrollTo().performClick()
        composeRule.onNodeWithTag("automatic-download-review-continue").performClick()
        composeRule.runOnIdle {
            liveOwner.value = liveOwner.value.copy(storageScopeId = "account-b")
        }
        composeRule.onNodeWithTag("automatic-download-confirm-enable").performClick()

        composeRule.onAllNodesWithTag("automatic-download-consent-dialog").assertCountEquals(0)
        composeRule.onNodeWithTag("automatic-download-activation-error").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(0, saves)
            assertEquals(false, policy.value.enabled)
        }
    }

    @Test
    fun automaticDownloadRiskConfirmationRejectsChangedProfileOwner() {
        val policy = mutableStateOf(
            AutomaticDownloadPolicy(
                profileId = "profile-a",
                serverUrl = "https://books.example.test",
                storageScopeId = "account-a",
                automaticRemovalEnabled = false
            )
        )
        val liveOwner = mutableStateOf(policy.value.ownerKey())
        var saves = 0
        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AutomaticBookDownloadConfiguration(
                        policy = policy.value,
                        libraries = emptyList(),
                        status = AutomaticDownloadStatus(),
                        onPolicyChange = { saves += 1; policy.value = it },
                        ownerIsCurrent = {
                            automaticDownloadOwnersMatch(it, liveOwner.value)
                        },
                        onSyncNow = {},
                        onCancel = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("automatic-download-removal").performScrollTo().performClick()
        composeRule.runOnIdle {
            liveOwner.value = liveOwner.value.copy(profileId = "profile-b")
        }
        composeRule.onNodeWithTag("automatic-download-confirm-risky-change").performClick()

        composeRule.onAllNodesWithTag("automatic-download-risk-dialog").assertCountEquals(0)
        composeRule.onNodeWithTag("automatic-download-activation-error").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(0, saves)
            assertEquals(false, policy.value.automaticRemovalEnabled)
        }
    }

    @Test
    fun automaticDownloadConfirmationDisappearsWhenComposedOwnerChanges() {
        val policy = mutableStateOf(
            AutomaticDownloadPolicy(
                profileId = "profile-a",
                serverUrl = "https://books.example.test",
                storageScopeId = "account-a",
                scope = AutomaticDownloadScope.ALL_LIBRARIES
            )
        )
        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AutomaticBookDownloadConfiguration(
                        policy = policy.value,
                        libraries = listOf(LibrarySummary("books", "Books")),
                        status = AutomaticDownloadStatus(),
                        onPolicyChange = { policy.value = it },
                        onSyncNow = {},
                        onCancel = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("automatic-download-enabled").performScrollTo().performClick()
        composeRule.onNodeWithTag("automatic-download-review-dialog").assertIsDisplayed()
        composeRule.runOnIdle {
            policy.value = policy.value.copy(
                profileId = "profile-b",
                storageScopeId = "account-b"
            )
        }
        composeRule.onAllNodesWithTag("automatic-download-review-dialog").assertCountEquals(0)
    }

    @Test
    fun optionsCategoryNavigationShowsControlsAndBackReturnsToRoot() {
        composeRule.setContent {
            BookOrbitTheme {
                OptionsScreen(preferences = AppPreferences(), onPreferencesChange = {})
            }
        }

        composeRule.onNodeWithText("Appearance").performClick()
        composeRule.onNodeWithText("Theme").assertIsDisplayed()
        composeRule.onNodeWithText("Theme").assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithTag("options-list").assertIsDisplayed()
        composeRule.onNodeWithText("General").assertIsDisplayed()
        composeRule.onNodeWithText("Library").performClick()
        composeRule.onNodeWithTag("options-library-card-size").assertIsDisplayed()
    }

    @Test
    fun settingsSubpageKeepsCanonicalPathAndConsecutiveBacksAnimate() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-options")
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithText("Playback").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("options-playback-android-auto").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Options › Playback › Android Auto")

        composeRule.mainClock.autoAdvance = false
        try {
            pressBack()
            composeRule.mainClock.advanceTimeBy(100)
            val firstBackBounds = composeRule.onAllNodesWithTag("browser_page_options")
                .fetchSemanticsNodes().map { it.boundsInRoot }
            assertTrue(
                firstBackBounds.size >= 2 &&
                    firstBackBounds.any { kotlin.math.abs(it.left) > 1f }
            )

            pressBack()
            composeRule.mainClock.advanceTimeBy(100)
            val secondBackBounds = composeRule.onAllNodesWithTag("browser_page_options")
                .fetchSemanticsNodes().map { it.boundsInRoot }
            assertTrue(
                secondBackBounds.size >= 2 &&
                    secondBackBounds.any { kotlin.math.abs(it.left) > 1f }
            )
            composeRule.mainClock.advanceTimeBy(500)
            composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
                .assertTextEquals("Me › Options")

            pressBack()
            composeRule.mainClock.advanceTimeBy(100)
            val thirdBackBounds =
                composeRule.onAllNodesWithTag("browser_page_options")
                    .fetchSemanticsNodes().map { it.boundsInRoot } +
                    composeRule.onAllNodesWithTag("my-page")
                        .fetchSemanticsNodes().map { it.boundsInRoot }
            assertTrue(
                thirdBackBounds.size >= 2 &&
                    thirdBackBounds.any { kotlin.math.abs(it.left) > 1f }
            )
            composeRule.mainClock.advanceTimeBy(500)
            composeRule.onNodeWithTag("my-page").assertIsDisplayed()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun optionsExposePersistableInterfaceControls() {
        val preferences = mutableStateOf(AppPreferences())
        composeRule.setContent {
            BookOrbitTheme(themeMode = preferences.value.themeMode) {
                OptionsScreen(
                    preferences = preferences.value,
                    onPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithText("Appearance").performClick()
        composeRule.onNodeWithTag("options-theme").assertIsDisplayed()
        composeRule.onAllNodesWithText("Haptic feedback").assertCountEquals(0)

        composeRule.onNodeWithTag("options-theme").performClick()
        composeRule.onAllNodesWithText("Follow system").assertCountEquals(2)
        composeRule.onNodeWithText("Light").assertIsDisplayed()
        composeRule.onNodeWithText("Charcoal").assertIsDisplayed()
        composeRule.onNodeWithText("Warm black").assertIsDisplayed()
        composeRule.onNodeWithText("OLED black").performClick()
        composeRule.runOnIdle { assertEquals(AppThemeMode.OLED_BLACK, preferences.value.themeMode) }

        composeRule.onNodeWithTag("options-reduce-motion").performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(preferences.value.reduceMotion) }

        pressBack()
        composeRule.onNodeWithText("Library").performClick()
        composeRule.onNodeWithTag("options-library-card-size").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Auto").assertCountEquals(2)
        composeRule.onNodeWithText("Small").performClick()
        composeRule.onNodeWithText("Small cards can make scrolling less smooth", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("options-library-card-size").performScrollTo().performClick()
        composeRule.onNodeWithText("Medium").performClick()
        composeRule.runOnIdle {
            assertEquals(LibraryCardSize.MEDIUM, preferences.value.libraryCardSize)
        }

        pressBack()
        composeRule.onNodeWithText("General").performClick()
        composeRule.onNodeWithTag("options-lock-orientation").performClick()
        composeRule.runOnIdle { assertTrue(preferences.value.lockOrientation) }
        composeRule.onNodeWithTag("options-opening-screen").performScrollTo().performClick()
        composeRule.onNodeWithText("Local books").performClick()
        composeRule.runOnIdle {
            assertEquals(DefaultOpeningScreen.LOCAL_BOOKS, preferences.value.defaultOpeningScreen)
        }

        pressBack()
        composeRule.onNodeWithText("Network & Sync").performClick()
        composeRule.onNodeWithTag("options-server-loss-friendly-mode")
            .performScrollTo()
            .assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithText("Playback").performClick()
        composeRule.onNodeWithTag("options-pause-audiobook-interruptions")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            assertEquals(false, preferences.value.pauseAudiobookForAudioInterruptions)
        }
    }

    @Test
    fun playbackOptionsControlFullAudiobookPlayerOnStart() {
        val preferences = mutableStateOf(AppPreferences())
        composeRule.setContent {
            BookOrbitTheme {
                OptionsScreen(
                    preferences = preferences.value,
                    onPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithText("Playback").performClick()
        val playerSwitch = composeRule.onNodeWithTag("options-full-audiobook-player-on-start")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(preferences.value.openFullAudioPlayerOnStart) }
        playerSwitch.performClick()
        composeRule.runOnIdle { assertEquals(false, preferences.value.openFullAudioPlayerOnStart) }
    }

    @Test
    fun optionsExposeDataPoliciesAndSafeCacheClearing() {
        val preferences = mutableStateOf(AppPreferences())
        var clearCount = 0
        var offlineUpdateCount = 0
        var offlineClearCount = 0
        composeRule.setContent {
            BookOrbitTheme {
                OptionsScreen(
                    preferences = preferences.value,
                    libraries = listOf(LibrarySummary("library-1", "Primary")),
                    onPreferencesChange = { preferences.value = it },
                    storageUsageLoader = {
                        StorageUsage(downloadedBytes = 10L * 1024L, cacheBytes = 2L * 1024L)
                    },
                    onClearCache = { clearCount += 1 },
                    onStartOfflineCacheUpdate = {
                        offlineUpdateCount += 1
                        true
                    },
                    onClearOfflineCache = { offlineClearCount += 1 }
                )
            }
        }

        composeRule.onNodeWithText("Downloads & Offline").performClick()
        composeRule.onNodeWithTag("options-cellular-downloads").performScrollTo().performClick()
        composeRule.onNodeWithText("Never").performClick()
        composeRule.runOnIdle {
            assertEquals(CellularDownloadPolicy.NEVER, preferences.value.cellularDownloadPolicy)
        }

        composeRule.onNodeWithTag("options-storage").performScrollTo()
        composeRule.onNodeWithText("Downloads 10 KB · Cache 2.0 KB").assertIsDisplayed()
        composeRule.onNodeWithTag("options-clear-cache").performClick()
        composeRule.onNodeWithText("Downloaded books are kept.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm-clear-cache").performClick()
        composeRule.waitUntil { clearCount == 1 }

        composeRule.onNodeWithTag("options-offline-cache").performScrollTo()
        composeRule.onNodeWithTag("offline-cache-library-library-1").performClick()
        composeRule.onNodeWithTag("offline-cache-covers").performClick()
        composeRule.onNodeWithTag("offline-cache-auto-refresh").performClick()
        composeRule.runOnIdle {
            assertEquals(setOf("library-1"), preferences.value.offlineCacheLibraryIds)
            assertTrue(preferences.value.offlineCacheDetailsEnabled)
            assertTrue(preferences.value.offlineCacheCoversEnabled)
            assertTrue(preferences.value.offlineCacheAutoRefreshEnabled)
        }
        composeRule.onNodeWithTag("offline-cache-update").performClick()
        composeRule.waitUntil { offlineUpdateCount == 1 }
        composeRule.onNodeWithTag("offline-cache-clear").performClick()
        composeRule.waitUntil { offlineClearCount == 1 }

        composeRule.onNodeWithTag("options-list")
            .performScrollToNode(hasTestTag("options-confirm-local-delete"))
        composeRule.onNodeWithTag("options-confirm-local-delete")
            .assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertEquals(false, preferences.value.confirmDeleteLocalCopy) }

        pressBack()
        composeRule.onNodeWithText("Network & Sync").performClick()
        composeRule.onNodeWithTag("options-server-loss-friendly-mode")
            .performScrollTo()
            .assertIsDisplayed()
        pressBack()
        composeRule.onNodeWithText("Playback").performClick()
        composeRule.onNodeWithTag("options-pause-audiobook-interruptions")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(false, preferences.value.pauseAudiobookForAudioInterruptions) }
    }

    @Test
    fun browserConfirmsBeforeDeletingDownloadedLocalCopy() {
        val downloadedBook = BookSummary(
            libraryId = "lib-1",
            id = "book-delete-confirm",
            fileId = "file-delete-confirm",
            title = "Keep My Download",
            mediaKind = MediaKind.EPUB,
            localPath = "/downloads/keep-my-download.epub"
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            bookDetailResult = BookDetailInfo(downloadedBook)
        }
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(downloadedBook)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = AppPreferences(confirmDeleteLocalCopy = true)
                )
            }
        }

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Browse").performClick()
        composeRule.onNodeWithText("Keep My Download").performClick()
        composeRule.onNodeWithContentDescription("Delete local").performClick()
        composeRule.onNodeWithText("Delete local copy?").assertIsDisplayed()
        composeRule.runOnIdle { assertTrue(dataSource.deletedLocalBooks.isEmpty()) }
        composeRule.onNodeWithTag("confirm-delete-local-copy").performClick()
        composeRule.waitUntil { dataSource.deletedLocalBooks == listOf(downloadedBook) }
        composeRule.onNodeWithText("Download").assertIsDisplayed()
        composeRule.onAllNodesWithText("Delete local").assertCountEquals(0)

        openMyPage()
        clickMyPageItem("my-page-options")
        composeRule.onNodeWithText("Appearance").performClick()
        composeRule.onNodeWithText("Interface").assertIsDisplayed()
    }

    @Test
    fun completedSearchWithNoMatchesIsAddedToRecentHistory() {
        val dataSource = InstrumentedFakeDataSource()
        val preferences = mutableStateOf(AppPreferences())
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = preferences.value,
                    onAppPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_search").performClick()
        composeRule.onNodeWithText("Search your library").performTextInput("No matching books")
        composeRule.waitUntil { dataSource.searchQueries == listOf("No matching books") }
        composeRule.waitUntil { preferences.value.recentSearches == listOf("No matching books") }
        composeRule.onNodeWithText("Search results").assertIsDisplayed()
    }

    @Test
    fun searchResultListRowExposesBookActionsFromOverflowAndLongPress() {
        val searchBook = BookSummary(
            libraryId = "lib-1",
            id = "book-search",
            fileId = "file-search",
            title = "Search Result Book",
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            searchBooksResult = listOf(searchBook)
        }
        val preferences = mutableStateOf(AppPreferences())

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main),
                    appPreferences = preferences.value,
                    onAppPreferencesChange = { preferences.value = it }
                )
            }
        }

        composeRule.onNodeWithTag("browser_navigation_search").performClick()
        composeRule.onNodeWithText("Search your library").performTextInput("Search Result")
        composeRule.waitUntil { dataSource.searchQueries == listOf("Search Result") }
        composeRule.waitUntil { preferences.value.recentSearches == listOf("Search Result") }

        composeRule.onNodeWithText("Search Result Book").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("More options for Search Result Book").performClick()
        composeRule.onAllNodesWithText("Delete local").assertCountEquals(0)
        composeRule.onNodeWithText("Mark as...").performClick()
        composeRule.onNodeWithTag("book-detail-status-read").performClick()
        composeRule.waitUntil { dataSource.markedReadBooks == listOf(searchBook) }

        composeRule.onNodeWithTag("search_result_book_${searchBook.id}").performTouchInput { longClick() }
        composeRule.onNodeWithText("Mark as...").performClick()
        composeRule.onNodeWithTag("book-detail-status-unread").performClick()
        composeRule.waitUntil { dataSource.resetReadingStateBooks == listOf(searchBook) }
    }

    @Test
    fun seriesDetailBreadcrumbUsesCatalogParentAndBothBackPathsReturnToSeriesList() {
        val dataSource = InstrumentedFakeDataSource().apply {
            seriesCatalogPages[0] = SeriesCatalogPage(
                items = listOf(SeriesSummary(id = "series-a", name = "Alpha Series")),
                total = 1,
                page = 0,
                size = 100
            )
            seriesDetailResult = SeriesDetailInfo(
                id = "series-a",
                name = "Alpha Series",
                bookCount = 0,
                readCount = 0
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-series")
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("series_card_series-a").performClick()
        composeRule.mainClock.advanceTimeBy(550)

        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Alpha Series")
        composeRule.onAllNodesWithTag("series_card_series-a").assertCountEquals(0)
        composeRule.onNodeWithTag("book_orbit_top_bar_back").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("series_card_series-a").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series")

        composeRule.onNodeWithTag("series_card_series-a").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        pressBack()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("series_card_series-a").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series")
    }

    @Test
    fun modalRelationBreaksAtBookToAuthorButBackUnwindsTheExactHistory() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-author",
            fileId = "file-author",
            title = "Author's Book",
            author = "Test Author",
            seriesId = "series-a",
            seriesName = "Alpha Series",
            seriesIndex = 1.0,
            mediaKind = MediaKind.EPUB
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            seriesCatalogPages[0] = SeriesCatalogPage(
                items = listOf(SeriesSummary(id = "series-a", name = "Alpha Series")),
                total = 1,
                page = 0,
                size = 100
            )
            seriesDetailResult = SeriesDetailInfo(
                id = "series-a",
                name = "Alpha Series",
                bookCount = 1,
                readCount = 0,
                books = listOf(book)
            )
            bookDetailResult = BookDetailInfo(book = book, libraryName = "Main")
            authorCatalogPages[0] = AuthorCatalogPage(
                items = listOf(AuthorSummary(id = "author-test", name = "Test Author")),
                total = 1,
                page = 0,
                size = 1
            )
            authorBooksResult = AuthorBooksPage(
                author = AuthorSummary(id = "author-test", name = ""),
                total = 1,
                page = 0,
                size = 1
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-series")
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("series_card_series-a").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_card_book-author").performClick()
        composeRule.mainClock.advanceTimeBy(550)

        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Alpha Series › Author's Book")
        composeRule.onNodeWithContentDescription("Open author Test Author").performClick()
        composeRule.waitUntil {
            composeRule.onAllNodesWithTag("browser_page_author_details")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithText("Test Author").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Author › Test Author")

        pressBack()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Alpha Series › Author's Book")
        pressBack()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Alpha Series")
        pressBack()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("series_card_series-a").assertIsDisplayed()
    }

    @Test
    fun repeatedSeriesAndBookVisitsKeepDistinctHistoryEntries() {
        val firstBook = BookSummary(
            libraryId = "lib-1",
            id = "book-repeat-1",
            fileId = "file-repeat-1",
            title = "First Repeat",
            author = "Test Author",
            seriesId = "series-repeat",
            seriesName = "Repeat Series",
            seriesIndex = 1.0,
            mediaKind = MediaKind.EPUB
        )
        val secondBook = firstBook.copy(
            id = "book-repeat-2",
            fileId = "file-repeat-2",
            title = "Second Repeat",
            seriesIndex = 2.0
        )
        val dataSource = InstrumentedFakeDataSource().apply {
            seriesCatalogPages[0] = SeriesCatalogPage(
                items = listOf(SeriesSummary(id = "series-repeat", name = "Repeat Series")),
                total = 1,
                page = 0,
                size = 100
            )
            seriesDetailResult = SeriesDetailInfo(
                id = "series-repeat",
                name = "Repeat Series",
                bookCount = 2,
                readCount = 0,
                books = listOf(firstBook, secondBook)
            )
            bookDetailResultsByBookId = mapOf(
                firstBook.id to BookDetailInfo(book = firstBook, libraryName = "Main"),
                secondBook.id to BookDetailInfo(book = secondBook, libraryName = "Main")
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-series")
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("series_card_series-repeat").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_card_book-repeat-1").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Repeat Series › First Repeat")

        composeRule.onNodeWithContentDescription("Open series Repeat Series").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_card_book-repeat-2").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Repeat Series › Second Repeat")

        composeRule.onNodeWithContentDescription("Open series Repeat Series").performClick()
        composeRule.mainClock.advanceTimeBy(550)
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
            .assertTextEquals("Me › Series › Repeat Series")

        val expectedBreadcrumbsAfterBack = listOf(
            "Me › Series › Repeat Series › Second Repeat",
            "Me › Series › Repeat Series",
            "Me › Series › Repeat Series › First Repeat",
            "Me › Series › Repeat Series",
            "Me › Series"
        )
        expectedBreadcrumbsAfterBack.forEach { expected ->
            composeRule.onNodeWithTag("book_orbit_top_bar_back").performClick()
            composeRule.mainClock.advanceTimeBy(550)
            composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb")
                .assertTextEquals(expected)
        }
        composeRule.onNodeWithTag("series_card_series-repeat").assertIsDisplayed()
    }

    @Test
    fun seriesCatalogUsesJumpRailWithoutLoadMore() {
        val dataSource = InstrumentedFakeDataSource().apply {
            seriesCatalogPages[0] = SeriesCatalogPage(
                items = listOf(
                    SeriesSummary(id = "series-a", name = "Alpha Series"),
                    SeriesSummary(id = "series-z", name = "Zulu Series")
                ),
                total = 2,
                page = 0,
                size = 100
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-series")

        composeRule.onNodeWithContentDescription("Jump to A").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("B unavailable").assertIsDisplayed().assertHasNoClickAction()
        val seriesCardBounds = composeRule.onNodeWithTag("series_card_series-a")
            .fetchSemanticsNode().boundsInRoot
        val jumpRailBounds = composeRule.onNodeWithTag("catalog_jump_rail")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(seriesCardBounds.right <= jumpRailBounds.left)
        composeRule.onAllNodesWithText("Load more").assertCountEquals(0)
    }

    @Test
    fun authorsCatalogLoadsEveryPageAndUsesSharedJumpRail() {
        val dataSource = InstrumentedFakeDataSource().apply {
            authorCatalogPages[0] = AuthorCatalogPage(
                items = listOf(
                    AuthorSummary(id = "author-m", name = "Middle Author"),
                    AuthorSummary(id = "author-a", name = "Alpha Author")
                ),
                total = 3,
                page = 0,
                size = 2
            )
            authorCatalogPages[1] = AuthorCatalogPage(
                items = listOf(AuthorSummary(id = "author-z", name = "Zulu Author")),
                total = 3,
                page = 1,
                size = 2
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-authors")
        composeRule.waitUntil { dataSource.loadedAuthorCatalogPages == listOf(0, 1) }

        composeRule.onNodeWithContentDescription("Jump to A").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("B unavailable").assertIsDisplayed().assertHasNoClickAction()
        composeRule.onNodeWithContentDescription("Jump to Z").assertIsDisplayed()
        val authorCardBounds = composeRule.onNodeWithTag("author_card_author-a")
            .fetchSemanticsNode().boundsInRoot
        val jumpRailBounds = composeRule.onNodeWithTag("catalog_jump_rail")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(authorCardBounds.right <= jumpRailBounds.left)
        composeRule.onAllNodesWithText("Load more").assertCountEquals(0)
    }

    @Test
    fun libraryGridCardsEndBeforeTheVisibleJumpRail() {
        val book = BookSummary(
            libraryId = "lib-1",
            id = "book-alpha",
            fileId = "file-alpha",
            title = "Alpha Book",
            mediaKind = MediaKind.EPUB
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(book),
                            isCatalogComplete = true
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Browse").performClick()

        composeRule.onNodeWithContentDescription("Jump to A").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("B unavailable").assertIsDisplayed().assertHasNoClickAction()

        val bookCardBounds = composeRule.onNodeWithContentDescription("Alpha Book")
            .fetchSemanticsNode().boundsInRoot
        val jumpRailBounds = composeRule.onNodeWithTag("catalog_jump_rail")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(bookCardBounds.right <= jumpRailBounds.left)
    }

    @Test
    fun collapsedLibrarySeriesCardShowsItsBookCount() {
        val books = listOf(
            BookSummary(
                libraryId = "lib-1",
                id = "book-1",
                fileId = "file-1",
                title = "Volume One",
                seriesId = "series-1",
                seriesName = "Test Series",
                seriesIndex = 1.0
            ),
            BookSummary(
                libraryId = "lib-1",
                id = "book-2",
                fileId = "file-2",
                title = "Volume Two",
                seriesId = "series-1",
                seriesName = "Test Series",
                seriesIndex = 2.0
            )
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = books,
                            isCatalogComplete = true
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Browse").performClick()
        composeRule.onNodeWithContentDescription("Collapse series").performClick()

        composeRule.onNodeWithText("2 books").assertIsDisplayed()
    }

    @Test
    fun librarySeriesCanCollapseAndExpand() {
        val first = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "Series Book One",
            seriesId = "series-1",
            seriesName = "Test Series",
            seriesIndex = 1.0,
            mediaKind = MediaKind.EPUB
        )
        val second = first.copy(id = "book-2", fileId = "file-2", title = "Series Book Two", seriesIndex = 2.0)
        val dataSource = InstrumentedFakeDataSource().apply { loadBooksResult = listOf(first, second) }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(first, second)
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onAllNodesWithContentDescription("Lagrange logo").assertCountEquals(0)
        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Main").assertIsDisplayed()
        composeRule.onNodeWithText("Browse").performClick()
        composeRule.onNodeWithTag("library-collapse-series").performClick()
        composeRule.onNode(
            hasTestTag("book_card_book-1") and
                hasAnyAncestor(hasTestTag("library_page_browse"))
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("library-collapse-series").performClick()
        composeRule.onNode(
            hasTestTag("book_card_book-2") and
                hasAnyAncestor(hasTestTag("library_page_browse"))
        ).assertIsDisplayed()
    }

    @Test
    fun libraryBrowseToolbarStaysFixedWhenCatalogScrolls() {
        val books = (1..40).map { index ->
            BookSummary(
                libraryId = "lib-1",
                id = "book-$index",
                fileId = "file-$index",
                title = "Book ${index.toString().padStart(2, '0')}",
                mediaKind = MediaKind.EPUB
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = books,
                            booksTotal = books.size,
                            isCatalogComplete = true
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Browse").performClick()
        val toolbarBefore = composeRule.onNodeWithTag("library_books_toolbar")
            .fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("library_books_grid")
            .performScrollToNode(hasText("Book 40"))
        composeRule.onNodeWithText("Book 40").assertIsDisplayed()

        val toolbarAfter = composeRule.onNodeWithTag("library_books_toolbar")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals(toolbarBefore.top, toolbarAfter.top, 0.5f)
        assertEquals(toolbarBefore.bottom, toolbarAfter.bottom, 0.5f)
        composeRule.onNodeWithText("40 books").assertIsDisplayed()
        composeRule.onNodeWithText("Filter").assertIsDisplayed()
        composeRule.onNodeWithTag("library_tab_count").assertIsDisplayed()
    }

    @Test
    fun seriesCatalogToolbarStaysFixedWhenCatalogScrolls() {
        val series = (1..40).map { index ->
            SeriesSummary(id = "series-${index.toString().padStart(2, '0')}", name = "Series ${index.toString().padStart(2, '0')}")
        }
        val dataSource = InstrumentedFakeDataSource().apply {
            seriesCatalogPages[0] = SeriesCatalogPage(
                items = series,
                total = series.size,
                page = 0,
                size = 100
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-series")
        val toolbarBefore = composeRule.onNodeWithTag("series_catalog_toolbar")
            .fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("series_card_series-40").performScrollTo().assertIsDisplayed()

        val toolbarAfter = composeRule.onNodeWithTag("series_catalog_toolbar")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals(toolbarBefore.top, toolbarAfter.top, 0.5f)
        assertEquals(toolbarBefore.bottom, toolbarAfter.bottom, 0.5f)
        composeRule.onNodeWithText("40 series").assertIsDisplayed()
        composeRule.onNodeWithText("Filter").assertIsDisplayed()
    }

    @Test
    fun authorsCatalogToolbarStaysFixedWhenCatalogScrolls() {
        val authors = (1..40).map { index ->
            AuthorSummary(id = "author-${index.toString().padStart(2, '0')}", name = "Author ${index.toString().padStart(2, '0')}")
        }
        val dataSource = InstrumentedFakeDataSource().apply {
            authorCatalogPages[0] = AuthorCatalogPage(
                items = authors,
                total = authors.size,
                page = 0,
                size = 100
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList()
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        openMyPage()
        clickMyPageItem("my-page-authors")
        val toolbarBefore = composeRule.onNodeWithTag("authors_catalog_toolbar")
            .fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("author_card_author-40").performScrollTo().assertIsDisplayed()

        val toolbarAfter = composeRule.onNodeWithTag("authors_catalog_toolbar")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals(toolbarBefore.top, toolbarAfter.top, 0.5f)
        assertEquals(toolbarBefore.bottom, toolbarAfter.bottom, 0.5f)
        composeRule.onNodeWithText("40 authors").assertIsDisplayed()
    }

    @Test
    fun libraryBrowseCanLoadMorePages() {
        val first = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "file-1",
            title = "Page One",
            mediaKind = MediaKind.EPUB
        )
        val second = first.copy(id = "book-2", fileId = "file-2", title = "Page Two")
        val dataSource = InstrumentedFakeDataSource().apply {
            loadBooksResult = listOf(first)
            libraryPageResults[1] = LibraryBooksPage(
                items = listOf(second),
                total = 2,
                page = 1,
                size = 1
            )
        }

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = listOf(first),
                            booksTotal = 2,
                            booksPage = 0,
                            booksPageSize = 1
                        )
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Browse").performClick()
        composeRule.onNodeWithText("Page Two").assertIsDisplayed()
    }

    @Test
    fun browserLoadingStateDisablesRefreshAndLibrarySelection() {
        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Browser(
                        BrowserState(
                            serverUrl = "https://books.example.test",
                            libraries = listOf(LibrarySummary(id = "lib-1", name = "Main")),
                            selectedLibraryId = "lib-1",
                            books = emptyList(),
                            isRefreshing = true,
                            isLoadingBooks = true
                        )
                    ),
                    coordinator = AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithText("Loading books...").assertIsDisplayed()
        composeRule.onNodeWithText("Libraries").performClick()
        composeRule.onNodeWithText("Recommended").assertIsDisplayed()
    }

    @Test
    fun descriptionsExpandAndCollapseFromTextTap() {
        val description = """
            This is a deliberately long description that should exceed four rendered lines on a phone-sized layout. It should expose the inline expand action only after measured overflow, expand when the description itself is tapped, and collapse again when tapped a second time.
        """.trimIndent()

        composeRule.setContent {
            BookOrbitTheme {
                ExpandableDescription(title = "Synopsis", body = description)
            }
        }

        composeRule.onNodeWithContentDescription("Expand Synopsis").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Synopsis description").performClick()
        composeRule.onNodeWithContentDescription("Collapse Synopsis").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Synopsis description").performClick()
        composeRule.onNodeWithContentDescription("Expand Synopsis").assertIsDisplayed()
    }

    @Test
    fun remoteComicUsesBookOrbitPageEndpoints() {
        val pagesUrl = "https://books.example.test/api/v1/cbz/files/42/pages"
        val pageBytes = ByteArrayOutputStream().use { output ->
            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                setPixel(0, 0, Color.BLACK)
                compress(Bitmap.CompressFormat.PNG, 100, output)
                recycle()
            }
            output.toByteArray()
        }
        val dataSource = InstrumentedFakeDataSource().apply {
            catalogImageResults[pagesUrl] = "{\"pageCount\":2}".toByteArray()
            catalogImageResults["$pagesUrl/0"] = pageBytes
            catalogImageResults["$pagesUrl/1"] = pageBytes
        }
        val comic = BookSummary(
            libraryId = "lib-manga",
            id = "book-comic",
            fileId = "42",
            title = "Remote Comic",
            format = "cbr",
            mediaKind = MediaKind.COMIC
        )

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitApp(
                    screen = AppScreen.Reader(
                        ReaderState(book = comic, comicPagesUrl = pagesUrl)
                    ),
                    coordinator = AppCoordinator(dataSource, Dispatchers.Main)
                )
            }
        }

        composeRule.onNodeWithContentDescription("Comic page 1 of 2").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next comic page").performClick()
        composeRule.onNodeWithContentDescription("Comic page 2 of 2").assertIsDisplayed()
        composeRule.waitUntil { "$pagesUrl/1" in dataSource.loadedCatalogImageUrls }

        composeRule.onNodeWithTag("comic_reader_surface").performTouchInput { swipeRight() }
        composeRule.onNodeWithContentDescription("Comic page 1 of 2").assertIsDisplayed()
        composeRule.onNodeWithTag("comic_reader_surface").performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription("Comic page 2 of 2").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Open comic reader options").performClick()
        composeRule.onNodeWithText("Reader options").assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("Dismiss reader options and continue reading")
            .performTouchInput { click(Offset(1f, 1f)) }
        composeRule.onAllNodesWithText("Reader options").assertCountEquals(0)
    }

    @Test
    fun librarySettingsPersistReaderConfigurationPerLibrary() {
        val preferences = mutableStateOf(AppPreferences())
        val libraries = listOf(
            LibrarySummary(id = "novels", name = "Novels"),
            LibrarySummary(id = "manga", name = "Manga")
        )
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profileId = "reader-settings-profile"
        val profileStore = ServerProfileStore(context)
        val accountScopeStore = AuthenticatedAccountScopeStore(context)
        val previousActiveProfileId = profileStore.activeId()
        profileStore.upsert(
            ServerProfile(
                id = profileId,
                serverUrl = "https://reader-settings.example.test"
            ),
            makeActive = true
        )
        accountScopeStore.writeAuthoritative(
            profileId = profileId,
            providerId = PROVIDER_BOOKORBIT,
            principal = "id:reader-settings-test"
        )
        val readerPreferenceOwner =
            requireNotNull(resolveReaderPreferenceOwnerForProfile(context, profileId))
        try {
            composeRule.setContent {
                BookOrbitTheme {
                    OptionsScreen(
                        preferences = preferences.value,
                        libraries = libraries,
                        profileId = profileId,
                        onPreferencesChange = { preferences.value = it }
                    )
                }
            }

            composeRule.onNodeWithText("Library").performClick()
            composeRule.onNodeWithTag("options-library-card-size").assertIsDisplayed()
            composeRule.onAllNodesWithTag("options-reading-library").assertCountEquals(0)
            pressBack()
            composeRule.onNodeWithText("Reader").performClick()
            composeRule.onNodeWithTag("options-reading-library").performScrollTo().performClick()
            composeRule.onNodeWithTag("options-reading-library-manga").performClick()
            composeRule.onNodeWithText("Manga").assertIsDisplayed()
            composeRule.onAllNodesWithTag("options-reading-direction-dropdown")
                .assertCountEquals(0)
            composeRule.onAllNodesWithTag("options-reading-tap-zone-layout-dropdown")
                .assertCountEquals(0)
            composeRule.onNodeWithTag("options-reading-section-navigation").performClick()
            composeRule.onNodeWithTag("options-reading-tap-zone-layout-dropdown")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithTag("options-reading-direction-dropdown")
                .performScrollTo()
                .performClick()
            composeRule.onNodeWithTag("options-reading-direction-right_to_left")
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Right to left").assertIsDisplayed()
            composeRule.onNodeWithTag("options-reading-epub-layout-continuous")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("options-reading-tap-zone-layout-dropdown")
                .performScrollTo()
                .performClick()
            composeRule.onNodeWithTag("options-reading-tap-zone-layout-kindle")
                .performScrollTo()
                .performClick()

            composeRule.runOnIdle {
                assertEquals(
                    LibraryReadingDirection.RIGHT_TO_LEFT,
                    preferences.value.readerPreferencesFor(
                        readerPreferenceOwner,
                        "manga"
                    ).readingDirection
                )
                assertEquals(
                    LibraryReadingDirection.LEFT_TO_RIGHT,
                    preferences.value.readerPreferencesFor(
                        readerPreferenceOwner,
                        "novels"
                    ).readingDirection
                )
                assertEquals(
                    ReaderLayoutMode.CONTINUOUS,
                    preferences.value.readerPreferencesFor(
                        readerPreferenceOwner,
                        "manga"
                    ).epubLayoutMode
                )
                assertEquals(
                    ReaderTapZoneLayout.KINDLE,
                    preferences.value.readerPreferencesFor(
                        readerPreferenceOwner,
                        "manga"
                    ).tapZoneLayout
                )
                assertEquals(
                    ReaderLayoutMode.PAGINATED,
                    preferences.value.readerPreferencesFor(
                        readerPreferenceOwner,
                        "novels"
                    ).epubLayoutMode
                )
            }
        } finally {
            accountScopeStore.clear(profileId)
            profileStore.remove(profileId)
            previousActiveProfileId?.let(profileStore::markActive)
        }
    }

    @Test
    fun fullscreenBookCoverViewerShowsAndSelectsAlternateAudiobookCover() {
        val book = BookSummary(
            libraryId = "library",
            id = "book-1",
            fileId = "file-book",
            title = "Cover Test",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            coverUrl = "https://books.example.test/book-cover"
        )
        val audiobook = book.copy(
            fileId = "file-audio",
            format = "m4b",
            mediaKind = MediaKind.AUDIO,
            audiobookCoverUrl = "https://books.example.test/audio-cover",
            coverAspectRatio = CoverAspectRatio.SQUARE
        )

        val coverBitmap = Bitmap.createBitmap(48, 72, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        val coverOutput = java.io.ByteArrayOutputStream()
        check(coverBitmap.compress(Bitmap.CompressFormat.PNG, 100, coverOutput))
        val coverBytes = coverOutput.toByteArray()

        composeRule.setContent {
            BookOrbitTheme {
                FullScreenCoverViewer(
                    book = book,
                    coverOptions = listOf(book, audiobook),
                    coverLoader = { coverBytes },
                    onDismiss = {}
                )
            }
        }

        val mainCoverNode = composeRule.onNodeWithTag("book-cover-viewer-main-cover")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val image = mainCoverNode.captureToImage().asAndroidBitmap()
            image.getPixel(image.width / 2, image.height / 2) == Color.RED
        }
        val mainCover = mainCoverNode.captureToImage().asAndroidBitmap()
        assertEquals(Color.RED, mainCover.getPixel(0, 0))
        assertEquals(Color.RED, mainCover.getPixel(mainCover.width / 2, mainCover.height / 2))
        composeRule.onNodeWithTag("book-cover-viewer-options").assertIsDisplayed()
        composeRule.onNodeWithTag("book-cover-viewer-option-0")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected cover"))
        composeRule.onNodeWithTag("book-cover-viewer-option-1").performClick()
        composeRule.onNodeWithTag("book-cover-viewer-option-1")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected cover"))
        composeRule.onNodeWithTag("book-cover-viewer-option-0")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, ""))
    }

}

internal class InstrumentedFakeDataSource : BookOrbitDataSource {
    var serverUrl: String? = null
    var sessionState: SessionState = SessionState.Unauthenticated
    var selectedLibraryId: String? = null
    var librariesResult: List<LibrarySummary> = emptyList()
    var clearServerCalls = 0
    var loadLibrariesCalls = 0
    var loadCollectionsCalls = 0
    var loadSmartScopesCalls = 0
    val savedServerUrls = mutableListOf<String>()
    val markedReadBooks = mutableListOf<BookSummary>()
    val readingStatusUpdates = mutableListOf<Pair<BookSummary, BookReadStatus>>()
    val resetReadingStateBooks = mutableListOf<BookSummary>()
    val deletedLocalBooks = mutableListOf<BookSummary>()
    val downloadedBooks = mutableListOf<BookSummary>()
    val userRatingUpdates = mutableListOf<Double?>()
    var loadBooksResult: List<BookSummary> = emptyList()
    var collectionsResult: List<BookCollection> = emptyList()
    var smartScopesResult: List<SmartScope> = emptyList()
    val collectionBookPages = mutableMapOf<String, LibraryBooksPage>()
    val smartScopeBookPages = mutableMapOf<String, LibraryBooksPage>()
    var localBooksResult: List<BookSummary> = emptyList()
    var deleteLocalErrorsByBookId: Map<String, Throwable> = emptyMap()
    var searchBooksResult: List<BookSummary> = emptyList()
    var bookDetailResult: BookDetailInfo? = null
    var bookDetailResultsByBookId: Map<String, BookDetailInfo> = emptyMap()
    var authorBooksResult: AuthorBooksPage? = null
    var seriesDetailResult: SeriesDetailInfo? = null
    var seriesDetailLoadCalls = 0
    var achievementsResult: AchievementCatalogue = AchievementCatalogue(
        status = AchievementCatalogueStatus.UNSUPPORTED
    )
    val searchQueries = mutableListOf<String>()
    val libraryPageResults = mutableMapOf<Int, LibraryBooksPage>()
    val seriesCatalogPages = mutableMapOf<Int, SeriesCatalogPage>()
    val authorCatalogPages = mutableMapOf<Int, AuthorCatalogPage>()
    val loadedAuthorCatalogPages = mutableListOf<Int>()
    val catalogImageResults = mutableMapOf<String, ByteArray>()
    val loadedCatalogImageUrls = mutableListOf<String>()

    override suspend fun getServerUrl(): String? = serverUrl
    override suspend fun setServerUrl(serverUrl: String) {
        this.serverUrl = serverUrl
        savedServerUrls += serverUrl
    }
    override suspend fun clearServer() {
        serverUrl = null
        clearServerCalls += 1
    }
    override suspend fun clearSession() = Unit
    override suspend fun getSelectedLibraryId(): String? = selectedLibraryId
    override suspend fun setSelectedLibraryId(libraryId: String) {
        selectedLibraryId = libraryId
    }
    override suspend fun getSessionState(): SessionState = sessionState
    override suspend fun login(username: String, password: String) = Unit
    override suspend fun loadLibraries(): List<LibrarySummary> {
        loadLibrariesCalls += 1
        return librariesResult
    }
    override suspend fun loadCollections(): List<BookCollection> {
        loadCollectionsCalls += 1
        return collectionsResult
    }
    override suspend fun loadCollectionBooksPage(collectionId: String, page: Int): LibraryBooksPage =
        collectionBookPages["$collectionId:$page"] ?: LibraryBooksPage(page = page)
    override suspend fun loadSmartScopes(): List<SmartScope> {
        loadSmartScopesCalls += 1
        return smartScopesResult
    }
    override suspend fun loadSmartScopeBooksPage(scopeId: Long, page: Int): LibraryBooksPage =
        smartScopeBookPages["$scopeId:$page"] ?: LibraryBooksPage(page = page)
    override suspend fun loadBooks(libraryId: String): List<BookSummary> = loadBooksResult
    override suspend fun searchBooks(query: String): List<BookSummary> {
        searchQueries += query
        return searchBooksResult
    }
    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? =
        bookDetailResultsByBookId[book.id] ?: bookDetailResult

    override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo {
        userRatingUpdates += rating
        val updated = (
            bookDetailResultsByBookId[book.id]
                ?: bookDetailResult
                ?: BookDetailInfo(book = book)
            ).copy(userRating = rating)
        bookDetailResult = updated
        return updated
    }
    override suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo? {
        seriesDetailLoadCalls += 1
        return seriesDetailResult
    }
    override suspend fun loadAchievements(): AchievementCatalogue = achievementsResult
    override suspend fun loadCatalogImage(url: String): ByteArray? {
        loadedCatalogImageUrls += url
        return catalogImageResults[url]
    }
    override suspend fun loadBooksPage(libraryId: String, page: Int): LibraryBooksPage {
        if (page == 0) return LibraryBooksPage(items = loadBooksResult, total = loadBooksResult.size, page = 0, size = loadBooksResult.size)
        return libraryPageResults[page] ?: LibraryBooksPage(page = page)
    }
    override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int): SeriesCatalogPage =
        seriesCatalogPages[page] ?: SeriesCatalogPage(page = page)
    override suspend fun loadAuthorsCatalog(query: String?, page: Int): AuthorCatalogPage {
        loadedAuthorCatalogPages += page
        return authorCatalogPages[page] ?: AuthorCatalogPage(page = page)
    }
    override suspend fun loadAuthorBooks(authorId: String, page: Int): AuthorBooksPage? =
        authorBooksResult
    override suspend fun loadLocalBooks(): List<BookSummary> = localBooksResult
    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? = null
    override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState = ReaderState(book)
    override suspend fun saveActiveReader(
        book: BookSummary,
        launchMode: ReaderLaunchMode
    ) = Unit
    override suspend fun clearActiveReader() = Unit
    override suspend fun markBookAsRead(book: BookSummary) {
        markedReadBooks += book
    }
    override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) {
        readingStatusUpdates += book to status
    }
    override suspend fun resetBookReadingState(book: BookSummary) {
        resetReadingStateBooks += book
    }
    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? = null
    override suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String?,
        onProgress: (Float?) -> Unit
    ): DownloadedBookFile {
        downloadedBooks += book
        return File("unused").let { DownloadedBookFile(it.absolutePath, it) }
    }
    override suspend fun deleteLocalCopy(book: BookSummary) {
        deleteLocalErrorsByBookId[book.id]?.let { throw it }
        deletedLocalBooks += book
        localBooksResult = localBooksResult.filterNot { it.id == book.id }
    }
    override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) = Unit
    override suspend fun pendingProgressCount(): Int = 0
    override suspend fun syncPendingProgress(): SyncAttemptResult = SyncAttemptResult.Success
    override suspend fun canReachServer(serverUrl: String): Boolean = false
    override suspend fun checkServer(serverUrl: String): ServerCheckResult = ServerCheckResult.Reachable
}
