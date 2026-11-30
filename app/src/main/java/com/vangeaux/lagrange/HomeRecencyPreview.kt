package com.vangeaux.lagrange

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class HomeRecencyPreview(
    val addedBooks: List<BookSummary> = emptyList(),
    val updatedSeries: List<Pair<String, BookSummary>> = emptyList()
)

internal suspend fun projectHomeRecencyPreview(
    books: List<BookSummary>,
    limit: Int,
    dispatcher: CoroutineDispatcher = Dispatchers.Default
): HomeRecencyPreview = withContext(dispatcher) {
    val addedBooks = books.sortedWith(
        compareByDescending<BookSummary> { it.addedAtMillis != null }
            .thenByDescending { it.addedAtMillis ?: 0L }
    ).take(limit)
    ensureActive()
    HomeRecencyPreview(addedBooks, recentSeries(books, useUpdatedAt = true, limit = limit))
}
