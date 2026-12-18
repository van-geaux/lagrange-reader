package com.vangeaux.lagrange

internal fun routeBookDetailReadAction(
    book: BookSummary,
    onBookOpen: (BookSummary) -> Unit,
    onReturnToBrowser: () -> Unit
) {
    onBookOpen(book)
    if (book.mediaKind == MediaKind.AUDIO) onReturnToBrowser()
}
