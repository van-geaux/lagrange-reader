package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*

internal class AudiobookshelfModuleSet(private val repository: AudiobookshelfRepository) {
    private val downloadModule = AudiobookshelfDownloadModule(repository.appContext, repository)
    val serverSelection = object : ServerSelectionModule {
        override suspend fun getServerUrl() = repository.getServerUrl()
        override suspend fun setServerUrl(serverUrl: String) = repository.setServerUrl(serverUrl)
        override suspend fun clearServer() = repository.clearServer()
        override suspend fun getSelectedLibraryId() = repository.getSelectedLibraryId()
        override suspend fun setSelectedLibraryId(libraryId: String) = repository.setSelectedLibraryId(libraryId)
    }
    val serverDetection: ServerDetectionModule get() = repository.authModule
    val login: LoginModule get() = repository.authModule
    val session: ProviderSessionModule get() = repository.authModule
    val authenticatedMedia: AuthenticatedMediaModule get() = repository.authModule
    val libraries = object : LibraryModule {
        override suspend fun loadLibraries() = repository.loadLibraries()
    }
    val catalog = object : BookCatalogModule {
        override suspend fun loadBooks(libraryId: String) = repository.loadBooks(libraryId)
        override suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter) =
            repository.loadBooksPage(libraryId, page, filter)
        override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int) =
            repository.loadRecentBooksPage(libraryId, section, page)
        override suspend fun loadCachedLibraryCatalog(libraryId: String) = repository.loadCachedLibraryCatalog(libraryId)
        override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?) =
            repository.refreshLibraryCatalog(libraryId, firstPage)
        override suspend fun searchBooks(query: String) =
            throw UnsupportedOperationException("Audiobookshelf search is not available in this integration.")
        override suspend fun isSearchAvailable() = false
    }
    val seriesCatalog = object : SeriesCatalogModule {
        override suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int): SeriesCatalogPage =
            throw UnsupportedOperationException("Audiobookshelf Series browsing is not available.")
        override suspend fun loadSeriesDetail(seriesId: String) = repository.loadSeriesDetail(seriesId)
        override suspend fun loadSeriesDetail(seriesId: String, libraryId: String?) =
            repository.loadSeriesDetail(seriesId, libraryId)
    }
    val detail = object : BookDetailModule {
        override suspend fun loadBookDetail(book: BookSummary) = repository.loadBookDetail(book)
        override suspend fun loadCachedBookDetail(book: BookSummary) = repository.loadCachedBookDetail(book)
        override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo =
            throw UnsupportedOperationException("Audiobookshelf rating mutation is not exposed by this integration.")
    }
    val covers = object : BookCoverModule {
        override suspend fun loadBookCover(book: BookSummary) = repository.loadBookCover(book)
        override suspend fun loadCatalogImage(url: String) = repository.loadCatalogImage(url)
    }
    val reader = object : ReaderModule {
        override suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption>) =
            repository.loadReaderProgress(book, availableFiles)
        override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean) =
            repository.buildReaderState(book, localOnly)
        override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean, serverProgressFetched: Boolean) =
            repository.buildReaderState(book, localOnly, serverProgressFetched)
        override suspend fun prepareEpubImageLibrarySource(book: BookSummary, allowRemoteCache: Boolean) =
            EpubImageLibrarySourceResult.Unavailable("Audiobookshelf EPUB reading is not available in this integration yet.")
        override suspend fun restoreActiveReaderState(session: ActiveReaderSession, localOnly: Boolean) =
            repository.restoreActiveReaderState(localOnly)
    }
    val downloads = object : DownloadModule {
        override val handlesDownloadsDirectly = downloadModule.handlesDownloadsDirectly
        override suspend fun downloadBook(book: BookSummary, storageScopeId: String?, onProgress: (Float?) -> Unit) =
            downloadModule.downloadBook(book, storageScopeId, onProgress)
        override suspend fun loadAudiobookDownloadFiles(book: BookSummary) = downloadModule.loadAudiobookDownloadFiles(book)
        override suspend fun deleteLocalCopy(book: BookSummary) = downloadModule.deleteLocalCopy(book)
        override suspend fun deleteLocalCopies(book: BookSummary) = downloadModule.deleteLocalCopies(book)
    }
    val readingStatus = object : ReadingStatusModule {
        override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) =
            repository.setBookReadingStatus(book, status)
        override suspend fun markBookAsRead(book: BookSummary) = repository.markBookAsRead(book)
        override suspend fun resetBookReadingState(book: BookSummary) = repository.resetBookReadingState(book)
    }
    val progress = object : ReadingProgressModule {
        override val refreshesLocalBooksHomeAfterProgress = true
        override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) =
            repository.queueProgress(book, position, pageIndex, progressPercent)
        override suspend fun pendingProgressCount() = repository.pendingProgressCount()
        override suspend fun syncPendingProgress() = repository.syncPendingProgress()
    }
    val home = object : HomeShelfModule {
        override val deferInitialCatalogLoad = false
        override suspend fun loadCachedHomeBooks() = emptyList<BookSummary>()
        override suspend fun loadHomeShelves() = repository.loadHomeShelves()
    }
    val featureAvailability = ProviderFeatureAvailability(
        serverHostedSignIn = false,
        libraryRecommendations = false,
        seriesCatalog = false,
        seriesDetail = true,
        annotations = false,
        achievements = false,
        statistics = false,
        smartScopes = false,
        collections = false,
        authors = false,
        userRating = false,
        extendedReadingStatuses = false,
        readingStatusOptions = listOf(BookReadStatus.READ, BookReadStatus.UNREAD)
    )
}
