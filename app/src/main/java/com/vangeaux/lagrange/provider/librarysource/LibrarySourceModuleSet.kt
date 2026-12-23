package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*

internal class LibrarySourceModuleSet(private val repository: LibrarySourceRepository) {
    val libraries: LibraryModule = object : LibraryModule {
        override suspend fun loadLibraries() = repository.catalog.loadLibraries()
    }
    val catalog: BookCatalogModule get() = repository.catalog
    val detail: BookDetailModule get() = repository.catalog
    val reader: ReaderModule = object : ReaderModule {
        override suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption>) = book
        override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean) = repository.buildReaderState(book, localOnly)
        override suspend fun prepareEpubImageLibrarySource(book: BookSummary, allowRemoteCache: Boolean) =
            repository.prepareEpubImageLibrarySource(book, allowRemoteCache)
        override suspend fun restoreActiveReaderState(session: ActiveReaderSession, localOnly: Boolean) =
            repository.restoreActiveReaderState(session, localOnly)
    }
    val downloads: DownloadModule = object : DownloadModule {
        override val handlesDownloadsDirectly = true
        override suspend fun downloadBook(book: BookSummary, storageScopeId: String?, onProgress: (Float?) -> Unit) =
            repository.downloadBook(book, storageScopeId, onProgress)
        override suspend fun loadAudiobookDownloadFiles(book: BookSummary) = listOf(book)
        override suspend fun deleteLocalCopy(book: BookSummary) = repository.deleteLocalCopy(book)
        override suspend fun deleteLocalCopies(book: BookSummary) = setOfNotNull(book.fileId)
    }
    val localBooks: LocalBooksModule = object : LocalBooksModule {
        override suspend fun loadLocalBooks() = repository.loadLocalBooks()
    }
    val readingStatus: ReadingStatusModule = object : ReadingStatusModule {
        override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) = unavailable()
        override suspend fun markBookAsRead(book: BookSummary) = unavailable()
        override suspend fun resetBookReadingState(book: BookSummary) = unavailable()
    }
    val readingProgress: ReadingProgressModule = object : ReadingProgressModule {
        override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) = unavailable()
        override suspend fun pendingProgressCount() = 0
        override suspend fun syncPendingProgress() = SyncAttemptResult.Unsupported
    }
    val readingSessions: ReadingSessionModule = object : ReadingSessionModule {
        override suspend fun loadBookReadingSessions(bookId: String, page: Int, pageSize: Int) =
            BookReadingSessionsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
        override suspend fun loadBookReadingAttempts(bookId: String, page: Int, pageSize: Int) =
            ReadingAttemptsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
        override suspend fun queueReadingSession(payload: ReadingSessionPayload) = unavailable()
        override suspend fun pendingReadingSessionCount() = 0
        override suspend fun syncPendingReadingSessions() = SyncAttemptResult.Unsupported
    }
    val annotations: AnnotationModule = object : AnnotationModule {
        override suspend fun loadAnnotations(filter: AnnotationsFilter, page: Int, pageSize: Int): BookAnnotationsPage = unavailable()
        override suspend fun createAnnotation(bookId: String, cfi: String?, bookFileId: String?, text: String, color: String, style: String, note: String?, chapterTitle: String?): BookAnnotation = unavailable()
        override suspend fun updateAnnotation(bookId: String, annotationId: String, note: String?, color: String?, style: String?) = unavailable()
        override suspend fun deleteAnnotation(bookId: String, annotationId: String) = unavailable()
        override suspend fun restoreAnnotation(annotationId: String) = unavailable()
        override suspend fun purgeAnnotation(annotationId: String) = unavailable()
        override suspend fun pendingMutationCount() = 0
        override suspend fun syncPendingMutations() = SyncAttemptResult.Unsupported
    }
    val epubBookmarks: EpubBookmarkModule = object : EpubBookmarkModule {
        override val isAvailable = false
        override val supportsEditing = false
        override suspend fun loadBookmarks(bookId: String, readerFileId: String): List<EpubBookmark> = unavailable()
        override suspend fun createBookmark(bookId: String, bookFileId: String, position: EpubBookmarkPosition, title: String): EpubBookmark = unavailable()
        override suspend fun updateBookmark(bookId: String, bookmarkId: String, title: String?, note: String?) = unavailable()
        override suspend fun deleteBookmark(bookId: String, bookmarkId: String) = unavailable()
    }
    val achievements: AchievementModule = object : AchievementModule {
        override suspend fun loadAchievements() = AchievementCatalogue(status = AchievementCatalogueStatus.UNSUPPORTED)
    }
    val statistics: StatisticsModule = object : StatisticsModule {
        override suspend fun loadUserStatistics() = UserStatistics(status = UserStatisticsStatus.UNSUPPORTED)
    }
    val smartScopes: SmartScopeModule = object : SmartScopeModule {
        override suspend fun loadSmartScopes(): List<SmartScope> = unavailable()
        override suspend fun loadBooksPage(scopeId: Long, page: Int): LibraryBooksPage = unavailable()
    }
    val collections: CollectionCatalogModule = object : CollectionCatalogModule {
        override suspend fun loadCollections(): List<BookCollection> = unavailable()
        override suspend fun loadBooksPage(collectionId: String, page: Int): LibraryBooksPage = unavailable()
    }
    val authors: AuthorModule = object : AuthorModule {
        override suspend fun loadAuthorsCatalog(query: String?, page: Int): AuthorCatalogPage = unavailable()
        override suspend fun loadAuthorBooks(authorId: String, page: Int): AuthorBooksPage? = unavailable()
    }
    val covers: BookCoverModule = object : BookCoverModule {
        override suspend fun loadHomeBannerCover(book: BookSummary) = repository.loadLibrarySourceHomeBannerCover(book)
        override suspend fun loadCachedBookCover(book: BookSummary) = repository.loadCachedBookCover(book)
        override suspend fun loadBookCover(book: BookSummary) = repository.loadLibrarySourceBookCover(book)
        override suspend fun loadCatalogImage(url: String) = repository.loadLibrarySourceCatalogImage(url)
    }
    val backgroundCache: BackgroundCacheModule = object : BackgroundCacheModule {
        override val isAvailable = false
        override suspend fun warmCoverCacheBatch(expectedServerUrl: String, libraryId: String, startIndex: Int, maxDownloads: Int): Int? = null
        override suspend fun warmOfflineCacheBatch(expectedServerUrl: String, libraryId: String, startIndex: Int, maxItems: Int, includeDetails: Boolean, includeCovers: Boolean): OfflineCacheBatchResult? = null
    }
    val home: HomeShelfModule = object : HomeShelfModule {
        override val usesLocalBooksAsHome = true
        override suspend fun loadCachedHomeBooks() = emptyList<BookSummary>()
    }
    val seriesCatalog: SeriesCatalogModule = object : SeriesCatalogModule {
        override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int) =
            throw UnsupportedOperationException("Series catalogs are not available for folder libraries.")
        override suspend fun loadSeriesDetail(seriesId: String) =
            throw UnsupportedOperationException("Series details are not available for folder libraries.")
    }
    val authenticatedMedia: AuthenticatedMediaModule = object : AuthenticatedMediaModule {
        override suspend fun requestHeaders(url: String): Map<String, String> =
            librarySourceAuthorizationHeaders(repository.configuredSources(), url, repository.credentials::authorization)
        override suspend fun recoverAuthentication() = false
    }
    val session: ProviderSessionModule = object : ProviderSessionModule {
        override suspend fun saveCurrentProfileSession() = true
        override suspend fun restoreCurrentProfileSession() = true
    }
    private fun unavailable(): Nothing = throw UnsupportedOperationException("Folder libraries do not synchronize reading state.")

    val login: LoginModule = object : LoginModule {
        override suspend fun getSessionState() = SessionState.Authenticated
        override suspend fun login(username: String, password: String) = unavailable()
        override suspend fun clearSession() = repository.clearSession()
    }
    val serverDetection: ServerDetectionModule = object : ServerDetectionModule {
        override suspend fun canReachServer(serverUrl: String) = false
        override suspend fun checkServer(serverUrl: String): ServerCheckResult =
            throw UnsupportedOperationException("Folder libraries do not use a server profile URL.")
    }
    val serverSelection: ServerSelectionModule = object : ServerSelectionModule {
        override suspend fun getServerUrl() = repository.getServerUrl()
        override suspend fun setServerUrl(serverUrl: String) = repository.setServerUrl(serverUrl)
        override suspend fun clearServer() = repository.clearServer()
        override suspend fun getSelectedLibraryId() =
            repository.profiles.active()?.takeIf {
                it.providerId == PROVIDER_LIBRARY_SOURCE || it.providerId == PROVIDER_WEBDAV
            }?.selectedLibraryId
        override suspend fun setSelectedLibraryId(libraryId: String) {
            repository.profiles.activeId()?.let { repository.profiles.updateSelectedLibrary(it, libraryId) }
        }
    }
    val cache: CacheModule = object : CacheModule {
        override val offlineCacheAvailable = false
        override suspend fun loadStorageUsage() = StorageUsage()
        override suspend fun clearAppCache() = Unit
        override suspend fun loadOfflineCacheStatus() = OfflineCacheStatus()
        override suspend fun startOfflineCacheUpdate() = false
        override suspend fun cancelOfflineCacheUpdate() = Unit
        override suspend fun clearOfflineCache() = Unit
        override suspend fun reconfigureBackgroundRefresh() = Unit
    }
    val featureAvailability = ProviderFeatureAvailability(
        serverHostedSignIn = false,
        libraryBookCatalog = true,
        libraryRecommendations = false,
        seriesCatalog = false,
        seriesDetail = false,
        annotations = false,
        achievements = false,
        statistics = false,
        smartScopes = false,
        collections = false,
        authors = false,
        userRating = false,
        extendedReadingStatuses = false,
        readingStatusOptions = emptyList(),
        libraryCatalogNavigation = true
    )
}
