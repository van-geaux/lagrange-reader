package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogSkeletonHintTest {
    private val seriesBook = BookSummary(
        libraryId = "library-1",
        id = "book-1",
        fileId = "file-1",
        title = "Book",
        author = "Author",
        seriesId = "series-1"
    )

    @Test
    fun `an incomplete catalog without matching books keeps the skeleton count unknown`() {
        assertNull(
            knownSeriesCountHint(
                books = emptyList(),
                seriesTotal = null,
                isCatalogComplete = false
            )
        )
        assertNull(
            knownAuthorCountHint(
                books = emptyList(),
                isCatalogComplete = false
            )
        )
    }

    @Test
    fun `a complete empty catalog is known to have no content`() {
        assertEquals(
            0,
            knownSeriesCountHint(
                books = emptyList(),
                seriesTotal = null,
                isCatalogComplete = true
            )
        )
        assertEquals(
            0,
            knownAuthorCountHint(
                books = emptyList(),
                isCatalogComplete = true
            )
        )
    }

    @Test
    fun `known books provide skeleton counts before the full catalog arrives`() {
        assertEquals(
            1,
            knownSeriesCountHint(
                books = listOf(seriesBook),
                seriesTotal = null,
                isCatalogComplete = false
            )
        )
        assertEquals(
            1,
            knownAuthorCountHint(
                books = listOf(seriesBook),
                isCatalogComplete = false
            )
        )
        assertEquals(
            0,
            knownSeriesCountHint(
                books = listOf(seriesBook),
                seriesTotal = 0,
                isCatalogComplete = false
            )
        )
    }
}
