package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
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
import com.vangeaux.lagrange.provider.librarysource.LIBRARY_SOURCES_ROOT_TARGET
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CatalogDirectoryTreeInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun breadcrumbHasItsOwnRowAndNavigationKeepsAncestorTargets() {
        val root = CatalogNavigationTarget("root", "Root")
        val libraries = CatalogNavigationTarget("libraries-target", "Libraries")
        val lightNovel = CatalogNavigationTarget("light-novel-target", "Light Novel")
        val sibling = CatalogNavigationEntry("sibling", "Sibling", "sibling-target")
        val path = mutableStateOf(listOf(libraries, lightNovel))
        val rootEntries = listOf(CatalogNavigationEntry("libraries", "Libraries", libraries.targetId))
        val entriesByTargetId = mapOf(lightNovel.targetId to listOf(sibling))

        composeRule.setContent {
            BookOrbitTheme {
                Column(Modifier.fillMaxSize()) {
                    CatalogDirectoryBreadcrumb(
                        root = root,
                        activePath = path.value,
                        onNavigate = { path.value = it }
                    )
                    CatalogDirectorySection(
                        root = root,
                        rows = buildCatalogDirectoryRows(root, rootEntries, entriesByTargetId, path.value),
                        activePath = path.value,
                        onNavigate = { path.value = it },
                        onNavigateBack = { path.value = path.value.dropLast(1) }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-row").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-breadcrumb-root").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-breadcrumb-1").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-breadcrumb-2").assertIsDisplayed()
        val breadcrumbBottom = composeRule.onNodeWithTag("opds-catalog-breadcrumb-row")
            .fetchSemanticsNode().boundsInRoot.bottom
        val foldersTop = composeRule.onNodeWithTag("opds-catalog-directory")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("breadcrumb should be in its own row above folders", breadcrumbBottom <= foldersTop)

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-1").performClick()
        composeRule.runOnIdle { assertTrue(path.value == listOf(libraries)) }
        composeRule.onNodeWithTag("opds-catalog-breadcrumb-root").performClick()
        composeRule.runOnIdle { assertTrue(path.value.isEmpty()) }
        composeRule.onNodeWithTag("opds-catalog-node-libraries").assertIsDisplayed()
    }

    @Test
    fun fileProviderLibraryTopBarOmitsBackAndDuplicateBreadcrumb() {
        val rootState = BrowserState(
            serverUrl = "library-source://local",
            libraries = listOf(LibrarySummary("library", "Test")),
            selectedLibraryId = "library",
            books = emptyList(),
            catalogRootTargetId = LIBRARY_SOURCES_ROOT_TARGET,
            activeCatalogTargetId = "library",
            catalogNavigationStack = listOf(CatalogNavigationTarget("library", "Test"))
        )
        val libraryDestination = initialNavigationFor(DefaultOpeningScreen.LIBRARY).currentEntry.destination

        composeRule.setContent {
            BookOrbitTheme {
                BookOrbitTopBar(
                    title = "Library",
                    backAction = fileLibraryTopBarBackAction(libraryDestination, rootState, {}),
                    breadcrumb = fileLibraryTopBarBreadcrumb(libraryDestination, rootState, "Library › Test"),
                    titleContent = {
                        Text("Library Test", modifier = Modifier.testTag("file-library-title-picker"))
                    },
                    actions = {}
                )
            }
        }

        composeRule.onNodeWithTag("file-library-title-picker").assertIsDisplayed()
        composeRule.onNodeWithTag("book_orbit_top_bar_back").assertDoesNotExist()
        composeRule.onNodeWithTag("book_orbit_top_bar_breadcrumb").assertDoesNotExist()
    }

    @Test
    fun inlineDirectoryShowsBackBeforeFoldersWithoutCollapsibleWrapper() {
        val root = CatalogNavigationTarget("root", "Root")
        val activePath = listOf(CatalogNavigationTarget("parent", "Parent"))
        val child = CatalogNavigationEntry("child", "Child", "child-target")
        val rows = buildCatalogDirectoryRows(
            root = root,
            rootEntries = emptyList(),
            entriesByTargetId = mapOf("parent" to listOf(child)),
            activePath = activePath
        )

        composeRule.setContent {
            BookOrbitTheme {
                CatalogDirectoryList(
                    rows = rows,
                    activePath = activePath,
                    onNavigate = {},
                    onNavigateBack = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.onNodeWithTag("opds-catalog-inline-folders").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory").assertDoesNotExist()
        val backTop = composeRule.onNodeWithTag("catalog-feed-back").fetchSemanticsNode().boundsInRoot.top
        val folderTop = composeRule.onNodeWithTag("opds-catalog-node-child").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Back row must precede the first folder", backTop < folderTop)
    }

    @Test
    fun directorySectionIsBoundedScrollableAndCollapsesWithoutHidingBreadcrumb() {
        val root = CatalogNavigationTarget("root", "Root")
        val entries = (1..30).map { index ->
            CatalogNavigationEntry("feed-$index", "Feed $index", "target-$index")
        }
        val path = emptyList<CatalogNavigationTarget>()

        composeRule.setContent {
            BookOrbitTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(600.dp)
                        .testTag("opds-directory-host")
                ) {
                    Column(Modifier.fillMaxSize()) {
                        CatalogDirectoryBreadcrumb(root, path, onNavigate = {})
                        CatalogDirectorySection(
                            root = root,
                            rows = buildCatalogDirectoryRows(root, entries, emptyMap(), path),
                            activePath = path,
                            onNavigate = {},
                            onNavigateBack = {},
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        val hostHeight = composeRule.onNodeWithTag("opds-directory-host")
            .fetchSemanticsNode().boundsInRoot.height
        val directoryHeight = composeRule.onNodeWithTag("opds-catalog-directory")
            .fetchSemanticsNode().boundsInRoot.height
        assertTrue("directory exceeds half its available host height", directoryHeight <= hostHeight / 2f + 1f)
        composeRule.onNodeWithText("Feed 30").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("opds-catalog-directory-toggle").performClick()
        composeRule.onNodeWithTag("opds-catalog-node-feed-1").assertDoesNotExist()
        composeRule.onNodeWithTag("opds-catalog-breadcrumb-row").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").performClick()
        composeRule.onNodeWithTag("opds-catalog-node-feed-1").assertIsDisplayed()
    }

    @Test
    fun libraryBrowseShowsFoldersInMainContentWhenFeedHasNoBooks() {
        val state = browseState(
            books = emptyList(),
            navigationEntries = listOf(CatalogNavigationEntry("folder", "Folder", "folder-target"))
        )
        composeLibraryBrowse(state)

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-row").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-inline-folders").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-node-folder").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("library-browse-empty").assertDoesNotExist()
    }

    @Test
    fun libraryBrowseShowsCollapsibleFolderSectionAboveBooksWhenBothExist() {
        val state = browseState(
            books = listOf(BookSummary(libraryId = "library", id = "book", fileId = null, title = "Book")),
            navigationEntries = listOf(CatalogNavigationEntry("folder", "Folder", "folder-target"))
        )
        composeLibraryBrowse(state)

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-row").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-folders-title").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-node-folder").assertIsDisplayed()
        composeRule.onNodeWithText("Book").assertIsDisplayed()
    }

    @Test
    fun libraryBrowseShowsOrdinaryEmptyStateWhenNeitherBooksNorFoldersExist() {
        composeLibraryBrowse(browseState(books = emptyList(), navigationEntries = emptyList()))

        composeRule.onNodeWithTag("opds-catalog-breadcrumb-row").assertIsDisplayed()
        composeRule.onNodeWithTag("opds-catalog-directory-toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("opds-catalog-inline-folders").assertDoesNotExist()
        composeRule.onNodeWithTag("library-browse-empty").assertIsDisplayed()
    }

    private fun browseState(
        books: List<BookSummary>,
        navigationEntries: List<CatalogNavigationEntry>
    ) = BrowserState(
        serverUrl = "https://example.test",
        libraries = listOf(LibrarySummary("library", "Library")),
        selectedLibraryId = "library",
        books = books,
        isCatalogComplete = true,
        catalogNavigationEntries = navigationEntries
    )

    private fun composeLibraryBrowse(state: BrowserState) {
        composeRule.setContent {
            BookOrbitTheme {
                LibraryBrowseScreen(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    onNavigateCatalogFeed = {},
                    onNavigateCatalogBack = {},
                    libraryCatalogNavigationAvailable = true,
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
                    downloadLibraryEnabled = true,
                    onDeleteLibraryLocalCopies = null,
                    deleteLibraryLocalCopiesEnabled = true
                )
            }
        }
    }
}
