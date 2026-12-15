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
        assertFalse(usesLocalBooksScreen(BrowserDestination.HOME))
        assertTrue(usesLocalBooksScreen(BrowserDestination.LOCAL_BOOKS))
    }

    @Test
    fun opdsHonorsSavedLocalBooksStartDestination() {
        assertEquals(
            BrowserDestination.LOCAL_BOOKS,
            initialBrowserDestination(DefaultOpeningScreen.LOCAL_BOOKS)
        )
        assertEquals(
            BrowserDestination.HOME,
            initialBrowserDestination(DefaultOpeningScreen.HOME)
        )
    }

    @Test
    fun kavitaAdvertisesImplementedCatalogCapabilities() {
        val availability = kavitaFeatureAvailability()

        assertTrue(availability.libraryBookCatalog)
        assertTrue(availability.seriesCatalog)
    }
}
