package com.vangeaux.lagrange.provider.komga

import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

private inline fun <T> komgaRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (error: CancellationException) {
    throw error
} catch (error: Throwable) {
    Result.failure(error)
}

internal fun komgaDownloadedLocalFile(record: DownloadRecord?, fallbackPath: String?): File? =
    listOfNotNull(record?.localPath, fallbackPath)
        .asSequence()
        .map(::File)
        .firstOrNull(File::isFile)

internal fun komgaLocalReaderBook(book: BookSummary, record: DownloadRecord?): BookSummary? =
    komgaDownloadedLocalFile(record, book.localPath)?.let { file ->
        book.copy(localPath = file.absolutePath)
    }

internal fun komgaCatalogPageNumbers(total: Int?, pageSize: Int, firstPage: Int = 0): IntRange {
    if (total == null || total <= 0 || pageSize <= 0) return IntRange.EMPTY
    val pageCount = (total + pageSize - 1) / pageSize
    return if (pageCount <= firstPage + 1) IntRange.EMPTY else (firstPage + 1)..(pageCount - 1)
}

internal fun komgaReaderPageIndex(book: BookSummary): Int =
    if (book.mediaKind == MediaKind.EPUB) 0 else book.progressPageIndex ?: 0

internal fun komgaOfflineBrowserState(serverUrl: String, books: List<BookSummary>): BrowserState? =
    books.takeIf { it.isNotEmpty() }?.let { localBooks ->
        BrowserState(
            serverUrl = serverUrl,
            libraries = emptyList(),
            selectedLibraryId = null,
            books = localBooks,
            homeBooks = localBooks,
            isCatalogComplete = true
        )
    }

internal fun komgaMergeDownloadedBooks(cached: List<BookSummary>, local: List<BookSummary>): List<BookSummary> {
    val localByKey = local.flatMap { book -> listOfNotNull(book.fileId, book.id).map { it to book } }.toMap()
    val merged = cached.map { book -> localByKey[book.fileId ?: book.id]?.let { book.copy(localPath = it.localPath) } ?: book }
    val known = merged.flatMap { listOfNotNull(it.fileId, it.id) }.toSet()
    return merged + local.filter { book -> listOfNotNull(book.fileId, book.id).none(known::contains) }
}

internal fun komgaCachedSeriesCatalogFromBooks(
    books: List<BookSummary>,
    filter: SeriesCatalogFilter,
    page: Int
): SeriesCatalogPage {
    val filtered = filterAndSortSeriesCatalog(
        aggregateBooksToSeriesCatalog(filterBooksForSeriesCatalog(books, filter.libraryId)).items,
        filter
    )
    val from = (page * 20).coerceAtMost(filtered.size)
    val to = (from + 20).coerceAtMost(filtered.size)
    return SeriesCatalogPage(filtered.subList(from, to), filtered.size, page, 20)
}

internal fun komgaCachedSeriesDetailFromBooks(
    books: List<BookSummary>,
    seriesId: String
): SeriesDetailInfo? {
    val seriesBooks = books
        .filter { it.seriesId == seriesId || (it.seriesId.isNullOrBlank() && "name:${it.seriesName}" == seriesId) }
        .sortedWith(compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }.thenBy { it.title })
    if (seriesBooks.isEmpty()) return null
    return SeriesDetailInfo(
        id = seriesId,
        name = seriesBooks.firstNotNullOfOrNull { it.seriesName?.takeIf(String::isNotBlank) } ?: "Series",
        bookCount = seriesBooks.size,
        readCount = seriesBooks.count { it.isRead || (it.progressPercent ?: 0f) >= 99.5f },
        authors = seriesBooks.flatMap { it.author.orEmpty().split(",") }.map(String::trim)
            .filter(String::isNotBlank).distinct().sorted(),
        books = seriesBooks
    )
}

internal fun komgaDownloadedEpubFile(record: DownloadRecord?, fallbackPath: String?): File? =
    komgaDownloadedLocalFile(record, fallbackPath)

class KomgaRepository(context: Context) : BookOrbitDataSource, ProfileSessionAware {
    internal fun localizedMessage(messageRes: Int, fallback: String, vararg formatArgs: Any): String =
        providerErrorMessage(appContext, messageRes, fallback, *formatArgs)

    private val appContext = context.applicationContext
    private val preferences = context.getSharedPreferences("komga_connection", Context.MODE_PRIVATE)
    private val authModule = KomgaAuthModuleImpl(appContext)
    private val libraryModule = KomgaLibraryModuleImpl(authModule)
    private val catalogModule = KomgaBookCatalogModuleImpl(authModule)
    private val collectionModule = KomgaCollectionModuleImpl(authModule, catalogModule)
    private val seriesModule = KomgaSeriesModuleImpl(authModule, catalogModule)
    private val homeModule = KomgaHomeShelfModuleImpl(authModule)
    private val readingStatusModule = KomgaReadingStatusModuleImpl(authModule) { getServerUrl().orEmpty() }
    private val readingProgressModule = KomgaReadingProgressModuleImpl(authModule) { getServerUrl().orEmpty() }
    private val detailModule = KomgaBookDetailModuleImpl(authModule)
    private val coverModule = KomgaCoverModuleImpl(authModule)
    private val downloadModule = KomgaDownloadModuleImpl(appContext, authModule)
    private val downloadStore = DownloadStore(appContext)
    private val localDownloadAccess = LocalDownloadAccess(appContext)
    private val browserSnapshotStore = BrowserSnapshotStore(appContext)

    override suspend fun getServerUrl(): String? = preferences.getString(SERVER_URL_KEY, null)

    override suspend fun setServerUrl(serverUrl: String) {
        val normalized = normalizeServerUrl(serverUrl)
            ?: throw UserFacingException(providerErrorMessage(appContext, R.string.perror_komga_server_url, "Enter a valid Komga server URL."))
        preferences.edit().putString(SERVER_URL_KEY, normalized).apply()
    }

    override suspend fun clearServer() {
        val profileId = komgaRunCatching { ServerProfileStore(appContext).activeId() }.getOrNull()
        val automaticPolicy = komgaRunCatching { activeAutomaticDownloadPolicy(profileId) }.getOrNull()
        try {
            preferences.edit().remove(SERVER_URL_KEY).remove(SELECTED_LIBRARY_KEY).apply()
            authModule.clearRuntimeSession()
            browserSnapshotStore.clear()
        } finally {
            profileId?.let { AuthenticatedAccountScopeStore(appContext).deactivate(it) }
            pauseAutomaticDownloadsForInactiveProfile(automaticPolicy)
        }
    }

    override suspend fun clearSession() {
        val profileId = komgaRunCatching { ServerProfileStore(appContext).activeId() }.getOrNull()
        val readerScope = komgaRunCatching {
            resolveEpubReaderScope(appContext, getServerUrl())
        }.getOrNull()
        val automaticPolicy = komgaRunCatching { activeAutomaticDownloadPolicy(profileId) }.getOrNull()
        try {
            // Per-book languages are kept per profile across profile switches; sign-out forgets them.
            EpubBookLanguageStore(appContext).clearProfile()
            authModule.clearSession()
            browserSnapshotStore.clear()
        } finally {
            clearScopedEpubResumeState(readerScope)
            profileId?.let { AuthenticatedAccountScopeStore(appContext).deactivate(it) }
            pauseAutomaticDownloadsForInactiveProfile(automaticPolicy)
        }
    }

    override suspend fun beginInteractiveSignIn() {
        // The web sign-in must not ride on the previous account's saved credential or cookies.
        authModule.clearSession()
    }

    override suspend fun discardPreviousAccountState() {
        withContext(Dispatchers.IO) {
            komgaRunCatching { browserSnapshotStore.clear() }
                .onFailure { Log.w("KomgaRepository", "Unable to clear the previous account's library snapshot", it) }
        }
    }

    private suspend fun clearScopedEpubResumeState(scope: EpubReaderScope?) {
        if (scope == null) return
        bestEffortResumeCleanup("resume state") {
            clearEpubResumeStateForScope(appContext, scope)
        }
    }

    private suspend fun bestEffortResumeCleanup(
        name: String,
        cleanup: suspend () -> Unit
    ) {
        try {
            cleanup()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("KomgaRepository", "Unable to clear scoped EPUB $name", error)
        }
    }

    private fun activeAutomaticDownloadPolicy(profileId: String?): AutomaticDownloadPolicy? {
        val serverUrl = preferences.getString(SERVER_URL_KEY, null).orEmpty()
        if (serverUrl.isBlank()) return null
        val resolvedProfileId = profileId ?: serverProfileId(serverUrl)
        val storageScopeId = downloadStorageScopeId(appContext, serverUrl, resolvedProfileId)
            ?: return null
        return AutomaticDownloadPolicyStore(appContext)
            .read(resolvedProfileId, serverUrl, storageScopeId)
    }

    private fun pauseAutomaticDownloadsForInactiveProfile(policy: AutomaticDownloadPolicy?) {
        if (policy == null) return
        komgaRunCatching {
            AutomaticDownloadScheduler.pauseForInactiveProfile(appContext, policy)
        }
    }

    internal suspend fun streamingRequestHeaders(url: String): Map<String, String> {
        val serverUrl = getServerUrl().orEmpty()
        if (!sameHttpOrigin(url, serverUrl)) return emptyMap()
        return authModule.requestHeaders(serverUrl)
    }

    internal suspend fun recoverStreamingAuthentication(): Boolean =
        authModule.restoreCurrentProfileSession()

    override suspend fun saveCurrentProfileSession() = authModule.saveCurrentProfileSession()

    override suspend fun restoreCurrentProfileSession(): Boolean = authModule.restoreCurrentProfileSession()

    override suspend fun getSelectedLibraryId(): String? = preferences.getString(SELECTED_LIBRARY_KEY, null)

    override suspend fun setSelectedLibraryId(libraryId: String) {
        preferences.edit().putString(SELECTED_LIBRARY_KEY, libraryId).apply()
    }

    override suspend fun getSessionState(): SessionState = authModule.sessionState(getServerUrl().orEmpty())

    override suspend fun login(username: String, password: String) {
        val url = getServerUrl() ?: throw UserFacingException(providerErrorMessage(appContext, R.string.perror_komga_server_url_first, "Enter a Komga server URL first."))
        authModule.login(url, username, password)
    }

    override suspend fun loadLibraries(): List<LibrarySummary> {
        val serverUrl = getServerUrl().orEmpty()
        return komgaRunCatching { libraryModule.loadLibraries(serverUrl) }
            .onSuccess { libraries ->
                browserSnapshotStore.saveLibraries(serverUrl, getSelectedLibraryId(), libraries)
            }
            .getOrElse { error ->
                browserSnapshotStore.read(serverUrl)?.libraries?.takeIf { it.isNotEmpty() } ?: throw error
            }
    }

    override suspend fun loadCollections(): List<BookCollection> {
        val serverUrl = getServerUrl().orEmpty()
        val collections = try {
            collectionModule.loadCollections()
        } catch (error: Exception) {
            if (error is CancellationException || error is AuthenticationRequiredException) throw error
            try {
                browserSnapshotStore.readCollections(serverUrl)?.let { return it }
            } catch (cacheError: Exception) {
                if (cacheError is CancellationException) throw cacheError
                error.addSuppressed(cacheError)
            }
            throw error
        }
        browserSnapshotStore.saveCollections(serverUrl, collections)
        return collections
    }

    override suspend fun loadCollectionBooksPage(collectionId: String, page: Int): LibraryBooksPage {
        val serverUrl = getServerUrl().orEmpty()
        val result = try {
            val loaded = collectionModule.loadBooksPage(collectionId, page)
            loaded.copy(items = withDownloadPaths(serverUrl, loaded.items))
        } catch (error: Exception) {
            if (error is CancellationException || error is AuthenticationRequiredException) throw error
            try {
                browserSnapshotStore.readCollectionBooksPage(serverUrl, collectionId, page)
                    ?.let { return it.copy(items = withDownloadPaths(serverUrl, it.items)) }
            } catch (cacheError: Exception) {
                if (cacheError is CancellationException) throw cacheError
                error.addSuppressed(cacheError)
            }
            throw error
        }
        browserSnapshotStore.saveCollectionBooksPage(serverUrl, collectionId, page, result)
        return result
    }

    override suspend fun loadHomeShelves(): HomeShelfData {
        val shelves = homeModule.loadHomeShelves(getServerUrl().orEmpty())
        val downloads = downloadStore.readAll(getServerUrl().orEmpty()).associateBy { it.fileId }
        return shelves.copy(
            booksBySection = shelves.booksBySection.mapValues { (_, books) -> books.withCurrentDownloads(downloads) },
            seriesBySection = shelves.seriesBySection.mapValues { (_, books) -> books.withCurrentDownloads(downloads) }
        )
    }

    override suspend fun loadBooks(libraryId: String): List<BookSummary> =
        loadBooksPage(libraryId, 0).items

    suspend fun loadCompleteLibraryBooks(libraryId: String): List<BookSummary> =
        refreshLibraryCatalog(libraryId).items

    override suspend fun searchBooks(query: String): List<BookSummary> =
        withDownloadPaths(getServerUrl().orEmpty(), catalogModule.searchBooks(getServerUrl().orEmpty(), query))

    override suspend fun loadBooksPage(libraryId: String, page: Int): LibraryBooksPage {
        val serverUrl = getServerUrl().orEmpty()
        return komgaRunCatching {
            val result = loadBooksPageFromNetwork(serverUrl, libraryId, page)
            val books = withDownloadPaths(serverUrl, result.items)
            val cachedBooks = browserSnapshotStore.read(serverUrl)?.booksByLibraryId?.get(libraryId).orEmpty()
            browserSnapshotStore.saveBooks(
                serverUrl = serverUrl,
                selectedLibraryId = getSelectedLibraryId(),
                libraryId = libraryId,
                books = (cachedBooks + books).distinctBy { it.id }
            )
            result.copy(items = books)
        }.getOrElse { error ->
            cachedLibraryPage(serverUrl, libraryId)?.takeIf { it.items.isNotEmpty() } ?: throw error
        }
    }

    private suspend fun loadBooksPageFromNetwork(
        serverUrl: String,
        libraryId: String,
        page: Int
    ): LibraryBooksPage = catalogModule.loadBooks(serverUrl, libraryId, page)

    override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? =
        cachedLibraryPage(getServerUrl().orEmpty(), libraryId)

    override suspend fun refreshLibraryCatalog(
        libraryId: String,
        firstPage: LibraryBooksPage?
    ): LibraryBooksPage = komgaRunCatching {
        val first = firstPage ?: loadBooksPage(libraryId, 0)
        val firstPageNumber = first.page ?: 0
        val remainingPages = komgaCatalogPageNumbers(first.total, first.size ?: 100, firstPageNumber)
        val remaining = if (!remainingPages.isEmpty()) {
            val pageConcurrency = Semaphore(4)
            coroutineScope {
                remainingPages.map { page ->
                    async(Dispatchers.IO) {
                        pageConcurrency.withPermit {
                            loadBooksPageFromNetwork(getServerUrl().orEmpty(), libraryId, page)
                        }
                    }
                }.awaitAll()
            }
        } else if (!first.isComplete && first.total == null) {
            buildList {
                var page = firstPageNumber + 1
                while (page < 1000) {
                    val next = loadBooksPageFromNetwork(getServerUrl().orEmpty(), libraryId, page)
                    add(next)
                    if (next.isComplete || next.items.isEmpty()) break
                    page++
                }
            }
        } else {
            emptyList()
        }
        val completeBooks = withDownloadPaths(
            getServerUrl().orEmpty(),
            (listOf(first) + remaining).flatMap { it.items }.distinctBy { it.id }
        )
        browserSnapshotStore.saveBooks(
            serverUrl = getServerUrl().orEmpty(),
            selectedLibraryId = getSelectedLibraryId(),
            libraryId = libraryId,
            books = completeBooks
        )
        LibraryBooksPage(
            items = completeBooks,
            total = completeBooks.size,
            page = 0,
            size = completeBooks.size,
            isComplete = true,
            refreshedAtMillis = System.currentTimeMillis()
        )
    }.getOrElse { error ->
        cachedLibraryPage(getServerUrl().orEmpty(), libraryId)?.copy(isComplete = true) ?: throw error
    }

    override suspend fun loadLocalBooks(): List<BookSummary> = withContext(Dispatchers.IO) {
        downloadStore.readAll(getServerUrl().orEmpty())
            .filter { it.status == DownloadRecordStatus.COMPLETE && localDownloadAccess.exists(it.localPath) }
            .map { record ->
                BookSummary(
                    libraryId = "",
                    id = record.bookId,
                    fileId = record.fileId,
                    title = record.title,
                    filename = record.filename ?: localDownloadAccess.displayName(record.localPath),
                    format = record.mimeType,
                    mediaKind = record.mediaKind,
                    localPath = record.localPath,
                    offlineSizeBytes = localDownloadAccess.length(record.localPath)
                        .takeIf { it > 0L } ?: record.sizeBytes,
                    updatedAtMillis = record.sourceUpdatedAtMillis
                )
            }
    }

    override suspend fun loadBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter
    ): LibraryBooksPage {
        if (!filter.isActive) return loadBooksPage(libraryId, page)
        val serverUrl = getServerUrl().orEmpty()
        return komgaRunCatching {
            val allBooks = buildList {
                var currentPage = 0
                while (currentPage < 1000) {
                    val result = catalogModule.loadBooks(serverUrl, libraryId, currentPage)
                    addAll(result.items)
                    if (result.isComplete || result.items.isEmpty()) break
                    currentPage++
                }
            }
            filteredLibraryPage(allBooks, filter, page)
        }.getOrElse { error ->
            val cached = cachedLibraryPage(serverUrl, libraryId)?.items.orEmpty()
            if (cached.isEmpty()) throw error
            filteredLibraryPage(cached, filter, page)
        }
    }

    private fun filteredLibraryPage(
        books: List<BookSummary>,
        filter: BookBrowseFilter,
        page: Int
    ): LibraryBooksPage {
        val filtered = filterAndSortLocalBooks(books, filter)
        val from = (page * 100).coerceAtMost(filtered.size)
        val to = (from + 100).coerceAtMost(filtered.size)
        return LibraryBooksPage(
            items = filtered.subList(from, to),
            total = filtered.size,
            page = page,
            size = 100,
            isComplete = to >= filtered.size
        )
    }

    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo {
        val record = book.fileId?.let { downloadStore.find(getServerUrl().orEmpty(), it) }
            ?.takeIf { it.status == DownloadRecordStatus.COMPLETE && localDownloadAccess.exists(it.localPath) }
        return detailModule.loadBookDetail(getServerUrl().orEmpty(), book.copy(localPath = record?.localPath ?: book.localPath))
    }

    override suspend fun prepareEpubImageLibrarySource(
        book: BookSummary,
        allowRemoteCache: Boolean
    ): EpubImageLibrarySourceResult {
        val record = book.fileId?.let { downloadStore.find(getServerUrl().orEmpty(), it) }
            ?.takeIf { it.status == DownloadRecordStatus.COMPLETE }
        val locator = listOfNotNull(record?.localPath, book.localPath)
            .firstOrNull(localDownloadAccess::exists)
        return epubImageLibrarySourceResult(
            localFile = locator?.let {
                localDownloadAccess.materialize(it, book.fileId ?: book.id, book.format)
            },
            localFileError = null,
            fileId = book.fileId,
            allowRemoteCache = allowRemoteCache,
            context = appContext
        )
    }

    override suspend fun loadSeriesCatalog(query: String?, page: Int): SeriesCatalogPage =
        loadSeriesCatalog(SeriesCatalogFilter(query = query), page)

    override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int): SeriesCatalogPage {
        val serverUrl = getServerUrl().orEmpty()
        return komgaRunCatching { seriesModule.loadSeriesCatalog(serverUrl, null, filter, page) }
            .getOrElse { error -> cachedSeriesCatalog(serverUrl, filter, page) ?: throw error }
    }

    override suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo? {
        val serverUrl = getServerUrl().orEmpty()
        return komgaRunCatching { seriesModule.loadSeriesDetail(serverUrl, seriesId) }
            .getOrElse { cachedSeriesDetail(serverUrl, seriesId) }
    }

    override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) =
        readingStatusModule.setBookReadingStatus(book, status)

    override suspend fun markBookAsRead(book: BookSummary) = readingStatusModule.markBookAsRead(book)

    override suspend fun resetBookReadingState(book: BookSummary) = readingStatusModule.resetBookReadingState(book)

    override suspend fun loadBookCover(book: BookSummary): ByteArray? =
        coverModule.loadBookCover(getServerUrl().orEmpty(), book)

    override suspend fun loadCatalogImage(url: String): ByteArray? =
        coverModule.loadCatalogImage(url)

    override suspend fun canReachServer(serverUrl: String): Boolean =
        checkServer(serverUrl) == ServerCheckResult.Reachable

    override suspend fun checkServer(serverUrl: String): ServerCheckResult =
        authModule.checkServer(serverUrl)

    override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) {
        readingProgressModule.queueProgress(book, position, pageIndex, progressPercent)
    }

    override suspend fun pendingProgressCount(): Int = 0

    override suspend fun syncPendingProgress(): SyncAttemptResult = SyncAttemptResult.Unsupported

    override suspend fun loadReaderProgress(
        book: BookSummary,
        availableFiles: List<BookFileOption>
    ): BookSummary = detailModule.loadBookDetail(getServerUrl().orEmpty(), book).book

    override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState {
        val record = book.fileId?.let { downloadStore.find(getServerUrl().orEmpty(), it) }
            ?.takeIf { it.status == DownloadRecordStatus.COMPLETE }
        val localLocator = listOfNotNull(record?.localPath, book.localPath)
            .firstOrNull(localDownloadAccess::exists)
        if (localLocator != null) {
            val localBook = book.copy(localPath = localLocator)
            val localFile = localDownloadAccess.materialize(
                localLocator,
                book.fileId ?: book.id,
                book.format
            )
            return ReaderState(
                book = localBook,
                localFile = localFile,
                pageIndex = komgaReaderPageIndex(localBook),
                progressPercent = localBook.progressPercent,
                serverProgressAuthoritative = !localOnly,
                initialLocatorJson = localBook.readerLocatorJson
            )
        }
        if (localOnly) {
            throw UserFacingException(providerErrorMessage(appContext, R.string.perror_komga_not_downloaded, "This Komga book is not downloaded for offline reading."))
        }
        val detail = loadBookDetail(book)
        val resolvedBook = detail.book
        if (resolvedBook.mediaKind == MediaKind.COMIC) {
            return ReaderState(
                book = resolvedBook,
                comicPagesUrl = "${getServerUrl().orEmpty().trimEnd('/')}/api/v1/books/${resolvedBook.id}/pages?zero_based=true",
                pageIndex = komgaReaderPageIndex(resolvedBook),
                progressPercent = resolvedBook.progressPercent,
                serverProgressAuthoritative = true,
                initialLocatorJson = resolvedBook.readerLocatorJson
            )
        }
        val download = downloadBook(resolvedBook) { }
        val localFile = download.readableFile(
            appContext,
            resolvedBook.fileId ?: resolvedBook.id,
            resolvedBook.format
        )
        val readerBook = resolvedBook.copy(localPath = download.locator)
        return ReaderState(
            book = readerBook,
            localFile = localFile,
            pageIndex = komgaReaderPageIndex(readerBook),
            progressPercent = readerBook.progressPercent,
            serverProgressAuthoritative = !localOnly,
            initialLocatorJson = readerBook.readerLocatorJson
        )
    }

    suspend fun buildComicReaderState(
        book: BookSummary,
        localOnly: Boolean,
        sourcePreference: ComicReaderSourcePreference
    ): ReaderState = when (sourcePreference) {
        ComicReaderSourcePreference.AUTOMATIC -> buildReaderState(book, localOnly)
        ComicReaderSourcePreference.LOCAL_ONLY -> buildReaderState(book, localOnly = true)
        ComicReaderSourcePreference.REMOTE_ONLY -> {
            if (localOnly) throw UserFacingException("The selected comic source is not available offline.")
            val resolvedBook = loadBookDetail(book).book.copy(localPath = null)
            if (resolvedBook.mediaKind != MediaKind.COMIC) {
                throw UserFacingException("The adjacent book is not a readable comic.")
            }
            ReaderState(
                book = resolvedBook,
                comicPagesUrl = "${getServerUrl().orEmpty().trimEnd('/')}/api/v1/books/${resolvedBook.id}/pages?zero_based=true",
                pageIndex = komgaReaderPageIndex(resolvedBook),
                progressPercent = resolvedBook.progressPercent,
                serverProgressAuthoritative = true,
                initialLocatorJson = resolvedBook.readerLocatorJson
            )
        }
    }

    override suspend fun saveActiveReader(book: BookSummary, launchMode: ReaderLaunchMode) {
        preferences.edit()
            .putString(ACTIVE_READER_BOOK_ID_KEY, book.id)
            .putString(ACTIVE_READER_FILE_ID_KEY, book.fileId)
            .putString(ACTIVE_READER_TITLE_KEY, book.title)
            .putString(ACTIVE_READER_LOCAL_PATH_KEY, book.localPath)
            .putString(ACTIVE_READER_FORMAT_KEY, book.format)
            .putString(ACTIVE_READER_MEDIA_KIND_KEY, book.mediaKind.name)
            .apply()
    }

    override suspend fun clearActiveReader() {
        preferences.edit()
            .remove(ACTIVE_READER_BOOK_ID_KEY)
            .remove(ACTIVE_READER_FILE_ID_KEY)
            .remove(ACTIVE_READER_TITLE_KEY)
            .remove(ACTIVE_READER_LOCAL_PATH_KEY)
            .remove(ACTIVE_READER_FORMAT_KEY)
            .remove(ACTIVE_READER_MEDIA_KIND_KEY)
            .apply()
    }

    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? = null

    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val snapshot = browserSnapshotStore.read(serverUrl)
        val localBooks = loadLocalBooks()
        val selectedId = libraryId ?: getSelectedLibraryId() ?: snapshot?.selectedLibraryId
        val cachedBooks = if (selectedId != null) snapshot?.booksByLibraryId?.get(selectedId).orEmpty()
        else snapshot?.booksByLibraryId?.values?.flatten().orEmpty()
        val books = komgaMergeDownloadedBooks(cachedBooks, localBooks)
        if (snapshot == null || books.isEmpty()) komgaOfflineBrowserState(serverUrl, localBooks)
        else BrowserState(
            serverUrl = serverUrl,
            libraries = snapshot.libraries,
            selectedLibraryId = selectedId,
            books = books,
            homeBooks = snapshot.booksByLibraryId.values.flatten().let { komgaMergeDownloadedBooks(it, localBooks) },
            isCatalogComplete = true,
            catalogRefreshedAtMillis = System.currentTimeMillis()
        )
    }

    override suspend fun loadCachedHomeBooks(): List<BookSummary> = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val snapshotBooks = browserSnapshotStore.read(serverUrl)?.booksByLibraryId?.values?.flatten().orEmpty()
        komgaMergeDownloadedBooks(snapshotBooks, loadLocalBooks())
    }

    private suspend fun withDownloadPaths(serverUrl: String, books: List<BookSummary>): List<BookSummary> {
        val records = downloadStore.readAll(serverUrl)
            .filter { it.status == DownloadRecordStatus.COMPLETE && localDownloadAccess.exists(it.localPath) }
            .associateBy { it.fileId }
        return books.withCurrentDownloads(records)
    }

    private suspend fun cachedLibraryPage(serverUrl: String, libraryId: String): LibraryBooksPage? {
        val books = browserSnapshotStore.read(serverUrl)?.booksByLibraryId?.get(libraryId).orEmpty()
        if (books.isEmpty()) return null
        return LibraryBooksPage(
            items = withDownloadPaths(serverUrl, books),
            total = books.size,
            page = 0,
            size = books.size,
            isComplete = true
        )
    }


    private suspend fun cachedSeriesCatalog(
        serverUrl: String,
        filter: SeriesCatalogFilter,
        page: Int
    ): SeriesCatalogPage? {
        val books = browserSnapshotStore.read(serverUrl)?.booksByLibraryId?.values?.flatten().orEmpty()
        if (books.isEmpty()) return null
        return komgaCachedSeriesCatalogFromBooks(books, filter, page)
    }

    private suspend fun cachedSeriesDetail(serverUrl: String, seriesId: String): SeriesDetailInfo? {
        val books = browserSnapshotStore.read(serverUrl)?.booksByLibraryId?.values?.flatten().orEmpty()
        return komgaCachedSeriesDetailFromBooks(books, seriesId)
    }

    override suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String?,
        onProgress: (Float?) -> Unit
    ): DownloadedBookFile {
        val serverUrl = getServerUrl().orEmpty()
        return downloadModule.downloadBook(serverUrl, book, storageScopeId, onProgress)
    }

    override suspend fun clearInterruptedDownload(fileId: String) {
        val serverUrl = getServerUrl().orEmpty()
        downloadStore.removeAttempt(serverUrl, fileId)
    }

    override suspend fun deleteLocalCopy(book: BookSummary) {
        val serverUrl = getServerUrl().orEmpty()
        val deleted = downloadStore.delete(serverUrl, book.fileId ?: book.id)
        if (!deleted) {
            book.localPath?.takeUnless(String::isContentLocator)
                ?.let(::File)?.takeIf(File::exists)?.delete()
        }
    }

    private companion object {
        const val SERVER_URL_KEY = "server_url"
        const val SELECTED_LIBRARY_KEY = "selected_library_id"
        const val ACTIVE_READER_BOOK_ID_KEY = "active_reader_book_id"
        const val ACTIVE_READER_FILE_ID_KEY = "active_reader_file_id"
        const val ACTIVE_READER_TITLE_KEY = "active_reader_title"
        const val ACTIVE_READER_LOCAL_PATH_KEY = "active_reader_local_path"
        const val ACTIVE_READER_FORMAT_KEY = "active_reader_format"
        const val ACTIVE_READER_MEDIA_KIND_KEY = "active_reader_media_kind"
    }
}
