package com.vangeaux.lagrange

import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject

enum class BookReadFilter(
    val label: String,
    @StringRes val labelRes: Int,
    internal val serverOperator: String?
) {
    ALL("All", R.string.browse_filter_all, null),
    UNREAD("Unread", R.string.browse_filter_unread, "isUnread"),
    IN_PROGRESS("In progress", R.string.browse_filter_in_progress, "isInProgress"),
    FINISHED("Finished", R.string.browse_filter_finished, "isFinished")
}

enum class BookFormatFilter(
    val label: String,
    @StringRes val labelRes: Int,
    internal val serverValues: List<String>,
    internal val mediaKinds: Set<MediaKind>
) {
    ALL("All formats", R.string.browse_filter_all_formats, emptyList(), emptySet()),
    EPUB("EPUB", R.string.browse_filter_epub, listOf("epub"), setOf(MediaKind.EPUB)),
    PDF("PDF", R.string.browse_filter_pdf, listOf("pdf"), setOf(MediaKind.PDF)),
    AUDIO("Audio", R.string.browse_filter_audio, listOf("mp3", "m4b", "audio"), setOf(MediaKind.AUDIO)),
    COMIC("Comic", R.string.browse_filter_comic, listOf("cbz", "cbr", "cb7", "comic"), setOf(MediaKind.COMIC))
}

enum class BookSortOption(
    val label: String,
    @StringRes val labelRes: Int,
    internal val serverField: String?
) {
    SERVER_DEFAULT("Server default", R.string.browse_filter_server_default, null),
    TITLE("Title", R.string.browse_filter_title, "title"),
    AUTHOR("Author", R.string.browse_filter_author, "author"),
    SERIES("Series", R.string.browse_filter_sort_series, "series"),
    ADDED("Date added", R.string.browse_filter_date_added, "addedAt"),
    UPDATED("Date updated", R.string.browse_filter_date_updated, "updatedAt"),
    READ_PROGRESS("Read progress", R.string.browse_filter_read_progress, "readProgress"),
    LAST_READ("Last read", R.string.browse_filter_last_read, "lastReadAt"),
    FORMAT("Format", R.string.browse_filter_format, "format")
}

enum class SortDirection(
    val label: String,
    @StringRes val labelRes: Int,
    internal val serverValue: String
) {
    ASCENDING("Ascending", R.string.browse_filter_ascending, "asc"),
    DESCENDING("Descending", R.string.browse_filter_descending, "desc")
}

data class BookBrowseFilter(
    val title: String? = null,
    val author: String? = null,
    val series: String? = null,
    val genre: String? = null,
    val readStatus: BookReadFilter = BookReadFilter.ALL,
    val format: BookFormatFilter = BookFormatFilter.ALL,
    val sort: BookSortOption = BookSortOption.SERVER_DEFAULT,
    val direction: SortDirection = SortDirection.ASCENDING,
    val readStatuses: Set<BookReadFilter> = emptySet(),
    val formats: Set<BookFormatFilter> = emptySet()
) {
    val effectiveReadStatuses: Set<BookReadFilter>
        get() = if (readStatuses.isEmpty()) setOf(readStatus) else readStatuses

    val effectiveFormats: Set<BookFormatFilter>
        get() = if (formats.isEmpty()) setOf(format) else formats

    val isActive: Boolean
        get() = !title.isNullOrBlank() || !author.isNullOrBlank() || !series.isNullOrBlank() || !genre.isNullOrBlank() ||
            effectiveReadStatuses.any { it != BookReadFilter.ALL } ||
            effectiveFormats.any { it != BookFormatFilter.ALL } ||
            sort != BookSortOption.SERVER_DEFAULT
}

internal fun <T> toggleExclusiveFilterSelection(selected: Set<T>, option: T, allOption: T): Set<T> {
    if (option == allOption) return setOf(allOption)
    val withoutAll = selected - allOption
    val next = if (option in withoutAll) withoutAll - option else withoutAll + option
    return next.ifEmpty { setOf(allOption) }
}

enum class SeriesCompletionFilter(
    val label: String,
    @StringRes val labelRes: Int,
    internal val serverValue: String?
) {
    ALL("All", R.string.browse_filter_all, null),
    NOT_STARTED("Not started", R.string.browse_series_filter_not_started, "not_started"),
    IN_PROGRESS("In progress", R.string.browse_filter_in_progress, "in_progress"),
    COMPLETE("Complete", R.string.browse_series_filter_complete, "complete")
}

enum class SeriesSortOption(
    val label: String,
    @StringRes val labelRes: Int,
    internal val serverField: String
) {
    NAME("Name", R.string.browse_series_sort_name, "name"),
    BOOK_COUNT("Book count", R.string.browse_series_sort_book_count, "bookCount"),
    LAST_ADDED("Last added", R.string.browse_series_sort_last_added, "lastAddedAt"),
    READ_PROGRESS("Read progress", R.string.browse_filter_read_progress, "readProgress")
}

data class SeriesCatalogFilter(
    val query: String? = null,
    val author: String? = null,
    val genre: String? = null,
    val libraryId: String? = null,
    val completion: SeriesCompletionFilter = SeriesCompletionFilter.ALL,
    val libraryIds: Set<String> = emptySet(),
    val completions: Set<SeriesCompletionFilter> = emptySet(),
    val sort: SeriesSortOption = SeriesSortOption.NAME,
    val direction: SortDirection = SortDirection.ASCENDING,
    val includeCounts: Boolean = true,
    val homeSection: HomeSection? = null
) {
    val effectiveLibraryIds: Set<String>
        get() = if (libraryIds.isEmpty()) libraryId?.let(::setOf).orEmpty() else libraryIds

    val effectiveCompletions: Set<SeriesCompletionFilter>
        get() = if (completions.isEmpty()) setOf(completion) else completions

    val isActive: Boolean
        get() = !query.isNullOrBlank() || !author.isNullOrBlank() || !genre.isNullOrBlank() ||
            effectiveLibraryIds.isNotEmpty() || effectiveCompletions.any { it != SeriesCompletionFilter.ALL } ||
            sort != SeriesSortOption.NAME || direction != SortDirection.ASCENDING
}

internal fun SeriesCatalogFilter.toStorageValue(): String = JSONObject()
    .put("query", query)
    .put("author", author)
    .put("genre", genre)
    .put("libraryId", libraryId)
    .put("completion", completion.name)
    .put("libraryIds", JSONArray(libraryIds.toList().sorted()))
    .put("completions", JSONArray(completions.map { it.name }.sorted()))
    .put("sort", sort.name)
    .put("direction", direction.name)
    .toString()

internal fun SeriesCatalogFilter.toSeriesQueryParameters(): List<Pair<String, String>> = buildList {
    author?.trim()?.takeIf { it.isNotBlank() }?.let { add("author" to it) }
    genre?.trim()?.takeIf { it.isNotBlank() }?.let { add("genre" to it) }
    effectiveLibraryIds
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinct()
        .forEach { add("libraryId" to it) }
    effectiveCompletions
        .mapNotNull { it.serverValue }
        .distinct()
        .forEach { add("completionStatus" to it) }
}

internal fun mergeSeriesCatalogPages(pages: List<SeriesCatalogPage>): SeriesCatalogPage {
    val items = LinkedHashMap<String, SeriesSummary>()
    pages.flatMap { it.items }.forEach { items.putIfAbsent(seriesCatalogItemKey(it), it) }
    val jumpIndex = pages.flatMap { it.jumpIndex.orEmpty() }
        .distinctBy { it.id }
        .takeIf { it.isNotEmpty() }
    return SeriesCatalogPage(
        items = items.values.toList(),
        total = pages.sumOf { it.total ?: it.items.size },
        page = pages.firstOrNull()?.page,
        size = pages.sumOf { it.size ?: it.items.size }.takeIf { it > 0 },
        jumpIndex = jumpIndex
    )
}

internal fun seriesCatalogItemKey(series: SeriesSummary): String =
    series.libraryId?.let { "$it\u0000${series.id}" } ?: series.id

internal fun seriesCatalogFilterFromStorage(value: String?): SeriesCatalogFilter? = runCatching {
    val json = JSONObject(value ?: return null)
    SeriesCatalogFilter(
        query = json.optString("query").takeIf { it.isNotBlank() },
        author = json.optString("author").takeIf { it.isNotBlank() },
        genre = json.optString("genre").takeIf { it.isNotBlank() },
        libraryId = json.optString("libraryId").takeIf { it.isNotBlank() },
        completion = SeriesCompletionFilter.valueOf(json.optString("completion")),
        libraryIds = json.optJSONArray("libraryIds")?.let { values ->
            buildSet { repeat(values.length()) { add(values.getString(it)) } }
        }.orEmpty(),
        completions = json.optJSONArray("completions")?.let { values ->
            buildSet { repeat(values.length()) { add(SeriesCompletionFilter.valueOf(values.getString(it))) } }
        }.orEmpty(),
        sort = SeriesSortOption.valueOf(json.optString("sort")),
        direction = SortDirection.valueOf(json.optString("direction"))
    )
}.getOrNull()

internal fun BookBrowseFilter.toServerFilter(): JSONObject? {
    val rules = JSONArray()
    listOf("title" to title, "series" to series).forEach { (field, value) ->
        value?.trim()?.takeIf { it.isNotBlank() }?.let { text ->
            rules.put(
                JSONObject()
                    .put("type", "rule")
                    .put("field", field)
                    .put("operator", "contains")
                    .put("value", text)
            )
        }
    }
    listOf("author" to author, "genre" to genre).forEach { (field, value) ->
        value?.trim()?.takeIf { it.isNotBlank() }?.let { text ->
            rules.put(
                JSONObject()
                    .put("type", "rule")
                    .put("field", field)
                    .put("operator", "includesAny")
                    .put("value", JSONArray().put(text))
            )
        }
    }
    val readStatusRules = effectiveReadStatuses.mapNotNull { status ->
        status.serverOperator?.let { operator ->
            JSONObject()
                .put("type", "rule")
                .put("field", "readProgress")
                .put("operator", operator)
        }
    }
    when (readStatusRules.size) {
        1 -> rules.put(readStatusRules.single())
        in 2..Int.MAX_VALUE -> rules.put(
            JSONObject()
                .put("type", "group")
                .put("join", "OR")
                .put("rules", JSONArray(readStatusRules))
        )
    }
    val serverFormats = effectiveFormats.flatMap { it.serverValues }.distinct()
    if (serverFormats.isNotEmpty()) {
        rules.put(
            JSONObject()
                .put("type", "rule")
                .put("field", "format")
                .put("operator", "includesAny")
                .put("value", JSONArray(serverFormats))
        )
    }
    return if (rules.length() == 0) {
        null
    } else {
        JSONObject()
            .put("type", "group")
            .put("join", "AND")
            .put("rules", rules)
    }
}

internal fun BookBrowseFilter.toStorageValue(): String = JSONObject()
    .put("title", title)
    .put("author", author)
    .put("series", series)
    .put("genre", genre)
    .put("readStatus", readStatus.name)
    .put("format", format.name)
    .put("sort", sort.name)
    .put("direction", direction.name)
    .put("readStatuses", JSONArray(readStatuses.map { it.name }))
    .put("formats", JSONArray(formats.map { it.name }))
    .toString()

internal fun bookBrowseFilterFromStorage(value: String?): BookBrowseFilter? = runCatching {
    val json = JSONObject(value ?: return null)
    BookBrowseFilter(
        title = json.optString("title").takeIf { it.isNotBlank() },
        author = json.optString("author").takeIf { it.isNotBlank() },
        series = json.optString("series").takeIf { it.isNotBlank() },
        genre = json.optString("genre").takeIf { it.isNotBlank() },
        readStatus = BookReadFilter.valueOf(json.optString("readStatus")),
        format = BookFormatFilter.valueOf(json.optString("format")),
        sort = BookSortOption.valueOf(json.optString("sort")),
        direction = SortDirection.valueOf(json.optString("direction")),
        readStatuses = json.optJSONArray("readStatuses")?.let { values ->
            buildSet { repeat(values.length()) { add(BookReadFilter.valueOf(values.getString(it))) } }
                .takeUnless { it.isEmpty() || BookReadFilter.ALL in it }
                .orEmpty()
        }.orEmpty(),
        formats = json.optJSONArray("formats")?.let { values ->
            buildSet { repeat(values.length()) { add(BookFormatFilter.valueOf(values.getString(it))) } }
                .takeUnless { it.isEmpty() || BookFormatFilter.ALL in it }
                .orEmpty()
        }.orEmpty()
    )
}.getOrNull()

internal fun filterAndSortLocalBooks(
    books: List<BookSummary>,
    filter: BookBrowseFilter
): List<BookSummary> {
    val filtered = books.filter { book ->
        val titleMatches = filter.title.isNullOrBlank() || book.title.contains(filter.title.trim(), ignoreCase = true)
        val authorMatches = filter.author.isNullOrBlank() || book.author.orEmpty().contains(filter.author.trim(), ignoreCase = true)
        val seriesMatches = filter.series.isNullOrBlank() || book.seriesName.orEmpty().contains(filter.series.trim(), ignoreCase = true)
        val genreMatches = filter.genre.isNullOrBlank() || book.genres.any {
            it.contains(filter.genre.trim(), ignoreCase = true)
        }
        val readMatches = filter.effectiveReadStatuses.any { status ->
            when (status) {
                BookReadFilter.ALL -> true
                BookReadFilter.UNREAD -> !book.hasStartedReading() && !book.isRead
                BookReadFilter.IN_PROGRESS -> book.hasStartedReading() && !book.isRead && (book.progressPercent ?: 0f) < 99.5f
                BookReadFilter.FINISHED -> book.isRead || (book.progressPercent ?: 0f) >= 99.5f
            }
        }
        val formatMatches = filter.effectiveFormats.any {
            it == BookFormatFilter.ALL || book.mediaKind in it.mediaKinds
        }
        titleMatches && authorMatches && seriesMatches && genreMatches && readMatches && formatMatches
    }
    val comparator = when (filter.sort) {
        BookSortOption.SERVER_DEFAULT -> null
        BookSortOption.TITLE -> compareBy<BookSummary> { it.title.lowercase() }
        BookSortOption.AUTHOR -> compareBy<BookSummary> { it.author.orEmpty().lowercase() }.thenBy { it.title.lowercase() }
        BookSortOption.SERIES -> compareBy<BookSummary> { it.seriesName.orEmpty().lowercase() }.thenBy { it.seriesIndex ?: Double.MAX_VALUE }
        BookSortOption.ADDED -> compareBy<BookSummary> { it.addedAtMillis ?: 0L }
        BookSortOption.UPDATED -> compareBy<BookSummary> { it.updatedAtMillis ?: 0L }
        BookSortOption.READ_PROGRESS -> compareBy<BookSummary> { it.progressPercent ?: 0f }
        BookSortOption.LAST_READ -> compareBy<BookSummary> { it.lastReadAtMillis ?: 0L }
        BookSortOption.FORMAT -> compareBy<BookSummary> { it.format.orEmpty().lowercase() }
    }
    return comparator?.let { base ->
        if (filter.direction == SortDirection.ASCENDING) filtered.sortedWith(base) else filtered.sortedWith(base.reversed())
    } ?: filtered
}

internal fun aggregateBooksToSeriesCatalog(books: List<BookSummary>): SeriesCatalogPage {
    val items = books.asSequence()
        .filter { !it.seriesId.isNullOrBlank() || !it.seriesName.isNullOrBlank() }
        .groupBy { it.seriesId?.takeIf(String::isNotBlank) ?: "name:${it.seriesName!!.trim()}" }
        .map { (key, grouped) ->
            SeriesSummary(
                id = key,
                name = grouped.firstNotNullOfOrNull { it.seriesName?.takeIf(String::isNotBlank) } ?: "Series",
                authors = grouped.flatMap { it.author.orEmpty().split(",") }.map(String::trim).filter(String::isNotBlank).distinct().sorted(),
                bookCount = grouped.size,
                readCount = grouped.count { it.isRead || (it.progressPercent ?: 0f) >= 99.5f },
                availableFormats = normalizedAvailableFormats(
                    grouped.flatMap { book ->
                        book.availableFormats.map { it to MediaKind.UNKNOWN }
                            .ifEmpty { listOf(book.format to book.mediaKind) }
                    }
                ),
                downloadedFormats = normalizedAvailableFormats(
                    grouped.flatMap { book -> downloadedFormatLabels(book).map { it to MediaKind.UNKNOWN } }
                ),
                genres = grouped.flatMap { it.genres }.distinct().sorted(),
                coverUrl = grouped.firstNotNullOfOrNull { it.coverUrl },
                coverBookId = grouped.firstOrNull { it.coverUrl != null }?.id,
                coverAspectRatio = grouped.firstOrNull { it.coverUrl != null }?.coverAspectRatio
                    ?: grouped.first().coverAspectRatio,
                lastAddedAtMillis = grouped.mapNotNull { it.addedAtMillis }.maxOrNull()
            )
        }
        .sortedBy { it.name.lowercase() }
    return SeriesCatalogPage(items = items, total = items.size, page = 0, size = items.size)
}

internal fun filterBooksForSeriesCatalog(books: List<BookSummary>, libraryId: String?): List<BookSummary> =
    books.filter { libraryId.isNullOrBlank() || it.libraryId == libraryId }

internal fun enrichSeriesAvailableFormats(
    series: List<SeriesSummary>,
    books: List<BookSummary>
): List<SeriesSummary> {
    if (series.isEmpty() || books.isEmpty()) return series

    val byId = mutableMapOf<String, MutableList<IndexedValue<BookSummary>>>()
    val byName = sortedMapOf<String, MutableList<IndexedValue<BookSummary>>>(String.CASE_INSENSITIVE_ORDER)
    for ((position, book) in books.withIndex()) {
        val entry = IndexedValue(position, book)
        book.seriesId?.let { byId.getOrPut(it) { mutableListOf() }.add(entry) }
        book.seriesName?.let { byName.getOrPut(it) { mutableListOf() }.add(entry) }
    }

    return series.map { item ->
        val idMatches = byId[item.id].orEmpty()
        val nameMatches = byName[item.name].orEmpty()
        // Merge the ordered index hits so a book matched by both keys is used only once.
        val matchingBooks = buildList {
            var i = 0
            var j = 0
            while (i < idMatches.size || j < nameMatches.size) {
                val id = idMatches.getOrNull(i)
                val name = nameMatches.getOrNull(j)
                if (id != null && (name == null || id.index <= name.index)) {
                    add(id.value)
                    i++
                    if (id.index == name?.index) j++
                } else if (name != null) {
                    add(name.value)
                    j++
                }
            }
        }
        if (matchingBooks.isEmpty()) item else item.copy(
            availableFormats = normalizedAvailableFormats(
                item.availableFormats.map { it to MediaKind.UNKNOWN } + matchingBooks.flatMap { book ->
                    book.availableFormats.map { it to MediaKind.UNKNOWN }
                        .ifEmpty { listOf(book.format to book.mediaKind) }
                }
            ),
            downloadedFormats = normalizedAvailableFormats(
                item.downloadedFormats.map { it to MediaKind.UNKNOWN } +
                    matchingBooks.flatMap { book -> downloadedFormatLabels(book).map { it to MediaKind.UNKNOWN } }
            )
        )
    }
}

internal fun enrichSeriesCoverAspects(
    series: List<SeriesSummary>,
    books: List<BookSummary>
): List<SeriesSummary> {
    if (series.isEmpty()) return series

    val booksById = books.groupBy { it.id }
    val booksBySeriesId = books.filter { !it.seriesId.isNullOrBlank() }.groupBy { it.seriesId }
    val booksBySeriesName = books.filter { !it.seriesName.isNullOrBlank() }
        .groupBy { it.seriesName!!.trim().lowercase() }
    return series.map { item ->
        val coverBooks = item.coverBookId?.let { booksById[it] }.orEmpty()
        val matchingBooks = booksBySeriesId[item.id]
            ?: booksBySeriesName[item.name.trim().lowercase()].orEmpty()
        val candidates = coverBooks.ifEmpty { matchingBooks }
        val ratio = candidates.map { it.coverAspectRatio }.distinct().singleOrNull()
        if (ratio == null || ratio == item.coverAspectRatio) item else item.copy(coverAspectRatio = ratio)
    }
}

internal fun filterAndSortSeriesCatalog(
    items: List<SeriesSummary>,
    filter: SeriesCatalogFilter
): List<SeriesSummary> {
    val filtered = items.filter { series ->
        val queryMatches = filter.query.isNullOrBlank() || series.name.contains(filter.query.trim(), ignoreCase = true)
        val authorMatches = filter.author.isNullOrBlank() || series.authors.any {
            it.contains(filter.author.trim(), ignoreCase = true)
        }
        val genreMatches = filter.genre.isNullOrBlank() || series.genres.any {
            it.contains(filter.genre.trim(), ignoreCase = true)
        }
        val completionMatches = filter.effectiveCompletions.any { completion ->
            when (completion) {
                SeriesCompletionFilter.ALL -> true
                SeriesCompletionFilter.NOT_STARTED -> series.readCount == 0
                SeriesCompletionFilter.IN_PROGRESS -> series.readCount in 1 until series.bookCount
                SeriesCompletionFilter.COMPLETE -> series.bookCount > 0 && series.readCount >= series.bookCount
            }
        }
        queryMatches && authorMatches && genreMatches && completionMatches
    }
    return sortSeriesCatalogItems(filtered, filter)
}

internal fun sortSeriesCatalogItems(
    items: List<SeriesSummary>,
    filter: SeriesCatalogFilter
): List<SeriesSummary> {
    val comparator = when (filter.sort) {
        SeriesSortOption.NAME -> compareBy<SeriesSummary> { it.name.lowercase() }
        SeriesSortOption.BOOK_COUNT -> compareBy { it.bookCount }
        SeriesSortOption.LAST_ADDED -> compareBy<SeriesSummary> { it.lastAddedAtMillis ?: 0L }
        SeriesSortOption.READ_PROGRESS -> compareBy<SeriesSummary> {
            if (it.bookCount == 0) 0f else it.readCount.toFloat() / it.bookCount
        }
    }
    return if (filter.direction == SortDirection.ASCENDING) items.sortedWith(comparator)
    else items.sortedWith(comparator.reversed())
}

internal fun mergeSmartScopeBookPages(pages: List<List<BookSummary>>): List<BookSummary> =
    pages.flatten().asReversed().distinctBy { it.id to it.fileId }.asReversed()

internal fun cachedSmartScopeBooksPage(
    scopeId: Long,
    requestedPage: Int,
    cachedPayloads: List<String>,
    downloads: Map<String, DownloadRecord>,
    serverBase: String
): LibraryBooksPage? {
    val page = requestedPage.coerceAtLeast(0)
    for ((index, payload) in cachedPayloads.withIndex()) {
        val parsed = BookOrbitPayloadParser.parseSmartScopeBooksPage(scopeId, payload, downloads, serverBase)
        val cachedPage = parsed.page ?: index
        if (cachedPage == page) {
            val size = parsed.size
            return LibraryBooksPage(
                items = parsed.books,
                total = parsed.total,
                page = cachedPage,
                size = size,
                isComplete = parsed.total?.let { (page + 1) * (size ?: parsed.books.size) >= it }
                    ?: (parsed.books.size < (size ?: 100))
            )
        }
    }
    return null
}

internal fun BookSummary.isUnread(): Boolean {
    return !isRead && !hasStartedReading()
}

private fun BookSummary.hasStartedReading(): Boolean {
    return (progressPercent ?: 0f) > 0f ||
        (progressPositionMs ?: 0L) > 0L ||
        (progressPageIndex ?: 0) > 0 ||
        !progressLabel.isNullOrBlank()
}
