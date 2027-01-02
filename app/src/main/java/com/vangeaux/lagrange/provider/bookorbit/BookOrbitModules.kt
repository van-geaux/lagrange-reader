package com.vangeaux.lagrange.provider.bookorbit

import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*

class BookOrbitModuleSet(private val source: BookOrbitDataSource) {
    val modules: ProviderModules = ProviderModules(
        serverSelection = object : ServerSelectionModule {
            override suspend fun getServerUrl() = source.getServerUrl()
            override suspend fun setServerUrl(serverUrl: String) = source.setServerUrl(serverUrl)
            override suspend fun clearServer() = source.clearServer()
            override suspend fun getSelectedLibraryId() = source.getSelectedLibraryId()
            override suspend fun setSelectedLibraryId(libraryId: String) = source.setSelectedLibraryId(libraryId)
        },
        serverDetection = object : ServerDetectionModule {
            override suspend fun canReachServer(serverUrl: String) = source.canReachServer(serverUrl)
            override suspend fun checkServer(serverUrl: String) = source.checkServer(serverUrl)
        },
        login = object : LoginModule {
            override suspend fun getSessionState() = source.getSessionState()
            override suspend fun login(username: String, password: String) = source.login(username, password)
            override suspend fun clearSession() = source.clearSession()
        },
        libraries = object : LibraryModule {
            override suspend fun loadLibraries() = source.loadLibraries()
        },
        bookCatalog = object : BookCatalogModule {
            override suspend fun loadBooks(libraryId: String) = source.loadBooks(libraryId)
            override suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter) = source.loadBooksPage(libraryId, page, filter)
            override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int) = source.loadRecentBooksPage(libraryId, section, page)
            override suspend fun loadCachedLibraryCatalog(libraryId: String) = source.loadCachedLibraryCatalog(libraryId)
            override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?) = source.refreshLibraryCatalog(libraryId, firstPage)
            override suspend fun searchBooks(query: String) = source.searchBooks(query)
        },
        seriesCatalog = object : SeriesCatalogModule {
            override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int) = source.loadSeriesCatalog(filter, page)
            override suspend fun loadSeriesDetail(seriesId: String) = source.loadSeriesDetail(seriesId)
        },
        home = object : HomeShelfModule {
            override suspend fun loadCachedHomeBooks() = source.loadCachedHomeBooks()
            override suspend fun loadHomeShelfPreferences() = source.loadHomeShelfPreferences()
            override suspend fun loadHomeShelves() = source.loadHomeShelves()
        },
        smartScopes = object : SmartScopeModule {
            override suspend fun loadSmartScopes() = source.loadSmartScopes()
            override suspend fun loadBooksPage(scopeId: Long, page: Int) =
                source.loadSmartScopeBooksPage(scopeId, page)
        },
        authors = object : AuthorModule {
            override suspend fun loadAuthorsCatalog(query: String?, page: Int) = source.loadAuthorsCatalog(query, page)
            override suspend fun loadAuthorBooks(authorId: String, page: Int) = source.loadAuthorBooks(authorId, page)
        },
        bookDetail = object : BookDetailModule {
            private val cawpileSupport = source as? BookOrbitCawpileSupport

            private suspend fun decorateCawpileAvailability(detail: BookDetailInfo): BookDetailInfo {
                val availability = cawpileSupport?.getCawpileRatingAvailability() ?: CawpileRatingAvailability()
                return detail.copy(
                    userRatingSupportsHalfStars = true,
                    cawpileRatingAvailable = availability.enabled,
                    cawpileSupportsHalfStarConversion = availability.supportsHalfStarConversion
                )
            }

            override suspend fun loadBookDetail(book: BookSummary) =
                source.loadBookDetail(book)?.let { decorateCawpileAvailability(it) }

            override suspend fun loadCachedBookDetail(book: BookSummary) =
                source.loadCachedBookDetail(book)?.let { decorateCawpileAvailability(it) }
            override suspend fun setBookUserRating(book: BookSummary, rating: Double?) = source.setBookUserRating(book, rating)
            override suspend fun setBookCawpile(book: BookSummary, rating: CawpileRating): BookDetailInfo {
                val updated = cawpileSupport?.setBookCawpile(book, rating)
                    ?: throw UserFacingException("BookOrbit CAWPILE ratings are unavailable.")
                return decorateCawpileAvailability(updated)
            }
            override suspend fun clearBookCawpile(book: BookSummary): BookDetailInfo {
                val updated = cawpileSupport?.clearBookCawpile(book)
                    ?: throw UserFacingException("BookOrbit CAWPILE ratings are unavailable.")
                return decorateCawpileAvailability(updated)
            }
        },
        covers = object : BookCoverModule {
            override suspend fun loadHomeBannerCover(book: BookSummary) =
                (source as? com.vangeaux.lagrange.BookOrbitRepository)?.loadHomeBannerCover(book)
            override suspend fun loadCachedBookCover(book: BookSummary) =
                (source as? com.vangeaux.lagrange.BookOrbitRepository)?.loadCachedBookCover(book)
            override suspend fun loadBookCover(book: BookSummary) = source.loadBookCover(book)
            override suspend fun loadCatalogImage(url: String) = source.loadCatalogImage(url)
        },
        reader = object : ReaderModule {
            override suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption>) = source.loadReaderProgress(book, availableFiles)
            override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean) = source.buildReaderState(book, localOnly)
            override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean, serverProgressFetched: Boolean) =
                source.buildReaderState(book, localOnly, serverProgressFetched)
            override suspend fun buildComicReaderState(
                book: BookSummary,
                localOnly: Boolean,
                sourcePreference: ComicReaderSourcePreference
            ) = (source as? ComicReaderSourcePreferenceModule)?.buildComicReaderState(
                book, localOnly, sourcePreference
            ) ?: when (sourcePreference) {
                ComicReaderSourcePreference.AUTOMATIC -> source.buildReaderState(book, localOnly)
                ComicReaderSourcePreference.LOCAL_ONLY,
                ComicReaderSourcePreference.REMOTE_ONLY -> throw UserFacingException(
                    "This provider cannot preserve the selected comic source."
                )
            }
            override suspend fun prepareEpubImageLibrarySource(book: BookSummary, allowRemoteCache: Boolean) = source.prepareEpubImageLibrarySource(book, allowRemoteCache)
            override suspend fun restoreActiveReaderState(session: ActiveReaderSession, localOnly: Boolean) = source.restoreActiveReaderState(session, localOnly)
        },
        downloads = object : DownloadModule {
            override suspend fun downloadBook(
                book: BookSummary,
                storageScopeId: String?,
                onProgress: (Float?) -> Unit
            ) = source.downloadBook(book, storageScopeId, onProgress)
            override suspend fun loadAudiobookDownloadFiles(book: BookSummary) = source.loadAudiobookDownloadFiles(book)
            override suspend fun deleteLocalCopy(book: BookSummary) = source.deleteLocalCopy(book)
            override suspend fun deleteLocalCopies(book: BookSummary) = source.deleteLocalCopies(book)
        },
        localBooks = object : LocalBooksModule {
            override suspend fun loadLocalBooks() = source.loadLocalBooks()
        },
        readingStatus = object : ReadingStatusModule {
            override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) = source.setBookReadingStatus(book, status)
            override suspend fun markBookAsRead(book: BookSummary) = source.markBookAsRead(book)
            override suspend fun resetBookReadingState(book: BookSummary) = source.resetBookReadingState(book)
        },
        readingProgress = object : ReadingProgressModule {
            override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) = source.queueProgress(book, position, pageIndex, progressPercent)
            override suspend fun pendingProgressCount() = source.pendingProgressCount()
            override suspend fun syncPendingProgress() = source.syncPendingProgress()
        },
        readingSessions = object : ReadingSessionModule {
            override suspend fun loadBookReadingSessions(bookId: String, page: Int, pageSize: Int) = source.loadBookReadingSessions(bookId, page, pageSize)
            override suspend fun loadBookReadingAttempts(bookId: String, page: Int, pageSize: Int) = source.loadBookReadingAttempts(bookId, page, pageSize)
            override suspend fun queueReadingSession(payload: ReadingSessionPayload) = source.queueReadingSession(payload)
            override suspend fun pendingReadingSessionCount() = source.pendingReadingSessionCount()
            override suspend fun syncPendingReadingSessions() = source.syncPendingReadingSessions()
        },
        annotations = object : AnnotationModule {
            override suspend fun loadAnnotations(filter: AnnotationsFilter, page: Int, pageSize: Int) = source.loadAnnotations(filter, page, pageSize)
            override suspend fun createAnnotation(bookId: String, cfi: String?, bookFileId: String?, text: String, color: String, style: String, note: String?, chapterTitle: String?) = source.createAnnotation(bookId, cfi, bookFileId, text, color, style, note, chapterTitle)
            override suspend fun updateAnnotation(bookId: String, annotationId: String, note: String?, color: String?, style: String?) = source.updateAnnotation(bookId, annotationId, note, color, style)
            override suspend fun deleteAnnotation(bookId: String, annotationId: String) = source.deleteAnnotation(bookId, annotationId)
            override suspend fun restoreAnnotation(annotationId: String) = source.restoreAnnotation(annotationId)
            override suspend fun purgeAnnotation(annotationId: String) = source.purgeAnnotation(annotationId)
            override suspend fun pendingMutationCount() = source.pendingAnnotationMutationCount()
            override suspend fun syncPendingMutations() = source.syncPendingAnnotationMutations()
        },
        epubBookmarks = BookOrbitEpubBookmarkModule(source as? BookOrbitAuthenticatedJsonRequestExecutor),
        achievements = object : AchievementModule { override suspend fun loadAchievements() = source.loadAchievements() },
        statistics = object : StatisticsModule {
            private val adapter = (source as? BookOrbitAuthenticatedJsonRequestExecutor)
                ?.let(::BookOrbitStatisticsModule)

            override suspend fun loadUserStatistics() =
                adapter?.loadUserStatistics() ?: source.loadUserStatistics()

            override suspend fun loadReadingDay(day: String) = adapter?.loadReadingDay(day)
                ?: UserReadingDayDetail(day, null, 0L, 0L, emptyList(), ReadingDayDetailStatus.UNSUPPORTED)
        },
        cache = object : CacheModule {
            override val offlineCacheAvailable: Boolean = true
            override suspend fun loadStorageUsage() = source.loadStorageUsage()
            override suspend fun clearAppCache() = source.clearAppCache()
            override suspend fun loadOfflineCacheStatus() = source.loadOfflineCacheStatus()
            override suspend fun startOfflineCacheUpdate() = source.startOfflineCacheUpdate()
            override suspend fun cancelOfflineCacheUpdate() = source.cancelOfflineCacheUpdate()
            override suspend fun clearOfflineCache() = source.clearOfflineCache()
            override suspend fun reconfigureBackgroundRefresh() = source.reconfigureBackgroundRefresh()
        }
    )

    val collections: CollectionCatalogModule = object : CollectionCatalogModule {
        override suspend fun loadCollections() = source.loadCollections()
        override suspend fun loadBooksPage(collectionId: String, page: Int) =
            source.loadCollectionBooksPage(collectionId, page)
    }
}
