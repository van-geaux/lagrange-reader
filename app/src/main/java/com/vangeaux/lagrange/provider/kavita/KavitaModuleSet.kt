package com.vangeaux.lagrange.provider.kavita

import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*

internal class KavitaModuleSet(private val repository: KavitaRepository) {
    val collections: CollectionCatalogModule = object : CollectionCatalogModule {
        override suspend fun loadCollections() = repository.loadCollections()
        override suspend fun loadBooksPage(collectionId: String, page: Int) =
            repository.loadCollectionBooksPage(collectionId, page)
    }

    private fun unavailable(): Nothing =
        throw UserFacingException(repository.localizedMessage(R.string.perror_kavita_not_implemented, "Kavita catalog and reading support are not implemented yet."))

    val modules: ProviderModules = ProviderModules(
        serverSelection = object : ServerSelectionModule {
            override suspend fun getServerUrl() = repository.getServerUrl()
            override suspend fun setServerUrl(serverUrl: String) = repository.setServerUrl(serverUrl)
            override suspend fun clearServer() = repository.clearServer()
            override suspend fun getSelectedLibraryId() = repository.getSelectedLibraryId()
            override suspend fun setSelectedLibraryId(libraryId: String) = repository.setSelectedLibraryId(libraryId)
        },
        serverDetection = object : ServerDetectionModule {
            override suspend fun canReachServer(serverUrl: String) = repository.canReachServer(serverUrl)
            override suspend fun checkServer(serverUrl: String) = repository.checkServer(serverUrl)
        },
        login = object : LoginModule {
            override suspend fun getSessionState() = repository.getSessionState()
            override suspend fun login(username: String, password: String) = repository.login(username, password)
            override suspend fun clearSession() = repository.clearSession()
        },
        libraries = object : LibraryModule {
            override suspend fun loadLibraries() = repository.loadLibraries()
        },
        bookCatalog = object : BookCatalogModule {
            override val loadsCompleteLibraryOnBrowseOpen: Boolean = true
            override suspend fun loadBooks(libraryId: String): List<BookSummary> = repository.loadBooks(libraryId)
            override suspend fun loadCompleteLibraryBooks(libraryId: String): List<BookSummary> =
                repository.loadCompleteLibraryBooks(libraryId)
            override suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter): LibraryBooksPage =
                repository.loadBooksPage(libraryId, page, filter)
            override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int): LibraryBooksPage =
                repository.loadRecentBooksPage(libraryId, section, page)
            override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? =
                repository.loadCachedLibraryCatalog(libraryId)
            override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?): LibraryBooksPage =
                repository.refreshLibraryCatalog(libraryId, firstPage)
            override suspend fun searchBooks(query: String): List<BookSummary> = repository.searchBooks(query)
        },
        seriesCatalog = object : SeriesCatalogModule {
            override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int): SeriesCatalogPage =
                repository.loadSeriesCatalog(filter, page)
            override suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo? =
                repository.loadSeriesDetail(seriesId)
        },
        home = object : HomeShelfModule {
            override val deferInitialCatalogLoad: Boolean = true
            override suspend fun loadCachedHomeBooks(): List<BookSummary> = repository.loadCachedHomeBooks()
            override suspend fun loadHomeShelves(): HomeShelfData = repository.loadHomeShelves()
        },
        smartScopes = object : SmartScopeModule {
            override suspend fun loadSmartScopes(): List<SmartScope> = unavailable()
        },
        authors = object : AuthorModule {
            override suspend fun loadAuthorsCatalog(query: String?, page: Int): AuthorCatalogPage = unavailable()
            override suspend fun loadAuthorBooks(authorId: String, page: Int): AuthorBooksPage? = unavailable()
        },
        bookDetail = object : BookDetailModule {
            override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? = repository.loadBookDetail(book)
            override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = repository.loadCachedBookDetail(book)
            override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo =
                repository.setBookUserRating(book, rating)
        },
        covers = object : BookCoverModule {
            override suspend fun loadBookCover(book: BookSummary): ByteArray? = repository.loadBookCover(book)
            override suspend fun loadCatalogImage(url: String): ByteArray? = repository.loadCatalogImage(url)
        },
        reader = object : ReaderModule {
            override suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption>): BookSummary =
                repository.loadReaderProgress(book, availableFiles)
            override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState =
                repository.buildReaderState(book, localOnly)
            override suspend fun prepareEpubImageLibrarySource(book: BookSummary, allowRemoteCache: Boolean): EpubImageLibrarySourceResult =
                repository.prepareEpubImageLibrarySource(book, allowRemoteCache)
            override suspend fun restoreActiveReaderState(session: ActiveReaderSession, localOnly: Boolean): ReaderState? =
                repository.restoreActiveReaderState(session, localOnly)
        },
        downloads = object : DownloadModule {
            override val handlesDownloadsDirectly: Boolean = true
            override suspend fun downloadBook(
                book: BookSummary,
                storageScopeId: String?,
                onProgress: (Float?) -> Unit
            ) = repository.downloadBook(book, storageScopeId, onProgress)
            override suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary> =
                kavitaDownloadFilesForBook(book)
            override suspend fun deleteLocalCopy(book: BookSummary) = repository.deleteLocalCopy(book)
            override suspend fun deleteLocalCopies(book: BookSummary): Set<String> = repository.deleteLocalCopies(book)
        },
        localBooks = object : LocalBooksModule {
            override suspend fun loadLocalBooks(): List<BookSummary> = repository.loadLocalBooks()
        },
        readingStatus = object : ReadingStatusModule {
            override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) =
                repository.setBookReadingStatus(book, status)
            override suspend fun markBookAsRead(book: BookSummary) = repository.markBookAsRead(book)
            override suspend fun resetBookReadingState(book: BookSummary) = repository.resetBookReadingState(book)
        },
        readingProgress = object : ReadingProgressModule {
            override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) =
                repository.queueProgress(book, position, pageIndex, progressPercent)
            override suspend fun pendingProgressCount(): Int = repository.pendingProgressCount()
            override suspend fun syncPendingProgress(): SyncAttemptResult = repository.syncPendingProgress()
        },
        readingSessions = object : ReadingSessionModule {
            override suspend fun loadBookReadingSessions(bookId: String, page: Int, pageSize: Int): BookReadingSessionsResult = unavailable()
            override suspend fun loadBookReadingAttempts(bookId: String, page: Int, pageSize: Int): ReadingAttemptsResult = unavailable()
            override suspend fun queueReadingSession(payload: ReadingSessionPayload) = unavailable()
            override suspend fun pendingReadingSessionCount(): Int = 0
            override suspend fun syncPendingReadingSessions(): SyncAttemptResult = SyncAttemptResult.Unsupported
        },
        annotations = object : AnnotationModule {
            override suspend fun loadAnnotations(filter: AnnotationsFilter, page: Int, pageSize: Int): BookAnnotationsPage = unavailable()
            override suspend fun createAnnotation(bookId: String, cfi: String?, bookFileId: String?, text: String, color: String, style: String, note: String?, chapterTitle: String?): BookAnnotation = unavailable()
            override suspend fun updateAnnotation(bookId: String, annotationId: String, note: String?, color: String?, style: String?) = unavailable()
            override suspend fun deleteAnnotation(bookId: String, annotationId: String) = unavailable()
            override suspend fun restoreAnnotation(annotationId: String) = unavailable()
            override suspend fun purgeAnnotation(annotationId: String) = unavailable()
            override suspend fun pendingMutationCount(): Int = 0
            override suspend fun syncPendingMutations(): SyncAttemptResult = SyncAttemptResult.Unsupported
        },
        epubBookmarks = repository.epubBookmarkModule,
        achievements = object : AchievementModule {
            override suspend fun loadAchievements() = AchievementCatalogue(status = AchievementCatalogueStatus.UNSUPPORTED)
        },
        statistics = object : StatisticsModule {
            override suspend fun loadUserStatistics() = UserStatistics(status = UserStatisticsStatus.UNSUPPORTED)
        },
        cache = object : CacheModule {
            override val offlineCacheAvailable: Boolean = true
            override suspend fun loadCachedBrowserState(): BrowserState? = repository.loadCachedBrowserState()
            override suspend fun loadStorageUsage(): StorageUsage = repository.loadStorageUsage()
            override suspend fun clearAppCache() = repository.clearAppCache()
            override suspend fun loadOfflineCacheStatus(): OfflineCacheStatus = repository.loadOfflineCacheStatus()
            override suspend fun startOfflineCacheUpdate(): Boolean = repository.startOfflineCacheUpdate()
            override suspend fun cancelOfflineCacheUpdate() = repository.cancelOfflineCacheUpdate()
            override suspend fun clearOfflineCache() = repository.clearOfflineCache()
            override suspend fun reconfigureBackgroundRefresh() = Unit
        }
    )

    val featureAvailability = kavitaFeatureAvailability()

    val session: ProviderSessionModule = object : ProviderSessionModule {
        override suspend fun saveCurrentProfileSession(): Boolean {
            repository.saveCurrentProfileSession()
            return true
        }

        override suspend fun restoreCurrentProfileSession(): Boolean =
            repository.restoreCurrentProfileSession()
    }

    val authenticatedMedia: AuthenticatedMediaModule = object : AuthenticatedMediaModule {
        override suspend fun requestHeaders(url: String) = repository.requestHeaders()
        override suspend fun recoverAuthentication() = repository.restoreCurrentProfileSession()
    }

    val backgroundCache: BackgroundCacheModule = object : BackgroundCacheModule {
        override val isAvailable: Boolean = true

        override suspend fun warmCoverCacheBatch(
            expectedServerUrl: String,
            libraryId: String,
            startIndex: Int,
            maxDownloads: Int
        ): Int? {
            if (repository.getServerUrl() != expectedServerUrl) return null
            val page = repository.loadBooksPage(libraryId, startIndex)
            val books = page.items
            books.forEach { repository.loadBookCover(it) }
            return (startIndex + 1).takeUnless { page.isComplete }
        }

        override suspend fun warmOfflineCacheBatch(
            expectedServerUrl: String,
            libraryId: String,
            startIndex: Int,
            maxItems: Int,
            includeDetails: Boolean,
            includeCovers: Boolean
        ): OfflineCacheBatchResult? {
            if (repository.getServerUrl() != expectedServerUrl) return null
            val page = repository.loadBooksPage(libraryId, startIndex)
            val books = page.items
            var downloaded = 0
            var skipped = 0
            var failed = 0
            books.forEach { book ->
                try {
                    if (includeDetails) repository.loadBookDetail(book)
                    if (includeCovers) repository.loadBookCover(book)
                    repository.downloadBook(book) { }
                    downloaded++
                } catch (_: Throwable) {
                    failed++
                }
            }
            return OfflineCacheBatchResult(
                nextIndex = (startIndex + 1).takeUnless { page.isComplete },
                processed = books.size,
                downloaded = downloaded,
                skipped = skipped,
                unavailable = 0,
                failed = failed
            )
        }
    }
}

internal fun kavitaFeatureAvailability() = ProviderFeatureAvailability(
    serverHostedSignIn = true,
    libraryBookCatalog = false,
    seriesCatalog = true,
    annotations = false,
    achievements = false,
    statistics = false,
    smartScopes = false,
    collections = true,
    authors = false,
    userRating = false,
    extendedReadingStatuses = false,
    readingStatusOptions = listOf(BookReadStatus.UNREAD, BookReadStatus.READ)
)
