package com.vangeaux.lagrange

import com.vangeaux.lagrange.core.ProviderModules
import com.vangeaux.lagrange.core.ProviderFeatureAvailability
import com.vangeaux.lagrange.core.HomeShelfModule
import com.vangeaux.lagrange.provider.kavita.kavitaFeatureAvailability
import com.vangeaux.lagrange.provider.opds.opdsFeatureAvailability
import com.vangeaux.lagrange.provider.opds.opdsUsesLocalBooksAsHome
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
    fun genericOpdsHomeUsesLocalBooksScreenButOtherProviderHomeDoesNot() {
        assertTrue(usesLocalBooksScreen(BrowserDestination.HOME, homeUsesLocalBooks = true))
        assertFalse(usesLocalBooksScreen(BrowserDestination.HOME, homeUsesLocalBooks = false))
        assertTrue(usesLocalBooksScreen(BrowserDestination.LOCAL_BOOKS, homeUsesLocalBooks = false))
    }

    @Test
    fun opdsHomeNormalizesSavedLocalBooksStartToHomeLabel() {
        assertEquals(
            BrowserDestination.HOME,
            initialBrowserDestination(DefaultOpeningScreen.LOCAL_BOOKS, homeUsesLocalBooks = true)
        )
        assertEquals(
            BrowserDestination.LOCAL_BOOKS,
            initialBrowserDestination(DefaultOpeningScreen.LOCAL_BOOKS, homeUsesLocalBooks = false)
        )
    }

    @Test
    fun kavitaAdvertisesImplementedCatalogCapabilities() {
        val availability = kavitaFeatureAvailability()

        assertTrue(availability.libraryBookCatalog)
        assertTrue(availability.seriesCatalog)
    }
}
