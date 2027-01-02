package com.vangeaux.lagrange.core

import com.vangeaux.lagrange.*
import java.io.File

interface ServerSelectionModule {
    suspend fun getServerUrl(): String?
    suspend fun setServerUrl(serverUrl: String)
    suspend fun clearServer()
    suspend fun getSelectedLibraryId(): String?
    suspend fun setSelectedLibraryId(libraryId: String)
}

interface ServerDetectionModule {
    suspend fun canReachServer(serverUrl: String): Boolean
    suspend fun checkServer(serverUrl: String): ServerCheckResult
}

interface AuthenticatedMediaModule {
    suspend fun requestHeaders(url: String): Map<String, String>
    suspend fun recoverAuthentication(): Boolean
}

interface ProviderSessionModule {
    suspend fun saveCurrentProfileSession(): Boolean
    suspend fun restoreCurrentProfileSession(): Boolean
}

interface LoginModule {
    suspend fun getSessionState(): SessionState
    suspend fun login(username: String, password: String)
    suspend fun clearSession()
}

interface ServerHostedOidcModule {
    suspend fun loadProviders(): List<BookOrbitOidcProvider>
    suspend fun requestState(providerSlug: String): BookOrbitOidcState =
        throw BookOrbitOidcException("SSO state is not available for this provider.")
    suspend fun createTransaction(
        provider: BookOrbitOidcProvider,
        serverUrl: String,
        profileId: String?
    ): BookOrbitOidcTransaction? {
        val state = requestState(provider.slug)
        return BookOrbitOidc.buildTransaction(provider, serverUrl, state, profileId = profileId)
    }
    suspend fun exchangeCallback(transaction: BookOrbitOidcTransaction, callback: BookOrbitOidcCallback)
}

interface LibraryModule {
    suspend fun loadLibraries(): List<LibrarySummary>
}

interface BookCatalogModule {
    /** Stable target used for the provider's configured catalog root, when navigation is hierarchical. */
    val catalogRootTargetId: String?
        get() = null
    suspend fun loadBooks(libraryId: String): List<BookSummary>
    val loadsCompleteLibraryOnBrowseOpen: Boolean
        get() = false
    /** Returns a complete catalog when the provider supports loading it in one operation. */
    suspend fun loadCompleteLibraryBooks(libraryId: String): List<BookSummary>? = null
    suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter = BookBrowseFilter()): LibraryBooksPage
    suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int): LibraryBooksPage
    suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage?
    suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage? = null): LibraryBooksPage
    suspend fun searchBooks(query: String): List<BookSummary>
    suspend fun isSearchAvailable(): Boolean = true
}

interface SeriesCatalogModule {
    suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int = 0): SeriesCatalogPage
    suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo?
    suspend fun loadSeriesDetail(seriesId: String, libraryId: String?): SeriesDetailInfo? =
        loadSeriesDetail(seriesId)
}

interface HomeShelfModule {
    val deferInitialCatalogLoad: Boolean
        get() = false
    /** True when the provider's Home destination should render local downloads instead of shelves. */
    val usesLocalBooksAsHome: Boolean
        get() = false
    suspend fun loadCachedHomeBooks(): List<BookSummary>
    suspend fun loadHomeShelfPreferences(): HomeShelfPreferences = HomeShelfPreferences()
    suspend fun loadHomeShelves(): HomeShelfData = HomeShelfData(
        booksBySection = mapOf(HomeSection.RECENTLY_ADDED_BOOKS to loadCachedHomeBooks())
    )
}

interface SmartScopeModule {
    suspend fun loadSmartScopes(): List<SmartScope>
    suspend fun loadBooksPage(scopeId: Long, page: Int): LibraryBooksPage = LibraryBooksPage(page = page)
}

interface CollectionCatalogModule {
    suspend fun loadCollections(): List<BookCollection>
    suspend fun loadBooksPage(collectionId: String, page: Int): LibraryBooksPage
}

interface AuthorModule {
    suspend fun loadAuthorsCatalog(query: String? = null, page: Int = 0): AuthorCatalogPage
    suspend fun loadAuthorBooks(authorId: String, page: Int = 0): AuthorBooksPage?
}

interface BookDetailModule {
    suspend fun loadBookDetail(book: BookSummary): BookDetailInfo?
    suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo?
    suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo
    suspend fun setBookCawpile(book: BookSummary, rating: CawpileRating): BookDetailInfo =
        throw UserFacingException("The active provider does not support CAWPILE ratings.")
    suspend fun clearBookCawpile(book: BookSummary): BookDetailInfo =
        throw UserFacingException("The active provider does not support CAWPILE ratings.")
}

interface BookCoverModule {
    /** Decorative artwork must not fall back to opening a local book file. */
    suspend fun loadHomeBannerCover(book: BookSummary): ByteArray? = book.coverUrl?.let { loadCatalogImage(it) }
    /** Cache lookup only; a miss must not fetch or extract artwork. */
    suspend fun loadCachedBookCover(book: BookSummary): ByteArray? = null
    suspend fun loadBookCover(book: BookSummary): ByteArray?
    suspend fun loadCatalogImage(url: String): ByteArray?
}

interface ComicReaderSourcePreferenceModule {
    suspend fun buildComicReaderState(
        book: BookSummary,
        localOnly: Boolean,
        sourcePreference: ComicReaderSourcePreference
    ): ReaderState
}

interface ReaderModule {
    suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption> = emptyList()): BookSummary
    suspend fun buildReaderState(book: BookSummary, localOnly: Boolean = false): ReaderState
    /**
     * Like [buildReaderState], for an open that has just read [book]'s progress from the server
     * when [serverProgressFetched] is true. Providers that don't need to know build it as usual.
     */
    suspend fun buildReaderState(
        book: BookSummary,
        localOnly: Boolean,
        serverProgressFetched: Boolean
    ): ReaderState = buildReaderState(book, localOnly)
    /** Builds a comic state without changing the source selected by adjacent-volume navigation. */
    suspend fun buildComicReaderState(
        book: BookSummary,
        localOnly: Boolean,
        sourcePreference: ComicReaderSourcePreference
    ): ReaderState = when (sourcePreference) {
        ComicReaderSourcePreference.AUTOMATIC -> buildReaderState(book, localOnly)
        ComicReaderSourcePreference.LOCAL_ONLY,
        ComicReaderSourcePreference.REMOTE_ONLY -> throw UserFacingException(
            "This provider cannot preserve the selected comic source."
        )
    }
    suspend fun prepareEpubImageLibrarySource(book: BookSummary, allowRemoteCache: Boolean): EpubImageLibrarySourceResult
    suspend fun restoreActiveReaderState(session: ActiveReaderSession, localOnly: Boolean = false): ReaderState?
}

interface DownloadModule {
    val handlesDownloadsDirectly: Boolean get() = false
    suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String? = null,
        onProgress: (Float?) -> Unit = {}
    ): DownloadedBookFile
    suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary>
    suspend fun deleteLocalCopy(book: BookSummary)
    suspend fun deleteLocalCopies(book: BookSummary): Set<String>
}

interface LocalBooksModule {
    suspend fun loadLocalBooks(): List<BookSummary>
}

interface ReadingStatusModule {
    suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus)
    suspend fun markBookAsRead(book: BookSummary)
    suspend fun resetBookReadingState(book: BookSummary)
}

interface ReadingProgressModule {
    val refreshesLocalBooksHomeAfterProgress: Boolean get() = false
    suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?)
    suspend fun pendingProgressCount(): Int
    suspend fun syncPendingProgress(): SyncAttemptResult
}

interface ReadingSessionModule {
    suspend fun loadBookReadingSessions(bookId: String, page: Int = 1, pageSize: Int = 20): BookReadingSessionsResult
    suspend fun loadBookReadingAttempts(bookId: String, page: Int = 1, pageSize: Int = 20): ReadingAttemptsResult
    suspend fun queueReadingSession(payload: ReadingSessionPayload)
    suspend fun pendingReadingSessionCount(): Int
    suspend fun syncPendingReadingSessions(): SyncAttemptResult
}

interface AnnotationModule {
    suspend fun loadAnnotations(filter: AnnotationsFilter, page: Int = 1, pageSize: Int = ANNOTATIONS_PAGE_SIZE): BookAnnotationsPage
    suspend fun createAnnotation(bookId: String, cfi: String?, bookFileId: String?, text: String, color: String, style: String, note: String? = null, chapterTitle: String? = null): BookAnnotation
    suspend fun updateAnnotation(bookId: String, annotationId: String, note: String? = null, color: String? = null, style: String? = null)
    suspend fun deleteAnnotation(bookId: String, annotationId: String)
    suspend fun restoreAnnotation(annotationId: String)
    suspend fun purgeAnnotation(annotationId: String)
    suspend fun pendingMutationCount(): Int
    suspend fun syncPendingMutations(): SyncAttemptResult
}

interface EpubBookmarkModule {
    val isAvailable: Boolean
    val supportsEditing: Boolean get() = true
    suspend fun loadBookmarks(bookId: String, readerFileId: String): List<EpubBookmark>
    suspend fun createBookmark(bookId: String, bookFileId: String, position: EpubBookmarkPosition, title: String): EpubBookmark
    suspend fun updateBookmark(bookId: String, bookmarkId: String, title: String?, note: String?)
    suspend fun deleteBookmark(bookId: String, bookmarkId: String)
}

interface AchievementModule { suspend fun loadAchievements(): AchievementCatalogue }
interface StatisticsModule {
    suspend fun loadUserStatistics(): UserStatistics
    suspend fun loadReadingDay(day: String): UserReadingDayDetail = UserReadingDayDetail(
        day = day,
        timezone = null,
        readingSeconds = 0L,
        listeningSeconds = 0L,
        sessions = emptyList(),
        status = ReadingDayDetailStatus.UNSUPPORTED
    )
}
interface CacheModule {
    val offlineCacheAvailable: Boolean get() = true
    suspend fun loadCachedBrowserState(): BrowserState? = null
    suspend fun loadStorageUsage(): StorageUsage
    suspend fun clearAppCache()
    suspend fun loadOfflineCacheStatus(): OfflineCacheStatus
    suspend fun startOfflineCacheUpdate(): Boolean
    suspend fun cancelOfflineCacheUpdate()
    suspend fun clearOfflineCache()
    suspend fun reconfigureBackgroundRefresh()
}

interface BackgroundCacheModule {
   val isAvailable: Boolean
   suspend fun warmCoverCacheBatch(
       expectedServerUrl: String,
       libraryId: String,
       startIndex: Int,
       maxDownloads: Int
   ): Int?
   suspend fun warmOfflineCacheBatch(
       expectedServerUrl: String,
       libraryId: String,
       startIndex: Int,
       maxItems: Int,
       includeDetails: Boolean,
       includeCovers: Boolean
   ): OfflineCacheBatchResult?
}

data class ProviderFeatureAvailability(
    val serverHostedSignIn: Boolean = false,
    val libraryBookCatalog: Boolean = true,
    val libraryRecommendations: Boolean = true,
    val seriesCatalog: Boolean = true,
    val seriesDetail: Boolean = seriesCatalog,
    val annotations: Boolean = true,
    val achievements: Boolean = true,
    val statistics: Boolean = true,
    val smartScopes: Boolean = true,
    val collections: Boolean = true,
    val authors: Boolean = true,
    val userRating: Boolean = true,
    val extendedReadingStatuses: Boolean = true,
    val readingStatusOptions: List<BookReadStatus> = BOOK_READ_STATUS_OPTIONS,
    val libraryCatalogNavigation: Boolean = false
)

data class ProviderModules(
    val serverSelection: ServerSelectionModule,
    val serverDetection: ServerDetectionModule,
    val login: LoginModule,
    val libraries: LibraryModule,
    val bookCatalog: BookCatalogModule,
    val seriesCatalog: SeriesCatalogModule,
    val home: HomeShelfModule,
    val smartScopes: SmartScopeModule,
    val authors: AuthorModule,
    val bookDetail: BookDetailModule,
    val covers: BookCoverModule,
    val reader: ReaderModule,
    val downloads: DownloadModule,
    val localBooks: LocalBooksModule,
    val readingStatus: ReadingStatusModule,
    val readingProgress: ReadingProgressModule,
    val readingSessions: ReadingSessionModule,
    val annotations: AnnotationModule,
    val epubBookmarks: EpubBookmarkModule,
    val achievements: AchievementModule,
    val statistics: StatisticsModule,
    val cache: CacheModule
)
