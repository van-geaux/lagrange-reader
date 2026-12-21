package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import com.vangeaux.lagrange.R
import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*
import java.io.File

/** Provider-owned repository for user-selected local folders and WebDAV roots. */
class LibrarySourceRepository(context: Context) : BookOrbitDataSource {
    private val appContext = runCatching { context.applicationContext }.getOrNull() ?: context
    internal val profiles by lazy { ServerProfileStore(appContext) }
    internal val sourceStore by lazy { LibrarySourceStore(appContext) }
    internal val credentials by lazy { LibrarySourceCredentialsStore(appContext) }
    internal val catalog by lazy {
        LibrarySourceCatalogModule(
            sources = sourceStore::readAll,
            storage = LibrarySourceStorageAccess(appContext, credentials::authorization),
            rootTitle = { appContext.getString(R.string.library_source_root_title) }
        )
    }
    private val localAccess by lazy { LocalDownloadAccess(appContext) }

    override suspend fun getServerUrl(): String? = LIBRARY_SOURCE_SERVER_URL
    override suspend fun setServerUrl(serverUrl: String) = Unit
    override suspend fun clearServer() = Unit
    override suspend fun clearSession() = sourceStore.readAll().forEach { credentials.clear(it.id) }
    override suspend fun getSelectedLibraryId(): String? = null
    override suspend fun setSelectedLibraryId(libraryId: String) = Unit
    override suspend fun getSessionState(): SessionState = SessionState.Authenticated
    override suspend fun login(username: String, password: String) =
        throw UnsupportedOperationException("Folder libraries authenticate each WebDAV source separately.")

    override suspend fun loadLibraries() = catalog.loadLibraries()
    override suspend fun loadBooks(libraryId: String) = catalog.loadBooks(libraryId)
    override suspend fun loadBooksPage(libraryId: String, page: Int) = catalog.loadBooksPage(libraryId, page)
    override suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter) =
        catalog.loadBooksPage(libraryId, page, filter)
    override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int) =
        catalog.loadRecentBooksPage(libraryId, section, page)
    override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?) =
        catalog.refreshLibraryCatalog(libraryId, firstPage)
    override suspend fun searchBooks(query: String) = catalog.searchBooks(query)
    override suspend fun loadBookDetail(book: BookSummary) = catalog.loadBookDetail(book)
    override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = null
    override suspend fun setBookUserRating(book: BookSummary, rating: Int?): BookDetailInfo =
        throw UnsupportedOperationException("Ratings are not available for folder libraries.")
    override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState {
        if (localOnly && book.localPath.isNullOrBlank()) {
            throw UserFacingException("The selected folder file is not available offline.")
        }
        val localPath = book.localPath
        if (!localPath.isNullOrBlank()) {
            val file = localAccess.materialize(localPath, book.fileId ?: book.id, book.format)
            return ReaderState(
                book = book,
                localFile = file,
                streamUrl = book.streamUrl,
                pageIndex = book.progressPageIndex ?: 0,
                progressPercent = book.progressPercent,
                initialLocatorJson = book.readerLocatorJson
            )
        }
        val remote = book.downloadUrl
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        val source = sourceStore.readAll().firstOrNull { it.id == book.libraryId }
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_library_unavailable))
        val scopedRemote = scopedLibrarySourceWebDavUrl(source, remote)
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_webdav_scope))
        if (book.mediaKind == MediaKind.EPUB || book.mediaKind == MediaKind.AUDIO) {
            return ReaderState(
                book = book,
                remotePublicationUrl = scopedRemote.takeIf { book.mediaKind == MediaKind.EPUB },
                streamUrl = scopedRemote.takeIf { book.mediaKind == MediaKind.AUDIO },
                pageIndex = book.progressPageIndex ?: 0,
                progressPercent = book.progressPercent,
                initialLocatorJson = book.readerLocatorJson
            )
        }
        val downloaded = downloadBook(book)
        return ReaderState(
            book = book.copy(localPath = downloaded.locator),
            localFile = downloaded.readableFile(appContext, book.fileId ?: book.id, book.format),
            pageIndex = book.progressPageIndex ?: 0,
            progressPercent = book.progressPercent,
            initialLocatorJson = book.readerLocatorJson
        )
    }
    override suspend fun prepareEpubImageLibrarySource(book: BookSummary, allowRemoteCache: Boolean) =
        EpubImageLibrarySourceResult.Unavailable("Image libraries are not available for folder sources.")
    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? = null
    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? = null
    override suspend fun saveActiveReader(book: BookSummary, launchMode: ReaderLaunchMode) = Unit
    override suspend fun clearActiveReader() = Unit
    override suspend fun downloadBook(book: BookSummary, storageScopeId: String?, onProgress: (Float?) -> Unit): DownloadedBookFile {
        val source = sourceStore.readAll().firstOrNull { it.id == book.libraryId }
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_library_unavailable))
        val localPath = book.localPath?.takeIf(String::isNotBlank)
        if (source.kind == LibrarySourceKind.LOCAL_FOLDER && localPath?.isContentLocator() == true) {
            return DownloadedBookFile(localPath)
        }
        localPath?.let { path ->
            File(path).takeIf(File::isFile)?.let { return DownloadedBookFile(path, it) }
        }
        if (source.kind != LibrarySourceKind.WEBDAV) {
            throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        }
        val remote = book.downloadUrl
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        val scopedRemote = scopedLibrarySourceWebDavUrl(source, remote)
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_webdav_scope))
        val target = File(
            appContext.cacheDir,
            "library-source/${librarySourceCacheFileName(book.fileId ?: book.id, book.format.orEmpty())}"
        )
        com.vangeaux.lagrange.provider.webdav.WebDavClient().download(
            scopedRemote,
            target,
            credentials.authorization(source.id)?.takeIf { isSecureWebDavRoot(source.root) },
            source.root
        )
        onProgress(1f)
        return DownloadedBookFile(target.absolutePath, target)
    }
    override suspend fun deleteLocalCopy(book: BookSummary) = Unit
    override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) = Unit
    override suspend fun pendingProgressCount(): Int = 0
    override suspend fun syncPendingProgress(): SyncAttemptResult = SyncAttemptResult.Unsupported
    override suspend fun canReachServer(serverUrl: String): Boolean = true
    override suspend fun checkServer(serverUrl: String): ServerCheckResult = ServerCheckResult.Reachable

    internal companion object { const val LIBRARY_SOURCE_SERVER_URL = "library-source://local" }
}
