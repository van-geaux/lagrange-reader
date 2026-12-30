package com.vangeaux.lagrange

import com.vangeaux.lagrange.core.ProviderModules
import com.vangeaux.lagrange.core.ProviderFeatureAvailability
import com.vangeaux.lagrange.core.HomeShelfModule
import com.vangeaux.lagrange.provider.kavita.kavitaFeatureAvailability
import com.vangeaux.lagrange.provider.librarysource.LIBRARY_SOURCES_ROOT_TARGET
import com.vangeaux.lagrange.provider.opds.opdsFeatureAvailability
import com.vangeaux.lagrange.provider.opds.opdsUsesLocalBooksAsHome
import com.vangeaux.lagrange.navigation.DownloadsDestination
import com.vangeaux.lagrange.navigation.MeDestination
import com.vangeaux.lagrange.navigation.PrimaryRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderModuleContractTest {
    @Test
    fun providerCompositionHasIndependentFeatureSlots() {
        val fields = ProviderModules::class.java.declaredFields.map { it.name }.toSet()
        assertTrue(fields.containsAll(setOf("login", "libraries", "bookCatalog", "reader", "downloads", "epubBookmarks")))
        assertTrue(fields.size >= 20)
    }

    @Test
    fun seriesCatalogAvailabilityIsIndependentFromHomeCatalogLoading() {
        assertTrue(ProviderFeatureAvailability().seriesCatalog)
        assertFalse(ProviderFeatureAvailability(seriesCatalog = false).seriesCatalog)
    }

    @Test
    fun seriesDetailAvailabilityDefaultsToSeriesCatalogButCanBeIndependent() {
        assertTrue(ProviderFeatureAvailability().seriesDetail)
        assertFalse(ProviderFeatureAvailability(seriesCatalog = false).seriesDetail)
        assertTrue(ProviderFeatureAvailability(seriesCatalog = false, seriesDetail = true).seriesDetail)
    }

    @Test
    fun annotationsAreOnlyAdvertisedByProvidersThatImplementThem() {
        assertTrue(ProviderFeatureAvailability().annotations)
        assertFalse(opdsFeatureAvailability(legacyCwa = false).annotations)
        assertFalse(kavitaFeatureAvailability().annotations)
    }

    @Test
    fun libraryBookCatalogAvailabilityIsIndependentFromHomeCatalogLoading() {
        assertTrue(ProviderFeatureAvailability().libraryBookCatalog)
        assertFalse(ProviderFeatureAvailability(libraryBookCatalog = false).libraryBookCatalog)
    }

    @Test
    fun genericOpdsAdvertisesCatalogNavigationButLegacyCwaDoesNot() {
        assertTrue(opdsFeatureAvailability(legacyCwa = false).libraryCatalogNavigation)
        assertFalse(opdsFeatureAvailability(legacyCwa = true).libraryCatalogNavigation)
    }

    @Test
    fun opdsModesHideCollectionsButDefaultProvidersSupportThem() {
        assertTrue(ProviderFeatureAvailability().collections)
        assertFalse(opdsFeatureAvailability(legacyCwa = false).collections)
        assertFalse(opdsFeatureAvailability(legacyCwa = true).collections)
    }

    @Test
    fun genericOpdsDoesNotAdvertiseRecommendedButLegacyCwaDoes() {
        assertFalse(opdsFeatureAvailability(legacyCwa = false).libraryRecommendations)
        assertTrue(opdsFeatureAvailability(legacyCwa = true).libraryRecommendations)
    }

    @Test
    fun homeShelfModulesDefaultToTheirExistingHomeShelves() {
        val module = object : HomeShelfModule {
            override suspend fun loadCachedHomeBooks() = emptyList<BookSummary>()
        }

        assertFalse(module.usesLocalBooksAsHome)
    }

    @Test
    fun genericOpdsUsesLocalBooksAsHomeButLegacyCwaKeepsItsHomeShelves() {
        assertTrue(opdsUsesLocalBooksAsHome(legacyCwa = false))
        assertFalse(opdsUsesLocalBooksAsHome(legacyCwa = true))
    }

    @Test
    fun genericOpdsHomeUsesHomeFeedAndLocalBooksRemainsADedicatedDestination() {
        assertEquals(PrimaryRoot.HOME, initialNavigationFor(DefaultOpeningScreen.HOME).activePrimary)
        assertTrue(
            DownloadsDestination() in
                initialNavigationFor(DefaultOpeningScreen.LOCAL_BOOKS).currentStack.map { it.destination }
        )
    }

    @Test
    fun opdsHonorsSavedLocalBooksStartDestination() {
        assertEquals(
            listOf(MeDestination, DownloadsDestination()),
            initialNavigationFor(DefaultOpeningScreen.LOCAL_BOOKS)
                .currentStack.map { it.destination }
        )
        assertEquals(
            PrimaryRoot.HOME,
            initialNavigationFor(DefaultOpeningScreen.HOME).activePrimary
        )
    }

    @Test
    fun kavitaAdvertisesImplementedCatalogCapabilities() {
        val availability = kavitaFeatureAvailability()

        assertFalse(availability.libraryBookCatalog)
        assertTrue(availability.seriesCatalog)
    }

    @Test
    fun localAndWebDavRootNavigationOpensTheFirstConfiguredLibrary() {
        val state = BrowserState(
            serverUrl = "library-source://local",
            libraries = listOf(
                LibrarySummary(id = "first", name = "First"),
                LibrarySummary(id = "second", name = "Second")
            ),
            selectedLibraryId = null,
            books = emptyList(),
            catalogRootTargetId = LIBRARY_SOURCES_ROOT_TARGET
        )

        assertEquals("first", libraryIdToOpenOnLibraryScreen(state))
    }

    @Test
    fun openingTheLibraryDestinationSelectsTheFirstConfiguredLibrary() {
        val state = BrowserState(
            serverUrl = "library-source://local",
            libraries = listOf(
                LibrarySummary(id = "first", name = "First"),
                LibrarySummary(id = "second", name = "Second")
            ),
            selectedLibraryId = null,
            books = emptyList(),
            catalogRootTargetId = LIBRARY_SOURCES_ROOT_TARGET
        )
        val startupDestination = initialNavigationFor(DefaultOpeningScreen.LIBRARY).currentEntry.destination
        val homeDestination = initialNavigationFor(DefaultOpeningScreen.HOME).currentEntry.destination

        assertEquals("first", libraryIdToOpenForDestination(startupDestination, state))
        assertEquals("second", libraryIdToOpenForDestination(startupDestination, state, "second"))
        assertEquals(null, libraryIdToOpenForDestination(homeDestination, state))
    }

    @Test
    fun libraryTitlePickerStaysVisibleInsideFileProviderLibraryPath() {
        val fileProviderState = BrowserState(
            serverUrl = "library-source://local",
            libraries = listOf(LibrarySummary(id = "first", name = "First")),
            selectedLibraryId = "first",
            books = emptyList(),
            catalogRootTargetId = LIBRARY_SOURCES_ROOT_TARGET,
            activeCatalogTargetId = "first",
            catalogNavigationStack = listOf(CatalogNavigationTarget("first", "First"))
        )
        val otherProviderState = fileProviderState.copy(catalogRootTargetId = "opds-root")

        val libraryDestination = initialNavigationFor(DefaultOpeningScreen.LIBRARY).currentEntry.destination
        val homeDestination = initialNavigationFor(DefaultOpeningScreen.HOME).currentEntry.destination

        assertTrue(libraryTitlePickerVisible(libraryDestination, fileProviderState))
        assertFalse(libraryTitlePickerVisible(libraryDestination, otherProviderState))
        assertFalse(libraryTitlePickerVisible(homeDestination, fileProviderState))

        val backAction = {}
        assertTrue(usesInContentFileLibraryNavigation(libraryDestination, fileProviderState))
        assertEquals(null, fileLibraryTopBarBackAction(libraryDestination, fileProviderState, backAction))
        assertEquals(null, fileLibraryTopBarBreadcrumb(libraryDestination, fileProviderState, "Library › First"))
        assertTrue(fileLibraryTopBarBackAction(libraryDestination, otherProviderState, backAction) === backAction)
        assertEquals(
            "Library › First",
            fileLibraryTopBarBreadcrumb(libraryDestination, otherProviderState, "Library › First")
        )
        assertFalse(usesInContentFileLibraryNavigation(homeDestination, fileProviderState))
    }

    @Test
    fun libraryScreenOpensConfiguredLibraryFromRootAndKeepsEmptyRoot() {
        val selected = BrowserState(
            serverUrl = "library-source://local",
            libraries = listOf(LibrarySummary(id = "first", name = "First")),
            selectedLibraryId = "first",
            books = emptyList(),
            catalogRootTargetId = LIBRARY_SOURCES_ROOT_TARGET
        )
        val activeLibrary = selected.copy(
            activeCatalogTargetId = "first",
            catalogNavigationStack = listOf(CatalogNavigationTarget("first", "First"))
        )
        val emptyRoot = selected.copy(libraries = emptyList(), selectedLibraryId = null)
        val otherProviderRoot = selected.copy(
            selectedLibraryId = null,
            catalogRootTargetId = "opds-root"
        )

        assertEquals("first", libraryIdToOpenOnLibraryScreen(selected))
        assertEquals(null, libraryIdToOpenOnLibraryScreen(activeLibrary))
        assertEquals(null, libraryIdToOpenOnLibraryScreen(emptyRoot))
        assertEquals(null, libraryIdToOpenOnLibraryScreen(otherProviderRoot))
        val libraryDestination = initialNavigationFor(DefaultOpeningScreen.LIBRARY).currentEntry.destination
        assertEquals("first", libraryIdToOpenForDestination(libraryDestination, selected))
        assertEquals(null, libraryIdToOpenForDestination(libraryDestination, activeLibrary))
        assertEquals(null, libraryIdToOpenForDestination(libraryDestination, emptyRoot))
        assertEquals(null, libraryIdToOpenForDestination(libraryDestination, otherProviderRoot))
    }
}
