package com.vangeaux.lagrange

internal enum class ContinuousSeriesDirection { PREVIOUS, NEXT }

internal fun continuousSeriesStreamBooks(
    current: BookSummary,
    candidates: List<BookSummary>
): List<BookSummary> {
    val seriesId = current.seriesId?.takeIf(String::isNotBlank) ?: return listOf(current)
    if (current.seriesIndex?.isFinite() != true) return listOf(current)
    val books = candidates.filter { candidate ->
        candidate.seriesId == seriesId &&
            candidate.mediaKind == current.mediaKind &&
            candidate.seriesIndex?.isFinite() == true &&
            candidate.id != current.id &&
            candidate.seriesIndex != current.seriesIndex
    } + current
    return books.sortedWith(
        compareBy<BookSummary> { it.seriesIndex }
            .thenBy { if (it.libraryId == current.libraryId) 0 else 1 }
            .thenBy { it.title.lowercase(java.util.Locale.ROOT) }
            .thenBy { it.libraryId }
            .thenBy { it.id }
            .thenBy { it.fileId.orEmpty() }
    ).distinctBy { it.seriesIndex }
}

internal fun continuousAdjacentSeriesBook(
    current: BookSummary,
    candidates: List<BookSummary>,
    direction: ContinuousSeriesDirection
): BookSummary? {
    val currentIndex = current.seriesIndex?.takeIf(Double::isFinite) ?: return null
    val currentSeriesId = current.seriesId?.takeIf(String::isNotBlank) ?: return null
    val relevant = candidates.filter { candidate ->
        candidate.seriesId == currentSeriesId &&
            candidate.mediaKind == current.mediaKind &&
            candidate.seriesIndex?.isFinite() == true &&
            candidate.id != current.id
    }
    val adjacentIndex = when (direction) {
        ContinuousSeriesDirection.PREVIOUS -> relevant.asSequence()
            .mapNotNull(BookSummary::seriesIndex)
            .filter { it < currentIndex }
            .maxOrNull()
        ContinuousSeriesDirection.NEXT -> relevant.asSequence()
            .mapNotNull(BookSummary::seriesIndex)
            .filter { it > currentIndex }
            .minOrNull()
    } ?: return null
    return relevant
        .filter { it.seriesIndex == adjacentIndex }
        .sortedWith(
            compareBy<BookSummary> { if (it.libraryId == current.libraryId) 0 else 1 }
                .thenBy { it.title.lowercase() }
                .thenBy { it.libraryId }
                .thenBy { it.id }
                .thenBy { it.fileId.orEmpty() }
        )
        .firstOrNull()
}
