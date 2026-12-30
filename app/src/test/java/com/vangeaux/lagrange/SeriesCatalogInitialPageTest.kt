package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesCatalogInitialPageTest {
    @Test
    fun `Kavita library starts with the complete series endpoint`() {
        assertEquals(-1, seriesCatalogInitialRequestPage(isKavitaLibrary = true))
    }

    @Test
    fun `other series catalogs retain paged initial loading`() {
        assertEquals(0, seriesCatalogInitialRequestPage(isKavitaLibrary = false))
    }
}
