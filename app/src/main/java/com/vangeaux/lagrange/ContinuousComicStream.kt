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
    val pageCount: Int,
    val pageMediaType: String?,
    val initialPage: Int
)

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
                        pageCount = json.getInt("pageCount"),
                        pageMediaType = json.nullableString("pageMediaType"),
                        initialPage = json.optInt("initialPage", 0).coerceAtLeast(0)
                    )
                }.getOrNull() ?: continue
                if (descriptor.bookId.isNotBlank() && descriptor.libraryId.isNotBlank() &&
                    descriptor.readerKey.isNotBlank() && descriptor.pageCount >= 0 &&
                    (descriptor.localFilePath != null ||
                        (!descriptor.pagesUrl.isNullOrBlank() && descriptor.pageCount > 0))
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

    suspend fun loadOrEmpty(loader: suspend () -> List<BookSummary>): List<BookSummary> = try {
        loader()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Throwable) {
        emptyList()
    }

    val candidates = if (offline) {
        loadOrEmpty(loadCachedBooks)
    } else {
        loadOrEmpty(loadSeriesBooks) + loadOrEmpty(loadCachedBooks)
    }
    val orderedBooks = continuousSeriesStreamBooks(current.book, candidates)
        .distinctBy { listOf(it.libraryId, it.id, it.fileId.orEmpty()) }

    return orderedBooks.mapNotNull { candidate ->
        if (candidate.id == current.book.id && candidate.fileId == current.book.fileId) {
            return@mapNotNull current
        }
        val prepared = try {
            buildState(candidate, offline)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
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
