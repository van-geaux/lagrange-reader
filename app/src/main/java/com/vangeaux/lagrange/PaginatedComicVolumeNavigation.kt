package com.vangeaux.lagrange

enum class ComicReaderSourcePreference {
    AUTOMATIC,
    LOCAL_ONLY,
    REMOTE_ONLY
}

internal fun comicReaderSourcePreferenceFor(isLocalSource: Boolean): ComicReaderSourcePreference =
    if (isLocalSource) ComicReaderSourcePreference.LOCAL_ONLY else ComicReaderSourcePreference.REMOTE_ONLY

internal enum class ComicVolumeNavigationDirection {
    PREVIOUS,
    NEXT
}

internal enum class ComicPageTurnDirection {
    PREVIOUS,
    NEXT
}

internal fun comicVolumeNavigationDirectionAtBoundary(
    pageIndex: Int,
    pageCount: Int,
    pageTurn: ComicPageTurnDirection
): ComicVolumeNavigationDirection? {
    if (pageCount <= 0 || pageIndex !in 0 until pageCount) return null
    return when {
        pageTurn == ComicPageTurnDirection.PREVIOUS && pageIndex == 0 ->
            ComicVolumeNavigationDirection.PREVIOUS
        pageTurn == ComicPageTurnDirection.NEXT && pageIndex == pageCount - 1 ->
            ComicVolumeNavigationDirection.NEXT
        else -> null
    }
}

internal fun comicBoundaryInitialPage(
    direction: ComicVolumeNavigationDirection,
    pageCount: Int? = null,
    savedPageIndex: Int? = null
): Int {
    val safePageCount = pageCount?.takeIf { it > 0 }
    val resumePage = savedPageIndex?.takeIf { it >= 0 }
    if (resumePage != null) {
        return safePageCount?.let { resumePage.coerceIn(0, it - 1) } ?: resumePage
    }
    return when (direction) {
        ComicVolumeNavigationDirection.NEXT -> 0
        ComicVolumeNavigationDirection.PREVIOUS -> safePageCount?.minus(1) ?: Int.MAX_VALUE
    }
}

internal fun paginatedComicBoundarySwipeDirection(
    startPageIndex: Int,
    pageCount: Int,
    horizontalOffset: Float,
    verticalOffset: Float,
    readingDirection: LibraryReadingDirection,
    pagingTouchSlop: Int
): ComicVolumeNavigationDirection? {
    if (!horizontalOffset.isFinite() || !verticalOffset.isFinite()) return null
    if (kotlin.math.abs(horizontalOffset) <= kotlin.math.abs(verticalOffset) * COMIC_BOUNDARY_HORIZONTAL_DOMINANCE) {
        return null
    }
    val turn = comicPageTurnDirectionForSwipe(
        horizontalOffset = horizontalOffset,
        readingDirection = readingDirection,
        pagingTouchSlop = pagingTouchSlop
    ) ?: return null
    return comicVolumeNavigationDirectionAtBoundary(startPageIndex, pageCount, turn)
}

private const val COMIC_BOUNDARY_HORIZONTAL_DOMINANCE = 1.2f

internal fun comicPageTurnDirectionForSwipe(
    horizontalOffset: Float,
    readingDirection: LibraryReadingDirection,
    pagingTouchSlop: Int
): ComicPageTurnDirection? {
    if (!horizontalOffset.isFinite() || kotlin.math.abs(horizontalOffset) <= pagingTouchSlop.coerceAtLeast(0)) {
        return null
    }
    val swipeForward = when (readingDirection) {
        LibraryReadingDirection.LEFT_TO_RIGHT -> horizontalOffset < 0f
        LibraryReadingDirection.RIGHT_TO_LEFT -> horizontalOffset > 0f
    }
    return if (swipeForward) ComicPageTurnDirection.NEXT else ComicPageTurnDirection.PREVIOUS
}

internal suspend fun prepareAdjacentPaginatedComicReaderState(
    current: ReaderState,
    candidates: List<BookSummary>,
    direction: ComicVolumeNavigationDirection,
    localOnly: Boolean,
    buildTarget: suspend (
        BookSummary,
        Boolean,
        ComicReaderSourcePreference
    ) -> ReaderState?
): ReaderState? {
    if (current.launchMode == ReaderLaunchMode.PREVIEW || current.book.mediaKind != MediaKind.COMIC) {
        return null
    }
    val adjacent = adjacentPaginatedComicVolume(
        current = current.book,
        candidates = candidates,
        direction = direction,
        isReadableFromSelectedSource = { true }
    ) ?: return null
    val sourcePreference = comicReaderSourcePreferenceFor(isLocalSource = current.localFile != null)
    val target = buildTarget(adjacent, localOnly, sourcePreference) ?: return null
    val savedPageIndex = target.book.progressPageIndex
        ?: target.book.readerPageIndex
        ?: target.pageIndex.takeIf { it > 0 || (target.progressPercent ?: 0f) > 0f }
    val initialPage = comicBoundaryInitialPage(
        direction = direction,
        pageCount = target.comicPageCount ?: target.book.readerPageCount,
        savedPageIndex = savedPageIndex
    )
    return target.copy(
        pageIndex = initialPage,
        launchMode = ReaderLaunchMode.NORMAL
    )
}

internal fun adjacentPaginatedComicVolume(
    current: BookSummary,
    candidates: List<BookSummary>,
    direction: ComicVolumeNavigationDirection,
    isReadableFromSelectedSource: (BookSummary) -> Boolean
): BookSummary? {
    if (!isComicReaderBook(current)) return null
    val comicCandidates = candidates.filter(::isComicReaderBook)
    val neighbors = seriesBookNeighbors(current, comicCandidates)
    val adjacent = when (direction) {
        ComicVolumeNavigationDirection.PREVIOUS -> neighbors.previous
        ComicVolumeNavigationDirection.NEXT -> neighbors.next
    } ?: return null
    return adjacent.takeIf(isReadableFromSelectedSource)
}

private fun isComicReaderBook(book: BookSummary): Boolean =
    book.mediaKind == MediaKind.COMIC ||
        book.format?.lowercase() in setOf("cbz", "cbr", "cb7")
