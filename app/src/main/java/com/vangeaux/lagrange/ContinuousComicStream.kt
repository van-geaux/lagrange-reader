package com.vangeaux.lagrange

import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

internal data class ContinuousComicSourceDescriptor(
    val bookId: String,
    val fileId: String?,
    val libraryId: String,
    val title: String,
    val author: String?,
    val readerKey: String,
    val localFilePath: String?,
    val pagesUrl: String?,
    val archiveExtension: String?,
    val pageCount: Int,
    val pageMediaType: String?,
    val initialPage: Int
)

internal data class ContinuousComicRestorationTarget(
    val descriptor: ContinuousComicSourceDescriptor,
    val pageIndex: Int
)

internal fun continuousComicRestorationTarget(
    descriptors: List<ContinuousComicSourceDescriptor>,
    bookId: String?,
    fileId: String?,
    pageIndex: Int
): ContinuousComicRestorationTarget? {
    if (bookId.isNullOrBlank() || fileId.isNullOrBlank()) return null
    val descriptor = descriptors.firstOrNull { it.bookId == bookId && it.fileId == fileId } ?: return null
    return ContinuousComicRestorationTarget(descriptor, pageIndex.coerceAtLeast(0))
}

internal fun encodeContinuousComicSourceDescriptors(
    descriptors: List<ContinuousComicSourceDescriptor>
): String = JSONArray().apply {
    descriptors.forEach { descriptor ->
        put(JSONObject().apply {
            put("bookId", descriptor.bookId)
            put("fileId", descriptor.fileId ?: JSONObject.NULL)
            put("libraryId", descriptor.libraryId)
            put("title", descriptor.title)
            put("author", descriptor.author ?: JSONObject.NULL)
            put("readerKey", descriptor.readerKey)
            put("localFilePath", descriptor.localFilePath ?: JSONObject.NULL)
            put("pagesUrl", descriptor.pagesUrl ?: JSONObject.NULL)
            put("archiveExtension", descriptor.archiveExtension ?: JSONObject.NULL)
            put("pageCount", descriptor.pageCount)
            put("pageMediaType", descriptor.pageMediaType ?: JSONObject.NULL)
            put("initialPage", descriptor.initialPage)
        })
    }
}.toString()

internal fun decodeContinuousComicSourceDescriptors(payload: String): List<ContinuousComicSourceDescriptor> =
    runCatching {
        val array = JSONArray(payload)
        buildList {
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val descriptor = runCatching {
                    ContinuousComicSourceDescriptor(
                        bookId = json.getString("bookId"),
                        fileId = json.nullableString("fileId"),
                        libraryId = json.getString("libraryId"),
                        title = json.optString("title"),
                        author = json.nullableString("author"),
                        readerKey = json.getString("readerKey"),
                        localFilePath = json.nullableString("localFilePath"),
                        pagesUrl = json.nullableString("pagesUrl"),
                        archiveExtension = json.nullableString("archiveExtension"),
                        pageCount = json.getInt("pageCount"),
                        pageMediaType = json.nullableString("pageMediaType"),
                        initialPage = json.optInt("initialPage", 0).coerceAtLeast(0)
                    )
                }.getOrNull() ?: continue
                if (descriptor.bookId.isNotBlank() && descriptor.libraryId.isNotBlank() &&
                    descriptor.readerKey.isNotBlank() && descriptor.pageCount >= 0 &&
                    (descriptor.localFilePath != null || !descriptor.pagesUrl.isNullOrBlank())
                ) add(descriptor)
            }
        }
    }.getOrElse { emptyList() }

private fun JSONObject.nullableString(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf(String::isNotBlank)

internal suspend fun continuousComicSeriesReaderStates(
    current: ReaderState,
    offline: Boolean,
    loadSeriesBooks: suspend () -> List<BookSummary>,
    loadCachedBooks: suspend () -> List<BookSummary>,
    buildState: suspend (BookSummary, Boolean) -> ReaderState?
): List<ReaderState> {
    if (current.book.mediaKind != MediaKind.COMIC ||
        current.book.seriesId.isNullOrBlank() ||
        current.book.seriesIndex?.isFinite() != true
    ) return listOf(current)

    var primaryLookupFailure: Throwable? = null
    suspend fun loadOrEmpty(
        loader: suspend () -> List<BookSummary>,
        onFailure: (Throwable) -> Unit = {}
    ): List<BookSummary> = try {
        loader()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        onFailure(error)
        emptyList()
    }

    val candidates = if (offline) {
        loadOrEmpty(loadCachedBooks) { primaryLookupFailure = it }
    } else {
        loadOrEmpty(loadSeriesBooks) { primaryLookupFailure = it } + loadOrEmpty(loadCachedBooks)
    }
    val orderedBooks = continuousSeriesStreamBooks(current.book, candidates)
        .distinctBy { listOf(it.libraryId, it.id, it.fileId.orEmpty()) }

    var sourceBuildFailure: Throwable? = null
    val states = orderedBooks.mapNotNull { candidate ->
        if (candidate.id == current.book.id && candidate.fileId == current.book.fileId) {
            return@mapNotNull current
        }
        val prepared = try {
            buildState(candidate, offline)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            sourceBuildFailure = sourceBuildFailure ?: error
            null
        } ?: return@mapNotNull null
        if (prepared.book.mediaKind != MediaKind.COMIC) return@mapNotNull null
        val hasReadableSource = if (offline) {
            prepared.localFile != null
        } else {
            prepared.localFile != null || !prepared.comicPagesUrl.isNullOrBlank()
        }
        prepared.takeIf { hasReadableSource }
    }.ifEmpty { listOf(current) }
    val hasAdjacentSource = states.any {
        it.book.id != current.book.id || it.book.fileId != current.book.fileId
    }
    if (!hasAdjacentSource) {
        (primaryLookupFailure ?: sourceBuildFailure)?.let { throw it }
    }
    return states
}

internal fun continuousComicReaderSources(
    readerStates: List<ReaderState>
): List<ContinuousComicReaderSource> = readerStates.map { state ->
    ContinuousComicReaderSource(
        book = state.book,
        localFile = state.localFile,
        pagesUrl = state.comicPagesUrl,
        pageCount = state.comicPageCount,
        initialPage = state.pageIndex
    )
}

internal data class ContinuousComicStreamBook(
    val bookId: String,
    val fileId: String?,
    val pageCount: Int
)

internal data class ContinuousComicStreamPage(
    val bookId: String,
    val fileId: String?,
    val pageIndex: Int,
    val pageCount: Int
) {
    fun progressPercent(): Float = if (pageCount <= 1) {
        100f
    } else {
        pageIndex.coerceIn(0, pageCount - 1).toFloat() / (pageCount - 1).toFloat() * 100f
    }
}

internal fun continuousComicStreamPages(
    books: List<ContinuousComicStreamBook>
): List<ContinuousComicStreamPage> = buildList {
    books.forEach { book ->
        val pageCount = book.pageCount.coerceAtLeast(0)
        repeat(pageCount) { pageIndex ->
            add(
                ContinuousComicStreamPage(
                    bookId = book.bookId,
                    fileId = book.fileId,
                    pageIndex = pageIndex,
                    pageCount = pageCount
                )
            )
        }
    }
}

internal fun continuousComicDisplayTitle(
    page: ContinuousComicStreamPage,
    descriptors: List<ContinuousComicSourceDescriptor>,
    fallbackTitle: String
): String = descriptors.firstOrNull { descriptor ->
    descriptor.bookId == page.bookId && descriptor.fileId == page.fileId
}?.let { descriptor -> descriptor.title.ifBlank { descriptor.bookId } } ?: fallbackTitle

internal fun continuousComicVisibleStreamPages(
    pages: List<ContinuousComicStreamPage>,
    automaticNavigation: Boolean,
    activeSource: Pair<String, String?>?
): List<ContinuousComicStreamPage> = if (automaticNavigation) {
    pages
} else {
    activeSource?.let { source ->
        pages.filter { page -> page.bookId == source.first && page.fileId == source.second }
    }.orEmpty()
}

internal fun continuousComicSourceSwitchIsForward(
    previousSourceIndex: Int,
    currentSourceIndex: Int
): Boolean = previousSourceIndex < currentSourceIndex

/** Keep the catalog's series order while replacing the current entry with its opened page count. */
internal fun continuousComicOrderedBooks(
    orderedBooks: List<ContinuousComicStreamBook>,
    currentBook: ContinuousComicStreamBook
): List<ContinuousComicStreamBook> {
    val currentIndex = orderedBooks.indexOfFirst {
        it.bookId == currentBook.bookId && it.fileId == currentBook.fileId
    }
    if (currentIndex < 0) return listOf(currentBook)
    return orderedBooks.toMutableList().apply { set(currentIndex, currentBook) }
}

internal fun continuousComicStreamNavigationTarget(
    currentIndex: Int,
    offset: Int,
    pageCount: Int
): Int? {
    if (pageCount <= 0 || currentIndex !in 0 until pageCount || offset == 0) return null
    return (currentIndex + offset).takeIf { it in 0 until pageCount }
}

internal fun continuousComicInitialPage(
    pages: List<ContinuousComicStreamPage>,
    bookId: String,
    fileId: String?,
    pageIndex: Int
): Int? {
    val matchingPage = pages.indexOfFirst { page ->
        page.bookId == bookId && page.fileId == fileId && page.pageIndex == pageIndex.coerceAtLeast(0)
    }
    if (matchingPage >= 0) return matchingPage
    return pages.indexOfFirst { page -> page.bookId == bookId && page.fileId == fileId }
        .takeIf { it >= 0 }
}

internal fun continuousComicPageAt(
    pages: List<ContinuousComicStreamPage>,
    streamIndex: Int
): ContinuousComicStreamPage? = pages.getOrNull(streamIndex)

internal fun continuousComicPageKey(page: ContinuousComicStreamPage): String =
    "${page.bookId}|${page.fileId.orEmpty()}|${page.pageIndex}"

internal sealed interface ContinuousComicReaderItem {
    val key: String

    data class Page(
        val streamIndex: Int,
        val page: ContinuousComicStreamPage
    ) : ContinuousComicReaderItem {
        override val key: String get() = continuousComicPageKey(page)
    }

    data class Transition(
        val previousBookId: String,
        val previousFileId: String?,
        val nextBookId: String,
        val nextFileId: String?,
        val previousTitle: String,
        val nextTitle: String
    ) : ContinuousComicReaderItem {
        override val key: String
            get() = "transition|$previousBookId|${previousFileId.orEmpty()}|$nextBookId|${nextFileId.orEmpty()}"
    }
}

/** Convert stream pages to stable reader rows. */
internal fun continuousComicReaderItems(
    pages: List<ContinuousComicStreamPage>,
    titlesBySource: Map<Pair<String, String?>, String>
): List<ContinuousComicReaderItem> = buildList {
    var previousPage: ContinuousComicStreamPage? = null
    pages.forEachIndexed { streamIndex, page ->
        previousPage?.takeIf { previous -> previous.bookId != page.bookId }?.let { previous ->
            add(
                ContinuousComicReaderItem.Transition(
                    previousBookId = previous.bookId,
                    previousFileId = previous.fileId,
                    nextBookId = page.bookId,
                    nextFileId = page.fileId,
                    previousTitle = titlesBySource[previous.bookId to previous.fileId]
                        ?.takeIf(String::isNotBlank) ?: previous.bookId,
                    nextTitle = titlesBySource[page.bookId to page.fileId]
                        ?.takeIf(String::isNotBlank) ?: page.bookId
                )
            )
        }
        add(ContinuousComicReaderItem.Page(streamIndex, page))
        previousPage = page
    }
}

internal sealed interface ContinuousComicReaderRow {
    val key: String

    data class Item(val item: ContinuousComicReaderItem) : ContinuousComicReaderRow {
        override val key: String get() = item.key
    }

    data class PageGap(val previousPageKey: String, val nextPageKey: String) : ContinuousComicReaderRow {
        override val key: String get() = "page-gap|$previousPageKey|$nextPageKey"
    }
}

internal fun continuousComicReaderRows(
    items: List<ContinuousComicReaderItem>
): List<ContinuousComicReaderRow> = buildList {
    var previousItem: ContinuousComicReaderItem? = null
    items.forEach { item ->
        val previousPage = previousItem as? ContinuousComicReaderItem.Page
        val currentPage = item as? ContinuousComicReaderItem.Page
        if (previousPage != null && currentPage != null) {
            add(ContinuousComicReaderRow.PageGap(previousPage.key, currentPage.key))
        }
        add(ContinuousComicReaderRow.Item(item))
        previousItem = item
    }
}

internal fun continuousComicStreamPageIndexAtRow(
    rows: List<ContinuousComicReaderRow>,
    rowIndex: Int
): Int? = ((rows.getOrNull(rowIndex) as? ContinuousComicReaderRow.Item)?.item as? ContinuousComicReaderItem.Page)
    ?.streamIndex

internal fun continuousComicReaderRowIndexForStreamPage(
    items: List<ContinuousComicReaderItem>,
    streamPageIndex: Int
): Int? = continuousComicReaderRowIndexForStreamPageInRows(continuousComicReaderRows(items), streamPageIndex)

internal fun continuousComicReaderRowIndexForStreamPageInRows(
    rows: List<ContinuousComicReaderRow>,
    streamPageIndex: Int
): Int? = rows.indexOfFirst { row ->
    val item = (row as? ContinuousComicReaderRow.Item)?.item
    item is ContinuousComicReaderItem.Page && item.streamIndex == streamPageIndex
}.takeIf { it >= 0 }

internal fun continuousComicPrefetchAnchorStreamIndex(
    rows: List<ContinuousComicReaderRow>,
    firstVisibleRowIndex: Int
): Int? {
    val safeRowIndex = firstVisibleRowIndex.coerceIn(0, rows.size)
    return rows.asSequence()
        .drop(safeRowIndex)
        .mapNotNull { row ->
            ((row as? ContinuousComicReaderRow.Item)?.item as? ContinuousComicReaderItem.Page)?.streamIndex
        }
        .firstOrNull()
        ?: rows.asSequence()
            .take(safeRowIndex)
            .mapNotNull { row ->
                ((row as? ContinuousComicReaderRow.Item)?.item as? ContinuousComicReaderItem.Page)?.streamIndex
            }
            .lastOrNull()
}

internal fun continuousComicPrefetchPageIndices(
    rows: List<ContinuousComicReaderRow>,
    firstVisibleRowIndex: Int,
    radius: Int,
    pageCount: Int
): List<Int> {
    val anchorPage = continuousComicPrefetchAnchorStreamIndex(rows, firstVisibleRowIndex) ?: return emptyList()
    val safeRowIndex = firstVisibleRowIndex.coerceIn(0, rows.size)
    val anchorIsVisiblePage = continuousComicStreamPageIndexAtRow(rows, safeRowIndex) != null
    val safeRadius = radius.coerceAtLeast(0)
    val safePageCount = pageCount.coerceAtLeast(0)
    return buildList {
        for (offset in -safeRadius..safeRadius) {
            val pageIndex = anchorPage + offset
            if (
                pageIndex in 0 until safePageCount &&
                (!anchorIsVisiblePage || pageIndex != anchorPage)
            ) {
                add(pageIndex)
            }
        }
    }
}

internal enum class ContinuousComicBoundaryAction {
    NONE,
    LOAD_AUTOMATICALLY,
    CONFIRM_MANUAL_CHANGE
}

internal fun continuousComicBoundaryAction(
    automaticNavigation: Boolean,
    manualPull: Boolean,
    hasAdjacentSource: Boolean
): ContinuousComicBoundaryAction = when {
    !hasAdjacentSource -> ContinuousComicBoundaryAction.NONE
    automaticNavigation -> ContinuousComicBoundaryAction.LOAD_AUTOMATICALLY
    manualPull -> ContinuousComicBoundaryAction.CONFIRM_MANUAL_CHANGE
    else -> ContinuousComicBoundaryAction.NONE
}

internal data class ContinuousComicBookChangeRequest(
    val direction: Int,
    val sourceIndex: Int,
    val title: String
)

internal fun continuousComicAdjacentBookIndex(
    currentSourceIndex: Int,
    sourceCount: Int,
    direction: Int
): Int? {
    if (direction != -1 && direction != 1 || currentSourceIndex !in 0 until sourceCount) return null
    return (currentSourceIndex + direction).takeIf { it in 0 until sourceCount }
}

internal fun continuousComicBookChangeRequest(
    automaticNavigation: Boolean,
    manualPull: Boolean,
    descriptors: List<ContinuousComicSourceDescriptor>,
    currentSourceIndex: Int,
    direction: Int
): ContinuousComicBookChangeRequest? {
    val sourceIndex = continuousComicAdjacentBookIndex(
        currentSourceIndex = currentSourceIndex,
        sourceCount = descriptors.size,
        direction = direction
    )
    val action = continuousComicBoundaryAction(
        automaticNavigation = automaticNavigation,
        manualPull = manualPull,
        hasAdjacentSource = sourceIndex != null
    )
    if (action != ContinuousComicBoundaryAction.CONFIRM_MANUAL_CHANGE) return null
    val descriptor = descriptors.getOrNull(sourceIndex ?: return null) ?: return null
    return ContinuousComicBookChangeRequest(
        direction = direction,
        sourceIndex = sourceIndex,
        title = descriptor.title.ifBlank { descriptor.bookId }
    )
}

internal fun confirmedContinuousComicBookChange(
    request: ContinuousComicBookChangeRequest?,
    confirmed: Boolean
): Int? = request?.takeIf { confirmed }?.sourceIndex

internal fun continuousComicAdjacentSourceIndex(
    loadedIndices: Set<Int>,
    attemptedIndices: Set<Int>,
    sourceCount: Int,
    direction: Int
): Int? {
    if (direction != -1 && direction != 1) return null
    val edge = (if (direction < 0) loadedIndices.minOrNull() else loadedIndices.maxOrNull())
        ?: return null
    var candidate = edge + direction
    while (candidate in 0 until sourceCount && candidate in attemptedIndices) {
        candidate += direction
    }
    return candidate.takeIf { it in 0 until sourceCount }
}

internal class ContinuousComicProgressTracker(
    initialPages: List<ContinuousComicStreamPage>,
    restoredProgress: List<ReadiumComicProgressResult> = emptyList(),
    initialStreamIndex: Int? = null
) {
    private var pages = initialPages
    private val progressBySource = linkedMapOf<Pair<String, String?>, ContinuousComicStreamPage>()
    private val restoredResults = restoredProgress.mapNotNull { progress ->
        progress.bookId?.let { bookId -> (bookId to progress.fileId) to progress }
    }.toMap()
    private var activeStreamIndex: Int? = initialStreamIndex?.takeIf { it in pages.indices }

    init {
        restoreAvailableProgress()
    }

    private fun restoreAvailableProgress() {
        restoredResults.forEach { (key, progress) ->
            if (key in progressBySource) return@forEach
            val sourcePages = pages.filter { page ->
                page.bookId == progress.bookId && page.fileId == progress.fileId
            }
            val restoredPage = when {
                sourcePages.isEmpty() -> null
                progress.percent != null && progress.percent >= 99.5f -> sourcePages.last()
                else -> sourcePages[progress.pageIndex.coerceIn(0, sourcePages.lastIndex)]
            }
            restoredPage?.let { page -> progressBySource[key] = page }
        }
    }

    fun updatePages(updatedPages: List<ContinuousComicStreamPage>) {
        val activePage = activeStreamIndex?.let { continuousComicPageAt(pages, it) }
        pages = updatedPages
        activeStreamIndex = activePage?.let { active ->
            pages.indexOfFirst { page ->
                page.bookId == active.bookId && page.fileId == active.fileId && page.pageIndex == active.pageIndex
            }
        }?.takeIf { it >= 0 }
        restoreAvailableProgress()
    }

    fun recordPage(streamIndex: Int) {
        val page = continuousComicPageAt(pages, streamIndex) ?: return
        val previousIndex = activeStreamIndex
        val previousPage = previousIndex?.let { continuousComicPageAt(pages, it) }
        val currentKey = page.bookId to page.fileId
        val previousKey = previousPage?.let { it.bookId to it.fileId }

        if (
            previousIndex != null && previousKey != null && previousKey != currentKey &&
            streamIndex > previousIndex
        ) {
            pages.lastOrNull { candidate ->
                candidate.bookId == previousKey.first && candidate.fileId == previousKey.second
            }?.let { completedPage -> progressBySource[previousKey] = completedPage }
        }

        progressBySource[currentKey] = page
        activeStreamIndex = streamIndex
    }

    fun progressPages(): List<ContinuousComicStreamPage> {
        val pagesBySource = linkedMapOf<Pair<String, String?>, ContinuousComicStreamPage>()
        restoredResults.forEach { (key, progress) ->
            val pageCount = progress.pageCount.coerceAtLeast(1)
            val pageIndex = if (progress.percent != null && progress.percent >= 99.5f) {
                pageCount - 1
            } else {
                progress.pageIndex.coerceIn(0, pageCount - 1)
            }
            pagesBySource[key] = ContinuousComicStreamPage(
                bookId = key.first,
                fileId = key.second,
                pageIndex = pageIndex,
                pageCount = pageCount
            )
        }
        progressBySource.forEach { (key, page) -> pagesBySource[key] = page }
        return pagesBySource.values.toList()
    }
}

internal data class ContinuousComicProgressUpdate(
    val book: BookSummary,
    val pageIndex: Int,
    val pageCount: Int,
    val percent: Float?
)

internal fun continuousComicProgressResult(
    page: ContinuousComicStreamPage
): ReadiumComicProgressResult = ReadiumComicProgressResult(
    pageIndex = page.pageIndex,
    pageCount = page.pageCount,
    percent = page.progressPercent(),
    bookId = page.bookId,
    fileId = page.fileId
)

internal fun continuousComicProgressUpdates(
    progressResults: List<ReadiumComicProgressResult>,
    continuousSources: List<ContinuousComicReaderSource>,
    fallbackBook: BookSummary
): List<ContinuousComicProgressUpdate> = progressResults.mapNotNull { progress ->
    val sourceBook = if (progress.bookId == null) {
        fallbackBook
    } else {
        continuousSources.firstOrNull { source ->
            source.book.id == progress.bookId && source.book.fileId == progress.fileId
        }?.book
    }
    sourceBook?.let {
        ContinuousComicProgressUpdate(
            book = it,
            pageIndex = progress.pageIndex,
            pageCount = progress.pageCount,
            percent = progress.percent
        )
    }
}

internal fun continuousComicProgressResultPayload(
    pages: List<ContinuousComicStreamPage>
): ArrayList<ReadiumComicProgressResult> = ArrayList(pages.map(::continuousComicProgressResult))

internal fun continuousComicProgressResultsFromPayload(
    payload: java.io.Serializable?,
    fallback: ReadiumComicProgressResult?
): List<ReadiumComicProgressResult> {
    val restoredResults = (payload as? ArrayList<*>)
        ?.filterIsInstance<ReadiumComicProgressResult>()
        .orEmpty()
    return restoredResults.ifEmpty { listOfNotNull(fallback) }
}
