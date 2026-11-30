package com.vangeaux.lagrange

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class SeriesCatalogProjection(
    private val source: List<SeriesSummary>,
    private val enriched: List<SeriesSummary>
) {
    // Reuse an unchanged row while a new page is being enriched, never a replaced row.
    fun displayItem(index: Int, current: SeriesSummary): SeriesSummary =
        if (source.getOrNull(index) == current) enriched[index] else current
}

internal suspend fun projectSeriesCatalog(
    series: List<SeriesSummary>,
    books: List<BookSummary>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): SeriesCatalogProjection = withContext(dispatcher) {
    val formats = enrichSeriesAvailableFormats(series, books)
    ensureActive()
    SeriesCatalogProjection(series, enrichSeriesCoverAspects(formats, books))
}
