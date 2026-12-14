package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinuousSeriesStreamTest {
    @Test
    fun `next stays in series and comic media family using nearest higher index`() {
        val current = book(id = "current", index = 2.0, kind = MediaKind.COMIC)
        val candidate = book(id = "next", index = 3.0, kind = MediaKind.COMIC)
        val result = continuousAdjacentSeriesBook(
            current = current,
            candidates = listOf(
                book(id = "pdf", index = 3.0, kind = MediaKind.PDF),
                book(id = "other-series", index = 2.5, kind = MediaKind.COMIC, seriesId = "elsewhere"),
                candidate,
                book(id = "previous", index = 1.0, kind = MediaKind.COMIC)
            ),
            direction = ContinuousSeriesDirection.NEXT
        )

        assertEquals(candidate, result)
    }

    @Test
    fun `previous selects nearest lower index and missing edge has no continuation`() {
        val current = book(id = "current", index = 2.0, kind = MediaKind.EPUB)
        val previous = book(id = "previous", index = 1.5, kind = MediaKind.EPUB)

        assertEquals(
            previous,
            continuousAdjacentSeriesBook(
                current = current,
                candidates = listOf(book(id = "old", index = 1.0, kind = MediaKind.EPUB), previous),
                direction = ContinuousSeriesDirection.PREVIOUS
            )
        )
        assertNull(
            continuousAdjacentSeriesBook(
                current = current,
                candidates = listOf(book(id = "later", index = 3.0, kind = MediaKind.EPUB)),
                direction = ContinuousSeriesDirection.PREVIOUS
            )
        )
    }

    @Test
    fun `current-library copy wins when same adjacent volume exists in multiple libraries`() {
        val current = book(id = "current", index = 1.0, kind = MediaKind.COMIC, libraryId = "library-a")
        val preferred = book(id = "next-a", index = 2.0, kind = MediaKind.COMIC, libraryId = "library-a")
        val otherLibrary = book(id = "next-b", index = 2.0, kind = MediaKind.COMIC, libraryId = "library-b")

        assertEquals(
            preferred,
            continuousAdjacentSeriesBook(
                current = current,
                candidates = listOf(otherLibrary, preferred),
                direction = ContinuousSeriesDirection.NEXT
            )
        )
    }

    @Test
    fun `ordered stream books include current book and same-family neighbors only`() {
        val current = book(id = "current", index = 2.0, kind = MediaKind.COMIC)
        val previous = book(id = "previous", index = 1.0, kind = MediaKind.COMIC)
        val next = book(id = "next", index = 3.0, kind = MediaKind.COMIC)

        assertEquals(
            listOf(previous, current, next),
            continuousSeriesStreamBooks(
                current = current,
                candidates = listOf(
                    next,
                    book(id = "ebook", index = 2.5, kind = MediaKind.EPUB),
                    previous,
                    book(id = "other-series", index = 2.5, kind = MediaKind.COMIC, seriesId = "elsewhere")
                )
            )
        )
    }

    @Test
    fun `ordered stream keeps one book per index and prefers current library`() {
        val current = book(id = "current", index = 1.0, kind = MediaKind.COMIC, libraryId = "library-a")
        val currentDuplicate = book(id = "current-copy", index = 1.0, kind = MediaKind.COMIC, libraryId = "library-b")
        val preferredNext = book(id = "next-a", index = 2.0, kind = MediaKind.COMIC, libraryId = "library-a")
        val fallbackNext = book(id = "next-b", index = 2.0, kind = MediaKind.COMIC, libraryId = "library-b")

        assertEquals(
            listOf(current, preferredNext),
            continuousSeriesStreamBooks(
                current = current,
                candidates = listOf(fallbackNext, currentDuplicate, preferredNext)
            )
        )
    }

    private fun book(
        id: String,
        index: Double,
        kind: MediaKind,
        libraryId: String = "library",
        seriesId: String = "series"
    ) = BookSummary(
        libraryId = libraryId,
        id = id,
        fileId = "file-$id",
        title = id,
        mediaKind = kind,
        seriesId = seriesId,
        seriesIndex = index
    )
}
