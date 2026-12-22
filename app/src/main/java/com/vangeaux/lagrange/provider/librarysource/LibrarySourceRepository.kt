package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import com.vangeaux.lagrange.R
import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun EpubReaderPosition.hasMeaningfulReadingProgress(): Boolean {
    val locations = locatorJson
        ?.let { json -> runCatching { JSONObject(json).optJSONObject("locations") }.getOrNull() }
    val locatorProgress = maxOf(
        locations?.optDouble("progression", 0.0) ?: 0.0,
        locations?.optDouble("totalProgression", 0.0) ?: 0.0
    )
    return chapterIndex > 0 || pageIndex > 0 || (progressPercent ?: 0f) > 0f || locatorProgress > 0.0
}

private fun librarySourceApplicationContext(context: Context): Context =
    runCatching { context.applicationContext }.getOrNull() ?: context

/** Provider-owned repository for user-selected local folders and WebDAV roots. */
class LibrarySourceRepository internal constructor(
    context: Context,
    private val sources: () -> List<LibrarySource> = {
        LibrarySourceStore(librarySourceApplicationContext(context)).readAll()
    },
    private val authorization: (String) -> String? = { sourceId ->
        LibrarySourceCredentialsStore(librarySourceApplicationContext(context)).authorization(sourceId)
    },
    private val storageScopeId: (String) -> String? = { sourceId ->
        librarySourceDownloadStorageScopeId(sourceId)
    },
    private val downloadStore: DownloadStore? = null,
    private val webDavDownload: suspend (String, File, String?, String) -> Unit = { url, target, auth, root ->
        com.vangeaux.lagrange.provider.webdav.WebDavClient().download(url, target, auth, root)
    },
    private val readerScopeResolver: (Context, String?) -> EpubReaderScope? = ::resolveEpubReaderScope
) : BookOrbitDataSource {
    private val appContext = librarySourceApplicationContext(context)
    private val persistentDownloadStore by lazy { downloadStore ?: DownloadStore(appContext) }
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
    override suspend fun loadLocalBooks(): List<BookSummary> = withContext(Dispatchers.IO) {
        val savedEpubPositions = runCatching {
            readerScopeResolver(appContext, LIBRARY_SOURCE_SERVER_URL)
                ?.let { scope -> EpubReaderPositionStore(appContext).readAll(scope) }
        }.getOrNull().orEmpty()
        buildList {
            for (source in sources().filter { it.kind == LibrarySourceKind.WEBDAV }) {
                val sourceScope = this@LibrarySourceRepository.storageScopeId(source.id)
                    ?.takeIf(String::isNotBlank)
                val profileScope = runCatching {
                    downloadStorageScopeId(appContext, LIBRARY_SOURCE_SERVER_URL)
                }.getOrNull()?.takeIf(String::isNotBlank)
                val records = (listOfNotNull(sourceScope, profileScope).distinct())
                    .flatMap { scope -> persistentDownloadStore.readAll(LIBRARY_SOURCE_SERVER_URL, scope) }
                    .filter { it.libraryId == source.id }
                    .distinctBy { it.fileId }
                records
                    .mapNotNull { record ->
                        val book = BookSummary(
                            libraryId = record.libraryId,
                            id = record.bookId,
                            fileId = record.fileId,
                            title = record.title,
                            filename = record.filename,
                            format = record.mimeType,
                            mediaKind = record.mediaKind,
                            localPath = record.localPath,
                            downloadedSourceUpdatedAtMillis = record.sourceUpdatedAtMillis,
                            updatedAtMillis = record.sourceUpdatedAtMillis
                        )
                        val localFile = File(record.localPath)
                        if (!downloadedFilePassesIntegrity(book, localFile)) return@mapNotNull null
                        val matchingPositions = if (book.mediaKind == MediaKind.EPUB) {
                            savedEpubPositions.filter { it.bookId == book.id && it.fileId == book.fileId }
                        } else {
                            emptyList()
                        }
                        val fingerprint = if (matchingPositions.isNotEmpty()) {
                            runCatching { epubPublicationFingerprint(localFile) }.getOrNull()
                        } else {
                            null
                        }
                        val position = matchingPositions.firstOrNull {
                            it.publicationFingerprint == fingerprint
                        }
                        position?.let { saved ->
                            book.copy(
                                progressPageIndex = saved.chapterIndex,
                                readerPageIndex = saved.pageIndex,
                                readerPageCount = saved.pageCount,
                                readerLocatorJson = saved.locatorJson,
                                progressPercent = saved.progressPercent,
                                lastReadAtMillis = saved.updatedAtMillis.takeIf {
                                    saved.hasMeaningfulReadingProgress()
                                }
                            )
                        } ?: book
                    }
                    .forEach(::add)
            }
        }
    }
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
    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? {
        val scope = resolveEpubReaderScope(appContext, LIBRARY_SOURCE_SERVER_URL) ?: return null
        val session = ActiveReaderStore(appContext).readSession(scope) ?: return null
        return restoreActiveReaderState(session, localOnly)
    }

    override suspend fun restoreActiveReaderState(
        session: ActiveReaderSession,
        localOnly: Boolean
    ): ReaderState? {
        if (session.book.libraryId.isBlank()) return null
        if (sources().none { it.id == session.book.libraryId }) return null
        val state = runCatching { buildReaderState(session.book, localOnly) }.getOrNull() ?: return null
        return state.copy(
            book = session.book,
            pageIndex = session.book.progressPageIndex ?: state.pageIndex,
            readerPageIndex = session.book.readerPageIndex ?: state.readerPageIndex,
            progressPercent = session.book.progressPercent,
            initialLocatorJson = session.book.readerLocatorJson,
            launchMode = session.launchMode
        )
    }
    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? = null
    override suspend fun saveActiveReader(book: BookSummary, launchMode: ReaderLaunchMode) = Unit
    override suspend fun clearActiveReader() = Unit
    override suspend fun downloadBook(book: BookSummary, storageScopeId: String?, onProgress: (Float?) -> Unit): DownloadedBookFile {
        val source = sources().firstOrNull { it.id == book.libraryId }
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
        val serverUrl = LIBRARY_SOURCE_SERVER_URL
        val fileId = book.fileId?.takeIf(String::isNotBlank) ?: book.id
        val scope = storageScopeId?.takeIf(String::isNotBlank)
            ?: this.storageScopeId(source.id)?.takeIf(String::isNotBlank)
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        val existing = persistentDownloadStore.find(serverUrl, fileId, scope)
        if (existing != null && !downloadUpdateAvailable(book, existing) &&
            downloadedLocatorPassesIntegrity(appContext, book, existing.localPath)
        ) {
            onProgress(1f)
            return DownloadedBookFile(
                locator = existing.localPath,
                directlyReadableFile = existing.localPath.takeUnless(String::isContentLocator)?.let(::File)
            )
        }
        val target = persistentDownloadStore.ownedTargetOrIsolated(
            serverUrl = serverUrl,
            fileId = fileId,
            title = book.title,
            mediaKind = book.mediaKind,
            formatHint = book.format ?: book.filename,
            recordedPath = existing?.localPath,
            storageScopeId = scope
        )
        val parent = target.parentFile
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        if (!parent.exists() && !parent.mkdirs()) {
            throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        }
        val staged = File(parent, ".${target.name}.part.${java.util.UUID.randomUUID()}")
        try {
            webDavDownload(
                scopedRemote,
                staged,
                authorization(source.id)?.takeIf { isSecureWebDavRoot(source.root) },
                source.root
            )
            if (!downloadedFilePassesIntegrity(book, staged)) {
                throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
            }
            atomicReplaceDownloadedFile(staged, target)
            persistentDownloadStore.save(
                DownloadRecord(
                    serverUrl = serverUrl,
                    profileId = LIBRARY_SOURCE_PROFILE_ID,
                    storageScopeId = scope,
                    fileId = fileId,
                    bookId = book.id,
                    libraryId = book.libraryId,
                    title = book.title,
                    filename = book.filename,
                    localPath = target.absolutePath,
                    mediaKind = book.mediaKind,
                    mimeType = book.format,
                    sourceUpdatedAtMillis = book.updatedAtMillis,
                    sizeBytes = target.length(),
                    origin = DownloadOrigin.MANUAL
                )
            )
        } finally {
            if (staged.exists()) staged.delete()
        }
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
