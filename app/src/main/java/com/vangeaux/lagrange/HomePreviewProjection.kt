package com.vangeaux.lagrange

import java.util.PriorityQueue

internal fun <T> boundedSortedPreview(
    items: Sequence<T>,
    limit: Int?,
    comparator: Comparator<in T>
): List<T> {
    if (limit == null) return items.toList().sortedWith(comparator)
    if (limit <= 0) return emptyList()

    val stableComparator = Comparator<IndexedValue<T>> { left, right ->
        val itemOrder = comparator.compare(left.value, right.value)
        if (itemOrder != 0) itemOrder else left.index.compareTo(right.index)
    }
    val bestItems = PriorityQueue(
        minOf(limit, 16),
        stableComparator.reversed()
    )
    items.forEachIndexed { index, item ->
        val candidate = IndexedValue(index, item)
        if (bestItems.size < limit) {
            bestItems.add(candidate)
        } else if (stableComparator.compare(candidate, bestItems.peek()) < 0) {
            bestItems.poll()
            bestItems.add(candidate)
        }
    }
    return bestItems.toList()
        .sortedWith(stableComparator)
        .map { it.value }
}

internal class HomeCatalogIndex(catalog: List<BookSummary>) {
    private val firstByBookId = mutableMapOf<String, IndexedValue<BookSummary>>()
    private val firstByFileId = mutableMapOf<String, IndexedValue<BookSummary>>()

    init {
        catalog.forEachIndexed { index, book ->
            if (book.id !in firstByBookId) {
                firstByBookId[book.id] = IndexedValue(index, book)
            }
            book.fileId?.let { fileId ->
                if (fileId !in firstByFileId) {
                    firstByFileId[fileId] = IndexedValue(index, book)
                }
            }
        }
    }

    fun firstMatch(localBook: BookSummary): BookSummary? {
        val bookIdMatch = firstByBookId[localBook.id]
        val fileIdMatch = localBook.fileId?.let(firstByFileId::get)
        return when {
            bookIdMatch == null -> fileIdMatch?.value
            fileIdMatch == null -> bookIdMatch.value
            bookIdMatch.index <= fileIdMatch.index -> bookIdMatch.value
            else -> fileIdMatch.value
        }
    }
}
