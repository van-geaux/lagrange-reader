package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.BookBrowseFilter
import com.vangeaux.lagrange.BookDetailInfo
import com.vangeaux.lagrange.BookFileOption
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.CatalogNavigationEntry
import com.vangeaux.lagrange.HomeSection
import com.vangeaux.lagrange.LibraryBooksPage
import com.vangeaux.lagrange.LibrarySummary
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.SeriesDetailInfo
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.UserFacingReason
import com.vangeaux.lagrange.core.BookCatalogModule
import com.vangeaux.lagrange.core.BookCoverModule
import com.vangeaux.lagrange.core.BookDetailModule
import com.vangeaux.lagrange.core.LibraryModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal const val OPDS_ROOT_LIBRARY_ID = "opds-root"
private const val MAX_SEARCH_PAGES = 100
private const val MAX_SERIES_DETAIL_PAGES = 100

/** OPDS 1 catalog projection; server continuation links, not guessed page paths, drive paging. */
internal class OpdsCatalogModule(
    private val feedUrl: suspend () -> String?,
    private val client: OpdsFeedClient = OpdsFeedClient(),
    private val legacyCwa: Boolean = false,
    private val legacySelectedLibraryId: suspend () -> String? = { null },
    private val localCoverLoader: suspend (BookSummary) -> ByteArray? = { null }
) : BookCatalogModule, LibraryModule, BookCoverModule, BookDetailModule {
    override val catalogRootTargetId: String? get() = OPDS_ROOT_LIBRARY_ID.takeUnless { legacyCwa }

    private data class CachedPage(val result: LibraryBooksPage, val nextUrl: String?)
    private val mutex = Mutex()
    private val searchMutex = Mutex()
    private val pagesByTarget = mutableMapOf<String, MutableList<CachedPage>>()
    private val publicationsByBook = mutableMapOf<Pair<String, String>, OpdsEntry.Publication>()
    private val feedTitles = mutableMapOf<String, String>()
    private val searchDescriptionUrlsByRoot = mutableMapOf<String, String?>()
    private val searchTemplatesByRoot = mutableMapOf<String, OpdsSearchTemplate?>()
    private val searchMetadataLoadedRoots = mutableSetOf<String>()
    private val acquisitionSizesByUrl = ConcurrentHashMap<String, Long>()
    private val sizeLookupSemaphore = Semaphore(4)

    override suspend fun loadLibraries(): List<LibrarySummary> {
        val root = configuredFeedUrl()
        val page = loadPage(root, root, 0)
        val title = page.title ?: root
        if (!legacyCwa) {
            feedTitles[root] = title
            val rootEntries = page.navigationEntries.map { entry ->
                LibrarySummary(entry.targetId, entry.title)
            }
            return rootEntries.ifEmpty { listOf(LibrarySummary(OPDS_ROOT_LIBRARY_ID, title)) }
        }
        val saved = legacySelectedLibraryId()?.let { client.resolveLink(root, it, root) }
        val allBooks = page.navigationEntries.firstOrNull { it.title.contains("all books", ignoreCase = true) }
            ?: page.navigationEntries.singleOrNull()
        val target = saved ?: allBooks?.targetId
            ?: if (page.items.isNotEmpty()) root
            else "${root.substringBefore('?').trimEnd('/')}/books/letter/00"
        val targetTitle = allBooks?.title ?: page.title ?: "All books"
        feedTitles[target] = targetTitle
        return listOf(LibrarySummary(target, targetTitle))
    }

    override suspend fun loadBooks(libraryId: String): List<BookSummary> {
        val all = mutableListOf<BookSummary>()
        var page = 0
        while (true) {
            val result = loadBooksPage(libraryId, page)
            all += result.items
            if (result.isComplete) break
            page++
        }
        return all.distinctBy { it.id to it.fileId }
    }

    override suspend fun loadBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter
    ): LibraryBooksPage {
        require(page >= 0) { "OPDS page must not be negative." }
        val root = configuredFeedUrl()
        val target = if (libraryId == OPDS_ROOT_LIBRARY_ID) root else {
            client.resolveLink(root, libraryId, root)
                ?: throw IllegalArgumentException("The OPDS navigation target is outside the configured origin.")
        }
        return loadPage(target, root, page)
    }

    override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int) =
        LibraryBooksPage(page = page, isComplete = true)

    override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? = null

    override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?): LibraryBooksPage {
        val root = configuredFeedUrl()
        val target = if (libraryId == OPDS_ROOT_LIBRARY_ID) root else {
            client.resolveLink(root, libraryId, root)
                ?: throw IllegalArgumentException("The OPDS navigation target is outside the configured origin.")
        }
        if (target == root) {
            searchMutex.withLock {
                searchTemplatesByRoot.remove(root)
                searchMetadataLoadedRoots.remove(root)
            }
        }
        mutex.withLock {
            pagesByTarget.remove(target)
            if (target == root) searchDescriptionUrlsByRoot.remove(root)
        }
        return loadPage(target, root, 0)
    }

    override suspend fun searchBooks(query: String): List<BookSummary> {
        val searchTerms = query.trim()
        if (searchTerms.isBlank()) return emptyList()
        val root = configuredFeedUrl()
        val template = searchTemplate(root)
            ?: throw UserFacingException(
                "Search is not available for this OPDS feed.",
                UserFacingReason.CAPABILITY_UNAVAILABLE
            )
        var requestUrl = template.expand(searchTerms)
            ?: throw UserFacingException(
                "The OPDS search template is not supported.",
                UserFacingReason.CAPABILITY_UNAVAILABLE
            )
        val libraryId = if (legacyCwa) loadLibraries().singleOrNull()?.id ?: root else OPDS_ROOT_LIBRARY_ID
        val visitedUrls = mutableSetOf<String>()
        val results = mutableListOf<BookSummary>()
        var pageCount = 0
        while (true) {
            if (pageCount >= MAX_SEARCH_PAGES) {
                throw IOException("The OPDS search returned too many pages.")
            }
            if (!visitedUrls.add(requestUrl)) {
                throw IOException("The OPDS search feed contains a pagination cycle.")
            }
            val response = client.fetchFeed(requestUrl, root)
            val feed = OpdsAtomParser.parse(response.xml, response.url, root)
            feed.entries.filterIsInstance<OpdsEntry.Publication>().forEach { publication ->
                val acquisition = publication.acquisitions.firstOrNull { candidate ->
                    !legacyCwa || inferMediaKind(
                        acquisitionFormat(candidate.mediaType, candidate.href),
                        filenameFromUrl(candidate.href)
                    ) != MediaKind.AUDIO
                } ?: return@forEach
                val book = publication.toBook(acquisition, legacyCwa, libraryId)
                mutex.withLock { publicationsByBook[root to book.id] = publication }
                results += book
            }
            val nextUrl = feed.nextUrl ?: break
            requestUrl = nextUrl
            pageCount++
        }
        return results.distinctBy { it.id to it.fileId }
    }

    override suspend fun isSearchAvailable(): Boolean = try {
        searchTemplate(configuredFeedUrl()) != null
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    private suspend fun searchTemplate(root: String): OpdsSearchTemplate? = searchMutex.withLock {
        if (root in searchMetadataLoadedRoots) return@withLock searchTemplatesByRoot[root]
        loadPage(root, root, 0)
        val descriptionUrl = mutex.withLock { searchDescriptionUrlsByRoot[root] }
        val template = descriptionUrl?.let { url ->
            val description = client.fetchSearchDescription(url, root)
            OpdsSearchParser.parse(description.xml, description.url, root)
        }
        searchTemplatesByRoot[root] = template
        searchMetadataLoadedRoots += root
        template
    }

    override suspend fun loadBookCover(book: BookSummary): ByteArray? {
        val canExtractLocalCover = !book.localPath.isNullOrBlank() && when (book.mediaKind) {
            MediaKind.EPUB, MediaKind.PDF, MediaKind.COMIC -> true
            else -> false
        }
        if (canExtractLocalCover) {
            try {
                localCoverLoader(book)?.takeIf(ByteArray::isNotEmpty)?.let { return it }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // A missing or unreadable local cover falls back to the OPDS feed cover.
            }
        }
        return book.coverUrl?.let { loadCatalogImage(it) }
    }

    override suspend fun loadCatalogImage(url: String): ByteArray? {
        val root = configuredFeedUrl()
        val safeUrl = client.resolveLink(root, url, root) ?: return null
        return client.fetchImage(safeUrl, root)
    }

    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? =
        loadBookDetail(book, probeMissingSizes = true)

    override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? =
        loadBookDetail(book, probeMissingSizes = false)

    internal suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo {
        val root = configuredFeedUrl()
        val target = client.resolveLink(root, seriesId, root)
            ?: throw IllegalArgumentException("The OPDS Series target is outside the configured origin.")
        val books = mutableListOf<BookSummary>()
        val visitedUrls = mutableSetOf<String>()
        var nextRequestUrl: String? = target
        var page = 0
        var seriesTitle: String? = null
        var responseTotal: Int? = null
        var complete = false

        while (page < MAX_SERIES_DETAIL_PAGES) {
            val requestUrl = nextRequestUrl ?: break
            if (!visitedUrls.add(requestUrl)) {
                throw IOException("The OPDS Series feed contains a pagination cycle.")
            }
            val loaded = loadPage(target, root, page)
            if (page == 0) {
                seriesTitle = loaded.title
                responseTotal = loaded.total
            }
            val membershipName = loaded.title?.takeIf(String::isNotBlank)
                ?: seriesTitle?.takeIf(String::isNotBlank)
                ?: loaded.items.firstNotNullOfOrNull { book ->
                    seriesNameHint(book.seriesName, book.title)
                }
            books += loaded.items.map { book ->
                when {
                    book.seriesId.isNullOrBlank() -> book.copy(
                        seriesId = target,
                        seriesName = membershipName ?: seriesNameHint(book.seriesName, book.title)
                    )
                    book.seriesId == target -> book.copy(
                        seriesName = membershipName ?: seriesNameHint(book.seriesName, book.title)
                    )
                    else -> book
                }
            }
            if (loaded.isComplete) {
                complete = true
                break
            }
            nextRequestUrl = nextUrlAfter(target, page)
                ?: throw IOException("The OPDS Series feed omitted its continuation link.")
            page++
        }
        if (!complete) throw IOException("The OPDS Series feed returned too many pages.")

        val uniqueBooks = books.distinctBy { it.id to it.fileId }
        val name = seriesTitle?.takeIf(String::isNotBlank)
            ?: uniqueBooks.firstNotNullOfOrNull { book -> seriesNameHint(book.seriesName, book.title) }
            ?: "Series"
        return SeriesDetailInfo(
            id = target,
            name = name,
            bookCount = uniqueBooks.size,
            readCount = uniqueBooks.count(BookSummary::isRead),
            authors = uniqueBooks.mapNotNull(BookSummary::author).distinct(),
            books = uniqueBooks,
            responseTotal = responseTotal
        )
    }

    private suspend fun nextUrlAfter(target: String, page: Int): String? = mutex.withLock {
        pagesByTarget[target]?.getOrNull(page)?.nextUrl
    }

    private fun seriesNameHint(linkTitle: String?, bookTitle: String): String? =
        linkTitle?.trim()?.takeIf(String::isNotBlank)
            ?.takeUnless { it.equals(bookTitle.trim(), ignoreCase = true) }

    private suspend fun loadBookDetail(book: BookSummary, probeMissingSizes: Boolean): BookDetailInfo? {
        val root = configuredFeedUrl()
        val publication = mutex.withLock { publicationsByBook[root to book.id] } ?: return BookDetailInfo(book)
        val options = coroutineScope {
            publication.acquisitions.mapIndexed { index, acquisition ->
                async {
                    val detailBook = publication.toBook(acquisition, legacyCwa, book.libraryId)
                    val matchingSeries = publication.series?.takeIf { series ->
                        (book.seriesId.isNullOrBlank() || series.href == book.seriesId) &&
                            (book.seriesName.isNullOrBlank() || series.title == book.seriesName)
                    }
                    val contextualBook = detailBook.copy(
                        seriesId = book.seriesId?.takeIf(String::isNotBlank) ?: matchingSeries?.href,
                        seriesName = seriesNameHint(book.seriesName, detailBook.title)
                            ?: seriesNameHint(matchingSeries?.title, detailBook.title),
                        seriesIndex = book.seriesIndex
                    )
                    if (legacyCwa && contextualBook.mediaKind == MediaKind.AUDIO) return@async null
                    BookFileOption(
                        book = contextualBook,
                        filename = contextualBook.filename,
                        sizeBytes = acquisitionSizeBytes(acquisition, root, probeMissingSizes),
                        role = if (index == 0) "primary" else "alternate"
                    )
                }
            }.awaitAll().filterNotNull()
        }
        val selected = options.firstOrNull { it.book.fileId == book.fileId }?.book
            ?: options.firstOrNull()?.book
            ?: book
        return BookDetailInfo(
            book = selected,
            libraryName = feedTitles[root] ?: feedTitles[book.libraryId],
            publisher = publication.publisher,
            synopsis = publication.summary,
            publishedDate = publication.updated,
            language = publication.language,
            genres = publication.categories,
            fileCount = options.size,
            availableFiles = options,
            totalSizeBytes = options.mapNotNull { it.sizeBytes }.takeIf { it.isNotEmpty() }?.sum()
        )
    }

    override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo =
        throw UnsupportedOperationException("OPDS feeds do not define user-rating mutations.")

    private suspend fun loadPage(target: String, root: String, page: Int): LibraryBooksPage = mutex.withLock {
        val cache = pagesByTarget.getOrPut(target) { mutableListOf() }
        while (cache.size <= page) {
            val requestUrl = if (cache.isEmpty()) target else cache.last().nextUrl ?: break
            val response = client.fetchFeed(requestUrl, root)
            val feed = OpdsAtomParser.parse(response.xml, response.url, root)
            if (target == root && cache.isEmpty()) {
                searchDescriptionUrlsByRoot[root] = feed.searchDescriptionUrl
            }
            val publications = feed.entries.filterIsInstance<OpdsEntry.Publication>()
            val items = publications.mapNotNull { publication ->
                val acquisition = publication.acquisitions.firstOrNull { candidate ->
                    !legacyCwa || inferMediaKind(acquisitionFormat(candidate.mediaType, candidate.href), filenameFromUrl(candidate.href)) != MediaKind.AUDIO
                } ?: return@mapNotNull null
                publication.toBook(acquisition, legacyCwa, target).also { book ->
                    publicationsByBook[root to book.id] = publication
                }
            }
            val navigation = feed.entries.filterIsInstance<OpdsEntry.Navigation>()
                .map { CatalogNavigationEntry(it.id, it.title, it.href) }
            val title = feed.title
            val loaded = LibraryBooksPage(
                items = items,
                total = feed.totalResults,
                page = cache.size,
                size = items.size,
                isComplete = feed.nextUrl == null,
                title = title,
                navigationEntries = navigation
            )
            cache += CachedPage(loaded, feed.nextUrl)
            title?.let { feedTitles[target] = it }
        }
        cache.getOrNull(page)?.result ?: LibraryBooksPage(
            page = page,
            isComplete = cache.lastOrNull()?.nextUrl == null,
            title = cache.lastOrNull()?.result?.title
        )
    }

    private suspend fun configuredFeedUrl(): String = feedUrl()?.trim()?.takeIf(String::isNotEmpty)
        ?: throw IllegalStateException("No OPDS feed URL is configured.")

    private suspend fun acquisitionSizeBytes(
        acquisition: OpdsAcquisition,
        root: String,
        probeMissingSizes: Boolean
    ): Long? {
        acquisition.lengthBytes?.takeIf { it >= 0L }?.let { return it }
        val url = client.resolveLink(root, acquisition.href, root) ?: return null
        acquisitionSizesByUrl[url]?.let { return it }
        if (!probeMissingSizes) return null
        return sizeLookupSemaphore.withPermit {
            acquisitionSizesByUrl[url] ?: try {
                client.fetchContentLength(url, root)?.also { acquisitionSizesByUrl.putIfAbsent(url, it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun OpdsEntry.Publication.toBook(
        acquisition: OpdsAcquisition,
        useLegacyCwaIdentity: Boolean = legacyCwa,
        libraryId: String = OPDS_ROOT_LIBRARY_ID
    ): BookSummary {
        val format = acquisitionFormat(acquisition.mediaType, acquisition.href)
        val filename = if (useLegacyCwaIdentity) "$title.$format" else filenameFromUrl(acquisition.href)
        return BookSummary(
            libraryId = libraryId,
            id = id,
            fileId = if (useLegacyCwaIdentity) "$id:${acquisition.href}" else acquisition.href,
            title = title,
            filename = filename,
            author = author,
            format = format,
            mediaKind = inferMediaKind(format, filename),
            downloadUrl = acquisition.href,
            streamUrl = acquisition.href,
            coverUrl = coverUrl,
            updatedAtMillis = updated?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            seriesId = series?.href,
            seriesName = seriesNameHint(series?.title, title),
            genres = categories,
            availableFormats = acquisitions.mapNotNull { candidate ->
                val candidateFormat = acquisitionFormat(candidate.mediaType, candidate.href)
                if (useLegacyCwaIdentity && inferMediaKind(candidateFormat, filenameFromUrl(candidate.href)) == MediaKind.AUDIO) null
                else candidateFormat
            }.distinct()
        )
    }

    private fun acquisitionFormat(mediaType: String?, url: String): String {
        val mime = mediaType.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
        when {
            mime.contains("epub") -> return "epub"
            mime == "application/pdf" -> return "pdf"
            mime.contains("comicbook-rar") || mime.contains("x-rar") -> return "cbr"
            mime.contains("comicbook") || mime == "application/zip" -> return "cbz"
            mime.contains("mobi") -> return "mobi"
            mime.startsWith("audio/") -> return mime.substringAfter('/').substringBefore('+')
        }
        return filenameFromUrl(url).substringAfterLast('.', "").takeIf(String::isNotBlank)?.lowercase(Locale.ROOT)
            ?: mime.takeIf(String::isNotBlank)
            ?: "book"
    }

    private fun inferMediaKind(format: String?, filename: String): MediaKind {
        val token = (format?.substringAfterLast('/') ?: filename.substringAfterLast('.', ""))
            .substringBefore(';').trim().lowercase(Locale.ROOT)
        return when (token) {
            "epub", "epub+zip" -> MediaKind.EPUB
            "pdf" -> MediaKind.PDF
            "cbz", "cbr", "cb7" -> MediaKind.COMIC
            "mp3", "m4a", "m4b", "opus", "mpeg", "ogg" -> MediaKind.AUDIO
            else -> MediaKind.UNKNOWN
        }
    }

    private fun filenameFromUrl(value: String): String = runCatching {
        URI(value).path.substringAfterLast('/').ifBlank { "publication" }
    }.getOrDefault("publication")
}
