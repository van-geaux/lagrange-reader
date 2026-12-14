package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class BookCardMetadataTest {
    @Test
    fun `series index stays before a truncatable series name`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Book",
            seriesName = "A very long series name that can be truncated",
            seriesIndex = 12.0
        )

        assertEquals(
            "#12 · A very long series name that can be truncated",
            bookCardSeriesMetadata(book, showSeriesIndex = false)
        )
    }
}
