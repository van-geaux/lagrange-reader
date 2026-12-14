package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.shared.publication.Layout

class ContinuousReadiumEpubNavigatorTest {
    @Test
    fun `continuous route is selected only for non fixed layout publications`() {
        assertTrue(
            shouldUseContinuousReadiumEpubRoute(
                ReaderLayoutMode.CONTINUOUS,
                Layout.REFLOWABLE
            )
        )
        assertTrue(
            shouldUseContinuousReadiumEpubRoute(
                ReaderLayoutMode.CONTINUOUS,
                null
            )
        )
        assertFalse(
            shouldUseContinuousReadiumEpubRoute(
                ReaderLayoutMode.CONTINUOUS,
                Layout.FIXED
            )
        )
        assertFalse(
            shouldUseContinuousReadiumEpubRoute(
                ReaderLayoutMode.PAGINATED,
                Layout.REFLOWABLE
            )
        )
    }

    @Test
    fun `automatic continuous navigation requires the web rendition route`() {
        assertTrue(
            shouldUseContinuousReadiumEpubRoute(
                layoutMode = ReaderLayoutMode.CONTINUOUS,
                publicationLayout = Layout.REFLOWABLE,
                continuousAutoNavigation = true
            )
        )
        assertFalse(
            shouldUseContinuousReadiumEpubRoute(
                layoutMode = ReaderLayoutMode.CONTINUOUS,
                publicationLayout = Layout.REFLOWABLE,
                continuousAutoNavigation = false
            )
        )
    }

    @Test
    fun `continuous rendition disables additional Readium margins`() {
        assertEquals(0.0, continuousEpubMinMargins(), 0.0)
    }
}
