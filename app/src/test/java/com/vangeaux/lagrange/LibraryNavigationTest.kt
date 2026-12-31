package com.vangeaux.lagrange

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LibraryNavigationTest {
    @Test
    fun `catalog grid reserves trailing space only while jump rail is visible`() {
        assertEquals(16.dp, catalogGridEndPadding(hasJumpRail = false))
        assertEquals(32.dp, catalogGridEndPadding(hasJumpRail = true))
    }

    @Test
    fun `visible jump rail keeps the full alphabet in sort order`() {
        assertEquals(listOf('#') + ('A'..'Z'), catalogJumpRailLabels(SortDirection.ASCENDING))
        assertEquals(('Z' downTo 'A').toList() + '#', catalogJumpRailLabels(SortDirection.DESCENDING))
    }

    @Test
    fun `jump rail exposes only labels represented by books`() {
        val targets = listOf(
            BookSummary("library", "numeric", null, "123 Stories"),
            BookSummary("library", "alpha", null, "Alpha Book"),
            BookSummary("library", "m", null, "Monogatari"),
            BookSummary("library", "zulu", null, "Zulu Book")
        ).map { it to null }

        val rail = buildLibraryJumpTargets(targets)

        assertEquals(listOf('#', 'A', 'M', 'Z'), rail.map { it.first })
        assertEquals(listOf(0, 1, 2, 3), rail.map { it.second })
    }

    @Test
    fun `jump rail groups non alphabetic titles under hash`() {
        assertEquals('#', libraryJumpLabel("Éclair"))
        assertEquals('#', libraryJumpLabel("123 Stories"))
        assertEquals('M', libraryJumpLabel("monogatari"))
    }

    @Test
    fun `collapsed series are ordered by series name instead of representative title`() {
        val collapsed = collapsedLibraryBooks(
            listOf(
                BookSummary(
                    libraryId = "library",
                    id = "bakemonogatari",
                    fileId = null,
                    title = "Bakemonogatari",
                    seriesId = "monogatari",
                    seriesName = "Monogatari",
                    seriesIndex = 1.0
                ),
                BookSummary(
                    libraryId = "library",
                    id = "alpha",
                    fileId = null,
                    title = "Alpha standalone"
                )
            )
        )

        assertEquals(listOf("Alpha standalone", "Bakemonogatari"), collapsed.map { it.first.title })
        assertEquals("Monogatari", collapsed[1].first.seriesName)
        assertEquals('M', libraryJumpLabel(collapsed[1].first.seriesName))
    }

    @Test
    fun `collapsed series counts every matching book and uses singular grammar`() {
        val books = listOf(
            BookSummary("library", "one", null, "One", seriesId = "series-a", seriesName = "Series A"),
            BookSummary("library", "two", null, "Two", seriesId = "series-a", seriesName = "Series A"),
            BookSummary("library", "single", null, "Single", seriesId = "series-b", seriesName = "Series B"),
            BookSummary("library", "standalone", null, "Standalone")
        )

        val counts = collapsedSeriesBookCounts(books)

        assertEquals(mapOf("series-a" to 2, "series-b" to 1), counts)
        assertEquals(R.string.browse_books_count, seriesBookCountLabelRes(counts.getValue("series-a")))
        assertEquals(R.string.browse_book_count_one, seriesBookCountLabelRes(counts.getValue("series-b")))
    }

    @Test
    fun `active jump rail label follows the last target at or before the first visible item`() {
        val targets = listOf('#' to 0, 'A' to 3, 'M' to 40, 'Z' to 99)

        assertEquals(null, activeCatalogJumpLabel(0, emptyList()))
        assertEquals('#', activeCatalogJumpLabel(0, targets))
        assertEquals('A', activeCatalogJumpLabel(39, targets))
        assertEquals('M', activeCatalogJumpLabel(40, targets))
        assertEquals('Z', activeCatalogJumpLabel(120, targets))
    }

    @Test
    fun `active jump rail label works with descending target order`() {
        val targets = listOf('Z' to 0, 'M' to 40, 'A' to 99, '#' to 120)

        assertEquals('Z', activeCatalogJumpLabel(20, targets))
        assertEquals('M', activeCatalogJumpLabel(80, targets))
        assertEquals('#', activeCatalogJumpLabel(120, targets))
    }

    @Test
    fun `active jump rail prefers the label from the actually visible item`() {
        val targets = listOf('A' to 12, 'T' to 0)

        assertEquals('A', activeCatalogJumpLabel(0, targets, visibleLabel = 'A'))
    }

    @Test
    fun `active jump rail label defaults to the first represented target before its index`() {
        assertEquals('A', activeCatalogJumpLabel(-1, listOf('A' to 3, 'M' to 40)))
        assertEquals(null, activeCatalogJumpLabel(-1, emptyList()))
    }

    @Test
    fun `jump rail auto scrolls only when the active label leaves its viewport`() {
        assertEquals(true, jumpRailNeedsAutoScroll(21, 0, 20))
        assertEquals(true, jumpRailNeedsAutoScroll(0, 1, 20))
        assertEquals(false, jumpRailNeedsAutoScroll(10, 0, 20))
        assertEquals(true, jumpRailNeedsAutoScroll(10, null, null))
        assertEquals(false, jumpRailNeedsAutoScroll(-1, 0, 20))
    }

    @Test
    fun `jump rail auto scrolls when the active item is partially clipped`() {
        assertEquals(false, jumpRailItemNeedsAutoScroll(100, 20, 0, 200))
        assertEquals(true, jumpRailItemNeedsAutoScroll(-4, 20, 0, 200))
        assertEquals(true, jumpRailItemNeedsAutoScroll(190, 20, 0, 200))
    }

    @Test
    fun `collapsed series jump targets normalize the displayed series title`() {
        val collapsed = listOf(
            BookSummary(
                "library",
                "the-series",
                null,
                "The Case Files, Volume 1",
                seriesName = "The Case Files",
                language = "en"
            ) to "series-id",
            BookSummary(
                "library",
                "missing-series-name",
                null,
                "A Royal Rebound, Volume 1",
                language = "en"
            ) to "missing-series-id"
        )

        val rail = buildLibraryJumpTargets(collapsed).toMap()

        assertEquals(0, rail['C'])
        assertEquals(1, rail['R'])
        assertEquals(null, rail['T'])
    }

    @Test
    fun `server jump buckets keep only exact represented labels and absolute indexes`() {
        val rail = buildServerLibraryJumpTargets(
            buckets = listOf(
                LibraryJumpBucket(key = "#", label = "#", index = 0),
                LibraryJumpBucket(key = "A", label = "A", index = 3),
                LibraryJumpBucket(key = "M", label = "M", index = 40),
                LibraryJumpBucket(key = "Z", label = "Z", index = 99)
            ),
            itemCount = 100
        ).toMap()

        assertEquals(setOf('#', 'A', 'M', 'Z'), rail.keys)
        assertEquals(3, rail['A'])
        assertEquals(40, rail['M'])
        assertEquals(99, rail['Z'])
    }

    @Test
    fun `server jump targets normalize article titles before assigning indexes`() {
        assertEquals('C', libraryJumpLabel("The Case Files", "en"))
        assertEquals('R', libraryJumpLabel("Les Revenants", "fr"))
        val books = listOf(
            BookSummary("library", "the", null, "The Case Files", language = "en"),
            BookSummary("library", "a", null, "A Certain Magical Index", language = "en"),
            BookSummary("library", "les", null, "Les Revenants", language = "fr")
        ).map { it to null }

        val rail = buildServerLibraryJumpTargets(
            buckets = listOf(
                LibraryJumpBucket(key = "A", label = "A", index = 0),
                LibraryJumpBucket(key = "L", label = "L", index = 2)
            ),
            itemCount = books.size,
            displayedBooks = books
        ).toMap()

        assertEquals(mapOf('C' to 0, 'R' to 2), rail)
        assertEquals(2, rail['R'])
        assertFalse('A' in rail)
        assertFalse('L' in rail)
    }

    @Test
    fun `author jump targets use author labels in descending display order`() {
        val targets = listOf(
            BookSummary("library", "z", null, "Book Z", author = "Zulu"),
            BookSummary("library", "m", null, "Book M", author = "Mori"),
            BookSummary("library", "a", null, "Book A", author = "Adams")
        ).map { it to null }

        val rail = buildLibraryJumpTargets(
            displayedBooks = targets,
            sort = BookSortOption.AUTHOR,
            direction = SortDirection.DESCENDING
        )

        assertEquals('Z', rail.first().first)
        assertEquals(listOf('Z', 'M', 'A'), rail.map { it.first })
        assertEquals(0, rail.first().second)
        assertEquals(1, rail.first { it.first == 'M' }.second)
        assertEquals('A', rail.last().first)
    }
}
