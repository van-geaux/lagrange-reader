package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTabAvailabilityTest {
    @Test
    fun unavailableRecommendationsAlwaysExposeBrowseContent() {
        assertEquals(
            LibraryTab.BROWSE,
            libraryTabForAvailability(LibraryTab.RECOMMENDED, recommendationsAvailable = false)
        )
    }

    @Test
    fun availableRecommendationsPreserveBrowseTab() {
        assertEquals(
            LibraryTab.BROWSE,
            libraryTabForAvailability(LibraryTab.BROWSE, recommendationsAvailable = true)
        )
    }

    @Test
    fun availableRecommendationsPreserveTheSelectedLibraryTab() {
        assertEquals(
            LibraryTab.RECOMMENDED,
            libraryTabForAvailability(LibraryTab.RECOMMENDED, recommendationsAvailable = true)
        )
    }
}
