package com.vangeaux.lagrange.provider.audiobookshelf

import android.content.Context
import androidx.core.content.edit
import com.vangeaux.lagrange.*
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.File

class AudiobookshelfRepository(
    context: Context,
    httpClient: OkHttpClient = OkHttpClient()
) : BookOrbitDataSource {
    internal val appContext = context.applicationContext
    internal val httpClient = httpClient
    internal val profiles = ServerProfileStore(appContext)
    internal val authModule = AudiobookshelfAuthModuleImpl(appContext, this.httpClient)
    internal val api = AudiobookshelfApi(
        client = httpClient,
        requestHeaders = { url -> authModule.requestHeaders(url) },
        serverUrl = { getServerUrl() }
    )
    private val preferences = appContext.getSharedPreferences("audiobookshelf_reader", Context.MODE_PRIVATE)
    @Volatile
    private var libraryCoverAspectRatios: Map<String, CoverAspectRatio> = emptyMap()

    override suspend fun getServerUrl(): String? = profiles.active()
        ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
        ?.serverUrl

    override suspend fun setServerUrl(serverUrl: String) {
        val normalized = normalizeServerUrl(serverUrl)
            ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        libraryCoverAspectRatios = emptyMap()
        val matching = profiles.readAll().firstOrNull {
            it.providerId == PROVIDER_AUDIOBOOKSHELF && serverUrlsMatch(it.serverUrl, normalized)
        }
        val profile = matching?.copy(
            serverUrl = normalized,
            providerId = PROVIDER_AUDIOBOOKSHELF,
            displayName = "Audiobookshelf"
        ) ?: ServerProfile(
            id = serverProfileId(normalized),
            serverUrl = normalized,
            providerId = PROVIDER_AUDIOBOOKSHELF,
            displayName = "Audiobookshelf"
        )
        profiles.upsert(profile)
    }

    override suspend fun clearServer() {
        libraryCoverAspectRatios = emptyMap()
        val active = profiles.active()?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF } ?: return
        authModule.clearSession()
        clearActiveReader()
        profiles.remove(active.id)
    }

    override suspend fun clearSession() {
        libraryCoverAspectRatios = emptyMap()
        authModule.clearSession()
    }

    override suspend fun getSelectedLibraryId(): String? = profiles.active()
        ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
        ?.selectedLibraryId

    override suspend fun setSelectedLibraryId(libraryId: String) {
        profiles.active()?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?.let { profiles.updateSelectedLibrary(it.id, libraryId) }
    }

    override suspend fun getSessionState() = authModule.getSessionState()
    override suspend fun login(username: String, password: String) = authModule.login(username, password)
    override suspend fun canReachServer(serverUrl: String) = authModule.canReachServer(serverUrl)
    override suspend fun checkServer(serverUrl: String) = authModule.checkServer(serverUrl)

    override suspend fun loadLibraries(): List<LibrarySummary> {
        val libraries = api.libraries().filterNot { it.mediaType.equals("podcast", ignoreCase = true) }
        libraryCoverAspectRatios = libraries.associate { it.id to it.coverAspectRatio }
        return libraries.map(AudiobookshelfLibrary::toLibrarySummary)
    }

    private fun mapBookSummary(libraryId: String, row: JSONObject, baseUrl: String): BookSummary? =
        audiobookshelfBookSummary(
            libraryId = libraryId,
            row = row,
            baseUrl = baseUrl,
            coverAspectRatio = libraryCoverAspectRatios[libraryId] ?: CoverAspectRatio.PORTRAIT
        )

    override suspend fun loadHomeShelves(): HomeShelfData {
        val serverUrl = getServerUrl() ?: throw AuthenticationRequiredException()
        val books = audiobookshelfInProgressBookSummaries(
            rows = api.itemsInProgress(),
            baseUrl = serverUrl,
            coverAspectRatios = libraryCoverAspectRatios
        )
        return HomeShelfData(
            booksBySection = mapOf(HomeSection.CURRENTLY_READING to books),
            isAggregatedAcrossLibraries = true
        )
    }

    override suspend fun loadBooks(libraryId: String): List<BookSummary> {
        val first = api.items(libraryId, page = 0)
        val pages = mutableListOf(first)
        val limit = first.limit.takeIf { it > 0 } ?: 40
        var page = first.page + 1
        while (pages.sumOf { it.items.size } < first.total && page < 10000) {
            pages += api.items(libraryId, page = page, pageSize = limit)
            page++
        }
        val baseUrl = getServerUrl() ?: throw AuthenticationRequiredException()
        return pages.flatMap { it.items }.mapNotNull { mapBookSummary(libraryId, it, baseUrl) }
    }

    override suspend fun loadBooksPage(libraryId: String, page: Int): LibraryBooksPage =
        loadBooksPage(libraryId, page, BookBrowseFilter())

    override suspend fun loadBooksPage(libraryId: String, page: Int, filter: BookBrowseFilter): LibraryBooksPage {
        require(page >= 0)
        if (filter.isActive) throw UserFacingException("Audiobookshelf does not support these catalog filters yet.")
        val serverUrl = getServerUrl() ?: throw AuthenticationRequiredException()
        val response = api.items(libraryId, page)
        val items = response.items.mapNotNull { mapBookSummary(libraryId, it, serverUrl) }
        val total = response.total.takeIf { it > 0 || response.items.isEmpty() }
        return LibraryBooksPage(
            items = items,
            total = total,
            page = response.page,
            size = response.limit,
            isComplete = total != null && (response.page + 1) * response.limit >= total
        )
    }

    override suspend fun loadRecentBooksPage(libraryId: String, section: HomeSection, page: Int): LibraryBooksPage {
        if (section != HomeSection.RECENTLY_ADDED_BOOKS) return LibraryBooksPage(page = page)
        val serverUrl = getServerUrl() ?: throw AuthenticationRequiredException()
        val response = api.items(libraryId, page, sort = "addedAt", descending = true)
        val items = response.items.mapNotNull { mapBookSummary(libraryId, it, serverUrl) }
        return LibraryBooksPage(
            items = items,
            total = response.total.takeIf { it > 0 || response.items.isEmpty() },
            page = response.page,
            size = response.limit,
            isComplete = (response.page + 1) * response.limit >= response.total
        )
    }

    override suspend fun refreshLibraryCatalog(libraryId: String, firstPage: LibraryBooksPage?): LibraryBooksPage {
        val head = firstPage ?: loadBooksPage(libraryId, 0)
        val total = head.total ?: return head.copy(isComplete = false)
        val size = head.size?.takeIf { it > 0 } ?: 40
        val result = head.items.toMutableList()
        var page = (head.page ?: 0) + 1
        while (result.size < total && page < 10000) {
            result += loadBooksPage(libraryId, page).items
            page++
        }
        return head.copy(items = result.distinctBy { it.id }, isComplete = result.size >= total)
    }

    override suspend fun searchBooks(query: String): List<BookSummary> =
        throw UnsupportedOperationException("Audiobookshelf search is not implemented in this integration.")

    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? = null

    suspend fun loadSeriesDetail(seriesId: String, libraryId: String? = null): SeriesDetailInfo? {
        val resolvedLibraryId = libraryId?.takeIf(String::isNotBlank)
            ?: getSelectedLibraryId()
            ?: return null
        val baseUrl = getServerUrl() ?: throw AuthenticationRequiredException()
        val series = api.seriesDetail(resolvedLibraryId, seriesId)
        val progress = series.optJSONObject("progress")
        val finishedIds = progress?.optJSONArray("libraryItemIdsFinished")
            ?.let { ids -> (0 until ids.length()).mapNotNull { ids.optString(it).takeIf(String::isNotBlank) }.toSet() }
            .orEmpty()
        val firstPage = api.seriesItems(resolvedLibraryId, seriesId, page = 0)
        val rows = firstPage.items.toMutableList()
        val pageSize = firstPage.limit.takeIf { it > 0 } ?: 40
        var page = firstPage.page + 1
        while (rows.size < firstPage.total && page < 10000) {
            val next = api.seriesItems(resolvedLibraryId, seriesId, page = page, pageSize = pageSize)
            if (next.items.isEmpty()) break
            rows += next.items
            page++
        }
        val name = audiobookshelfSeriesName(series)
        val books = rows.mapNotNull { mapBookSummary(resolvedLibraryId, it, baseUrl) }
            .map { book ->
                val isRead = book.id in finishedIds
                book.copy(
                    seriesId = book.seriesId ?: seriesId,
                    seriesName = book.seriesName ?: name,
                    isRead = isRead,
                    readStatus = if (isRead) BookReadStatus.READ else BookReadStatus.UNREAD
                )
            }
        return SeriesDetailInfo(
            id = series.optString("id").takeIf(String::isNotBlank) ?: seriesId,
            name = name,
            bookCount = firstPage.total,
            readCount = books.count(BookSummary::isRead),
            books = books
        )
    }

    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? {
        val baseUrl = getServerUrl() ?: throw AuthenticationRequiredException()
        return audiobookshelfDetailInfo(book.libraryId, api.item(book.id), baseUrl)
            .withAudiobookshelfSelectedFile(book)
    }

    override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = null

    override suspend fun loadReaderProgress(book: BookSummary, availableFiles: List<BookFileOption>): BookSummary {
        val progress = api.progress(book.id) ?: return book.copy(
            progressPercent = null,
            progressPositionMs = null,
            serverProgressPercent = null,
            isRead = false,
            readStatus = BookReadStatus.UNREAD
        )
        val percent = progress.progress?.let { (it * 100.0).toFloat().coerceIn(0f, 100f) }
        val positionMs = ((progress.currentTimeSeconds ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)
        return book.copy(
            progressPercent = percent,
            progressPositionMs = positionMs,
            serverProgressPercent = percent,
            isRead = progress.isFinished,
            readStatus = if (progress.isFinished) BookReadStatus.READ else BookReadStatus.UNREAD,
            lastReadAtMillis = progress.lastUpdateMillis
        )
    }

    override suspend fun loadBookCover(book: BookSummary): ByteArray? = api.coverBytes(book.id)
    override suspend fun loadCatalogImage(url: String): ByteArray? = api.imageBytes(url)

    override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState =
        buildReaderState(book, localOnly, serverProgressFetched = false)

    override suspend fun buildReaderState(
        book: BookSummary,
        localOnly: Boolean,
        serverProgressFetched: Boolean
    ): ReaderState {
        val detail = if (localOnly) {
            null
        } else {
            loadBookDetail(book) ?: throw UserFacingException("Audiobookshelf could not load this item's details.")
        }
        val resolved = detail?.book ?: book
        when (resolved.mediaKind) {
            MediaKind.AUDIO -> {
                if (localOnly) {
                    throw UserFacingException("Audiobookshelf offline playback is not available in this integration.")
                }
                val currentDetail = requireNotNull(detail)
                val updated = if (serverProgressFetched) {
                    resolved
                } else {
                    loadReaderProgress(resolved, currentDetail.availableFiles)
                }
                val audioFiles = AudiobookTimeline.selectedPlaybackAudioFiles(
                    currentDetail.availableFiles,
                    resolved.fileId
                )
                return ReaderState(
                    book = updated,
                    streamUrl = resolved.streamUrl ?: audioFiles.firstOrNull()?.book?.streamUrl,
                    audioFiles = audioFiles,
                    audioTotalDurationMs = currentDetail.durationSeconds?.times(1000L),
                    lastKnownPosition = updated.progressPositionMs ?: 0L,
                    progressPercent = updated.progressPercent,
                    serverProgressAuthoritative = true
                )
            }
            MediaKind.EPUB, MediaKind.PDF -> {
                val file = resolved.localPath?.let(::File)
                    ?.takeIf { it.isFile && it.length() > 0L }
                val remotePublicationUrl = if (!localOnly && resolved.mediaKind == MediaKind.EPUB) {
                    resolved.downloadUrl?.takeIf(String::isNotBlank)
                } else {
                    null
                }
                if (file == null && remotePublicationUrl == null) {
                    throw UserFacingException(
                        "Download this Audiobookshelf ebook or PDF before opening it."
                    )
                }
                val updated = if (localOnly || serverProgressFetched) {
                    resolved
                } else {
                    loadReaderProgress(resolved, detail?.availableFiles.orEmpty())
                }
                return ReaderState(
                    book = updated.copy(localPath = file?.absolutePath),
                    localFile = file,
                    remotePublicationUrl = remotePublicationUrl,
                    lastKnownPosition = updated.progressPositionMs ?: 0L,
                    pageIndex = updated.serverProgressPageIndex ?: updated.progressPageIndex ?: 0,
                    readerPageIndex = updated.readerPageIndex ?: 0,
                    progressPercent = updated.progressPercent,
                    serverProgressAuthoritative = !localOnly &&
                        (updated.serverProgressPercent != null || updated.serverProgressPageIndex != null),
                    initialLocatorJson = updated.readerLocatorJson
                )
            }
            else -> throw UserFacingException(
                "Audiobookshelf cannot open this file format."
            )
        }
    }

    override suspend fun saveActiveReader(book: BookSummary, launchMode: ReaderLaunchMode) {
        val prefix = activeReaderPrefix()
        preferences.edit {
            putString("${prefix}book", book.id)
            putString("${prefix}library", book.libraryId)
            putString("${prefix}title", book.title)
            putString("${prefix}fileId", book.fileId)
            putString("${prefix}filename", book.filename)
            putString("${prefix}format", book.format)
            putString("${prefix}mediaKind", book.mediaKind.name)
            putString("${prefix}coverAspectRatio", book.coverAspectRatio.wireValue)
            putString("${prefix}localPath", book.localPath)
        }
    }

    override suspend fun clearActiveReader() {
        val prefix = activeReaderPrefix()
        preferences.edit {
            remove("${prefix}book")
            remove("${prefix}library")
            remove("${prefix}title")
            remove("${prefix}fileId")
            remove("${prefix}filename")
            remove("${prefix}format")
            remove("${prefix}mediaKind")
            remove("${prefix}coverAspectRatio")
            remove("${prefix}localPath")
        }
    }

    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? {
        val prefix = activeReaderPrefix()
        val id = preferences.getString("${prefix}book", null) ?: return null
        val library = preferences.getString("${prefix}library", null) ?: return null
        val baseUrl = getServerUrl() ?: return null
        val title = preferences.getString("${prefix}title", id)
        val row = JSONObject().put("id", id).put("mediaType", "book")
            .put("media", JSONObject().put("metadata", JSONObject().put("title", title)))
        val selectedMediaKind = preferences.getString("${prefix}mediaKind", null)
            ?.let { value -> runCatching { MediaKind.valueOf(value) }.getOrNull() }
            ?: MediaKind.UNKNOWN
        val book = mapBookSummary(library, row, baseUrl)?.copy(
            fileId = preferences.getString("${prefix}fileId", null),
            filename = preferences.getString("${prefix}filename", null),
            format = preferences.getString("${prefix}format", null),
            mediaKind = selectedMediaKind,
            coverAspectRatio = CoverAspectRatio.fromWireValue(
                preferences.getString("${prefix}coverAspectRatio", null)
            ),
            localPath = preferences.getString("${prefix}localPath", null)
        ) ?: return null
        return buildReaderState(book, localOnly)
    }

    override suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String?,
        onProgress: (Float?) -> Unit
    ): DownloadedBookFile = throw UnsupportedOperationException("Audiobookshelf downloads are not wired to durable storage yet.")

    override suspend fun deleteLocalCopy(book: BookSummary): Unit =
        throw UnsupportedOperationException("Audiobookshelf downloads are not wired to durable storage yet.")

    override suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) {
        val percent = progressPercent?.coerceIn(0f, 100f)?.div(100f)
        val body = JSONObject()
            .put("progress", percent ?: JSONObject.NULL)
            .put("isFinished", (progressPercent ?: 0f) >= 99.5f)
            .put("lastUpdate", System.currentTimeMillis())
        when (book.mediaKind) {
            MediaKind.AUDIO -> {
                val duration = loadBookDetail(book)?.durationSeconds?.toDouble()
                body.put("currentTime", position.coerceAtLeast(0L) / 1000.0)
                duration?.let { body.put("duration", it) }
            }
            MediaKind.EPUB, MediaKind.PDF -> {
                val locator = book.readerLocatorJson ?: throw UserFacingException("Audiobookshelf requires an ebook locator to sync reading progress.")
                body.put("ebookLocation", locator)
                percent?.let { body.put("ebookProgress", it) }
            }
            else -> throw UserFacingException("Audiobookshelf progress sync is unavailable for this media type.")
        }
        api.saveProgress(book.id, body)
    }

    override suspend fun pendingProgressCount(): Int = 0
    override suspend fun syncPendingProgress(): SyncAttemptResult = SyncAttemptResult.Unsupported

    override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) {
        when (status) {
            BookReadStatus.READ -> markBookAsRead(book)
            BookReadStatus.UNREAD -> resetBookReadingState(book)
            else -> throw UserFacingException("Audiobookshelf supports only read and unread status for books.")
        }
    }

    override suspend fun markBookAsRead(book: BookSummary) {
        val detail = loadBookDetail(book) ?: throw UserFacingException("Audiobookshelf could not load this item's details.")
        val duration = detail.durationSeconds?.toDouble() ?: 0.0
        api.saveProgress(book.id, JSONObject().put("duration", duration).put("currentTime", duration)
            .put("progress", 1.0).put("isFinished", true).put("lastUpdate", System.currentTimeMillis()))
    }

    override suspend fun resetBookReadingState(book: BookSummary) {
        api.progress(book.id)?.id?.let { api.deleteProgress(it) }
    }

    private fun activeReaderPrefix(): String =
        "${profiles.activeId().orEmpty()}_"
}
