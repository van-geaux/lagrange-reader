package com.vangeaux.lagrange

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesCatalogFilterVisibilityTest {
    @Test
    fun `library screen hides the library selector`() {
        assertFalse(seriesCatalogShowsLibraryFilter(isLibraryScreen = true))
    }

    @Test
    fun `non-library series screens keep the library selector`() {
        assertTrue(seriesCatalogShowsLibraryFilter(isLibraryScreen = false))
    }
}
