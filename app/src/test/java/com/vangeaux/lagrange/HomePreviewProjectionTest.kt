package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HomePreviewProjectionTest {
    private data class RankedItem(val rank: Int, val id: Int)

    @Test
    fun `bounded preview matches stable sorted prefix`() {
        val items = (0 until 60)
            .map { RankedItem(rank = it / 3, id = it) }
            .shuffled(Random(17))
        val comparator = compareBy<RankedItem> { it.rank }

        assertEquals(
            items.sortedWith(comparator).take(8),
            boundedSortedPreview(items.asSequence(), limit = 8, comparator = comparator)
        )
    }

    @Test
    fun `bounded preview compares fewer items than a full catalog sort`() {
        val items = (0 until 5_000)
            .map { RankedItem(rank = it, id = it) }
            .shuffled(Random(23))
        var comparisons = 0
        val comparator = Comparator<RankedItem> { left, right ->
            comparisons += 1
            left.rank.compareTo(right.rank)
        }

        val preview = boundedSortedPreview(items.asSequence(), limit = 8, comparator = comparator)

        assertEquals((0..7).toList(), preview.map { it.rank })
        assertTrue("expected bounded selection, observed $comparisons comparisons", comparisons < 25_000)
    }

    @Test
    fun `null limit preserves complete ordering and zero limit is empty`() {
        val items = listOf(RankedItem(2, 1), RankedItem(1, 2), RankedItem(1, 3))
        val comparator = compareBy<RankedItem> { it.rank }

        assertEquals(items.sortedWith(comparator), boundedSortedPreview(items.asSequence(), null, comparator))
        assertEquals(emptyList<RankedItem>(), boundedSortedPreview(items.asSequence(), 0, comparator))
    }

    @Test
    fun `catalog index preserves earliest match across book and file identities`() {
        val earliestFileMatch = BookSummary("lib-1", "other-book", "shared-file", "Earliest")
        val laterBookIdMatch = BookSummary("lib-1", "book-id", "other-file", "Later")
        val localBook = BookSummary("", "book-id", "shared-file", "Downloaded", localPath = "/local/book.epub")

        assertEquals(
            earliestFileMatch,
            HomeCatalogIndex(listOf(earliestFileMatch, laterBookIdMatch)).firstMatch(localBook)
        )
    }

    @Test
    fun `catalog index keeps the first duplicate identity`() {
        val first = BookSummary("lib-1", "book-id", "file-id", "First")
        val laterDuplicate = first.copy(title = "Later")

        assertEquals(first, HomeCatalogIndex(listOf(first, laterDuplicate)).firstMatch(first))
    }
}
