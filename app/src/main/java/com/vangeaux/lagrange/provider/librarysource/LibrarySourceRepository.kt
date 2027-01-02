package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.vangeaux.lagrange.R
import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.*
import com.vangeaux.lagrange.provider.webdav.WebDavClient
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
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
    private val catalogStorage: LibrarySourceDirectoryAccess? = null,
    private val webDavDownload: suspend (String, File, String?, String) -> Unit = { url, target, auth, root ->
        com.vangeaux.lagrange.provider.webdav.WebDavClient().download(url, target, auth, root)
    },
    private val readerScopeResolver: (Context, String?) -> EpubReaderScope? = ::resolveEpubReaderScope,
    private val profileSourceId: String? = null,
    private val profileServerUrl: String? = null,
    private val profileSourceKind: LibrarySourceKind? = null,
    private val localCoverFileMaterializer: ((String, String, String?) -> File?)? = null,
    private val libraryDefinitions: () -> List<LibraryDefinition>? = { null }
) : BookOrbitDataSource {
    private val appContext = librarySourceApplicationContext(context)
    private val persistentDownloadStore by lazy { downloadStore ?: DownloadStore(appContext) }
    private val coverCache by lazy { CoverCacheStore(appContext) }
    private val coverWebDavClient by lazy { WebDavClient() }
    internal val profiles by lazy { ServerProfileStore(appContext) }
    internal val sourceStore by lazy { LibrarySourceStore(appContext) }
    internal val credentials by lazy { LibrarySourceCredentialsStore(appContext) }
    internal val definitionStore by lazy { LibraryDefinitionStore(appContext) }
    internal val catalog by lazy {
        LibrarySourceCatalogModule(
            sources = ::configuredLibraries,
            storage = catalogStorage ?: LibrarySourceStorageAccess(appContext, credentials::authorization),
            projectDownloadedState = ::projectDownloadedState,
            embeddedMetadata = LocalEmbeddedLibraryMetadataReader(appContext)::read,
            rootTitle = { appContext.getString(R.string.library_source_root_title) }
        )
    }
    private val localAccess by lazy { LocalDownloadAccess(appContext) }
    private val persistenceServerUrl: String get() = profileServerUrl ?: LIBRARY_SOURCE_SERVER_URL
    private val downloadPersistenceServerUrls: List<String>
        get() = listOf(persistenceServerUrl, LIBRARY_SOURCE_SERVER_URL).distinct()
    private val readerPersistenceScopes: List<EpubReaderScope>
        get() = listOfNotNull(
            runCatching { readerScopeResolver(appContext, persistenceServerUrl) }.getOrNull(),
            if (profileSourceKind == LibrarySourceKind.WEBDAV) {
                EpubReaderScope(
                    serverUrl = LIBRARY_SOURCE_SERVER_URL,
                    profileId = LIBRARY_SOURCE_PROFILE_ID,
                    providerId = PROVIDER_LIBRARY_SOURCE,
                    accountScope = localProfilePersistenceScopeId(LIBRARY_SOURCE_PROFILE_ID).orEmpty()
                )
            } else {
                null
            }
        ).distinct()

    internal fun configuredSources(): List<LibrarySource> = sources().filter { source ->
        (profileSourceId == null || source.id == profileSourceId) &&
            (profileSourceKind == null || source.kind == profileSourceKind)
    }

    internal fun configuredLibraries(): List<LibrarySource> {
        val roots = configuredSources()
        val allRoots = sources()
        val definitions = libraryDefinitions() ?: runCatching { definitionStore.readAll(allRoots) }
            .getOrElse { migrateLegacyLibraries(allRoots) }
        val rootsById = roots.associateBy(LibrarySource::id)
        return definitions.mapNotNull { definition ->
            rootsById[definition.rootId]?.let { root -> librarySourceView(root, definition) }
        }
    }

    private fun downloadPersistenceScopes(sourceId: String, requestedScopeId: String? = null): List<String> =
        listOfNotNull(
            requestedScopeId?.takeIf(String::isNotBlank),
            runCatching { storageScopeId(sourceId) }.getOrNull()?.takeIf(String::isNotBlank),
            runCatching { downloadStorageScopeId(appContext, persistenceServerUrl) }.getOrNull()?.takeIf(String::isNotBlank),
            runCatching {
                downloadStorageScopeId(appContext, LIBRARY_SOURCE_SERVER_URL, LIBRARY_SOURCE_PROFILE_ID)
            }.getOrNull()?.takeIf(String::isNotBlank)
        ).distinct()

    private suspend fun findPersistedDownload(
        fileId: String,
        sourceId: String,
        requestedScopeId: String? = null
    ): DownloadRecord? {
        val candidates = mutableListOf<DownloadRecord>()
        for (scopeId in downloadPersistenceScopes(sourceId, requestedScopeId)) {
            for (serverUrl in downloadPersistenceServerUrls) {
                runCatching { persistentDownloadStore.find(serverUrl, fileId, scopeId) }
                    .getOrNull()?.takeIf { it.libraryId == sourceId }?.let(candidates::add)
            }
        }
        return candidates.maxByOrNull(DownloadRecord::downloadedAtMillis)
    }

    internal suspend fun loadCachedBookCover(book: BookSummary): ByteArray? = withContext(Dispatchers.IO) {
        val source = configuredLibraries().firstOrNull { it.id == book.libraryId } ?: return@withContext null
        val localFile = resolveLocalCoverFile(book, source, includeDownloadedRecord = false)
        coverCacheIdentityCandidates(book, source, localFile).firstNotNullOfOrNull { identity ->
            coverCache.read(LIBRARY_SOURCE_SERVER_URL, book.id, identity)
        }
    }

    internal suspend fun loadLibrarySourceHomeBannerCover(book: BookSummary): ByteArray? {
        val source = configuredLibraries().firstOrNull { it.id == book.libraryId } ?: return null
        val bannerBook = if (source.kind == LibrarySourceKind.LOCAL_FOLDER) book else book.copy(localPath = null)
        return loadLibrarySourceBookCover(bannerBook, includeDownloadedRecord = false)
    }

    internal suspend fun loadLibrarySourceBookCover(
        book: BookSummary,
        includeDownloadedRecord: Boolean = true
    ): ByteArray? = withContext(Dispatchers.IO) {
        val source = configuredLibraries().firstOrNull { it.id == book.libraryId } ?: return@withContext null
        val sidecarUrl = coverLocatorFor(source, book.audiobookCoverUrl ?: book.coverUrl)
        val sidecarIdentity = sidecarUrl?.let { coverCacheIdentity(book, "sidecar", it) }
        val localFile = resolveLocalCoverFile(book, source, includeDownloadedRecord)
        val localIdentity = localFile?.let { coverCacheIdentity(book, "local", localFileIdentity(it)) }
        val remoteUrl = (book.downloadUrl ?: book.streamUrl)
            ?.takeIf { source.kind == LibrarySourceKind.WEBDAV }
            ?.let { scopedLibrarySourceWebDavUrl(source, it) }
        val embeddedIdentity = remoteUrl?.let { coverCacheIdentity(book, "embedded", it) }

        listOfNotNull(sidecarIdentity, localIdentity, embeddedIdentity)
            .firstNotNullOfOrNull { identity -> coverCache.read(LIBRARY_SOURCE_SERVER_URL, book.id, identity) }
            ?.let { return@withContext it }

        if (sidecarUrl != null && sidecarIdentity != null) {
            val bytes = runCatching { readSourceCoverImage(source, sidecarUrl) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                coverCache.save(LIBRARY_SOURCE_SERVER_URL, book.id, sidecarIdentity, bytes)
                return@withContext bytes
            }
        }

        if (localFile != null && localIdentity != null) {
            val bytes = if (book.mediaKind == MediaKind.COMIC && bookCoverFormat(book) in setOf("cbr", "cb7")) {
                extractLocalComicArchiveCover(localFile)
            } else {
                extractLocalCover(localFile, preferEmbeddedAudioCover = book.mediaKind == MediaKind.AUDIO)
            }
            if (bytes != null && bytes.isNotEmpty()) {
                coverCache.save(LIBRARY_SOURCE_SERVER_URL, book.id, localIdentity, bytes)
                return@withContext bytes
            }
        }

        if (source.kind == LibrarySourceKind.WEBDAV && remoteUrl != null && embeddedIdentity != null) {
            val bytes = runCatching { extractRemoteEmbeddedCover(book, source, remoteUrl) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() && it.size.toLong() <= MAX_COVER_IMAGE_RESPONSE_BYTES }
            if (bytes != null) {
                coverCache.save(LIBRARY_SOURCE_SERVER_URL, book.id, embeddedIdentity, bytes)
                return@withContext bytes
            }
        }
        null
    }

    internal suspend fun loadLibrarySourceCatalogImage(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!isCoverImageLocator(url)) return@withContext null
        val source = configuredSources().filter { coverLocatorFor(it, url) != null }.singleOrNull()
            ?: return@withContext null
        val cached = coverCache.read(LIBRARY_SOURCE_SERVER_URL, url, url)
        if (cached != null && cached.isNotEmpty()) return@withContext cached
        val bytes = runCatching { readSourceCoverImage(source, url) }.getOrNull()
            ?.takeIf(ByteArray::isNotEmpty)
            ?: return@withContext null
        coverCache.save(LIBRARY_SOURCE_SERVER_URL, url, url, bytes)
        bytes
    }

    private fun coverCacheIdentityCandidates(
        book: BookSummary,
        source: LibrarySource,
        localFile: File?
    ): List<String> = buildList {
        coverLocatorFor(source, book.audiobookCoverUrl ?: book.coverUrl)?.let {
            add(coverCacheIdentity(book, "sidecar", it))
        }
        localFile?.takeIf(File::isFile)?.let {
            add(coverCacheIdentity(book, "local", localFileIdentity(it)))
        }
        if (source.kind == LibrarySourceKind.WEBDAV) {
            (book.downloadUrl ?: book.streamUrl)
                ?.let { scopedLibrarySourceWebDavUrl(source, it) }
                ?.let { add(coverCacheIdentity(book, "embedded", it)) }
        }
    }

    private fun coverCacheIdentity(book: BookSummary, kind: String, locator: String): String =
        "library-source-cover-v1\u0000$kind\u0000${book.fileId ?: book.id}\u0000${book.updatedAtMillis ?: 0L}\u0000$locator"

    private suspend fun projectDownloadedState(books: List<BookSummary>): List<BookSummary> =
        withContext(Dispatchers.IO) {
            if (books.isEmpty()) return@withContext books
            val relevantSourceIds = books.mapNotNull(BookSummary::libraryId).toSet()
            val webDavSources = configuredLibraries().filter {
                it.kind == LibrarySourceKind.WEBDAV && it.id in relevantSourceIds
            }
            val recordsBySource = webDavSources.associate { source ->
                val scopes = downloadPersistenceScopes(source.id)
                val records = scopes.flatMap { scope ->
                    downloadPersistenceServerUrls.flatMap { serverUrl ->
                        runCatching { persistentDownloadStore.readAll(serverUrl, scope) }
                            .getOrDefault(emptyList())
                    }
                }.filter { it.libraryId == source.id && it.status == DownloadRecordStatus.COMPLETE }
                source.id to records
            }
            books.map { book ->
                val source = webDavSources.firstOrNull { it.id == book.libraryId } ?: return@map book
                val record = recordsBySource[source.id].orEmpty()
                    .asSequence()
                    .filter { candidate ->
                        candidate.libraryId == book.libraryId &&
                            candidate.bookId == book.id &&
                            candidate.fileId == book.fileId &&
                            candidate.status == DownloadRecordStatus.COMPLETE
                    }
                    .sortedByDescending(DownloadRecord::downloadedAtMillis)
                    .firstOrNull { candidate ->
                        !downloadUpdateAvailable(book, candidate) &&
                            runCatching {
                                downloadedLocatorPassesIntegrity(
                                    appContext,
                                    book.copy(
                                        filename = candidate.filename ?: book.filename,
                                        format = candidate.mimeType ?: book.format,
                                        mediaKind = candidate.mediaKind
                                    ),
                                    candidate.localPath
                                )
                            }.getOrDefault(false)
                    } ?: return@map book
                val formatCandidates = normalizedAvailableFormats(
                    listOf(
                        record.mimeType to record.mediaKind,
                        record.filename?.substringAfterLast('.') to MediaKind.UNKNOWN,
                        record.localPath.substringAfterLast('/').substringAfterLast('.') to MediaKind.UNKNOWN
                    )
                )
                val availableFormats = book.availableFormats.ifEmpty {
                    normalizedAvailableFormats(listOf(book.format to book.mediaKind))
                }
                val downloadedFormats = formatCandidates.filter { it in availableFormats }
                book.copy(
                    localPath = record.localPath,
                    downloadedSourceUpdatedAtMillis = record.sourceUpdatedAtMillis,
                    downloadedFormats = (book.downloadedFormats + downloadedFormats).distinct(),
                    offlineSizeBytes = record.sizeBytes?.takeIf { it > 0L }
                        ?: localAccess.length(record.localPath).takeIf { it > 0L }
                )
            }
        }

    private suspend fun resolveLocalCoverFile(
        book: BookSummary,
        source: LibrarySource,
        includeDownloadedRecord: Boolean
    ): File? {
        book.localPath
            ?.takeUnless(String::isContentLocator)
            ?.let(::File)
            ?.takeIf(File::isFile)
            ?.let { return it }
        if (source.kind == LibrarySourceKind.LOCAL_FOLDER) {
            val localPath = book.localPath?.takeIf(String::isContentLocator) ?: return null
            val fileId = book.fileId?.takeIf(String::isNotBlank) ?: book.id
            val formatHint = book.format ?: book.filename
            return runCatching {
                localCoverFileMaterializer?.invoke(localPath, fileId, formatHint)
                    ?: localAccess.materialize(localPath, fileId, formatHint)
            }.getOrNull()?.takeIf(File::isFile)
        }
        if (!includeDownloadedRecord || source.kind != LibrarySourceKind.WEBDAV) return null

        val fileId = book.fileId?.takeIf(String::isNotBlank) ?: book.id
        val scope = runCatching { storageScopeId(source.id) }.getOrNull()?.takeIf(String::isNotBlank) ?: return null
        val record = findPersistedDownload(fileId, source.id, scope)
            ?.takeIf { it.status == DownloadRecordStatus.COMPLETE }
            ?.takeUnless { downloadUpdateAvailable(book, it) }
            ?.takeIf { runCatching { downloadedLocatorPassesIntegrity(appContext, book, it.localPath) }.getOrDefault(false) }
            ?: return null
        return runCatching {
            localAccess.materialize(record.localPath, fileId, book.format ?: book.filename)
        }.getOrNull()?.takeIf(File::isFile)
    }

    private fun localFileIdentity(file: File): String =
        "${file.absolutePath}\u0000${file.length()}\u0000${file.lastModified()}"

    private fun coverLocatorFor(source: LibrarySource, value: String?): String? {
        val locator = value?.takeIf(::isCoverImageLocator) ?: return null
        return when (source.kind) {
            LibrarySourceKind.WEBDAV -> scopedLibrarySourceWebDavUrl(source, locator)
            LibrarySourceKind.LOCAL_FOLDER -> locator.takeIf { isLocalDocumentWithinSource(source, it) }
        }
    }

    private fun isLocalDocumentWithinSource(source: LibrarySource, value: String): Boolean = runCatching {
        val root = Uri.parse(source.root)
        val candidate = Uri.parse(value)
        if (root.scheme != "content" || candidate.scheme != "content" || root.authority != candidate.authority) {
            return@runCatching false
        }
        val rootDocumentId = DocumentsContract.getTreeDocumentId(root)
        val candidateDocumentId = DocumentsContract.getDocumentId(candidate)
        candidateDocumentId == rootDocumentId || candidateDocumentId.startsWith("$rootDocumentId/")
    }.getOrDefault(false)

    private fun readSourceCoverImage(source: LibrarySource, url: String): ByteArray? {
        return when (source.kind) {
            LibrarySourceKind.WEBDAV -> readWebDavCoverImage(source, url)
            LibrarySourceKind.LOCAL_FOLDER -> {
                if (!isLocalDocumentWithinSource(source, url)) return null
                val input = appContext.contentResolver.openInputStream(Uri.parse(url)) ?: return null
                input.use {
                    readBoundedCatalogImageBytes(
                        input = it,
                        declaredLength = -1L,
                        maxBytes = MAX_COVER_IMAGE_RESPONSE_BYTES
                    )
                }
            }
        }
    }

    private fun readWebDavCoverImage(source: LibrarySource, url: String): ByteArray? {
        val scopedUrl = scopedLibrarySourceWebDavUrl(source, url) ?: return null
        val authorization = authorization(source.rootId)?.takeIf { isSecureWebDavRoot(source.root) }
        val first = coverWebDavClient.readRangeBlocking(
            scopedUrl,
            start = 0L,
            length = MAX_WEB_DAV_COVER_RANGE_BYTES,
            authorization = authorization,
            authorizationScopeRoot = source.root
        )
        if (first.totalLength !in 1L..MAX_COVER_IMAGE_RESPONSE_BYTES) return null
        val expectedFirstLength = minOf(first.totalLength, MAX_WEB_DAV_COVER_RANGE_BYTES.toLong()).toInt()
        if (first.start != 0L || first.bytes.size != expectedFirstLength) return null
        val output = ByteArrayOutputStream(first.totalLength.toInt())
        output.write(first.bytes)
        var offset = first.bytes.size.toLong()
        while (offset < first.totalLength) {
            val length = minOf(MAX_WEB_DAV_COVER_RANGE_BYTES.toLong(), first.totalLength - offset).toInt()
            val response = coverWebDavClient.readRangeBlocking(
                scopedUrl,
                start = offset,
                length = length,
                authorization = authorization,
                authorizationScopeRoot = source.root
            )
            if (response.start != offset || response.totalLength != first.totalLength || response.bytes.size != length) {
                throw IOException("The WebDAV cover range response was incomplete.")
            }
            output.write(response.bytes)
            offset += response.bytes.size
        }
        return output.toByteArray()
    }

    private fun extractRemoteEmbeddedCover(
        book: BookSummary,
        source: LibrarySource,
        remoteUrl: String
    ): ByteArray? {
        if (book.mediaKind == MediaKind.PDF || book.mediaKind == MediaKind.UNKNOWN) return null
        val authorization = authorization(source.rootId)?.takeIf { isSecureWebDavRoot(source.root) }
        val reader = BoundedWebDavRangeReader(
            readRange = { start, length ->
                coverWebDavClient.readRangeBlocking(
                    remoteUrl,
                    start,
                    length,
                    authorization,
                    source.root
                )
            }
        )
        return try {
            when (book.mediaKind) {
                MediaKind.EPUB -> RemoteZipCoverExtractor.extract(reader)
                MediaKind.COMIC -> when (bookCoverFormat(book)) {
                    "cbz" -> RemoteZipCoverExtractor.extract(reader)
                    "cbr", "cb7" -> RemoteComicCoverExtractor.extract(reader)
                    else -> null
                }
                MediaKind.AUDIO -> RemoteAudioCoverExtractor.extract(reader)
                MediaKind.PDF, MediaKind.UNKNOWN -> null
            }
        } finally {
            reader.close()
        }
    }

    private fun bookCoverFormat(book: BookSummary): String? = sequenceOf(book.filename, book.format)
        .filterNotNull()
        .map { value -> value.substringAfterLast('/').substringAfterLast('.').trimStart('.').lowercase() }
        .firstOrNull { it in SUPPORTED_EMBEDDED_COVER_FORMATS }

    private fun extractLocalComicArchiveCover(file: File): ByteArray? {
        val fileLength = file.length()
        if (!file.isFile || fileLength <= 1L) return null
        val reader = BoundedWebDavRangeReader(
            readRange = { start, length ->
                if (file.length() != fileLength || start < 0L || start > fileLength - length) {
                    throw IOException("The local comic archive changed during cover extraction.")
                }
                val bytes = ByteArray(length)
                java.io.RandomAccessFile(file, "r").use { randomAccess ->
                    randomAccess.seek(start)
                    randomAccess.readFully(bytes)
                }
                com.vangeaux.lagrange.provider.webdav.WebDavRangeResponse(
                    start = start,
                    endInclusive = start + length - 1L,
                    totalLength = fileLength,
                    bytes = bytes
                )
            }
        )
        return try {
            RemoteComicCoverExtractor.extract(reader)
        } finally {
            reader.close()
        }
    }

    private fun isCoverImageLocator(value: String): Boolean {
        val path = runCatching { java.net.URI(value).path }.getOrNull() ?: return false
        return path.substringAfterLast('.', "").lowercase() in COVER_IMAGE_EXTENSIONS
    }

    override suspend fun getServerUrl(): String? = persistenceServerUrl
    override suspend fun setServerUrl(serverUrl: String) = Unit
    override suspend fun clearServer() = Unit
    override suspend fun clearSession() = configuredSources().forEach { credentials.clear(it.id) }
    override suspend fun getSelectedLibraryId(): String? = null
    override suspend fun setSelectedLibraryId(libraryId: String) = Unit
    override suspend fun getSessionState(): SessionState = SessionState.Authenticated
    override suspend fun login(username: String, password: String) =
        throw UnsupportedOperationException("WebDAV credentials are configured per source.")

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
        val savedEpubPositions = readerPersistenceScopes.flatMap { scope ->
            runCatching { EpubReaderPositionStore(appContext).readAll(scope) }.getOrDefault(emptyList())
        }.distinctBy { Triple(it.bookId, it.fileId, it.publicationFingerprint) }
        buildList {
            for (source in configuredLibraries().filter { it.kind == LibrarySourceKind.WEBDAV }) {
                val records = downloadPersistenceScopes(source.id)
                    .flatMap { scope -> downloadPersistenceServerUrls.flatMap { serverUrl ->
                        persistentDownloadStore.readAll(serverUrl, scope)
                    } }
                    .filter { it.libraryId == source.id && it.status == DownloadRecordStatus.COMPLETE }
                    .sortedByDescending(DownloadRecord::downloadedAtMillis)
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
                            offlineSizeBytes = record.sizeBytes?.takeIf { it > 0L }
                                ?: localAccess.length(record.localPath).takeIf { it > 0L },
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
    override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo =
        throw UnsupportedOperationException("Ratings are not available for local libraries.")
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
        val source = configuredLibraries().firstOrNull { it.id == book.libraryId }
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
        val store = ActiveReaderStore(appContext)
        val sessions = buildList {
            for (scope in readerPersistenceScopes) {
                runCatching { store.readSession(scope) }.getOrNull()?.let(::add)
            }
        }
        val session = sessions.firstOrNull { candidate ->
            configuredLibraries().any { it.id == candidate.book.libraryId }
        } ?: return null
        return restoreActiveReaderState(session, localOnly)
    }

    override suspend fun restoreActiveReaderState(
        session: ActiveReaderSession,
        localOnly: Boolean
    ): ReaderState? {
        if (session.book.libraryId.isBlank()) return null
        if (configuredLibraries().none { it.id == session.book.libraryId }) return null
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
        val source = configuredLibraries().firstOrNull { it.id == book.libraryId }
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
        val serverUrl = persistenceServerUrl
        val fileId = book.fileId?.takeIf(String::isNotBlank) ?: book.id
        val scope = storageScopeId?.takeIf(String::isNotBlank)
            ?: this.storageScopeId(source.id)?.takeIf(String::isNotBlank)
            ?: throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
        val existing = findPersistedDownload(fileId, source.id, scope)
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
                authorization(source.rootId)?.takeIf { isSecureWebDavRoot(source.root) },
                source.root
            )
            if (!downloadedFilePassesIntegrity(book, staged)) {
                throw UserFacingException(appContext.getString(R.string.library_source_error_file_unavailable))
            }
            atomicReplaceDownloadedFile(staged, target)
            persistentDownloadStore.save(
                DownloadRecord(
                    serverUrl = serverUrl,
                    profileId = runCatching { profiles.activeId() }.getOrNull() ?: LIBRARY_SOURCE_PROFILE_ID,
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

    internal companion object {
        const val LIBRARY_SOURCE_SERVER_URL = "library-source://local"
        private const val MAX_WEB_DAV_COVER_RANGE_BYTES = 1024 * 1024
        private val COVER_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        private val SUPPORTED_EMBEDDED_COVER_FORMATS = setOf("cbz", "cbr", "cb7")
    }
}

internal fun librarySourceRepositoryForProfile(
    context: Context,
    profile: ServerProfile,
    sources: () -> List<LibrarySource> = {
        LibrarySourceStore(librarySourceApplicationContext(context)).readAll()
    }
): LibrarySourceRepository? = when (profile.providerId) {
    PROVIDER_WEBDAV -> LibrarySourceRepository(
        context,
        sources = sources,
        profileSourceId = profile.librarySourceId
            ?: profile.id.removePrefix("webdav-source-").takeIf { it != profile.id }
            ?: "missing-webdav-source-${profile.id}",
        profileServerUrl = profile.serverUrl,
        profileSourceKind = LibrarySourceKind.WEBDAV
    )
    PROVIDER_LIBRARY_SOURCE -> LibrarySourceRepository(
        context,
        sources = sources,
        profileServerUrl = profile.serverUrl,
        profileSourceKind = LibrarySourceKind.LOCAL_FOLDER
    )
    else -> null
}
