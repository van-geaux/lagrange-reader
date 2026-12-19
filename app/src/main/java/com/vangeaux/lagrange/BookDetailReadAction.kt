package com.vangeaux.lagrange

internal fun routeBookDetailReadAction(
    book: BookSummary,
    onBookOpen: (BookSummary) -> Unit
) {
    onBookOpen(book)
}
