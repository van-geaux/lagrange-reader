package com.vangeaux.lagrange

import org.junit.Assert.assertNotEquals
import org.junit.Test

class SeriesDetailCacheKeyTest {
    @Test
    fun sameSeriesIdInDifferentLibrariesUsesDifferentDetailCacheKeys() {
        assertNotEquals(
            seriesDetailCacheKey("series-1", "library-a"),
            seriesDetailCacheKey("series-1", "library-b")
        )
    }
}
