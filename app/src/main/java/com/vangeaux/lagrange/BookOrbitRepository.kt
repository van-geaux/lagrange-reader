package com.vangeaux.lagrange

import android.net.Uri
import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import android.webkit.CookieManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import com.vangeaux.lagrange.core.ActiveReaderSession
import com.vangeaux.lagrange.core.ComicReaderSourcePreferenceModule
import com.vangeaux.lagrange.provider.bookorbit.BookOrbitAuthenticatedJsonRequestExecutor
import com.vangeaux.lagrange.provider.bookorbit.BookOrbitCawpileSupport
import com.vangeaux.lagrange.provider.bookorbit.BookOrbitStatisticsModule
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystemException
import java.nio.file.NoSuchFileException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.DecimalFormat
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.TimeUnit
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong
import javax.net.ssl.SSLException
import com.vangeaux.lagrange.provider.bookorbit.BookOrbitModuleSet

private val Context.dataStore by preferencesDataStore(name = "lagrange_prefs")
private const val LIBRARY_PAGE_SIZE = 100
private const val LIBRARY_MAX_CONCURRENT_PAGE_REQUESTS = 4
private const val LIBRARY_PARALLEL_PAGE_THRESHOLD = 4
private const val COMPLETED_PROGRESS_PERCENT = 99.5f
internal const val MAX_COVER_IMAGE_RESPONSE_BYTES = 16L * 1024L * 1024L
internal const val MAX_COMIC_PAGE_IMAGE_RESPONSE_BYTES = 64L * 1024L * 1024L
private const val MAX_IN_MEMORY_COVER_CACHE_BYTES = 32L * 1024L * 1024L
private const val CATALOG_IMAGE_REQUEST_LOCK_COUNT = 64
private val progressSyncMutex = Mutex()
private val readingSessionSyncMutex = Mutex()
private val annotationSyncMutex = Mutex()

internal data class BookReadingActivity(
    val fileId: String,
    val lastReadAtMillis: Long?,
    val progressPercent: Float?
)

internal fun loadBookReadingActivity(
    bookId: String,
    request: (String) -> String
): BookReadingActivity? = BookOrbitPayloadParser.parseLatestReadingActivity(
    request("/api/v1/books/$bookId/progress")
)

internal fun loadBookReadingActivity(
    bookId: String,
    audioFileIds: List<String>,
    request: (String) -> String
): BookReadingActivity? {
    val fileActivity = loadBookReadingActivity(bookId, request)
    if (audioFileIds.isEmpty()) return fileActivity
    val audioActivity = try {
        val playbackPayload = request("/api/v1/audiobooks/$bookId/playback-state")
        if (playbackPayload.trim() == "null") {
            null
        } else {
            BookOrbitPayloadParser.parseAudiobookReadingActivity(
                playbackPayload = playbackPayload,
                manifestPayload = request("/api/v1/audiobooks/$bookId/manifest"),
                audioFileIds = audioFileIds
            )
        }
    } catch (error: HttpRequestException) {
        if (error.code == 404) null else throw error
    }
    return combineBookReadingActivities(fileActivity, audioActivity)
}

internal fun combineBookReadingActivities(
    fileActivity: BookReadingActivity?,
    audioActivity: BookReadingActivity?
): BookReadingActivity? = when {
    audioActivity == null -> fileActivity
    fileActivity == null -> audioActivity
    audioActivity.fileId == fileActivity.fileId -> audioActivity.copy(
        lastReadAtMillis = listOfNotNull(
            fileActivity.lastReadAtMillis,
            audioActivity.lastReadAtMillis
        ).maxOrNull()
    )
    else -> {
        val fileTimestamp = fileActivity.lastReadAtMillis
        val audioTimestamp = audioActivity.lastReadAtMillis
        when {
            fileTimestamp == null || audioTimestamp == null -> null
            audioTimestamp > fileTimestamp -> audioActivity
            fileTimestamp > audioTimestamp -> fileActivity
            else -> null
        }
    }
}

internal fun loadBookLastReadAt(bookId: String, request: (String) -> String): Long? =
    loadBookReadingActivity(bookId, request)?.lastReadAtMillis

private suspend fun loadBookReadingActivitySuspending(
    bookId: String,
    audioFileIds: List<String>,
    request: suspend (String) -> String
): BookReadingActivity? {
    val fileActivity = BookOrbitPayloadParser.parseLatestReadingActivity(
        request("/api/v1/books/$bookId/progress")
    )
    if (audioFileIds.isEmpty()) return fileActivity
    val playbackPayload = try {
        request("/api/v1/audiobooks/$bookId/playback-state")
    } catch (error: CancellationException) {
        throw error
    } catch (error: AuthenticationRequiredException) {
        throw error
    } catch (error: HttpRequestException) {
        if (error.code == 404) return fileActivity else throw error
    } catch (_: Exception) {
        return fileActivity
    }
    if (playbackPayload.trim() == "null") return fileActivity
    val audioActivity = try {
        BookOrbitPayloadParser.parseAudiobookReadingActivity(
            playbackPayload = playbackPayload,
            manifestPayload = request("/api/v1/audiobooks/$bookId/manifest"),
            audioFileIds = audioFileIds
        )
    } catch (error: CancellationException) {
        throw error
    } catch (error: AuthenticationRequiredException) {
        throw error
    } catch (_: Exception) {
        null
    }
    return combineBookReadingActivities(fileActivity, audioActivity)
}

private object CatalogImageCoordinator {
    val generation = AtomicLong(0L)
    val sessionMutationMutex = Mutex()
    val cacheMutationMutex = Mutex()
    val requestLocks = Array(CATALOG_IMAGE_REQUEST_LOCK_COUNT) { Mutex() }
    val memoryCache = LinkedHashMap<String, ByteArray>(32, 0.75f, true)
    var memoryCacheBytes = 0L
    /**
     * Profile whose interactive (server page) sign-in has started and not authenticated yet. The
     * previous account's token or cookies may still be present, so no cover request for that profile
     * may create or use a cache scope until the new account is known.
     */
    @Volatile
    var interactiveSignInProfileKey: String? = null
}

internal class CatalogImageRequestScope(
    val serverUrl: String,
    val profileId: String?,
    internal val accessToken: String?,
    internal val cookie: String?,
    val generation: Long,
    /** Stable for one signed-in account on this profile; see [CatalogImageAccountScopeStore]. */
    val accountScope: String = catalogImageAnonymousAccountScope
) {
    internal val authorization: String? = accessToken
        ?.takeIf(String::isNotBlank)
        ?.let { "Bearer $it" }

    /** The credentials in use. Changes on every token refresh; guards 401 retries. */
    val credentialScopeId: String = catalogImageCredentialScopeId(
        serverUrl = serverUrl,
        profileId = profileId,
        authorization = authorization,
        cookie = cookie
    )

    /**
     * Disk/memory cover-cache scope. Keyed by the signed-in account, not its token, so covers cached
     * before a token refresh stay usable (notably offline); different accounts never share it.
     */
    val cacheScopeId: String = catalogImageAccountCacheScopeId(
        serverUrl = serverUrl,
        profileId = profileId,
        accountScope = accountScope
    )

    fun sameLogicalSession(other: CatalogImageRequestScope): Boolean =
        generation == other.generation &&
            serverUrl == other.serverUrl &&
            profileId == other.profileId

    fun sameCredentialScope(other: CatalogImageRequestScope): Boolean =
        sameLogicalSession(other) && credentialScopeId == other.credentialScopeId
}

/** Browser state for offline use when only downloaded books are available. */
internal fun offlineDownloadsBrowserState(serverUrl: String, books: List<BookSummary>): BrowserState? =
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

internal const val catalogImageAnonymousAccountScope = "anonymous"

internal fun catalogImageAccountCacheScopeId(
    serverUrl: String,
    profileId: String?,
    accountScope: String
): String = sha256Hex(listOf("account-cache", serverUrl, profileId.orEmpty(), accountScope).joinToString("\u0000"))

/** Account scope for a password sign-in: the same user keeps its covers across sign-ins. */
internal fun catalogImageUserAccountScope(serverUrl: String, username: String): String =
    "user:" + sha256Hex(serverUrl.trim().trimEnd('/') + "\u0000" + username.trim().lowercase())

private fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

/**
 * Per-profile identity of the signed-in account for cover caching. Set at sign-in, kept across token
 * refreshes, profile switches and session restores, removed at sign-out. A missing value is created
 * on first authenticated use (sessions from before this store existed, or WebView cookie sign-ins).
 */
internal class CatalogImageAccountScopeStore(context: Context) {
    private val preferences = context.getSharedPreferences("catalog_image_account_scopes", Context.MODE_PRIVATE)

    fun read(profileKey: String): String? = preferences.getString(profileKey, null)

    fun write(profileKey: String, accountScope: String) {
        preferences.edit().putString(profileKey, accountScope).apply()
    }

    fun resolve(profileKey: String, hasCredentials: Boolean): String =
        read(profileKey) ?: if (hasCredentials) {
            ("session:" + java.util.UUID.randomUUID()).also { write(profileKey, it) }
        } else {
            catalogImageAnonymousAccountScope
        }

    fun clear(profileKey: String) {
        preferences.edit().remove(profileKey).apply()
    }
}

internal fun catalogImageCredentialScopeId(
    serverUrl: String,
    profileId: String?,
    authorization: String?,
    cookie: String?
): String {
    val value = listOf(serverUrl, profileId.orEmpty(), authorization.orEmpty(), cookie.orEmpty())
        .joinToString("\u0000")
    return MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}

internal fun scopedCoverCacheIdentity(
    scopeId: String,
    bookId: String,
    coverIdentity: String
): String = "$scopeId\u0000$bookId\u0000$coverIdentity"

private class StaleCatalogImageRequestException : IOException(
    "The catalog image request belongs to an inactive account session."
)

private data class CatalogImageResponse(
    val bytes: ByteArray,
    val scope: CatalogImageRequestScope
)

private data class ScopedCoverLoad(
    val bytes: ByteArray,
    val loadedFromNetwork: Boolean
)

internal fun catalogImageResponseMayPersistCookies(
    scope: CatalogImageRequestScope?,
    currentGeneration: Long,
    trustLatch: CredentialTrustLatch
): Boolean = scope != null &&
    scope.generation == currentGeneration &&
    trustLatch.credentialsRemainAllowed

internal const val LAGRANGE_GITHUB_RELEASES_API_URL =
    "https://api.github.com/repos/van-geaux/lagrange-reader/releases/latest"

private const val LAGRANGE_GITHUB_RELEASES_PAGE_URL =
    "https://github.com/van-geaux/lagrange-reader/releases/tag/"

data class ReleaseUpdate(
    val versionName: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String? = null,
    val apkFileName: String? = null
)

internal fun parseGitHubReleaseUpdate(
    payload: String,
    currentVersion: String
): ReleaseUpdate? {
    val release = runCatching { JSONObject(payload) }.getOrNull() ?: return null
    val tagName = release.optString("tag_name").trim().takeIf { it.isNotBlank() }
        ?: return null
    val remoteVersion = releaseVersionParts(tagName) ?: return null
    val localVersion = releaseVersionParts(currentVersion) ?: return null
    if (remoteVersion <= localVersion) return null

    val htmlUrl = release.optString("html_url").trim()
        .takeIf { it.startsWith("https://") || it.startsWith("http://") }
        ?: LAGRANGE_GITHUB_RELEASES_PAGE_URL + tagName
    val apkAsset = release.optJSONArray("assets")?.let { assets ->
        val expectedName = "Lagrange-${remoteVersion.toDisplayString()}.apk"
        (0 until assets.length()).asSequence()
            .mapNotNull(assets::optJSONObject)
            .firstOrNull { asset ->
                asset.optString("name") == expectedName &&
                    asset.optString("browser_download_url").let { url ->
                        runCatching { url.toHttpUrlOrNull() }.getOrNull()?.let { parsed ->
                            parsed.isHttps && parsed.host == "github.com" &&
                                parsed.encodedPathSegments.contains("releases") &&
                                parsed.encodedPathSegments.contains("download")
                        } == true
                    }
            }
    }
    return ReleaseUpdate(
        versionName = remoteVersion.toDisplayString(),
        tagName = tagName,
        title = release.optString("name").trim().ifBlank { "Lagrange " + remoteVersion.toDisplayString() },
        notes = release.optString("body").trim().take(8_000),
        htmlUrl = htmlUrl,
        apkDownloadUrl = apkAsset?.optString("browser_download_url"),
        apkFileName = apkAsset?.optString("name")
    )
}

internal fun isNewerReleaseVersion(currentVersion: String, candidateTag: String): Boolean {
    val current = releaseVersionParts(currentVersion) ?: return false
    val candidate = releaseVersionParts(candidateTag) ?: return false
    return candidate > current
}

private fun releaseVersionParts(value: String): ReleaseVersion? {
    val match = Regex("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)$").matchEntire(value.trim())
        ?: return null
    return ReleaseVersion(
        major = match.groupValues[1].toIntOrNull() ?: return null,
        minor = match.groupValues[2].toIntOrNull() ?: return null,
        patch = match.groupValues[3].toIntOrNull() ?: return null
    )
}

private data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int =
        compareValuesBy(this, other, ReleaseVersion::major, ReleaseVersion::minor, ReleaseVersion::patch)

    fun toDisplayString(): String = "$major.$minor.$patch"
}

internal class GitHubReleaseChecker(
    private val client: OkHttpClient = OkHttpClient()
) {
    suspend fun check(currentVersion: String): ReleaseUpdate? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LAGRANGE_GITHUB_RELEASES_API_URL)
                .get()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    null
                } else {
                    parseGitHubReleaseUpdate(
                        payload = response.body?.string().orEmpty(),
                        currentVersion = currentVersion
                    )
                }
            }
        }.getOrNull()
    }
}

private enum class ProgressPostResult {
    ACCEPTED,
    ALREADY_SYNCED,
    INVALID,
    DEFERRED
}

private enum class ReadingSessionPostResult {
    ACCEPTED,
    INVALID,
    DEFERRED
}

private enum class AnnotationMutationPostResult {
    ACCEPTED,
    INVALID,
    DEFERRED
}

internal fun extractAccessToken(payload: String): String? {
    val root = runCatching { JSONObject(payload) }.getOrNull() ?: return null

    fun tokenFrom(obj: JSONObject?): String? {
        obj ?: return null
        return listOf("accessToken", "access_token", "token")
            .firstNotNullOfOrNull { key ->
                when (val value = obj.opt(key)) {
                    is JSONObject -> value.optString("token").takeIf { it.isNotBlank() }
                        ?: value.optString("value").takeIf { it.isNotBlank() }
                        ?: value.optString("accessToken").takeIf { it.isNotBlank() }
                    else -> obj.optString(key).takeIf { it.isNotBlank() }
                }
            }
    }

    return tokenFrom(root)
        ?: tokenFrom(root.optJSONObject("data"))
        ?: tokenFrom(root.optJSONObject("result"))
}

interface BookOrbitDataSource {
    val supportsLocalReadingActivity: Boolean get() = false
    /** An interactive sign-in (server sign-in page) is starting; its account is not known yet. */
    suspend fun beginInteractiveSignIn() {}
    /** The interactive sign-in started by [beginInteractiveSignIn] has authenticated. */
    suspend fun completeInteractiveSignIn() {}
    /** The interactive sign-in was closed without signing in. */
    suspend fun cancelInteractiveSignIn() {}
    /**
     * Another account has signed in on the active profile while server loss-friendly mode kept
     * the previous account's local state. Drops what sign-out would have cleared for that account
     * (unsynced queues, cached library snapshots) and keeps the new session and its binding.
     */
    suspend fun discardPreviousAccountState() {}
    suspend fun getServerUrl(): String?
    suspend fun setServerUrl(serverUrl: String)
    suspend fun clearServer()
    suspend fun clearSession()
    suspend fun getSelectedLibraryId(): String?
    suspend fun setSelectedLibraryId(libraryId: String)
    suspend fun getSessionState(): SessionState
    suspend fun login(username: String, password: String)
    suspend fun loadOidcProviders(): List<BookOrbitOidcProvider> = emptyList()
    suspend fun requestOidcState(providerSlug: String): BookOrbitOidcState {
        throw BookOrbitOidcException("SSO is not available on this server.")
    }
    suspend fun exchangeOidcCallback(
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ) {
        throw BookOrbitOidcException("SSO is not available on this server.")
    }
    suspend fun loadLibraries(): List<LibrarySummary>
    suspend fun loadBooks(libraryId: String): List<BookSummary>
    suspend fun loadBooksPage(libraryId: String, page: Int): LibraryBooksPage {
        if (page != 0) return LibraryBooksPage(page = page)
        val books = loadBooks(libraryId)
        return LibraryBooksPage(items = books, total = books.size, page = 0, size = books.size)
    }
    suspend fun loadBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter
    ): LibraryBooksPage = loadBooksPage(libraryId, page)
    suspend fun loadRecentBooksPage(
        libraryId: String,
        section: HomeSection,
        page: Int
    ): LibraryBooksPage = loadBooksPage(libraryId, page, section.recentBooksFilter())
    suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? = null
    suspend fun refreshLibraryCatalog(
        libraryId: String,
        firstPage: LibraryBooksPage? = null
    ): LibraryBooksPage = (firstPage ?: loadBooksPage(libraryId, 0)).copy(isComplete = true)
    suspend fun loadCachedHomeBooks(): List<BookSummary> = emptyList()
    suspend fun loadHomeShelfPreferences(): HomeShelfPreferences = HomeShelfPreferences()
    suspend fun loadHomeShelves(): HomeShelfData = HomeShelfData()
    suspend fun loadReadingActivity(serverUrl: String): Map<ReadingActivityKey, Long> = emptyMap()
    suspend fun loadReadingActivityValues(serverUrl: String): Map<ReadingActivityKey, ReadingActivityValue> =
        loadReadingActivity(serverUrl).mapValues { ReadingActivityValue(it.value) }
    suspend fun recordReadingActivity(serverUrl: String, key: ReadingActivityKey, timestamp: Long) = Unit
    suspend fun recordRemoteReadingActivity(
        serverUrl: String,
        key: ReadingActivityKey,
        expectedTimestamp: Long,
        timestamp: Long
    ): ReadingActivityValue? = throw UnsupportedOperationException("Remote reading activity is not supported.")
    suspend fun removeReadingActivity(serverUrl: String, key: ReadingActivityKey) = Unit
    suspend fun loadReadingShelfOrder(serverUrl: String): List<ReadingActivityKey> = emptyList()
    suspend fun saveReadingShelfOrder(serverUrl: String, order: List<ReadingActivityKey>) = Unit
    suspend fun loadLocalBooks(): List<BookSummary> = emptyList()
    suspend fun loadSeriesCatalog(query: String? = null, page: Int = 0): SeriesCatalogPage = SeriesCatalogPage()
    suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int = 0): SeriesCatalogPage =
        loadSeriesCatalog(filter.query, page)
    suspend fun loadSmartScopes(): List<SmartScope> = emptyList()
    suspend fun loadSmartScopeBooksPage(scopeId: Long, page: Int): LibraryBooksPage =
        LibraryBooksPage(page = page)
    suspend fun loadCollections(): List<BookCollection> = emptyList()
    suspend fun loadCollectionBooksPage(collectionId: String, page: Int): LibraryBooksPage =
        LibraryBooksPage(page = page)
    suspend fun loadAuthorsCatalog(query: String? = null, page: Int = 0): AuthorCatalogPage = AuthorCatalogPage()
    suspend fun loadAuthorBooks(authorId: String, page: Int = 0): AuthorBooksPage? = null
    suspend fun loadAnnotations(
        filter: AnnotationsFilter,
        page: Int = 1,
        pageSize: Int = ANNOTATIONS_PAGE_SIZE
    ): BookAnnotationsPage = BookAnnotationsPage()
    suspend fun loadAchievements(): AchievementCatalogue = AchievementCatalogue(
        status = AchievementCatalogueStatus.UNSUPPORTED
    )
    suspend fun loadUserStatistics(): UserStatistics = UserStatistics(status = UserStatisticsStatus.UNSUPPORTED)
    suspend fun loadBookReadingSessions(
        bookId: String,
        page: Int = 1,
        pageSize: Int = 20
    ): BookReadingSessionsResult = BookReadingSessionsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
    suspend fun loadBookReadingAttempts(
        bookId: String,
        page: Int = 1,
        pageSize: Int = 20
    ): ReadingAttemptsResult = ReadingAttemptsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
    suspend fun searchBooks(query: String): List<BookSummary> = emptyList()
    suspend fun loadBookCover(book: BookSummary): ByteArray? = null
    suspend fun loadCatalogImage(url: String): ByteArray? = null
    suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? = null
    suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = null
    suspend fun loadReaderProgress(
        book: BookSummary,
        availableFiles: List<BookFileOption> = emptyList()
    ): BookSummary = book
    suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) = Unit
    suspend fun setBookUserRating(
        book: BookSummary,
        rating: Double?
    ): BookDetailInfo = BookDetailInfo(book, userRating = rating)
    suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo? = null
    suspend fun loadCachedBrowserState(libraryId: String? = null): BrowserState?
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
    suspend fun prepareEpubImageLibrarySource(
        book: BookSummary,
        allowRemoteCache: Boolean
    ): EpubImageLibrarySourceResult = EpubImageLibrarySourceResult.Unavailable(
        "The selected EPUB is not available locally."
    )
    suspend fun saveActiveReader(
        book: BookSummary,
        launchMode: ReaderLaunchMode = ReaderLaunchMode.NORMAL
    )
    suspend fun clearActiveReader()
    suspend fun restoreActiveReaderState(localOnly: Boolean = false): ReaderState?
    suspend fun restoreActiveReaderState(session: com.vangeaux.lagrange.core.ActiveReaderSession, localOnly: Boolean = false): ReaderState? =
        restoreActiveReaderState(localOnly)
    suspend fun saveEpubReaderPosition(book: BookSummary) = Unit
    suspend fun markBookAsRead(book: BookSummary) = Unit
    suspend fun resetBookReadingState(book: BookSummary) = Unit
    suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String? = null,
        onProgress: (Float?) -> Unit = {}
    ): DownloadedBookFile
    suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary> = listOf(book)
    suspend fun deleteLocalCopy(book: BookSummary)
    suspend fun deleteLocalCopies(book: BookSummary): Set<String> {
        deleteLocalCopy(book)
        return setOfNotNull(book.fileId)
    }
    suspend fun loadInterruptedDownloads(): List<DownloadRecord> = emptyList()
    suspend fun clearInterruptedDownload(fileId: String) = Unit
    suspend fun loadStorageUsage(): StorageUsage = StorageUsage()
    suspend fun clearAppCache() = Unit
    suspend fun loadOfflineCacheStatus(): OfflineCacheStatus = OfflineCacheStatus()
    suspend fun startOfflineCacheUpdate(): Boolean = false
    suspend fun cancelOfflineCacheUpdate() = Unit
    suspend fun clearOfflineCache() = Unit
    suspend fun reconfigureBackgroundRefresh() = Unit
    suspend fun queueProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?)
    suspend fun pendingProgressCount(): Int
    suspend fun syncPendingProgress(): SyncAttemptResult
    suspend fun queueReadingSession(payload: ReadingSessionPayload) = Unit
    suspend fun pendingReadingSessionCount(): Int = 0
    suspend fun syncPendingReadingSessions(): SyncAttemptResult = SyncAttemptResult.Unsupported
    suspend fun createAnnotation(
        bookId: String,
        cfi: String?,
        bookFileId: String?,
        text: String,
        color: String,
        style: String,
        note: String? = null,
        chapterTitle: String? = null
    ): BookAnnotation = BookAnnotation("", bookId, cfi, bookFileId, text = text, color = color, style = style, note = note, chapterTitle = chapterTitle)
    suspend fun updateAnnotation(bookId: String, annotationId: String, note: String? = null, color: String? = null, style: String? = null) = Unit
    suspend fun deleteAnnotation(bookId: String, annotationId: String) = Unit

    /**
     * Restores a trashed annotation via `POST /api/v1/annotations/{annotationId}/restore`.
     * This call is online-only: it is not queued through [AnnotationMutationQueueStore], so it
     * throws (rather than silently succeeding) when the device is offline or the request fails.
     */
    suspend fun restoreAnnotation(annotationId: String) = Unit

    /**
     * Permanently purges a trashed annotation via `DELETE /api/v1/annotations/{annotationId}`.
     * Only meaningful for already-trashed annotations. Online-only like [restoreAnnotation];
     * callers must surface any thrown error rather than treat it as a success.
     */
    suspend fun purgeAnnotation(annotationId: String) = Unit
    suspend fun pendingAnnotationMutationCount(): Int = 0
    suspend fun syncPendingAnnotationMutations(): SyncAttemptResult = SyncAttemptResult.Unsupported
    suspend fun canReachServer(serverUrl: String): Boolean
    suspend fun checkServer(serverUrl: String): ServerCheckResult
}

internal fun interruptedDownloadRecord(attempt: DownloadAttempt): DownloadRecord = DownloadRecord(
    serverUrl = attempt.serverUrl,
    profileId = attempt.profileId,
    storageScopeId = attempt.storageScopeId,
    fileId = attempt.fileId,
    bookId = attempt.bookId,
    libraryId = attempt.libraryId,
    title = attempt.title,
    filename = attempt.filename,
    localPath = attempt.targetPath,
    mediaKind = attempt.mediaKind,
    mimeType = attempt.mimeType,
    sourceUpdatedAtMillis = attempt.sourceUpdatedAtMillis,
    downloadedAtMillis = attempt.startedAtMillis,
    sizeBytes = attempt.expectedSizeBytes,
    origin = attempt.origin,
    status = DownloadRecordStatus.INTERRUPTED,
    hasExistingLocalCopy = attempt.existingLocalPath?.let { locator ->
        locator.isContentLocator() || File(locator).exists()
    } == true
)

internal fun bookOrbitAuthenticatedPrincipal(payload: String): AuthenticatedAccountPrincipal? =
    authenticatedAccountPrincipal(
        payload = payload,
        stableFields = listOf("id", "_id", "userId", "sub"),
        candidatePaths = listOf(
            emptyList(),
            listOf("data"),
            listOf("user"),
            listOf("data", "user"),
            listOf("result")
        )
    )

class BookOrbitRepository(private val context: Context) : BookOrbitDataSource, ProfileSessionAware, BookOrbitAuthenticatedJsonRequestExecutor, ComicReaderSourcePreferenceModule, BookOrbitCawpileSupport {
    override val supportsLocalReadingActivity: Boolean = true
    /**
     * Feature modules are composed around the existing BookOrbit implementation.
     * The legacy data-source surface remains temporarily for compatibility while
     * callers migrate one feature boundary at a time.
     */
    internal val featureModules by lazy { BookOrbitModuleSet(this).modules }

    private val queueStore = ProgressQueueStore(context)
    private val readingSessionQueueStore = ReadingSessionQueueStore(context)
    private val annotationMutationQueueStore = AnnotationMutationQueueStore(context)
    private val annotationLocalIdMappingStore = AnnotationLocalIdMappingStore(context)
    private val downloadStore = DownloadStore(context)
    private val catalogImageAccountScopeStore = CatalogImageAccountScopeStore(context)
    private val browserSnapshotStore = BrowserSnapshotStore(context)
    private val libraryCatalogStore = LibraryCatalogStore(context)
    private val catalogSnapshotStore = CatalogSnapshotStore(context)
    private val coverCacheStore = CoverCacheStore(context)
    private val profileSessionStore = ProfileSessionStore(context)
    private val bookDetailCacheStore = BookDetailCacheStore(context)
    private val activeReaderStore = ActiveReaderStore(context)
    private val epubReaderPositionStore = EpubReaderPositionStore(context)
    private val lastSyncedProgressStore = LastSyncedProgressStore(context)
    private val readingActivityStore = ReadingActivityStore(context)
    private val readingShelfOrderStore = ReadingShelfOrderStore(context)
    private val appStorageManager = AppStorageManager(context)
    private val client = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar())
        .addInterceptor { chain ->
            // BookOrbit localizes server-owned text (for example achievements) from this header.
            chain.proceed(
                chain.request().newBuilder()
                    .header("Accept-Language", context.bookOrbitAcceptLanguage())
                    .build()
            )
        }
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    private val imageClient = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar())
        .followRedirects(true)
        .followSslRedirects(true)
        .addNetworkInterceptor { chain ->
            val incoming = chain.request()
            val scope = incoming.tag(CatalogImageRequestScope::class.java)
            val latch = incoming.tag(CredentialTrustLatch::class.java)
                ?: CredentialTrustLatch(scope?.serverUrl)
            val tagged = incoming.newBuilder()
                .tag(CredentialTrustLatch::class.java, latch)
                .build()
            val generationAtEntry = CatalogImageCoordinator.generation.get()
            val outbound = if (scope != null && scope.generation == generationAtEntry) {
                originBoundRequest(tagged, scope.serverUrl, latch)
            } else {
                tagged.withoutCredentials()
            }
            val response = chain.proceed(outbound)
            if (
                catalogImageResponseMayPersistCookies(
                    scope,
                    CatalogImageCoordinator.generation.get(),
                    latch
                )
            ) {
                response
            } else {
                response.newBuilder()
                    .removeHeader("Set-Cookie")
                    .removeHeader("Set-Cookie2")
                    .build()
            }
        }
        .build()
    private val sessionRefreshLock = Any()
    @Volatile
    private var libraryCoverAspectRatios: Map<String, CoverAspectRatio> = emptyMap()
    @Volatile
    private var legacyFullMediaCachesPruned = false
    @Volatile
    private var lastHomeShelfPreferences: HomeShelfPreferences? = null

    private fun rememberLibraryCoverAspectRatios(libraries: List<LibrarySummary>) {
        libraryCoverAspectRatios = libraries.associate { it.id to it.coverAspectRatio }
    }

    private fun rememberCover(cacheIdentity: String, bytes: ByteArray) =
        synchronized(CatalogImageCoordinator.memoryCache) {
        CatalogImageCoordinator.memoryCache.put(cacheIdentity, bytes)?.let { previous ->
            CatalogImageCoordinator.memoryCacheBytes -= previous.size.toLong()
        }
        CatalogImageCoordinator.memoryCacheBytes += bytes.size.toLong()
        while (
            CatalogImageCoordinator.memoryCache.size > 32 ||
            CatalogImageCoordinator.memoryCacheBytes > MAX_IN_MEMORY_COVER_CACHE_BYTES
        ) {
            val oldest = CatalogImageCoordinator.memoryCache.entries.firstOrNull() ?: break
            CatalogImageCoordinator.memoryCacheBytes -= oldest.value.size.toLong()
            CatalogImageCoordinator.memoryCache.remove(oldest.key)
        }
    }

    private fun cachedCover(cacheIdentity: String): ByteArray? =
        synchronized(CatalogImageCoordinator.memoryCache) {
            CatalogImageCoordinator.memoryCache[cacheIdentity]
        }

    private fun clearMemoryCoverCache() = synchronized(CatalogImageCoordinator.memoryCache) {
        CatalogImageCoordinator.memoryCache.clear()
        CatalogImageCoordinator.memoryCacheBytes = 0L
    }

    private suspend fun captureCatalogImageRequestScope(
        requestUrl: String? = null
    ): CatalogImageRequestScope =
        CatalogImageCoordinator.sessionMutationMutex.withLock {
            captureCatalogImageRequestScopeLocked(requestUrl)
        }

    private suspend fun captureCatalogImageRequestScopeLocked(
        requestUrl: String? = null
    ): CatalogImageRequestScope {
            val generation = CatalogImageCoordinator.generation.get()
            val preferences = context.dataStore.data.first()
            val serverUrl = preferences[Keys.SERVER_URL].orEmpty()
            val profileId = ServerProfileStore(context).active()?.id
                ?: serverUrl.takeIf(String::isNotBlank)?.let(::serverProfileId)
            if (CatalogImageCoordinator.interactiveSignInProfileKey == (profileId ?: serverUrl)) {
                throw StaleCatalogImageRequestException()
            }
            val accessToken = preferences[Keys.ACCESS_TOKEN]
            val cookie = requestUrl
                ?.takeIf { sameHttpOrigin(it, serverUrl) }
                ?.let { CookieManager.getInstance().getCookie(it) }
            val hasCredentials = !accessToken.isNullOrBlank() ||
                !(cookie ?: serverUrl.takeIf(String::isNotBlank)?.let { CookieManager.getInstance().getCookie(it) })
                    .isNullOrBlank()
            val scope = CatalogImageRequestScope(
                serverUrl = serverUrl,
                profileId = profileId,
                accessToken = accessToken,
                cookie = cookie,
                generation = generation,
                accountScope = catalogImageAccountScopeStore.resolve(
                    profileKey = profileId ?: serverUrl,
                    hasCredentials = hasCredentials
                )
            )
            if (CatalogImageCoordinator.generation.get() != generation) {
                throw StaleCatalogImageRequestException()
            }
            return scope
        }

    private suspend fun requireCurrentCatalogImageScope(scope: CatalogImageRequestScope) {
        if (!scope.sameLogicalSession(captureCatalogImageRequestScope())) {
            throw StaleCatalogImageRequestException()
        }
    }

    private fun requireCurrentCatalogImageGeneration(scope: CatalogImageRequestScope) {
        if (scope.generation != CatalogImageCoordinator.generation.get()) {
            throw StaleCatalogImageRequestException()
        }
    }

    private suspend fun refreshCatalogImageSession(
        scope: CatalogImageRequestScope,
        requestUrl: String
    ): CatalogImageRequestScope? = CatalogImageCoordinator.sessionMutationMutex.withLock {
        val current = captureCatalogImageRequestScopeLocked(requestUrl)
        if (!scope.sameCredentialScope(current)) throw StaleCatalogImageRequestException()
        if (!refreshSession(scope.accessToken)) return@withLock null
        val refreshed = captureCatalogImageRequestScopeLocked(requestUrl)
        if (!scope.sameLogicalSession(refreshed)) throw StaleCatalogImageRequestException()
        refreshed
    }

    private fun catalogImageRequestLock(key: String): Mutex =
        CatalogImageCoordinator.requestLocks[
            Math.floorMod(key.hashCode(), CatalogImageCoordinator.requestLocks.size)
        ]

    private suspend fun invalidateCatalogImageSession(clearDiskCache: Boolean = false) {
        CatalogImageCoordinator.generation.incrementAndGet()
        CatalogImageCoordinator.cacheMutationMutex.withLock {
            clearMemoryCoverCache()
            if (clearDiskCache) coverCacheStore.clear()
        }
    }

    private suspend fun <T> mutateCatalogImageSession(
        clearDiskCacheAfter: Boolean = false,
        mutation: suspend () -> T
    ): T = CatalogImageCoordinator.sessionMutationMutex.withLock {
        invalidateCatalogImageSession()
        try {
            mutation()
        } finally {
            invalidateCatalogImageSession(clearDiskCache = clearDiskCacheAfter)
        }
    }

    override suspend fun getServerUrl(): String? = context.dataStore.data.first()[Keys.SERVER_URL]

    internal suspend fun streamingRequestHeaders(url: String): Map<String, String> {
        val serverUrl = getServerUrl().orEmpty()
        if (!sameHttpOrigin(url, serverUrl)) return emptyMap()
        return buildMap {
            context.dataStore.data.first()[Keys.ACCESS_TOKEN]
                ?.takeIf { it.isNotBlank() }
                ?.let { put("Authorization", "Bearer $it") }
            CookieManager.getInstance()
                .getCookie(url)
                ?.takeIf { it.isNotBlank() }
                ?.let { put("Cookie", it) }
        }
    }

    internal suspend fun recoverStreamingAuthentication(): Boolean =
        withContext(Dispatchers.IO) {
            refreshSession(sessionAccessToken())
        }

    override suspend fun setServerUrl(serverUrl: String) {
        if (!serverUrlsMatch(getServerUrl().orEmpty(), serverUrl)) {
            lastHomeShelfPreferences = null
        }
        mutateCatalogImageSession {
            context.dataStore.edit { prefs ->
                prefs[Keys.SERVER_URL] = normalizeStoredServerUrl(serverUrl)
            }
        }
    }

    override suspend fun clearServer() {
        lastHomeShelfPreferences = null
        val automaticServerUrl = runCatching { getServerUrl() }.getOrNull()
        val automaticProfileId = runCatching { currentProfileId() }.getOrNull()
        val activeReaderScope = runCatching {
            automaticServerUrl?.let { resolveEpubReaderScope(context, it) }
        }.getOrNull()
        val automaticPolicy = runCatching {
            activeAutomaticDownloadPolicy(automaticProfileId, automaticServerUrl)
        }.getOrNull()
        preserveLegacyReadingActivity(automaticServerUrl.orEmpty(), activeReaderScope)
        try {
            // Covers remain available across profile switches because their disk cache is already
            // isolated by server, profile and account.
            mutateCatalogImageSession {
                CatalogImageCoordinator.interactiveSignInProfileKey = null
                try {
                    clearRuntimeSession(activeReaderScope, clearReaderResumeState = false)
                } finally {
                    automaticProfileId?.let {
                        AuthenticatedAccountScopeStore(context).deactivate(it)
                    }
                }
                bestEffortRuntimeCleanup("cancel offline cache scheduling") {
                    OfflineCacheScheduler.cancelAll(context)
                    CoverCacheWarmWorker.cancelAll(context)
                }
                libraryCoverAspectRatios = emptyMap()
                context.dataStore.edit { prefs ->
                    prefs.remove(Keys.SERVER_URL)
                    prefs.remove(Keys.SELECTED_LIBRARY_ID)
                }
            }
        } finally {
            pauseAutomaticDownloadsForInactiveProfile(automaticPolicy)
        }
    }

    override suspend fun beginInteractiveSignIn() {
        lastHomeShelfPreferences = null
        val serverUrl = getServerUrl().orEmpty()
        preserveLegacyReadingActivity(serverUrl, resolveEpubReaderScope(context, serverUrl))
        val profileId = currentProfileId()
        profileId?.let { AuthenticatedAccountScopeStore(context).deactivate(it) }
        mutateCatalogImageSession {
            catalogImageAccountScopeStore.clear(profileId ?: getServerUrl().orEmpty())
            CatalogImageCoordinator.interactiveSignInProfileKey = profileId ?: getServerUrl().orEmpty()
        }
    }

    override suspend fun completeInteractiveSignIn() {
        mutateCatalogImageSession { CatalogImageCoordinator.interactiveSignInProfileKey = null }
        rememberAuthenticatedAccount()
    }

    override suspend fun cancelInteractiveSignIn() {
        mutateCatalogImageSession { CatalogImageCoordinator.interactiveSignInProfileKey = null }
        rememberAuthenticatedAccount()
    }

    override suspend fun discardPreviousAccountState() = withContext(Dispatchers.IO + NonCancellable) {
        lastHomeShelfPreferences = null
        bestEffortRuntimeCleanup("clear selected library") {
            context.dataStore.edit { prefs -> prefs.remove(Keys.SELECTED_LIBRARY_ID) }
        }
        val workManager = WorkManager.getInstance(context)
        bestEffortRuntimeCleanup("cancel previous account work") {
            workManager.cancelUniqueWork("bookorbit-progress-sync")
            workManager.cancelUniqueWork("bookorbit-reading-session-sync")
            workManager.cancelUniqueWork("bookorbit-annotation-sync")
        }
        clearAccountQueues()
        clearAccountCatalogSnapshots()
    }
    override suspend fun clearSession() {
        lastHomeShelfPreferences = null
        val automaticServerUrl = runCatching { getServerUrl() }.getOrNull()
        val automaticProfileId = runCatching { currentProfileId() }.getOrNull()
        val activeReaderScope = runCatching {
            automaticServerUrl?.let { resolveEpubReaderScope(context, it) }
        }.getOrNull()
        val automaticPolicy = runCatching {
            activeAutomaticDownloadPolicy(automaticProfileId, automaticServerUrl)
        }.getOrNull()
        try {
            mutateCatalogImageSession(clearDiskCacheAfter = true) {
                catalogImageAccountScopeStore.clear(
                    automaticProfileId ?: automaticServerUrl.orEmpty()
                )
                CatalogImageCoordinator.interactiveSignInProfileKey = null
                // Per-book languages are kept per profile across profile switches; sign-out forgets them.
                EpubBookLanguageStore(context).clearProfile()
                try {
                    clearRuntimeSession(activeReaderScope, clearReaderResumeState = true)
                } finally {
                    try {
                        automaticProfileId?.let(profileSessionStore::clear)
                    } finally {
                        automaticProfileId?.let {
                            AuthenticatedAccountScopeStore(context).deactivate(it)
                        }
                    }
                }
            }
        } finally {
            pauseAutomaticDownloadsForInactiveProfile(automaticPolicy)
        }
    }

    private fun activeAutomaticDownloadPolicy(
        profileId: String?,
        serverUrl: String?
    ): AutomaticDownloadPolicy? {
        profileId ?: return null
        serverUrl?.takeIf(String::isNotBlank) ?: return null
        val storageScopeId = downloadStorageScopeId(context, serverUrl, profileId) ?: return null
        return AutomaticDownloadPolicyStore(context).read(profileId, serverUrl, storageScopeId)
    }

    private fun pauseAutomaticDownloadsForInactiveProfile(policy: AutomaticDownloadPolicy?) {
        if (policy == null) return
        runCatching {
            AutomaticDownloadScheduler.pauseForInactiveProfile(context, policy)
        }.onFailure { error ->
            Log.w("BookOrbitRepository", "Unable to pause automatic downloads for inactive profile", error)
        }
    }

    private suspend fun clearRuntimeSession(
        activeReaderScope: EpubReaderScope?,
        clearReaderResumeState: Boolean
    ) =
        withContext(NonCancellable) {
        val legacyReadingActivityServerUrl = getServerUrl().orEmpty()
        var credentialFailure: Exception? = null
        try {
            context.dataStore.edit { prefs ->
                prefs.remove(Keys.ACCESS_TOKEN)
                prefs.remove(Keys.SELECTED_LIBRARY_ID)
            }
        } catch (error: Exception) {
            credentialFailure = error
        }
        try {
            clearCookies()
        } catch (error: Exception) {
            if (credentialFailure == null) credentialFailure = error
            else credentialFailure.addSuppressed(error)
        }

        val workManager = WorkManager.getInstance(context)
        bestEffortRuntimeCleanup("cancel account work") {
            workManager.cancelUniqueWork("bookorbit-progress-sync")
            workManager.cancelUniqueWork("bookorbit-reading-session-sync")
            workManager.cancelUniqueWork("bookorbit-annotation-sync")
            OfflineCacheSyncWorker.cancel(context)
        }
        // DownloadStore is device-shared local content; do not remove completed files on logout.
        clearAccountQueues()
        if (clearReaderResumeState) {
            bestEffortRuntimeCleanup("clear reading activity") {
                activeReaderScope?.let { scope ->
                    readingActivityStore.clearScope(epubReaderPersistenceScopePrefix(scope))
                    readingShelfOrderStore.clearScope(epubReaderPersistenceScopePrefix(scope))
                }
                if (legacyReadingActivityServerUrl.isNotBlank()) {
                    readingActivityStore.clearScope(legacyReadingActivityServerUrl)
                }
            }
        }
        clearAccountCatalogSnapshots()
        activeReaderScope?.let { scope ->
            bestEffortRuntimeCleanup("clear active reader") { activeReaderStore.clear(scope) }
            if (clearReaderResumeState) {
                bestEffortRuntimeCleanup("clear EPUB resume state") {
                    clearEpubResumeStateForScope(context, scope)
                }
            }
        }
        credentialFailure?.let { throw it }
    }

    /** Unsynced work of the signed-in account; it must never be sent under another account. */
    private suspend fun clearAccountQueues() {
        bestEffortRuntimeCleanup("clear progress queue") { queueStore.clear() }
        bestEffortRuntimeCleanup("clear reading session queue") { readingSessionQueueStore.clear() }
        bestEffortRuntimeCleanup("clear annotation queue") { annotationMutationQueueStore.clear() }
        bestEffortRuntimeCleanup("clear annotation mappings") { annotationLocalIdMappingStore.clear() }
        bestEffortRuntimeCleanup("clear last synced progress") { lastSyncedProgressStore.clear() }
    }

    private suspend fun clearAccountCatalogSnapshots() {
        bestEffortRuntimeCleanup("clear browser snapshot") { browserSnapshotStore.clear() }
        bestEffortRuntimeCleanup("clear catalog snapshot") { catalogSnapshotStore.clear() }
        bestEffortRuntimeCleanup("clear library catalog") { libraryCatalogStore.clear() }
        bestEffortRuntimeCleanup("clear book detail cache") { bookDetailCacheStore.clear() }
    }

    private suspend fun bestEffortRuntimeCleanup(
        action: String,
        cleanup: suspend () -> Unit
    ) {
        try {
            cleanup()
        } catch (error: Exception) {
            Log.w("BookOrbitRepository", "Unable to $action during session cleanup", error)
        }
    }

    override suspend fun saveCurrentProfileSession() {
        val profileId = currentProfileId() ?: return
        val token = context.dataStore.data.first()[Keys.ACCESS_TOKEN]
        val serverUrl = getServerUrl().orEmpty()
        val cookieApi = CookieManager.getInstance().getCookie("${serverUrl.trimEnd('/')}/api")
        val cookieAuth = CookieManager.getInstance().getCookie("${serverUrl.trimEnd('/')}/api/v1/auth")
        if (token.isNullOrBlank() && cookieApi.isNullOrBlank() && cookieAuth.isNullOrBlank()) {
            profileSessionStore.clear(profileId)
        } else {
            profileSessionStore.write(
                profileId,
                JSONObject()
                    .put("accessToken", token)
                    .put("cookieApi", cookieApi)
                    .put("cookieAuth", cookieAuth)
                    .toString()
            )
        }
    }

    override suspend fun restoreCurrentProfileSession(): Boolean {
        return mutateCatalogImageSession {
            val profileId = currentProfileId() ?: return@mutateCatalogImageSession false
            val storedSession = profileSessionStore.read(profileId)
            val parsedSession = storedSession?.let { value ->
                runCatching {
                    JSONObject(value).let { json ->
                        json.optString("accessToken").takeIf(String::isNotBlank) to
                            listOfNotNull(
                                json.optString("cookieApi").takeIf(String::isNotBlank),
                                json.optString("cookieAuth").takeIf(String::isNotBlank)
                            ).takeIf(List<String>::isNotEmpty)
                                ?.joinToString("\u0000")
                    }
                }.getOrNull()
            }
            val token = parsedSession?.first ?: storedSession
            val cookiesByPath = parsedSession?.second?.split('\u0000').orEmpty()
            context.dataStore.edit { prefs ->
                if (token.isNullOrBlank()) prefs.remove(Keys.ACCESS_TOKEN)
                else prefs[Keys.ACCESS_TOKEN] = token
            }
            val serverUrl = getServerUrl().orEmpty()
            if (cookiesByPath.isNotEmpty() && serverUrl.isNotBlank()) {
                withContext(Dispatchers.Main.immediate) {
                    cookiesByPath.forEachIndexed { index, cookie ->
                        val path = if (index == 0) "/api" else "/api/v1/auth"
                        cookie.split(';')
                            .map(String::trim)
                            .filter(String::isNotBlank)
                            .forEach { value ->
                                CookieManager.getInstance().setCookie(
                                    "${serverUrl.trimEnd('/')}$path",
                                    value
                                )
                            }
                    }
                    CookieManager.getInstance().flush()
                }
            }
            val authenticated = !token.isNullOrBlank()
            if (
                authenticated &&
                AuthenticatedAccountScopeStore(context).read(profileId) != null
            ) {
                DownloadStore(context).quarantineLegacyUnscopedDownloads()
            }
            authenticated
        }
    }

    private suspend fun currentProfileId(): String? =
        ServerProfileStore(context).active()?.id
            ?: getServerUrl()?.let(::serverProfileId)

    override suspend fun getSelectedLibraryId(): String? = context.dataStore.data.first()[Keys.SELECTED_LIBRARY_ID]

    override suspend fun setSelectedLibraryId(libraryId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_LIBRARY_ID] = libraryId
        }
    }

    override suspend fun getSessionState(): SessionState = withContext(Dispatchers.IO) {
        runCatching {
            val payload = request("/api/v1/auth/me", "GET", null)
            val profileId = currentProfileId() ?: return@runCatching SessionState.Unavailable
            val principal = bookOrbitAuthenticatedPrincipal(payload)
                ?: return@runCatching SessionState.Unavailable
            persistAuthenticatedAccount(profileId, principal)
            SessionState.Authenticated
        }.getOrElse { error ->
            when (error) {
                is AuthenticationRequiredException -> SessionState.Unauthenticated
                else -> SessionState.Unavailable
            }
        }
    }

    override suspend fun login(username: String, password: String) = withContext(Dispatchers.IO) {
        lastHomeShelfPreferences = null
        if (username.isBlank() || password.isBlank()) {
            throw InvalidCredentialsException()
        }
        val serverUrl = getServerUrl().orEmpty()
        preserveLegacyReadingActivity(serverUrl, resolveEpubReaderScope(context, serverUrl))
        val body = JSONObject()
            .put("username", username)
            .put("password", password)
            .toString()
            .toRequestBody(JSON)
        mutateCatalogImageSession {
            requestLogin(body)
            catalogImageAccountScopeStore.write(
                currentProfileId() ?: serverUrl,
                catalogImageUserAccountScope(serverUrl, username)
            )
            CatalogImageCoordinator.interactiveSignInProfileKey = null
        }
        if (!rememberAuthenticatedAccount()) {
            currentProfileId()?.let { AuthenticatedAccountScopeStore(context).deactivate(it) }
        }
    }

    override suspend fun loadOidcProviders(): List<BookOrbitOidcProvider> = withContext(Dispatchers.IO) {
        val payload = requestUnauthenticated("/api/v1/app-settings/oidc/providers/public", "GET", null)
        BookOrbitOidc.parseProviders(payload).filter { it.enabled }
    }

    override suspend fun requestOidcState(providerSlug: String): BookOrbitOidcState = withContext(Dispatchers.IO) {
        if (providerSlug.isBlank()) throw BookOrbitOidcException("The SSO provider is invalid.")
        val payload = requestUnauthenticated(
            path = buildOidcProviderStatePath(providerSlug),
            method = "POST",
            body = ByteArray(0).toRequestBody(JSON)
        )
        BookOrbitOidc.parseState(payload)
            ?: throw BookOrbitOidcException("The SSO server returned an invalid state.")
    }

    override suspend fun exchangeOidcCallback(
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ): Unit = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("code", callback.code)
            .put("codeVerifier", transaction.codeVerifier)
            .put("redirectUri", transaction.redirectUri)
            .put("nonce", transaction.nonce)
            .put("state", transaction.state)
            .toString()
            .toRequestBody(JSON)
        mutateCatalogImageSession {
            val payload = requestUnauthenticated(
                path = "/api/v1/auth/oidc/callback",
                method = "POST",
                body = body
            )
            val accessToken = extractAccessToken(payload)
            context.dataStore.edit { prefs ->
                if (accessToken.isNullOrBlank()) {
                    prefs.remove(Keys.ACCESS_TOKEN)
                } else {
                    prefs[Keys.ACCESS_TOKEN] = accessToken
                }
            }
            // The SSO identity is not known here: a new sign-in starts a new cover-cache scope.
            catalogImageAccountScopeStore.write(
                currentProfileId() ?: getServerUrl().orEmpty(),
                "oidc:" + java.util.UUID.randomUUID()
            )
            CatalogImageCoordinator.interactiveSignInProfileKey = null
        }
        if (!rememberAuthenticatedAccount()) {
            throw BookOrbitOidcException(
                "Sign-in succeeded, but the server did not provide a stable account identity."
            )
        }
    }

    private suspend fun rememberAuthenticatedAccount(): Boolean {
        val profileId = currentProfileId() ?: return false
        val payload = runCatching { request("/api/v1/auth/me", "GET", null) }.getOrNull()
            ?: return false
        val principal = bookOrbitAuthenticatedPrincipal(payload) ?: return false
        persistAuthenticatedAccount(profileId, principal)
        return true
    }

    private suspend fun persistAuthenticatedAccount(
        profileId: String,
        principal: AuthenticatedAccountPrincipal
    ) {
        AuthenticatedAccountScopeStore(context).writeAuthoritative(
            profileId = profileId,
            providerId = PROVIDER_BOOKORBIT,
            principal = principal.canonical,
            equivalentPrincipals = principal.provenAliases
        )
        DownloadStore(context).quarantineLegacyUnscopedDownloads()
    }

    override suspend fun loadAchievements(): AchievementCatalogue = withContext(Dispatchers.IO) {
        try {
            BookOrbitPayloadParser.parseAchievements(
                request("/api/v1/achievements", "GET", null)
            )
        } catch (error: HttpRequestException) {
            if (error.code == 404) {
                AchievementCatalogue(status = AchievementCatalogueStatus.UNSUPPORTED)
            } else {
                throw error
            }
        }
    }

    override suspend fun loadUserStatistics(): UserStatistics =
        BookOrbitStatisticsModule(this).loadUserStatistics()

    override suspend fun loadBookReadingSessions(
        bookId: String,
        page: Int,
        pageSize: Int
    ): BookReadingSessionsResult = withContext(Dispatchers.IO) {
        try {
            BookOrbitPayloadParser.parseBookReadingSessions(
                request(bookReadingSessionsPath(bookId, page, pageSize), "GET", null)
            )
        } catch (error: HttpRequestException) {
            if (error.code == 404) {
                BookReadingSessionsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
            } else {
                BookReadingSessionsResult(status = ServerReadingHistoryStatus.ERROR)
            }
        }
    }

    override suspend fun loadBookReadingAttempts(
        bookId: String,
        page: Int,
        pageSize: Int
    ): ReadingAttemptsResult = withContext(Dispatchers.IO) {
        try {
            BookOrbitPayloadParser.parseReadingAttempts(
                request(bookReadingAttemptsPath(bookId, page, pageSize), "GET", null)
            )
        } catch (error: HttpRequestException) {
            if (error.code == 404) {
                ReadingAttemptsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
            } else {
                ReadingAttemptsResult(status = ServerReadingHistoryStatus.ERROR)
            }
        }
    }

    override suspend fun loadLibraries(): List<LibrarySummary> = withContext(Dispatchers.IO) {
        BookOrbitPayloadParser.parseLibraries(request("/api/v1/libraries", "GET", null)).also { libraries ->
            rememberLibraryCoverAspectRatios(libraries)
            browserSnapshotStore.saveLibraries(
                serverUrl = getServerUrl().orEmpty(),
                selectedLibraryId = getSelectedLibraryId(),
                libraries = libraries
            )
        }
    }

    override suspend fun loadBooks(libraryId: String): List<BookSummary> {
        return loadBooksPage(libraryId, 0).items
    }

    override suspend fun loadBooksPage(libraryId: String, page: Int): LibraryBooksPage = withContext(Dispatchers.IO) {
        loadBooksPage(libraryId, page, BookBrowseFilter())
    }

    override suspend fun loadBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter
    ): LibraryBooksPage = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        requestLibraryBooksPage(libraryId, page, filter, downloads)
    }

    override suspend fun loadRecentBooksPage(
        libraryId: String,
        section: HomeSection,
        page: Int
    ): LibraryBooksPage = loadBooksPage(libraryId, page, section.recentBooksFilter())

    override suspend fun loadCachedLibraryCatalog(libraryId: String): LibraryBooksPage? =
        withContext(Dispatchers.IO) {
            val serverUrl = getServerUrl().orEmpty()
            val cached = libraryCatalogStore.read(serverUrl, libraryId) ?: return@withContext null
            val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
            LibraryBooksPage(
                items = cached.books
                    .withCoverAspectRatios(libraryCoverAspectRatios)
                    .withCurrentDownloads(downloads),
                total = cached.total,
                seriesTotal = cached.seriesTotal,
                page = 0,
                size = cached.pageSize,
                isComplete = true,
                refreshedAtMillis = cached.refreshedAtMillis,
                jumpBuckets = cached.jumpBuckets
            )
        }

    override suspend fun loadCachedHomeBooks(): List<BookSummary> = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        val catalogBooks = libraryCatalogStore.readAllBooks(serverUrl)
        val books = catalogBooks.ifEmpty {
            browserSnapshotStore.read(serverUrl)
                ?.booksByLibraryId
                ?.values
                ?.flatten()
                .orEmpty()
        }
        books.withCoverAspectRatios(libraryCoverAspectRatios).withCurrentDownloads(downloads)
    }

    override suspend fun loadReadingActivity(serverUrl: String): Map<ReadingActivityKey, Long> =
        withContext(Dispatchers.IO) {
            val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext emptyMap()
            val storageKey = epubReaderPersistenceScopePrefix(scope)
            readingActivityStore.migrateLegacy(serverUrl, storageKey)
            readingActivityStore.read(storageKey)
        }

    override suspend fun loadReadingActivityValues(serverUrl: String): Map<ReadingActivityKey, ReadingActivityValue> =
        withContext(Dispatchers.IO) {
            val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext emptyMap()
            val storageKey = epubReaderPersistenceScopePrefix(scope)
            readingActivityStore.migrateLegacy(serverUrl, storageKey)
            readingActivityStore.readValues(storageKey)
        }

    private suspend fun preserveLegacyReadingActivity(serverUrl: String, scope: EpubReaderScope?) {
        readingActivityStore.preserveLegacy(serverUrl, scope?.let(::epubReaderPersistenceScopePrefix))
    }

    override suspend fun recordReadingActivity(serverUrl: String, key: ReadingActivityKey, timestamp: Long) =
        withContext(Dispatchers.IO) {
            val scope = resolveEpubReaderScope(context, serverUrl)
                ?: throw IllegalStateException("Cannot save reading activity without an active account.")
            val storageKey = epubReaderPersistenceScopePrefix(scope)
            readingActivityStore.migrateLegacy(serverUrl, storageKey)
            readingActivityStore.record(storageKey, key, timestamp)
        }

    override suspend fun recordRemoteReadingActivity(
        serverUrl: String,
        key: ReadingActivityKey,
        expectedTimestamp: Long,
        timestamp: Long
    ): ReadingActivityValue? = withContext(Dispatchers.IO) {
        val scope = resolveEpubReaderScope(context, serverUrl)
            ?: throw IllegalStateException("Cannot save reading activity without an active account.")
        val storageKey = epubReaderPersistenceScopePrefix(scope)
        readingActivityStore.migrateLegacy(serverUrl, storageKey)
        readingActivityStore.recordRemote(storageKey, key, expectedTimestamp, timestamp)
    }

    override suspend fun removeReadingActivity(serverUrl: String, key: ReadingActivityKey) =
        withContext(Dispatchers.IO) {
            val scope = resolveEpubReaderScope(context, serverUrl)
                ?: throw IllegalStateException("Cannot remove reading activity without an active account.")
            val storageKey = epubReaderPersistenceScopePrefix(scope)
            readingActivityStore.migrateLegacy(serverUrl, storageKey)
            readingActivityStore.remove(storageKey, key)
        }

    override suspend fun loadReadingShelfOrder(serverUrl: String): List<ReadingActivityKey> =
        withContext(Dispatchers.IO) {
            val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext emptyList()
            readingShelfOrderStore.read(epubReaderPersistenceScopePrefix(scope))
        }

    override suspend fun saveReadingShelfOrder(serverUrl: String, order: List<ReadingActivityKey>) =
        withContext(Dispatchers.IO) {
            val scope = resolveEpubReaderScope(context, serverUrl)
                ?: throw IllegalStateException("Cannot save reading shelf order without an active account.")
            readingShelfOrderStore.write(epubReaderPersistenceScopePrefix(scope), order)
        }

    override suspend fun loadHomeShelfPreferences(): HomeShelfPreferences = withContext(Dispatchers.IO) {
        runCatching {
            BookOrbitPayloadParser.parseHomeShelfPreferences(
                request("/api/v1/auth/me", "GET", null)
            )
        }.onSuccess { lastHomeShelfPreferences = it }
            .getOrElse { lastHomeShelfPreferences ?: HomeShelfPreferences() }
    }

    override suspend fun loadHomeShelves(): HomeShelfData = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        val onDeck = runCatching {
            BookOrbitPayloadParser.parseBooks(
                libraryId = "",
                payload = request(
                    "/api/v1/dashboard/scrollers/up-next-in-series?limit=50",
                    "GET",
                    null
                ),
                downloads = downloads,
                serverBase = serverUrl,
                isLocalOnlyOverride = false
            ).withCoverAspectRatios(libraryCoverAspectRatios)
        }.getOrDefault(emptyList())
        HomeShelfData(
            booksBySection = mapOf(HomeSection.ON_DECK to onDeck)
        )
    }

    override suspend fun refreshLibraryCatalog(
        libraryId: String,
        firstPage: LibraryBooksPage?
    ): LibraryBooksPage = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        suspend fun loadPages(seed: LibraryBooksPage?): List<LibraryBooksPage> = loadCompleteLibraryPages(seed) { page ->
            requestLibraryBooksPage(
                libraryId = libraryId,
                page = page,
                filter = BookBrowseFilter(),
                downloads = downloads
            )
        }

        var pages = loadPages(firstPage)
        var books = mergeLibraryBooks(pages)
        if (!libraryCatalogPagesAreStable(pages, books)) {
            // The library changed while page offsets were being traversed. Retry once
            // from page zero so a shifted deletion/addition cannot create a partial cache.
            pages = loadPages(null)
            books = mergeLibraryBooks(pages)
        }
        if (!libraryCatalogPagesAreStable(pages, books)) {
            throw UserFacingException(
                providerErrorMessage(context, R.string.perror_bookorbit_library_changed_refresh, "The library changed while it was refreshing. Pull to refresh again.")
            )
        }
        books = enrichCurrentlyReadingActivity(books)
        val reportedTotal = pages.mapNotNull { it.total }.lastOrNull()
        val total = reportedTotal ?: books.size
        val seriesTotal = pages.mapNotNull { it.seriesTotal }.maxOrNull()
        val pageSize = pages.firstOrNull()?.size?.takeIf { it > 0 } ?: LIBRARY_PAGE_SIZE
        val jumpResponse = runCatching { requestLibraryJumpBuckets(libraryId, BookBrowseFilter()) }
            .getOrElse { error ->
                if (error is AuthenticationRequiredException) throw error
                LibraryJumpBucketsResponse(emptyList(), total)
            }
        val jumpBuckets = jumpResponse.buckets
            .filter { bucket -> bucket.index in books.indices }
            .takeIf { jumpResponse.total == total }
            .orEmpty()
        val refreshedAtMillis = System.currentTimeMillis()
        libraryCatalogStore.replace(
            serverUrl = serverUrl,
            libraryId = libraryId,
            pageSize = pageSize,
            total = total,
            seriesTotal = seriesTotal,
            books = books,
            jumpBuckets = jumpBuckets,
            refreshedAtMillis = refreshedAtMillis
        )
        LibraryBooksPage(
            items = books,
            total = total,
            seriesTotal = seriesTotal,
            page = 0,
            size = pageSize,
            isComplete = true,
            refreshedAtMillis = refreshedAtMillis,
            jumpBuckets = jumpBuckets
        )
    }

    private suspend fun enrichCurrentlyReadingActivity(books: List<BookSummary>): List<BookSummary> {
        val candidates = books.filter {
            it.readStatus == BookReadStatus.READING || it.readStatus == BookReadStatus.REREADING
        }
        val activity = mutableMapOf<ReadingActivityKey, BookReadingActivity>()
        candidates.chunked(LIBRARY_MAX_CONCURRENT_PAGE_REQUESTS).forEach { batch ->
            coroutineScope {
                batch.map { book ->
                    async {
                        try {
                            val audioFileIds = book.availableFileFormatsById
                                .filterValues { it == "Audiobook" }
                                .keys
                                .toList()
                            val readingActivity = loadBookReadingActivitySuspending(
                                bookId = book.id,
                                audioFileIds = audioFileIds
                            ) { path -> request(path, "GET", null) }
                            ReadingActivityKey(book.libraryId, book.id) to readingActivity
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: AuthenticationRequiredException) {
                            throw error
                        } catch (error: Exception) {
                            Log.w("ReadingActivity", "Unable to load server reading activity for book ${book.id}", error)
                            ReadingActivityKey(book.libraryId, book.id) to null
                        }
                    }
                }.awaitAll().forEach { (key, timestamp) ->
                    if (timestamp != null) activity[key] = timestamp
                }
            }
        }
        return books.map { book ->
            val readingActivity = activity[ReadingActivityKey(book.libraryId, book.id)]
            if (readingActivity == null) {
                book.copy(availableFileFormatsById = emptyMap())
            } else {
                book.copy(
                    lastReadAtMillis = readingActivity.lastReadAtMillis ?: book.lastReadAtMillis,
                    serverLastReadAtMillis = readingActivity.lastReadAtMillis ?: book.serverLastReadAtMillis,
                    progressSourceFileId = readingActivity.fileId,
                    progressSourceFormat = book.availableFileFormatsById[readingActivity.fileId],
                    progressSourcePercent = readingActivity.progressPercent,
                    availableFileFormatsById = emptyMap()
                )
            }
        }
    }

    private suspend fun requestLibraryBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter,
        downloads: Map<String, DownloadRecord>
    ): LibraryBooksPage {
        return BookOrbitPayloadParser.parseLibraryBooksPage(
            libraryId = libraryId,
            payload = request(
                path = "/api/v1/libraries/$libraryId/books",
                method = "POST",
                body = libraryQueryPayload(filter, page).toRequestBody(JSON)
            ),
            downloads = downloads,
            serverBase = serverBase()
        ).withCoverAspectRatios(libraryCoverAspectRatios)
    }

    private suspend fun requestLibraryJumpBuckets(
        libraryId: String,
        filter: BookBrowseFilter
    ): LibraryJumpBucketsResponse {
        return BookOrbitPayloadParser.parseLibraryJumpBuckets(
            request(
                path = "/api/v1/libraries/$libraryId/books/jump-buckets",
                method = "POST",
                body = libraryQueryPayload(filter, 0).toRequestBody(JSON)
            )
        )
    }

    private fun libraryQueryPayload(filter: BookBrowseFilter, page: Int): String {
        return JSONObject().apply {
            put("sort", JSONArray().apply {
                filter.sort.serverField?.let { field ->
                    put(JSONObject().put("field", field).put("dir", filter.direction.serverValue))
                }
            })
            filter.toServerFilter()?.let { put("filter", it) }
            put("pagination", JSONObject().apply {
                put("page", page.coerceAtLeast(0))
                put("size", LIBRARY_PAGE_SIZE)
            })
        }.toString()
    }

    override suspend fun loadLocalBooks(): List<BookSummary> = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val localAccess = LocalDownloadAccess(context)
        val localDownloads = downloadStore.readAll(serverUrl)
            .filter { it.status == DownloadRecordStatus.COMPLETE && localAccess.exists(it.localPath) }
        // With no local copy there is nothing to describe, so the saved catalogue isn't read.
        // Screens reload an empty shelf on every visit, which keeps that cheap.
        if (localDownloads.isEmpty()) return@withContext emptyList()
        val catalogBooks = libraryCatalogStore.readAllBooks(serverUrl)
        val snapshotBooks = catalogBooks.ifEmpty {
            browserSnapshotStore.read(serverUrl)
                ?.booksByLibraryId
                ?.values
                ?.flatten()
                .orEmpty()
        }
        localDownloads
            .sortedByDescending { it.downloadedAtMillis }
            .map { record ->
                val snapshotBook = selectLocalBookMetadata(snapshotBooks, record)
                val cachedDetailBook = bookDetailCacheStore.readLatest(
                    serverUrl = serverUrl,
                    bookId = record.bookId,
                    fileId = record.fileId
                )?.book
                val metadataBook = snapshotBook?.copy(
                    coverUrl = snapshotBook.coverUrl ?: cachedDetailBook?.coverUrl,
                    updatedAtMillis = snapshotBook.updatedAtMillis ?: cachedDetailBook?.updatedAtMillis,
                    author = snapshotBook.author ?: cachedDetailBook?.author,
                    format = snapshotBook.format ?: cachedDetailBook?.format,
                    seriesId = snapshotBook.seriesId ?: cachedDetailBook?.seriesId,
                    seriesName = snapshotBook.seriesName ?: cachedDetailBook?.seriesName,
                    seriesIndex = snapshotBook.seriesIndex ?: cachedDetailBook?.seriesIndex
                ) ?: cachedDetailBook
                metadataBook?.copy(
                    id = record.bookId,
                    fileId = record.fileId,
                    filename = record.filename ?: metadataBook.filename,
                    format = metadataBook.format.takeIf { metadataBook.fileId == record.fileId }
                        ?: record.mimeType
                        ?: metadataBook.format,
                    mediaKind = record.mediaKind,
                    localPath = record.localPath,
                    offlineSizeBytes = localAccess.length(record.localPath)
                        .takeIf { it > 0L } ?: record.sizeBytes,
                    downloadedSourceUpdatedAtMillis = record.sourceUpdatedAtMillis,
                    downloadedFormats = listOfNotNull(
                        normalizedDownloadedFormat(record.mimeType, record.mediaKind, record.localPath)
                    )
                ) ?: BookSummary(
                    libraryId = "",
                    id = record.bookId,
                    fileId = record.fileId,
                    title = record.title,
                    filename = record.filename,
                    format = record.mimeType,
                    mediaKind = record.mediaKind,
                    localPath = record.localPath,
                    offlineSizeBytes = localAccess.length(record.localPath)
                        .takeIf { it > 0L } ?: record.sizeBytes,
                    downloadedSourceUpdatedAtMillis = record.sourceUpdatedAtMillis,
                    downloadedFormats = listOfNotNull(
                        normalizedDownloadedFormat(record.mimeType, record.mediaKind, record.localPath)
                    )
                )
            }
            .let(::logicalLocalBooks)
            .withCoverAspectRatios(libraryCoverAspectRatios)
    }

    override suspend fun loadSeriesCatalog(query: String?, page: Int): SeriesCatalogPage =
        loadSeriesCatalog(SeriesCatalogFilter(query = query), page)

    override suspend fun loadSeriesCatalog(
        filter: SeriesCatalogFilter,
        page: Int
    ): SeriesCatalogPage = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val serverBase = serverBase()
        val librarySelections = filter.effectiveLibraryIds.ifEmpty { setOf("") }
        val completionSelections = filter.effectiveCompletions
            .filterNot { it == SeriesCompletionFilter.ALL }
            .ifEmpty { setOf(SeriesCompletionFilter.ALL) }
        val requestFilters = if (librarySelections.size == 1 && completionSelections.size == 1) {
            listOf(filter)
        } else {
            librarySelections.flatMap { libraryId ->
                completionSelections.map { completion ->
                    filter.copy(
                        libraryId = libraryId.takeIf(String::isNotBlank),
                        libraryIds = libraryId.takeIf(String::isNotBlank)?.let(::setOf).orEmpty(),
                        completion = completion,
                        completions = setOf(completion)
                    )
                }
            }
        }
        try {
            val pages = requestFilters.map { requestFilter ->
                val path = catalogPath(
                    path = "/api/v1/series",
                    query = requestFilter.query,
                    page = page,
                    sort = requestFilter.sort.serverField,
                    order = requestFilter.direction.serverValue,
                    extra = requestFilter.toSeriesQueryParameters()
                )
                val payload = request(path, "GET", null)
                catalogSnapshotStore.saveSeries(
                    serverUrl,
                    requestFilter.query,
                    requestFilter.toString(),
                    page,
                    payload
                )
                val parsed = BookOrbitPayloadParser.parseSeriesCatalogPage(payload, serverBase)
                requestFilter.effectiveLibraryIds.singleOrNull()?.let { libraryId ->
                    parsed.copy(items = parsed.items.map { it.copy(libraryId = libraryId) })
                } ?: parsed
            }
            mergeSeriesCatalogPages(pages)
        } catch (error: Throwable) {
            if (error is AuthenticationRequiredException) throw error
            if (!filter.isActive) catalogSnapshotStore.readSeries(serverUrl, filter.query, filter.toString(), page)?.let { cached ->
                return@withContext BookOrbitPayloadParser.parseSeriesCatalogPage(cached, serverBase)
            }
            throw error
        }
    }

    override suspend fun loadSmartScopes(): List<SmartScope> = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        try {
            val payload = request("/api/v1/smart-scopes", "GET", null)
            catalogSnapshotStore.saveSmartScopes(serverUrl, payload)
            BookOrbitPayloadParser.parseSmartScopes(payload)
        } catch (error: Throwable) {
            if (error is AuthenticationRequiredException) throw error
            catalogSnapshotStore.readSmartScopes(serverUrl)?.let { cached ->
                return@withContext BookOrbitPayloadParser.parseSmartScopes(cached)
            }
            throw error
        }
    }

    override suspend fun loadCollections(): List<BookCollection> = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val collections = try {
            BookOrbitPayloadParser.parseCollections(
                request("/api/v1/collections", "GET", null)
            )
        } catch (error: Exception) {
            if (error is CancellationException || error is AuthenticationRequiredException) throw error
            try {
                browserSnapshotStore.readCollections(serverUrl)?.let { return@withContext it }
            } catch (cacheError: Exception) {
                if (cacheError is CancellationException) throw cacheError
                error.addSuppressed(cacheError)
            }
            throw error
        }
        browserSnapshotStore.saveCollections(serverUrl, collections)
        collections
    }

    override suspend fun loadCollectionBooksPage(collectionId: String, page: Int): LibraryBooksPage =
        withContext(Dispatchers.IO) {
            val serverUrl = getServerUrl().orEmpty()
            val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
            val result = try {
                val payload = request(
                    "/api/v1/collections/${Uri.encode(collectionId)}/books?page=$page&size=100",
                    "GET",
                    null
                )
                val parsed = BookOrbitPayloadParser.parseLibraryBooksPage("", payload, downloads, serverUrl)
                    .withCoverAspectRatios(libraryCoverAspectRatios)
                parsed.copy(
                    isComplete = parsed.total?.let {
                        (page + 1) * (parsed.size ?: parsed.items.size) >= it
                    } ?: (parsed.items.size < (parsed.size ?: 100))
                )
            } catch (error: Exception) {
                if (error is CancellationException || error is AuthenticationRequiredException) throw error
                try {
                    browserSnapshotStore.readCollectionBooksPage(serverUrl, collectionId, page)
                        ?.let {
                            return@withContext it.copy(
                                items = it.items.withCoverAspectRatios(libraryCoverAspectRatios)
                                    .withCurrentDownloads(downloads)
                            )
                        }
                } catch (cacheError: Exception) {
                    if (cacheError is CancellationException) throw cacheError
                    error.addSuppressed(cacheError)
                }
                throw error
            }
            browserSnapshotStore.saveCollectionBooksPage(serverUrl, collectionId, page, result)
            result
        }

    override suspend fun loadSmartScopeBooksPage(scopeId: Long, page: Int): LibraryBooksPage =
        withContext(Dispatchers.IO) {
            val serverUrl = getServerUrl().orEmpty()
            val serverBase = serverBase()
            val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
            try {
                val body = JSONObject().apply {
                    put("sort", JSONArray())
                    put("pagination", JSONObject().apply {
                        put("page", page)
                        put("size", 100)
                    })
                }.toString().toRequestBody(JSON)
                val payload = request(
                    "/api/v1/smart-scopes/$scopeId/books/query",
                    "POST",
                    body
                )
                val parsed = BookOrbitPayloadParser.parseSmartScopeBooksPage(scopeId, payload, downloads, serverBase)
                catalogSnapshotStore.saveScopedBooks(serverUrl, scopeId, page, payload)
                LibraryBooksPage(
                    items = parsed.books.withCoverAspectRatios(libraryCoverAspectRatios),
                    total = parsed.total,
                    page = parsed.page ?: page,
                    size = parsed.size,
                    isComplete = parsed.total?.let { (page + 1) * (parsed.size ?: parsed.books.size) >= it }
                        ?: (parsed.books.size < (parsed.size ?: 100))
                )
            } catch (error: Exception) {
                if (error is CancellationException || error is AuthenticationRequiredException) throw error
                try {
                    val cached = catalogSnapshotStore.readScopedBookPages(serverUrl, scopeId)
                    cachedSmartScopeBooksPage(scopeId, page, cached, downloads, serverBase)
                        ?.let { return@withContext it.withCoverAspectRatios(libraryCoverAspectRatios) }
                } catch (cacheError: Exception) {
                    if (cacheError is CancellationException) throw cacheError
                    error.addSuppressed(cacheError)
                }
                throw error
            }
        }

    override suspend fun loadAuthorsCatalog(query: String?, page: Int): AuthorCatalogPage = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val serverBase = serverBase()
        val path = catalogPath("/api/v1/authors", query, page, "name")
        try {
            val payload = request(path, "GET", null)
            catalogSnapshotStore.saveAuthors(serverUrl, query, page, payload)
            BookOrbitPayloadParser.parseAuthorCatalogPage(payload, serverBase)
        } catch (error: Throwable) {
            if (error is AuthenticationRequiredException) throw error
            catalogSnapshotStore.readAuthors(serverUrl, query, page)?.let { cached ->
                return@withContext BookOrbitPayloadParser.parseAuthorCatalogPage(cached, serverBase)
            }
            throw error
        }
    }

    override suspend fun loadAuthorBooks(authorId: String, page: Int): AuthorBooksPage = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val serverBase = serverBase()
        val encodedAuthorId = java.net.URLEncoder.encode(authorId, Charsets.UTF_8.name())
        val path = catalogPath("/api/v1/authors/$encodedAuthorId/books", null, page, "title")
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        try {
            val payload = request(path, "GET", null)
            catalogSnapshotStore.saveAuthorBooks(serverUrl, authorId, page, payload)
            BookOrbitPayloadParser.parseAuthorBooksPage(authorId, payload, downloads, serverBase)
                .withCoverAspectRatios(libraryCoverAspectRatios)
        } catch (error: Throwable) {
            if (error is AuthenticationRequiredException) throw error
            catalogSnapshotStore.readAuthorBooks(serverUrl, authorId, page)?.let { cached ->
                return@withContext BookOrbitPayloadParser.parseAuthorBooksPage(
                    authorId,
                    cached,
                    downloads,
                    serverBase
                ).withCoverAspectRatios(libraryCoverAspectRatios)
            }
            throw error
        }
    }

    override suspend fun executeAuthenticatedJsonRequest(path: String, method: String, jsonBody: String?): String =
        withContext(Dispatchers.IO) {
            request(path, method, jsonBody?.toRequestBody(JSON))
        }

    override suspend fun loadAnnotations(
        filter: AnnotationsFilter,
        page: Int,
        pageSize: Int
    ): BookAnnotationsPage = withContext(Dispatchers.IO) {
        val responsePage = BookOrbitPayloadParser.parseAnnotations(
            request(annotationsPath(filter, page, pageSize), "GET", null)
        )
        val serverUrl = getServerUrl().orEmpty()
        val pending = annotationMutationQueueStore.readAll().filter { it.serverUrl == serverUrl }
        val mappings = annotationLocalIdMappingStore.readAll()
        overlayPendingAnnotations(responsePage, pending, mappings)
    }

    override suspend fun createAnnotation(
        bookId: String,
        cfi: String?,
        bookFileId: String?,
        text: String,
        color: String,
        style: String,
        note: String?,
        chapterTitle: String?
    ): BookAnnotation = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()
        val localId = LOCAL_ANNOTATION_ID_PREFIX + UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        annotationMutationQueueStore.enqueue(
            AnnotationMutationPayload(
                annotationId = localId,
                serverUrl = serverUrl,
                bookId = bookId,
                op = AnnotationMutationOp.CREATE,
                cfi = cfi,
                bookFileId = bookFileId,
                text = text,
                color = color,
                style = style,
                note = note,
                chapterTitle = chapterTitle,
                updatedAtMillis = now
            )
        )
        enqueueAnnotationSyncWorker()
        BookAnnotation(
            id = localId,
            bookId = bookId,
            cfi = cfi,
            jumpFileId = bookFileId,
            text = text,
            color = color,
            style = style,
            note = note,
            chapterTitle = chapterTitle,
            createdAt = Instant.ofEpochMilli(now).toString()
        )
    }

    override suspend fun updateAnnotation(
        bookId: String,
        annotationId: String,
        note: String?,
        color: String?,
        style: String?
    ) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()
        val resolvedAnnotationId = annotationLocalIdMappingStore.resolve(annotationId)
        annotationMutationQueueStore.enqueue(
            AnnotationMutationPayload(
                annotationId = resolvedAnnotationId,
                serverUrl = serverUrl,
                bookId = bookId,
                op = AnnotationMutationOp.UPDATE,
                note = note,
                noteSpecified = true,
                color = color,
                style = style,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        enqueueAnnotationSyncWorker()
    }

    override suspend fun deleteAnnotation(bookId: String, annotationId: String) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()
        val resolvedAnnotationId = annotationLocalIdMappingStore.resolve(annotationId)
        annotationMutationQueueStore.enqueue(
            AnnotationMutationPayload(
                annotationId = resolvedAnnotationId,
                serverUrl = serverUrl,
                bookId = bookId,
                op = AnnotationMutationOp.DELETE,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        enqueueAnnotationSyncWorker()
    }

    override suspend fun restoreAnnotation(annotationId: String) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()
        val resolvedAnnotationId = annotationLocalIdMappingStore.resolve(annotationId)
        if (resolvedAnnotationId.startsWith(LOCAL_ANNOTATION_ID_PREFIX)) {
            throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_annotation_syncing, "This annotation has not finished syncing yet. Try again once it syncs."))
        }
        request(annotationRestorePath(resolvedAnnotationId), "POST", JSONObject().toString().toRequestBody(JSON))
        Unit
    }

    override suspend fun purgeAnnotation(annotationId: String) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()
        val resolvedAnnotationId = annotationLocalIdMappingStore.resolve(annotationId)
        if (resolvedAnnotationId.startsWith(LOCAL_ANNOTATION_ID_PREFIX)) {
            throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_annotation_syncing, "This annotation has not finished syncing yet. Try again once it syncs."))
        }
        request(annotationPurgePath(resolvedAnnotationId), "DELETE", null)
        Unit
    }

    override suspend fun pendingAnnotationMutationCount(): Int = withContext(Dispatchers.IO) {
        annotationMutationQueueStore.countFor(getServerUrl().orEmpty())
    }

    override suspend fun syncPendingAnnotationMutations(): SyncAttemptResult = withContext(Dispatchers.IO) {
        annotationSyncMutex.withLock {
            val pending = annotationMutationQueueStore.readAll()
            if (pending.isEmpty()) return@withLock SyncAttemptResult.Success

            val currentServerUrl = getServerUrl().orEmpty()
            var authBlocked = false
            var transientFailure = false
            pending.sortedBy { it.updatedAtMillis }.forEach { item ->
                if (authBlocked || item.serverUrl != currentServerUrl) return@forEach
                runCatching { postAnnotationMutation(item) }
                    .onSuccess { result ->
                        if (result != AnnotationMutationPostResult.DEFERRED) {
                            annotationMutationQueueStore.acknowledge(setOf(item.annotationId))
                        }
                    }
                    .onFailure { error ->
                        when (error) {
                            is AuthenticationRequiredException -> authBlocked = true
                            else -> transientFailure = true
                        }
                    }
                    .getOrNull()
            }

            when {
                authBlocked -> SyncAttemptResult.AuthenticationBlocked
                transientFailure -> SyncAttemptResult.TransientFailure
                else -> SyncAttemptResult.Success
            }
        }
    }

    override suspend fun searchBooks(query: String): List<BookSummary> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val serverUrl = getServerUrl().orEmpty()
        val body = JSONObject().apply {
            put("q", query.trim())
            put("sort", JSONArray())
            put("pagination", JSONObject().apply {
                put("page", 0)
                put("size", 100)
            })
        }.toString().toRequestBody(JSON)
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        BookOrbitPayloadParser.parseBooks(
            libraryId = getSelectedLibraryId().orEmpty(),
            payload = request("/api/v1/books/query", "POST", body),
            downloads = downloads,
            serverBase = serverBase()
        ).withCoverAspectRatios(libraryCoverAspectRatios)
    }

    internal suspend fun loadHomeBannerCover(book: BookSummary): ByteArray? = withContext(Dispatchers.IO) {
        val scope = captureCatalogImageRequestScope()
        if (scope.serverUrl.isBlank()) return@withContext null
        val url = bookCoverCandidateUrls(book, scope.serverUrl).firstOrNull() ?: return@withContext null
        loadScopedCover(book, url, scope).bytes.takeIf { it.isNotEmpty() }
    }

    internal suspend fun loadCachedBookCover(book: BookSummary): ByteArray? = withContext(Dispatchers.IO) {
        val scope = captureCatalogImageRequestScope()
        if (scope.serverUrl.isBlank()) return@withContext null
        val candidates = bookCoverCandidateUrls(book, scope.serverUrl)
        CatalogImageCoordinator.cacheMutationMutex.withLock {
            requireCurrentCatalogImageGeneration(scope)
            candidates.firstNotNullOfOrNull { url ->
                val identity = scopedCoverCacheIdentity(
                    scope.cacheScopeId, book.id, coverCacheIdentity(url, book.updatedAtMillis)
                )
                (cachedCover(identity) ?: coverCacheStore.read(scope.serverUrl, book.id, identity))
                    ?.takeIf { it.isNotEmpty() }
                    ?.also { requireCurrentCatalogImageGeneration(scope) }
            }
        }
    }

    override suspend fun loadBookCover(book: BookSummary): ByteArray? = withContext(Dispatchers.IO) {
        val initialScope = captureCatalogImageRequestScope()
        val candidates = bookCoverCandidateUrls(book, initialScope.serverUrl)
        var lastFailure: Throwable? = null
        candidates.forEach { url ->
            val result = try {
                loadScopedCover(book, url, initialScope)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                lastFailure = error
                return@forEach
            }
            if (result.bytes.isNotEmpty()) return@withContext result.bytes
        }
        if (lastFailure is StaleCatalogImageRequestException) throw lastFailure as Throwable
        // No server cover reachable (offline) or none published: use the downloaded file's own.
        localFileCover(book, initialScope)?.let { return@withContext it }
        lastFailure?.let { throw it }
        null
    }

    private suspend fun localFileCover(book: BookSummary, scope: CatalogImageRequestScope): ByteArray? {
        // Audiobooks play directly from their content URI. Copying a potentially multi-gigabyte
        // audio file into the internal reader cache merely to attempt archive cover extraction
        // defeats the purpose of choosing removable storage.
        if (!shouldMaterializeDownloadedFileForCover(book.mediaKind)) return null
        val locator = book.localPath?.takeIf { LocalDownloadAccess(context).exists(it) }
            ?: downloadStore.readAll(scope.serverUrl)
                .filter { it.status == DownloadRecordStatus.COMPLETE }
                .let { records ->
                    records.firstOrNull { it.fileId == book.fileId } ?: records.firstOrNull { it.bookId == book.id }
                }
                ?.localPath?.takeIf { LocalDownloadAccess(context).exists(it) }
            ?: return null
        val file = if (locator.isContentLocator()) {
            runCatching {
                LocalDownloadAccess(context).materialize(
                    locator,
                    book.fileId ?: book.id,
                    book.filename ?: book.format
                )
            }.getOrNull()
        } else {
            File(locator).takeIf(File::isFile)
        } ?: return null
        val identity = scopedCoverCacheIdentity(
            scope.cacheScopeId,
            book.id,
            "local-file:${file.name}#modified=${file.lastModified()}"
        )
        CatalogImageCoordinator.cacheMutationMutex.withLock {
            requireCurrentCatalogImageGeneration(scope)
            coverCacheStore.read(scope.serverUrl, book.id, identity)?.takeIf { it.isNotEmpty() }
                // A sign-out can invalidate the session while the read is in flight.
                ?.also { requireCurrentCatalogImageGeneration(scope) }
        }?.let { return it }
        val bytes = extractLocalCover(file) ?: return null
        CatalogImageCoordinator.cacheMutationMutex.withLock {
            requireCurrentCatalogImageGeneration(scope)
            coverCacheStore.save(scope.serverUrl, book.id, identity, bytes)
        }
        return bytes
    }

    private suspend fun loadScopedCover(
        book: BookSummary,
        url: String,
        initialScope: CatalogImageRequestScope
    ): ScopedCoverLoad {
        val requestKey = listOf(
            initialScope.generation.toString(),
            initialScope.serverUrl,
            initialScope.profileId.orEmpty(),
            book.id,
            coverCacheIdentity(url, book.updatedAtMillis)
        ).joinToString("\u0000")
        return catalogImageRequestLock(requestKey).withLock {
            val scope = captureCatalogImageRequestScope(url)
            if (!initialScope.sameLogicalSession(scope)) throw StaleCatalogImageRequestException()
            val coverIdentity = coverCacheIdentity(url, book.updatedAtMillis)
            val scopedIdentity = scopedCoverCacheIdentity(scope.cacheScopeId, book.id, coverIdentity)
            val cached = CatalogImageCoordinator.cacheMutationMutex.withLock cacheLock@{
                requireCurrentCatalogImageGeneration(scope)
                cachedCover(scopedIdentity)?.let {
                    return@cacheLock ScopedCoverLoad(it, loadedFromNetwork = false)
                }
                coverCacheStore.read(scope.serverUrl, book.id, scopedIdentity)?.let { bytes ->
                    if (bytes.isEmpty()) return@let
                    requireCurrentCatalogImageGeneration(scope)
                    rememberCover(scopedIdentity, bytes)
                    return@cacheLock ScopedCoverLoad(bytes, loadedFromNetwork = false)
                }
                null
            }
            if (cached != null) return@withLock cached
            val response = requestBytes(url, scope)
            if (response.bytes.isEmpty()) {
                return@withLock ScopedCoverLoad(response.bytes, loadedFromNetwork = true)
            }
            val responseIdentity = scopedCoverCacheIdentity(
                response.scope.cacheScopeId,
                book.id,
                coverIdentity
            )
            requireCurrentCatalogImageScope(response.scope)
            CatalogImageCoordinator.cacheMutationMutex.withLock {
                requireCurrentCatalogImageGeneration(response.scope)
                coverCacheStore.save(
                    response.scope.serverUrl,
                    book.id,
                    responseIdentity,
                    response.bytes
                )
                rememberCover(responseIdentity, response.bytes)
            }
            ScopedCoverLoad(response.bytes, loadedFromNetwork = true)
        }
    }

    internal suspend fun warmCoverCacheBatch(
        expectedServerUrl: String,
        libraryId: String,
        startIndex: Int,
        maxDownloads: Int
    ): Int? = withContext(Dispatchers.IO) {
        if (getServerUrl().orEmpty() != expectedServerUrl) return@withContext null
        val books = libraryCatalogStore.read(expectedServerUrl, libraryId)?.books
            ?: return@withContext null
        var index = startIndex.coerceIn(0, books.size)
        var downloaded = 0
        while (index < books.size && downloaded < maxDownloads.coerceAtLeast(1)) {
            if (getServerUrl().orEmpty() != expectedServerUrl) return@withContext null
            val book = books[index]
            val url = book.coverUrl?.let(::coverThumbnailUrl)
            if (url != null) {
                try {
                    val scope = captureCatalogImageRequestScope(url)
                    if (scope.serverUrl != expectedServerUrl) return@withContext null
                    val result = loadScopedCover(book, url, scope)
                    if (result.bytes.isNotEmpty() && result.loadedFromNetwork) downloaded += 1
                } catch (_: StaleCatalogImageRequestException) {
                    return@withContext null
                } catch (error: HttpRequestException) {
                    if (error.code != 404) throw error
                }
            }
            index += 1
        }
        index.takeIf { it < books.size }
    }

    internal suspend fun warmOfflineCacheBatch(
        expectedServerUrl: String,
        libraryId: String,
        startIndex: Int,
        maxItems: Int,
        includeDetails: Boolean,
        includeCovers: Boolean
    ): OfflineCacheBatchResult? = withContext(Dispatchers.IO) {
        if (getServerUrl().orEmpty() != expectedServerUrl) return@withContext null
        val books = libraryCatalogStore.read(expectedServerUrl, libraryId)?.books
            ?: return@withContext null
        var index = startIndex.coerceIn(0, books.size)
        var processed = 0
        var downloaded = 0
        var skipped = 0
        var unavailable = 0
        var failed = 0
        while (index < books.size && processed < maxItems.coerceAtLeast(1)) {
            if (getServerUrl().orEmpty() != expectedServerUrl) return@withContext null
            val book = books[index]
            if (includeDetails) {
                if (bookDetailCacheStore.read(
                        expectedServerUrl,
                        book.id,
                        book.fileId,
                        book.updatedAtMillis
                    ) != null
                ) {
                    skipped += 1
                } else {
                    try {
                        fetchAuthoritativeBookDetail(book)
                        downloaded += 1
                    } catch (error: HttpRequestException) {
                        when {
                            error.code == 404 -> unavailable += 1
                            isRetryableOfflineCacheError(error) -> throw error
                            else -> failed += 1
                        }
                    }
                }
            }
            if (includeCovers) {
                val url = book.coverUrl?.let(::coverThumbnailUrl)
                if (url == null) {
                    unavailable += 1
                } else {
                    try {
                        val scope = captureCatalogImageRequestScope(url)
                        if (scope.serverUrl != expectedServerUrl) return@withContext null
                        val result = loadScopedCover(book, url, scope)
                        when {
                            result.bytes.isEmpty() -> unavailable += 1
                            result.loadedFromNetwork -> downloaded += 1
                            else -> skipped += 1
                        }
                    } catch (_: StaleCatalogImageRequestException) {
                        return@withContext null
                    } catch (error: HttpRequestException) {
                        when {
                            error.code == 404 -> unavailable += 1
                            isRetryableOfflineCacheError(error) -> throw error
                            else -> failed += 1
                        }
                    }
                }
            }
            processed += 1
            index += 1
        }
        OfflineCacheBatchResult(
            nextIndex = index.takeIf { it < books.size },
            processed = processed,
            downloaded = downloaded,
            skipped = skipped,
            unavailable = unavailable,
            failed = failed
        )
    }

    override suspend fun loadCatalogImage(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val scope = captureCatalogImageRequestScope(url)
        runCatching { requestBytes(url, scope).bytes }.getOrElse { error ->
            if (error is HttpRequestException && error.code == 404 && url.endsWith("/cover")) {
                val fallbackUrl = url.removeSuffix("/cover") + "/thumbnail"
                val fallbackScope = captureCatalogImageRequestScope(fallbackUrl)
                if (!scope.sameLogicalSession(fallbackScope)) throw StaleCatalogImageRequestException()
                requestBytes(fallbackUrl, fallbackScope).bytes
            } else {
                throw error
            }
        }
    }

    override suspend fun loadBookDetail(book: BookSummary): BookDetailInfo = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val cached = bookDetailCacheStore.read(serverUrl, book.id, book.fileId, book.updatedAtMillis)
        try {
            fetchAuthoritativeBookDetail(book)
        } catch (error: Throwable) {
            if (error is CancellationException || error is AuthenticationRequiredException) throw error
            cached ?: throw error
        }
    }

    override suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? = withContext(Dispatchers.IO) {
        bookDetailCacheStore.readLatest(
            serverUrl = getServerUrl().orEmpty(),
            bookId = book.id,
            fileId = book.fileId
        )
    }

    override suspend fun loadReaderProgress(
        book: BookSummary,
        availableFiles: List<BookFileOption>
    ): BookSummary = fetchReaderProgress(
        book.copy(serverProgressPercent = null, serverProgressPageIndex = null),
        availableFiles
    )

    private suspend fun fetchReaderProgress(
        book: BookSummary,
        availableFiles: List<BookFileOption>
    ): BookSummary = withContext(Dispatchers.IO) {
        if (book.fileId == null) return@withContext book
        if (book.mediaKind == MediaKind.AUDIO) {
            val manifest = runCatching {
                BookOrbitPayloadParser.parseAudiobookManifest(
                    request("/api/v1/audiobooks/${book.id}/manifest", "GET", null)
                )
            }.getOrNull() ?: return@withContext book
            val state = try {
                BookOrbitPayloadParser.parseAudiobookPlaybackState(
                    request("/api/v1/audiobooks/${book.id}/playback-state", "GET", null)
                )
            } catch (error: HttpRequestException) {
                if (error.code == 404) return@withContext book
                throw error
            } ?: return@withContext book
            val assetIndex = manifest.assets.sortedBy { it.sequence }
                .indexOfFirst { it.assetId == state.assetId }
            val matchedFile = availableFiles
                .filter { it.mediaKind == MediaKind.AUDIO }
                .getOrNull(assetIndex)
                ?: return@withContext book
            return@withContext matchedFile.book.copy(
                audioChapters = book.audioChapters,
                progressPositionMs = state.positionMs,
                progressPercent = state.percentage
            )
        }
        val path = "/api/v1/books/${book.id}/progress"
        val payload = try {
            request(path, "GET", null)
        } catch (error: HttpRequestException) {
            if (error.code == 404) return@withContext book
            throw error
        }
        BookOrbitPayloadParser.parseReaderProgress(book, payload, availableFiles)
    }

    private suspend fun fetchAuthoritativeBookDetail(book: BookSummary): BookDetailInfo {
        val serverUrl = getServerUrl().orEmpty()
        val parsedDetail = BookOrbitPayloadParser.parseBookDetail(
            fallback = book,
            payload = request("/api/v1/books/${book.id}", "GET", null),
            downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId },
            serverBase = serverBase()
        )
        val detail = if (parsedDetail.book.mediaKind == MediaKind.AUDIO) {
            runCatching {
                applyAudiobookManifest(
                    detail = parsedDetail,
                    manifest = BookOrbitPayloadParser.parseAudiobookManifest(
                        request("/api/v1/audiobooks/${book.id}/manifest", "GET", null)
                    ),
                    serverBase = serverBase()
                )
            }.getOrElse { parsedDetail }
        } else {
            parsedDetail
        }
        val readingActivity = if (
            book.readStatus == BookReadStatus.READING ||
            book.readStatus == BookReadStatus.REREADING ||
            book.progressPercent?.let { it > 0f } == true
        ) {
            try {
                loadBookReadingActivitySuspending(
                    bookId = book.id,
                    audioFileIds = detail.availableFiles
                        .filter { it.mediaKind == MediaKind.AUDIO }
                        .mapNotNull { it.fileId }
                ) { path -> request(path, "GET", null) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: AuthenticationRequiredException) {
                throw error
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val progressSourceFileId = readingActivity?.fileId ?: book.progressSourceFileId
        val progressSourceFile = detail.availableFiles.firstOrNull { it.fileId == progressSourceFileId }
        val sourcedDetail = detail.copy(
            book = detail.book.copy(
                lastReadAtMillis = readingActivity?.lastReadAtMillis ?: detail.book.lastReadAtMillis,
                progressSourceFileId = progressSourceFileId,
                progressSourceFormat = progressSourceFile?.book?.let { source ->
                    BookOrbitPayloadParser.progressSourceFormatLabel(source.format, source.mediaKind)
                } ?: book.progressSourceFormat,
                progressSourcePercent = readingActivity?.progressPercent ?: book.progressSourcePercent
            )
        )
        bookDetailCacheStore.save(serverUrl, book.id, book.fileId, sourcedDetail, book.updatedAtMillis)
        return sourcedDetail
    }

    private fun applyAudiobookManifest(
        detail: BookDetailInfo,
        manifest: AudiobookManifest,
        serverBase: String
    ): BookDetailInfo {
        val audioOptions = detail.availableFiles.filter { it.mediaKind == MediaKind.AUDIO }
        val assets = manifest.assets.sortedBy { it.sequence }
        val options = detail.availableFiles.map { option ->
            val audioIndex = audioOptions.indexOf(option)
            val asset = assets.getOrNull(audioIndex)
            if (asset == null) {
                option
            } else {
                option.copy(
                    durationMs = asset.durationMs ?: option.durationMs,
                    audioAssetId = asset.assetId,
                    audioManifestRevision = manifest.revision,
                    book = option.book.copy(
                        streamUrl = buildAudiobookAssetUrl(
                            serverBase = serverBase,
                            bookId = detail.book.id,
                            assetId = asset.assetId
                        ),
                        audioAssetId = asset.assetId,
                        audioManifestRevision = manifest.revision,
                        audioChapters = manifest.chapters.ifEmpty { option.book.audioChapters }
                    )
                )
            }
        }
        val selected = options.firstOrNull { it.fileId == detail.book.fileId }
        return detail.copy(
            book = selected?.book ?: detail.book.copy(
                audioChapters = manifest.chapters.ifEmpty { detail.book.audioChapters }
            ),
            availableFiles = options,
            durationSeconds = manifest.totalDurationMs.takeIf { it > 0L }?.div(1_000L)
                ?: detail.durationSeconds
        )
    }

    override suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo = withContext(Dispatchers.IO) {
        require(rating == null || rating.isFinite() && rating in 0.5..5.0 && rating * 2.0 % 1.0 == 0.0) {
            "Rating must be null or a half-star value from 0.5 through 5."
        }
        val id = book.id.toLongOrNull() ?: book.id
        val personalRatingBody = JSONObject().put("rating", rating ?: JSONObject.NULL).toString().toRequestBody(JSON)
        try {
            request("/api/v1/books/$id/personal-rating", "PATCH", personalRatingBody)
        } catch (error: HttpRequestException) {
            if (error.code != 404 || (rating != null && rating % 1.0 != 0.0)) throw error
            val legacyBody = JSONObject()
                .put("bookIds", JSONArray().put(id))
                .put("rating", rating ?: JSONObject.NULL)
                .toString()
                .toRequestBody(JSON)
            request("/api/v1/books/bulk-set-rating", "POST", legacyBody)
        }
        val detail = fetchAuthoritativeBookDetail(book)
        if (detail.userRating != rating) {
            throw UserFacingException(
                providerErrorMessage(context, R.string.perror_bookorbit_rating_rejected, "BookOrbit did not accept the rating; rating metadata may be locked.")
            )
        }
        detail
    }

    override suspend fun getCawpileRatingAvailability(): CawpileRatingAvailability = withContext(Dispatchers.IO) {
        try {
            val appInfo = request("/api/v1/app-info", "GET", null)
            val authMe = request("/api/v1/auth/me", "GET", null)
            BookOrbitPayloadParser.parseCawpileRatingAvailability(appInfo, authMe)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            CawpileRatingAvailability()
        }
    }

    override suspend fun setBookCawpile(book: BookSummary, rating: CawpileRating): BookDetailInfo = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("variant", rating.variant.wireValue)
            .put("scores", JSONObject(rating.scores.asWireMap()))
            .toString()
            .toRequestBody(JSON)
        request("/api/v1/books/${book.id}/cawpile", "PUT", body)
        val detail = fetchAuthoritativeBookDetail(book)
        if (detail.cawpile != rating) {
            throw UserFacingException("BookOrbit did not confirm the saved CAWPILE scores.")
        }
        detail
    }

    override suspend fun clearBookCawpile(book: BookSummary): BookDetailInfo = withContext(Dispatchers.IO) {
        request("/api/v1/books/${book.id}/cawpile", "DELETE", null)
        val detail = fetchAuthoritativeBookDetail(book)
        if (detail.cawpile != null) {
            throw UserFacingException("BookOrbit did not confirm that the CAWPILE scores were cleared.")
        }
        detail
    }

    override suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        val pages = loadCompleteSeriesPages { page ->
            BookOrbitPayloadParser.parseSeriesBooksPage(
                seriesId = seriesId,
                payload = request(
                    "/api/v1/series/$seriesId/books?page=$page&size=100&sort=seriesIndex&order=asc",
                    "GET",
                    null
                ),
                downloads = downloads,
                serverBase = serverBase()
            )
        }
        val libraries = BookOrbitPayloadParser.parseLibraries(
            request("/api/v1/libraries", "GET", null)
        )
        rememberLibraryCoverAspectRatios(libraries)
        val libraryBooks = libraries.flatMap { library ->
            val encodedLibraryId = java.net.URLEncoder.encode(library.id, Charsets.UTF_8.name())
            loadCompleteSeriesPages { page ->
                BookOrbitPayloadParser.parseSeriesBooksPage(
                    seriesId = seriesId,
                    payload = request(
                        "/api/v1/series/$seriesId/books?page=$page&size=100&sort=seriesIndex&order=asc&libraryId=$encodedLibraryId",
                        "GET",
                        null
                    ),
                    downloads = downloads,
                    serverBase = serverBase(),
                    libraryId = library.id
                )
            }.flatMap { it.books }
                .map { it.copy(coverAspectRatio = library.coverAspectRatio) }
        }
        val firstPage = requireNotNull(pages.firstOrNull())
        val responseTotal = pages.mapNotNull { it.total }.maxOrNull()
        val metadataBookCount = firstPage.seriesInfo.metadataBookCount
        val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (isDebuggable && responseTotal != null && metadataBookCount != null && responseTotal != metadataBookCount) {
            Log.d(
                "BookOrbit",
                "Series $seriesId reports total=$responseTotal but seriesInfo.bookCount=$metadataBookCount"
            )
        }
        val completeDetail = firstPage.seriesInfo.copy(
            bookCount = responseTotal ?: firstPage.seriesInfo.bookCount,
            responseTotal = responseTotal ?: firstPage.seriesInfo.responseTotal,
            books = mergeSeriesBooksWithLibraryOwnership(
                unscopedBooks = mergeSeriesBooks(pages),
                libraryBooks = libraryBooks
            )
        )
        completeDetail.copy(
            firstBook = completeDetail.books.firstOrNull()?.let { first ->
                runCatching {
                    BookOrbitPayloadParser.parseBookDetail(
                        fallback = first,
                        payload = request("/api/v1/books/${first.id}", "GET", null),
                        downloads = downloads,
                        serverBase = serverBase()
                    )
                }.getOrNull()
            }
        )
    }

    override suspend fun loadCachedBrowserState(libraryId: String?): BrowserState? = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val snapshot = browserSnapshotStore.read(serverUrl)
            // No catalog snapshot (never synced, or cleared): downloaded books are still readable,
            // so offer them instead of a login screen that cannot reach the server.
            ?: return@withContext offlineDownloadsBrowserState(serverUrl, loadLocalBooks())
        rememberLibraryCoverAspectRatios(snapshot.libraries)
        val downloads = downloadStore.readAll(serverUrl).associateBy { it.fileId }
        val selectedLibraryId = resolveSelectedLibraryId(
            preferredId = libraryId
                ?: getSelectedLibraryId()
                ?: snapshot.selectedLibraryId,
            libraries = snapshot.libraries
        )
        val cachedCatalog = selectedLibraryId?.let { libraryCatalogStore.read(serverUrl, it) }
        val books = cachedCatalog?.books
            ?: selectedLibraryId?.let { snapshot.booksByLibraryId[it] }
            .orEmpty()
        val homeBooks = libraryCatalogStore.readAllBooks(serverUrl)
            .ifEmpty { snapshot.booksByLibraryId.values.flatten() }
        BrowserState(
            serverUrl = serverUrl,
            libraries = snapshot.libraries,
            selectedLibraryId = selectedLibraryId,
            books = books.withCoverAspectRatios(libraryCoverAspectRatios).withCurrentDownloads(downloads),
            homeBooks = homeBooks.withCoverAspectRatios(libraryCoverAspectRatios).withCurrentDownloads(downloads),
            booksTotal = cachedCatalog?.total ?: books.size,
            booksSeriesTotal = cachedCatalog?.seriesTotal,
            booksPageSize = cachedCatalog?.pageSize,
            isCatalogComplete = cachedCatalog != null,
            catalogRefreshedAtMillis = cachedCatalog?.refreshedAtMillis,
            libraryJumpBuckets = cachedCatalog?.jumpBuckets.orEmpty(),
            debugPendingProgressCount = pendingProgressCount()
        )
    }

    override suspend fun buildReaderState(book: BookSummary, localOnly: Boolean): ReaderState =
        buildReaderState(book, localOnly, serverProgressFetched = false)

    override suspend fun buildReaderState(
        book: BookSummary,
        localOnly: Boolean,
        serverProgressFetched: Boolean
    ): ReaderState = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val localResolution = resolveReadableFile(book, allowRemoteCache = !localOnly)
        val localFile = localResolution.file
        val streamUrl = localResolution.streamLocator ?: buildReaderStreamUrl(
            fileId = book.fileId,
            serverBase = serverBase(),
            localOnly = localOnly
        )
        val comicPagesUrl = buildComicPagesUrl(
            fileId = book.fileId,
            serverBase = serverBase(),
            localOnly = localOnly,
            mediaKind = book.mediaKind
        )
        ensureReaderCanOpen(
            book = book,
            localFile = localFile,
            streamUrl = streamUrl,
            comicPagesUrl = comicPagesUrl,
            comicExtractionError = localResolution.comicExtractionError,
            localFileError = localResolution.localFileError
        )
        val localProgress = latestLocalProgress(serverUrl, book.id, book.fileId, book.mediaKind)
        val serverPageFetched = book.hasFreshServerPage(serverProgressFetched)
        val restoredProgress = resolveRestoredReaderProgress(
            book = book,
            localProgress = localProgress,
            serverPageFetched = serverPageFetched
        )
        rememberServerProgressAsSynced(book, localProgress, restoredProgress, serverPageFetched)
        ReaderState(
            book = if (localFile != null) book.copy(localPath = localFile.absolutePath) else book,
            localFile = localFile,
            streamUrl = streamUrl,
            comicPagesUrl = comicPagesUrl,
            lastKnownPosition = restoredProgress.positionMs,
            pageIndex = restoredProgress.pageIndex,
            followInitialPage = readerFollowsInitialPage(
                mediaKind = book.mediaKind,
                restored = restoredProgress,
                localProgress = localProgress,
                serverPageFetched = serverPageFetched
            ),
            readerPageIndex = 0,
            progressPercent = restoredProgress.progressPercent,
            lastReportedProgressPercent = normalizeStoredProgressPercent(localProgress?.progress?.progressPercent)
        )
    }

    override suspend fun buildComicReaderState(
        book: BookSummary,
        localOnly: Boolean,
        sourcePreference: ComicReaderSourcePreference
    ): ReaderState = when (sourcePreference) {
        ComicReaderSourcePreference.AUTOMATIC -> buildReaderState(book, localOnly)
        ComicReaderSourcePreference.LOCAL_ONLY -> buildReaderState(book, localOnly = true)
        ComicReaderSourcePreference.REMOTE_ONLY -> withContext(Dispatchers.IO) {
            if (localOnly) {
                throw UserFacingException("The selected comic source is not available offline.")
            }
            val remoteBook = book.copy(localPath = null)
            val streamUrl = buildReaderStreamUrl(
                fileId = remoteBook.fileId,
                serverBase = serverBase(),
                localOnly = false
            )
            val comicPagesUrl = buildComicPagesUrl(
                fileId = remoteBook.fileId,
                serverBase = serverBase(),
                localOnly = false,
                mediaKind = remoteBook.mediaKind
            )
            ensureReaderCanOpen(
                book = remoteBook,
                localFile = null,
                streamUrl = streamUrl,
                comicPagesUrl = comicPagesUrl
            )
            val localProgress = latestLocalProgress(
                getServerUrl().orEmpty(),
                remoteBook.id,
                remoteBook.fileId,
                remoteBook.mediaKind
            )
            // Adjacent-volume opens don't say whether the server's progress was read for them, so
            // they keep the further progress and the reader's saved locator.
            val restoredProgress = resolveRestoredReaderProgress(
                book = remoteBook,
                localProgress = localProgress,
                serverPageFetched = false
            )
            ReaderState(
                book = remoteBook,
                streamUrl = streamUrl,
                comicPagesUrl = comicPagesUrl,
                comicPageCount = remoteBook.readerPageCount,
                lastKnownPosition = restoredProgress.positionMs,
                pageIndex = restoredProgress.pageIndex,
                readerPageIndex = remoteBook.readerPageIndex ?: 0,
                progressPercent = restoredProgress.progressPercent,
                lastReportedProgressPercent = normalizeStoredProgressPercent(localProgress?.progress?.progressPercent),
                serverProgressAuthoritative = true,
                initialLocatorJson = remoteBook.readerLocatorJson
            )
        }
    }

    override suspend fun prepareEpubImageLibrarySource(
        book: BookSummary,
        allowRemoteCache: Boolean
    ): EpubImageLibrarySourceResult = withContext(Dispatchers.IO) {
        if (book.mediaKind != MediaKind.EPUB) {
            return@withContext EpubImageLibrarySourceResult.Unavailable(
                context.getString(R.string.polish_selected_file_not_epub)
            )
        }
        val resolution = resolveReadableFile(book, allowRemoteCache = allowRemoteCache)
        epubImageLibrarySourceResult(
            localFile = resolution.file,
            localFileError = resolution.localFileError,
            fileId = book.fileId,
            allowRemoteCache = allowRemoteCache,
            context = context
        )
    }

    override suspend fun saveActiveReader(
        book: BookSummary,
        launchMode: ReaderLaunchMode
    ) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext
        val storageScopeId = downloadStorageScopeId(context, serverUrl, scope.profileId)
            ?: return@withContext
        activeReaderStore.save(
            scope = scope,
            storageScopeId = storageScopeId,
            book = book,
            launchMode = launchMode
        )
        book.fileId?.let { downloadStore.markAccessed(serverUrl, it) }
        Unit
    }

    override suspend fun clearActiveReader(): Unit = withContext(Dispatchers.IO) {
        resolveEpubReaderScope(context)?.let { activeReaderStore.clear(it) }
        Unit
    }

    override suspend fun saveEpubReaderPosition(book: BookSummary) = withContext(Dispatchers.IO) {
        if (book.mediaKind != MediaKind.EPUB || book.readerPageIndex == null) return@withContext
        val serverUrl = getServerUrl().orEmpty()
        val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext
        val file = book.localPath?.let(::File)?.takeIf { it.isFile } ?: return@withContext
        val identity = runCatching {
            epubReaderPositionIdentity(scope, book.id, book.fileId, file)
        }.getOrNull() ?: return@withContext
        epubReaderPositionStore.importIfAbsent(
            identity.copy(
                chapterIndex = book.progressPageIndex ?: 0,
                pageIndex = book.readerPageIndex,
                pageCount = book.readerPageCount ?: 1,
                updatedAtMillis = System.currentTimeMillis(),
                locatorJson = book.readerLocatorJson,
                progressPercent = book.progressPercent
            )
        )
    }

    override suspend fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) = withContext(Dispatchers.IO) {
        if (status == BookReadStatus.UNREAD) {
            resetBookReadingState(book)
            return@withContext
        }
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()

        progressSyncMutex.withLock {
            request(
                "/api/v1/books/${book.id}/status",
                "PATCH",
                buildBookReadingStatusPayload(status).toString().toRequestBody(JSON)
            )
            queueStore.removeForBook(serverUrl, book.id)
        }

        val completedAtMillis = if (status.isCompletedStatus()) System.currentTimeMillis() else null
        bookDetailCacheStore.remove(serverUrl, book.id, book.fileId)
        libraryCatalogStore.setBookReadingStatus(
            serverUrl = serverUrl,
            bookId = book.id,
            status = status,
            isRead = status.isCompletedStatus(),
            lastReadAtMillis = completedAtMillis
        )
        browserSnapshotStore.setBookReadingStatus(
            serverUrl = serverUrl,
            bookId = book.id,
            status = status,
            isRead = status.isCompletedStatus(),
            lastReadAtMillis = completedAtMillis
        )
        downloadStore.updateBookReadingState(
            serverUrl = serverUrl,
            bookId = book.id,
            completed = status.isCompletedStatus(),
            accessedAtMillis = completedAtMillis
        )
        Unit
    }
    override suspend fun markBookAsRead(book: BookSummary) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()

        // A queued progress update posts a status of "reading". Let any active replay
        // finish, send the explicit "read" status, then discard older updates before
        // releasing the lock so a background worker cannot undo the user's choice.
        progressSyncMutex.withLock {
            request(
                "/api/v1/books/${book.id}/status",
                "PATCH",
                buildMarkedReadStatusPayload().toString().toRequestBody(JSON)
            )
            queueStore.removeForBook(serverUrl, book.id)
        }

        val markedAtMillis = System.currentTimeMillis()
        bookDetailCacheStore.remove(serverUrl, book.id, book.fileId)
        libraryCatalogStore.markBookAsRead(serverUrl, book.id, markedAtMillis)
        browserSnapshotStore.markBookAsRead(serverUrl, book.id, markedAtMillis)
        downloadStore.updateBookReadingState(
            serverUrl = serverUrl,
            bookId = book.id,
            completed = true,
            accessedAtMillis = markedAtMillis
        )
        Unit
    }

    override suspend fun resetBookReadingState(book: BookSummary) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) throw AuthenticationRequiredException()
        val progressResetRequest = buildProgressResetRequest(book)
            ?: throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_reset_progress_no_file, "Unable to reset progress because this book has no valid file ID."))

        // A worker may already be replaying an older progress event. Serialize the clear
        // behind that replay, then remove every queued/acknowledged marker before another
        // worker can put the title back into Reading. These endpoints are available to
        // ordinary users; BookOrbit's full reset-reading-state endpoint is metadata-admin only.
        progressSyncMutex.withLock {
            request(
                progressResetRequest.path,
                progressResetRequest.method,
                progressResetRequest.payload?.toString()?.toRequestBody(JSON)
            )
            request(
                "/api/v1/books/${book.id}/status",
                "PATCH",
                buildUnreadStatusPayload().toString().toRequestBody(JSON)
            )
            queueStore.removeForBook(serverUrl, book.id)
            lastSyncedProgressStore.removeForBook(serverUrl, book.id)
        }

        resolveEpubReaderScope(context, serverUrl)?.let { scope ->
            activeReaderStore.clearIfMatches(scope, book.id)
        }
        bookDetailCacheStore.remove(serverUrl, book.id, book.fileId)
        libraryCatalogStore.resetBookReadingState(serverUrl, book.id)
        browserSnapshotStore.resetBookReadingState(serverUrl, book.id)
        downloadStore.updateBookReadingState(
            serverUrl = serverUrl,
            bookId = book.id,
            completed = false
        )
        Unit
    }

    override suspend fun restoreActiveReaderState(localOnly: Boolean): ReaderState? = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank()) {
            return@withContext null
        }
        val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext null
        val savedSession = activeReaderStore.readSession(scope) ?: return@withContext null
        restoreActiveReaderState(savedSession, localOnly)
    }

    override suspend fun restoreActiveReaderState(
        session: com.vangeaux.lagrange.core.ActiveReaderSession,
        localOnly: Boolean
    ): ReaderState? = withContext(Dispatchers.IO) {
        val serverUrl = session.serverUrl
        val scope = resolveEpubReaderScope(context, serverUrl) ?: return@withContext null
        if (
            session.profileId != scope.profileId ||
            session.providerId != scope.providerId ||
            session.accountScope != scope.accountScope ||
            session.storageScopeId != downloadStorageScopeId(context, serverUrl, scope.profileId)
        ) return@withContext null
        val savedBook = session.book
        var bookForRestore = savedBook
        var audioFiles = emptyList<BookFileOption>()
        var audioTotalDurationMs: Long? = null
        var queuedAudioProgress: ProgressUpdate? = null
        if (!localOnly && savedBook.mediaKind == MediaKind.AUDIO) {
            val detail = runCatching { loadBookDetail(savedBook) }.getOrNull()
            audioTotalDurationMs = detail?.durationSeconds
                ?.takeIf { it > 0L }
                ?.let { seconds -> seconds.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L }
            audioFiles = detail
                ?.availableFiles
                ?.let { options ->
                    AudiobookTimeline.selectedPlaybackAudioFiles(options, savedBook.fileId)
                }
                .orEmpty()
            if (audioFiles.isNotEmpty()) {
                val detailBook = requireNotNull(detail).book
                bookForRestore = runCatching {
                    loadReaderProgress(detailBook, audioFiles)
                }.getOrDefault(detailBook)
                queuedAudioProgress = queueStore.readAll()
                    .asSequence()
                    .filter { update ->
                        update.serverUrl == serverUrl &&
                            update.bookId == savedBook.id &&
                            update.mediaKind == MediaKind.AUDIO
                    }
                    .maxByOrNull { it.updatedAtMillis }
                val queuedFile = queuedAudioProgress
                    ?.fileId
                    ?.let { fileId -> audioFiles.firstOrNull { it.fileId == fileId } }
                if (queuedFile != null) {
                    bookForRestore = bookForRestore.copy(
                        fileId = queuedFile.book.fileId,
                        streamUrl = queuedFile.book.streamUrl,
                        format = queuedFile.book.format,
                        localPath = queuedFile.book.localPath
                    )
                }
            }
        } else if (localOnly && savedBook.mediaKind == MediaKind.AUDIO) {
            val records = downloadStore.readAll(serverUrl)
                .filter { it.bookId == savedBook.id && it.mediaKind == MediaKind.AUDIO }
            val localPathsByFileId = records.associate { it.fileId to it.localPath }
            var cachedDetail: BookDetailInfo? = null
            for (record in records) {
                cachedDetail = bookDetailCacheStore.readLatest(serverUrl, savedBook.id, record.fileId)
                if (cachedDetail != null) break
            }
            audioTotalDurationMs = cachedDetail?.durationSeconds
                ?.takeIf { it > 0L }
                ?.let { seconds -> seconds.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L }
            audioFiles = cachedDetail
                ?.let { detail ->
                    AudiobookTimeline.selectedPlaybackAudioFiles(
                        detail.availableFiles,
                        savedBook.fileId
                    ).map { option ->
                        option.copy(
                            book = option.book.copy(
                                localPath = localPathsByFileId[option.fileId],
                                streamUrl = null
                            )
                        )
                    }
                }
                .orEmpty()
                .ifEmpty {
                    records.map { record ->
                        BookFileOption(
                            book = savedBook.copy(
                                fileId = record.fileId,
                                localPath = record.localPath,
                                format = record.mimeType,
                                mediaKind = record.mediaKind
                            ),
                            filename = record.filename
                                ?: LocalDownloadAccess(context).displayName(record.localPath)
                        )
                    }
                }
            val selectedRecord = savedBook.fileId?.let { fileId -> records.firstOrNull { it.fileId == fileId } }
            if (selectedRecord != null) {
                bookForRestore = savedBook.copy(
                    fileId = selectedRecord.fileId,
                    localPath = selectedRecord.localPath,
                    format = selectedRecord.mimeType,
                    mediaKind = selectedRecord.mediaKind,
                    streamUrl = null
                )
            }
        }
        val localResolution = resolveReadableFile(bookForRestore, allowRemoteCache = !localOnly)
        val localFile = localResolution.file
        if (localOnly && localFile == null && localResolution.streamLocator == null) {
            return@withContext null
        }
        val streamUrl = localResolution.streamLocator ?: buildReaderStreamUrl(
            fileId = bookForRestore.fileId,
            serverBase = serverBase(),
            localOnly = localOnly
        )
        val comicPagesUrl = buildComicPagesUrl(
            fileId = bookForRestore.fileId,
            serverBase = serverBase(),
            localOnly = localOnly,
            mediaKind = bookForRestore.mediaKind
        )
        if (localOnly && savedBook.mediaKind == MediaKind.COMIC && localFile?.let(ReaderFileValidator::canRenderComicLocally) != true) {
            return@withContext null
        }
        runCatching {
            ensureReaderCanOpen(
                book = bookForRestore,
                localFile = localFile,
                streamUrl = streamUrl,
                comicPagesUrl = comicPagesUrl,
                comicExtractionError = localResolution.comicExtractionError,
                localFileError = localResolution.localFileError
            )
        }.getOrElse {
            return@withContext null
        }
        // The saved session's book holds this device's own progress from the reader, not progress
        // fetched from the server for this open, so the further one wins as before, and the reader
        // keeps its own saved locator (followInitialPage stays false).
        val restoredProgress = resolveRestoredReaderProgress(
            book = bookForRestore,
            localProgress = queuedAudioProgress?.let { LocalReaderProgress(it, queued = true) }
                ?: latestLocalProgress(
                    serverUrl,
                    bookForRestore.id,
                    bookForRestore.fileId,
                    bookForRestore.mediaKind
                ),
            serverPageFetched = false
        )
        ReaderState(
            book = if (localFile != null) {
                bookForRestore.copy(localPath = localFile.absolutePath)
            } else {
                bookForRestore
            },
            localFile = localFile,
            streamUrl = streamUrl,
            comicPagesUrl = comicPagesUrl,
            lastKnownPosition = restoredProgress.positionMs,
            pageIndex = restoredProgress.pageIndex,
            readerPageIndex = savedBook.readerPageIndex ?: 0,
            progressPercent = restoredProgress.progressPercent,
            initialLocatorJson = bookForRestore.readerLocatorJson,
            launchMode = session.launchMode,
            audioFiles = audioFiles,
            audioTotalDurationMs = audioTotalDurationMs
        )
    }

    override suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String?,
        onProgress: (Float?) -> Unit
    ): DownloadedBookFile = withContext(Dispatchers.IO) {
        val fileId = book.fileId ?: throw UserFacingException(
            providerErrorMessage(
                context,
                R.string.perror_bookorbit_missing_download_file,
                "This title is missing a downloadable file."
            )
        )
        val serverUrl = getServerUrl().orEmpty()
        val profileId = currentProfileId().orEmpty()
        val currentStorageScopeId = downloadStorageScopeId(context, serverUrl, profileId)
            ?: throw AuthenticationRequiredException()
        val effectiveStorageScopeId = storageScopeId ?: currentStorageScopeId
        if (effectiveStorageScopeId != currentStorageScopeId) throw AuthenticationRequiredException()
        fun requireCapturedAccountScope() {
            if (downloadStorageScopeId(context, serverUrl, profileId) != effectiveStorageScopeId) {
                throw AuthenticationRequiredException()
            }
        }
        val existingRecord = downloadStore.find(serverUrl, fileId, effectiveStorageScopeId)
        val scheduledAttempt = downloadStore.findAttempt(serverUrl, fileId, effectiveStorageScopeId)
        val attemptOrigin = scheduledAttempt?.origin ?: DownloadOrigin.MANUAL
        val storagePolicy = AutomaticDownloadPolicyStore(context).read(
            profileId.ifBlank { serverProfileId(serverUrl) },
            serverUrl,
            effectiveStorageScopeId
        )
        if (DownloadStorageSelectionStore(context).read().usesPortableFolder) {
            val portable = downloadBookToPortableStorage(
                context = context,
                downloadStore = downloadStore,
                serverUrl = serverUrl,
                profileId = profileId,
                storageScopeId = effectiveStorageScopeId,
                book = book,
                scheduledAttempt = scheduledAttempt,
                existingRecord = existingRecord,
                storagePolicy = storagePolicy,
                requireCapturedAccountScope = ::requireCapturedAccountScope,
                onProgress = onProgress
            ) { consume ->
                executeAuthenticated(
                    requestFactory = {
                        requireCapturedAccountScope()
                        Request.Builder()
                            .url(buildDownloadUrl(fileId))
                            .get()
                            .addSessionAccessToken()
                            .build()
                    },
                    action = "download this title"
                ) { response ->
                    val body = response.body
                        ?: throw UserFacingException(
                            providerErrorMessage(
                                context,
                                R.string.perror_bookorbit_empty_download,
                                "The server returned an empty download."
                            )
                        )
                    body.byteStream().use { input ->
                        consume(input, body.contentLength().takeIf { it > 0L })
                    }
                }
            }
            requireCapturedAccountScope()
            libraryCatalogStore.updateLocalPath(serverUrl, book.id, portable.locator)
            browserSnapshotStore.updateLocalPath(serverUrl, book.id, portable.locator)
            val downloadedBook = book.copy(localPath = portable.locator)
            val detail = runCatching { loadBookDetail(downloadedBook) }
                .getOrElse { BookDetailInfo(downloadedBook) }
            bookDetailCacheStore.save(serverUrl, book.id, fileId, detail)
            return@withContext portable
        }
        reusableDownloadedBook(context, book, existingRecord)?.let { reusable ->
            downloadStore.removeAttemptIfOwned(
                serverUrl,
                fileId,
                scheduledAttempt?.requestId.orEmpty(),
                storageScopeId = effectiveStorageScopeId
            )
            requireCapturedAccountScope()
            onProgress(1f)
            return@withContext reusable
        }
        val target = downloadStore.ownedTargetOrIsolated(
            serverUrl = serverUrl,
            fileId = fileId,
            title = book.title,
            mediaKind = book.mediaKind,
            formatHint = book.format,
            recordedPath = existingRecord?.localPath,
            storageScopeId = effectiveStorageScopeId
        )
        val hadUsableExisting = existingRecord != null &&
            downloadedLocatorPassesIntegrity(context, book, existingRecord.localPath)
        if (scheduledAttempt == null) {
            downloadStore.saveAttemptIfAbsent(
                DownloadAttempt(
                serverUrl = serverUrl,
                requestId = "",
                profileId = profileId,
                storageScopeId = effectiveStorageScopeId,
                fileId = fileId,
                bookId = book.id,
                libraryId = book.libraryId,
                title = book.title,
                targetPath = target.absolutePath,
                existingLocalPath = existingRecord?.localPath.takeIf { hadUsableExisting },
                mediaKind = book.mediaKind,
                mimeType = book.format,
                sourceUpdatedAtMillis = book.updatedAtMillis,
                origin = DownloadOrigin.MANUAL,
                requiresQueueOwnership = false
                )
            )
        }
        var stagedForCommit: File? = null
        var retainStagedForRetry = false
        run {
            val parent = target.parentFile
            parent?.mkdirs()
            if (parent != null && !parent.exists()) {
                throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_download_storage_prepare, "Unable to prepare local storage for this download."))
            }
            val stagingId = scheduledAttempt?.requestId?.takeIf(String::isNotBlank)
                ?: UUID.randomUUID().toString()
            val staged = File(parent, ".${target.name}.part.$stagingId")
            val storageReservationId = "$serverUrl\u0000$fileId\u0000$stagingId"
            if (!downloadStore.markAttemptStateIfOwned(
                    serverUrl,
                    fileId,
                    scheduledAttempt?.requestId.orEmpty(),
                    DownloadAttemptState.STAGING,
                    staged,
                    effectiveStorageScopeId
                )
            ) {
                throw CancellationException("This download was replaced by a newer request.")
            }
            if (staged.exists() && !staged.delete()) {
                throw UserFacingException(providerErrorMessage(context, R.string.perror_download_stage_replace, "Unable to replace the interrupted download stage."))
            }
            val downloadContext = currentCoroutineContext()
            try {
                executeAuthenticated(
                    requestFactory = {
                        requireCapturedAccountScope()
                        Request.Builder()
                            .url(buildDownloadUrl(fileId))
                            .get()
                            .addSessionAccessToken()
                            .build()
                    },
                    action = "download this title"
                ) { response ->
                    val body = response.body
                        ?: throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_empty_download, "The server returned an empty download."))
                    val input = body.byteStream()
                    val totalBytes = body.contentLength().takeIf { it > 0L }
                    if (totalBytes != null) {
                        if (downloadIsIndividuallyOverCap(
                                totalBytes,
                                attemptOrigin,
                                storagePolicy
                            )
                        ) {
                            throw LocalBookStorageLimitException(
                                "This file is larger than the maximum local-book storage limit."
                            )
                        }
                    }
                    val (capacity, initialAllowance) = runBlocking {
                        AutomaticDownloadStorage.prepareTransfer(
                            context = context,
                            serverUrl = serverUrl,
                            profileId = profileId,
                            policy = storagePolicy,
                            declaredBytes = totalBytes,
                            existingFinalBytes = existingRecord
                                ?.let { LocalDownloadAccess(context).length(it.localPath) }
                                ?.coerceAtLeast(0L)
                                ?: 0L,
                            protectedFileIds = setOf(fileId),
                            allowRemoval = true,
                            reservationId = storageReservationId,
                            stagedPath = staged.absolutePath,
                            origin = attemptOrigin
                        )
                    }
                    if (!capacity.allowed ||
                        (totalBytes != null &&
                            initialAllowance.maximumAdditionalBytes != Long.MAX_VALUE &&
                            totalBytes > initialAllowance.maximumAdditionalBytes)
                    ) {
                        throw LocalBookStorageLimitException(
                            capacity.message
                                ?: "This download would exceed the configured storage limits."
                        )
                    }
                    onProgress(0f.takeIf { totalBytes != null })
                    var allowance = initialAllowance
                    try {
                        FileOutputStream(staged).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var copiedBytes = 0L
                            var lastReportedPercent = -1
                            while (true) {
                                downloadContext.ensureActive()
                                requireCapturedAccountScope()
                                val count = input.read(buffer)
                                if (count < 0) break
                                var permitted = allowance.permitsCurrentPolicyAndReserve(
                                    context,
                                    staged,
                                    copiedBytes,
                                    count,
                                    attemptOrigin
                                    )
                                if (!permitted && totalBytes == null) {
                                    val (extendedCapacity, extendedAllowance) = runBlocking {
                                        AutomaticDownloadStorage.extendUnknownTransfer(
                                            context = context,
                                            serverUrl = serverUrl,
                                            profileId = profileId,
                                            policy = storagePolicy,
                                            bytesWritten = copiedBytes,
                                            protectedFileIds = setOf(fileId),
                                            reservationId = storageReservationId,
                                            stagedPath = staged.absolutePath
                                        )
                                    }
                                    if (extendedCapacity.allowed) allowance = extendedAllowance
                                    permitted = extendedCapacity.allowed &&
                                        allowance.permitsCurrentPolicyAndReserve(
                                            context,
                                            staged,
                                            copiedBytes,
                                            count,
                                            attemptOrigin
                                        )
                                }
                                if (!permitted) {
                                    throw LocalBookStorageLimitException(
                                        "The download stopped before crossing the configured local-book storage limits."
                                    )
                                }
                                output.write(buffer, 0, count)
                                copiedBytes += count
                                val percent = totalBytes?.let { total ->
                                    ((copiedBytes * 100L) / total).coerceIn(0L, 100L).toInt()
                                }
                                if (percent != null && percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    onProgress(percent / 100f)
                                }
                            }
                        }
                    } catch (error: IOException) {
                        if (error.isLikelyLocalStorageFailure()) {
                            throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_local_storage_save, "Local storage could not save this download. Check free space and file access, then try again."))
                        }
                        throw error
                    }
                    ensureNonEmptyFile(
                        target = staged,
                        message = providerErrorMessage(context, R.string.perror_bookorbit_empty_download, "The server returned an empty download.")
                    )
                    if (!downloadedFilePassesIntegrity(book, staged)) {
                        val suffix = if (hadUsableExisting) " The previous local copy was kept." else ""
                        throw UserFacingException(providerErrorMessage(context, if (hadUsableExisting) R.string.perror_download_integrity_kept else R.string.perror_download_integrity, "The downloaded file did not pass integrity checks.$suffix"))
                    }
                    onProgress(1f)
                }
                stagedForCommit = staged
            } catch (error: Throwable) {
                if (staged.exists()) staged.delete()
                throw error
            } finally {
                runBlocking {
                    AutomaticDownloadStorage.releaseTransfer(context, storageReservationId)
                }
            }
        }
        val completedAttempt = scheduledAttempt
        val completedRecord = DownloadRecord(
                serverUrl = serverUrl,
                profileId = profileId,
                storageScopeId = effectiveStorageScopeId,
                fileId = fileId,
                bookId = book.id,
                libraryId = book.libraryId,
                title = book.title,
                filename = book.filename,
                localPath = target.absolutePath,
                mediaKind = book.mediaKind,
                mimeType = book.format,
                sourceUpdatedAtMillis = listOfNotNull(
                    existingRecord?.sourceUpdatedAtMillis,
                    book.updatedAtMillis
                ).maxOrNull(),
                downloadedAtMillis = existingRecord?.downloadedAtMillis
                    ?: System.currentTimeMillis(),
                lastAccessedAtMillis = listOfNotNull(
                    existingRecord?.lastAccessedAtMillis,
                    book.lastReadAtMillis
                ).maxOrNull(),
                lastKnownCompleted = when {
                    book.isRead -> true
                    book.readStatus != null -> book.readStatus.isCompletedStatus()
                    else -> existingRecord?.lastKnownCompleted
                },
                sizeBytes = (stagedForCommit ?: target).length().takeIf { it >= 0L },
                origin = existingRecord?.origin
                    ?: completedAttempt?.origin
                    ?: DownloadOrigin.MANUAL,
                status = DownloadRecordStatus.COMPLETE
        )
        existingRecord
            ?.takeUnless { localDownloadLocatorsMatch(it.localPath, target.absolutePath) }
            ?.let { PortableDownloadCleanup.defer(context, it) }
        try {
            requireCapturedAccountScope()
            val committed = stagedForCommit?.let { staged ->
                try {
                    verifyAndCommitDownloadWhenReaderInactive(
                        context = context,
                        downloadStore = downloadStore,
                        serverUrl = serverUrl,
                        storageScopeId = effectiveStorageScopeId,
                        fileId = fileId,
                        requestId = scheduledAttempt?.requestId.orEmpty(),
                        stagedFile = staged,
                        targetFile = target,
                        record = completedRecord
                    )
                } catch (deferred: DownloadReplacementDeferredException) {
                    retainStagedForRetry = true
                    throw deferred
                }
            } ?: downloadStore.commitDownloadIfOwned(
                    serverUrl = serverUrl,
                    fileId = fileId,
                    requestId = scheduledAttempt?.requestId.orEmpty(),
                    stagedFile = null,
                    targetFile = target,
                    record = completedRecord,
                    storageScopeId = effectiveStorageScopeId
                )
            if (!committed) {
                throw CancellationException("This download was replaced by a newer request.")
            }
        } finally {
            if (!retainStagedForRetry) {
                stagedForCommit?.let { if (it.exists()) it.delete() }
            }
        }
        requireCapturedAccountScope()
        libraryCatalogStore.updateLocalPath(serverUrl, book.id, target.absolutePath)
        browserSnapshotStore.updateLocalPath(serverUrl, book.id, target.absolutePath)
        val downloadedBook = book.copy(localPath = target.absolutePath)
        val detail = runCatching { loadBookDetail(downloadedBook) }
            .getOrElse { BookDetailInfo(downloadedBook) }
        bookDetailCacheStore.save(serverUrl, book.id, fileId, detail)
        PortableDownloadCleanup.schedule(context)
        DownloadedBookFile(target.absolutePath, target)
    }

    override suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary> = withContext(Dispatchers.IO) {
        if (book.mediaKind != MediaKind.AUDIO) return@withContext listOf(book)
        val detail = loadBookDetail(book)
        AudiobookTimeline.downloadableAudioFiles(detail.availableFiles).map { option ->
            option.book.copy(
                libraryId = book.libraryId,
                id = book.id,
                title = book.title,
                filename = option.filename,
                author = book.author ?: option.book.author,
                coverUrl = book.coverUrl ?: option.book.coverUrl,
                seriesName = book.seriesName ?: option.book.seriesName,
                seriesIndex = book.seriesIndex ?: option.book.seriesIndex
            )
        }.ifEmpty { listOf(book) }
    }

    override suspend fun deleteLocalCopy(book: BookSummary) = withContext(Dispatchers.IO) {
        val fileId = book.fileId ?: throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_remove_missing_file, "This title does not have a removable local file."))
        val serverUrl = getServerUrl().orEmpty()
        val deleted = downloadStore.delete(serverUrl, fileId)
        if (!deleted) {
            throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_remove_failed, "Unable to remove the local copy for this title."))
        }
        libraryCatalogStore.updateLocalPath(serverUrl, book.id, null)
        browserSnapshotStore.updateLocalPath(serverUrl, book.id, null)
        bookDetailCacheStore.remove(serverUrl, book.id, fileId)
    }

    override suspend fun deleteLocalCopies(book: BookSummary): Set<String> = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        val records = downloadStore.readAll(serverUrl).filter { it.bookId == book.id }
        if (records.isEmpty()) {
            deleteLocalCopy(book)
            return@withContext setOfNotNull(book.fileId)
        }
        val deleted = records.mapNotNull { record ->
            if (downloadStore.delete(serverUrl, record.fileId)) record.fileId else null
        }.toSet()
        deleted.forEach { fileId -> bookDetailCacheStore.remove(serverUrl, book.id, fileId) }
        libraryCatalogStore.updateLocalPath(serverUrl, book.id, null)
        browserSnapshotStore.updateLocalPath(serverUrl, book.id, null)
        deleted
    }

    override suspend fun loadInterruptedDownloads(): List<DownloadRecord> = withContext(Dispatchers.IO) {
        downloadStore.readAttempts(getServerUrl().orEmpty()).map(::interruptedDownloadRecord)
    }

    override suspend fun clearInterruptedDownload(fileId: String) = withContext(Dispatchers.IO) {
        downloadStore.removeAttempt(getServerUrl().orEmpty(), fileId)
        Unit
    }

    override suspend fun loadStorageUsage(): StorageUsage = appStorageManager.usage()

    override suspend fun clearAppCache() = withContext(Dispatchers.IO) {
        invalidateCatalogImageSession(clearDiskCache = true)
        // CoverCacheStore was cleared under the process-wide image cache lock above.
        // Do not delete the same directory again outside that lock.
        appStorageManager.clearDisposableCache(includeCoverCache = false)
    }

    override suspend fun loadOfflineCacheStatus(): OfflineCacheStatus =
        OfflineCacheStatusStore(context).read()

    override suspend fun startOfflineCacheUpdate(): Boolean =
        OfflineCacheSyncWorker.enqueueManual(
            context,
            getServerUrl().orEmpty(),
            AppPreferencesStore(context).read()
        )

    override suspend fun cancelOfflineCacheUpdate() {
        OfflineCacheSyncWorker.cancel(context)
    }

    override suspend fun clearOfflineCache() = withContext(Dispatchers.IO) {
        OfflineCacheSyncWorker.cancel(context)
        invalidateCatalogImageSession(clearDiskCache = true)
        bookDetailCacheStore.clear()
        OfflineCacheStatusStore(context).write(OfflineCacheStatus())
    }

    override suspend fun reconfigureBackgroundRefresh() {
        CoverCacheWarmWorker.cancelAll(context)
        OfflineCacheScheduler.reconfigure(context)
    }

    override suspend fun queueProgress(
        book: BookSummary,
        position: Long,
        pageIndex: Int,
        progressPercent: Float?
    ) = withContext(Dispatchers.IO) {
        val update = ProgressUpdate(
            id = UUID.randomUUID().toString(),
            serverUrl = getServerUrl().orEmpty(),
            bookId = book.id,
            fileId = book.fileId,
            mediaKind = book.mediaKind,
            positionMs = position,
            pageIndex = pageIndex,
            progressPercent = normalizeStoredProgressPercent(progressPercent ?: book.progressPercent),
            updatedAtMillis = System.currentTimeMillis(),
            audioAssetId = book.audioAssetId,
            audioManifestRevision = book.audioManifestRevision
        )
        val lastSynced = lastSyncedProgressStore.read(update.progressKey())
        if (lastSynced != null && update.isStaleComparedTo(lastSynced)) {
            return@withContext
        }
        queueStore.enqueue(update)
        enqueueSyncWorker()
    }

    override suspend fun pendingProgressCount(): Int = withContext(Dispatchers.IO) {
        queueStore.countFor(getServerUrl().orEmpty())
    }

    override suspend fun syncPendingProgress(): SyncAttemptResult = withContext(Dispatchers.IO) {
        // The foreground coordinator and WorkManager can both ask for a replay. Serialize
        // submissions across repository instances, while still allowing the reader to enqueue
        // a newer update during the network request.
        progressSyncMutex.withLock {
            val pending = queueStore.readAll()
            if (pending.isEmpty()) {
                return@withLock SyncAttemptResult.Success
            }
            val currentServerUrl = getServerUrl().orEmpty()
            val acknowledgedIds = mutableSetOf<String>()
            val orderedPending = pending.sortedBy { it.updatedAtMillis }
            var authBlocked = false
            var transientFailure = false
            orderedPending.forEach { item ->
                if (authBlocked || !item.targetsServer(currentServerUrl)) {
                    return@forEach
                }
                runCatching { postProgress(item) }
                    .onSuccess { result ->
                        when (result) {
                            ProgressPostResult.ACCEPTED -> {
                                lastSyncedProgressStore.save(item)
                                acknowledgedIds += item.id
                            }
                            ProgressPostResult.ALREADY_SYNCED,
                            ProgressPostResult.INVALID -> acknowledgedIds += item.id
                            ProgressPostResult.DEFERRED -> Unit
                        }
                    }
                    .onFailure { error ->
                        if (error is AuthenticationRequiredException) {
                            authBlocked = true
                        } else {
                            transientFailure = true
                        }
                    }
                    .getOrNull()
            }
            // Remove only the posted snapshot IDs. A newer update for the same book/file may
            // have replaced one of them while the request was in flight and must remain queued.
            queueStore.acknowledge(acknowledgedIds)
            when {
                authBlocked -> SyncAttemptResult.AuthenticationBlocked
                transientFailure -> SyncAttemptResult.TransientFailure
                else -> SyncAttemptResult.Success
            }
        }
    }

    override suspend fun queueReadingSession(payload: ReadingSessionPayload) = withContext(Dispatchers.IO) {
        val serverUrl = getServerUrl().orEmpty()
        if (serverUrl.isBlank() || payload.fileId.isBlank()) return@withContext
        readingSessionQueueStore.enqueue(
            payload.copy(
                serverUrl = payload.serverUrl.ifBlank { serverUrl },
                updatedAtMillis = payload.updatedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )
        enqueueReadingSessionWorker()
    }

    override suspend fun pendingReadingSessionCount(): Int = withContext(Dispatchers.IO) {
        readingSessionQueueStore.countFor(getServerUrl().orEmpty())
    }

    override suspend fun syncPendingReadingSessions(): SyncAttemptResult = withContext(Dispatchers.IO) {
        readingSessionSyncMutex.withLock {
            val pending = readingSessionQueueStore.readAll()
            if (pending.isEmpty()) return@withLock SyncAttemptResult.Success

            val currentServerUrl = getServerUrl().orEmpty()
            val acknowledgedIds = mutableSetOf<String>()
            var authBlocked = false
            var transientFailure = false
            pending.sortedBy { it.updatedAtMillis }.forEach { item ->
                if (authBlocked || item.serverUrl != currentServerUrl) return@forEach
                runCatching { postReadingSession(item) }
                    .onSuccess { result ->
                        if (result != ReadingSessionPostResult.DEFERRED) {
                            acknowledgedIds += item.sessionId
                        }
                    }
                    .onFailure { error ->
                        when (error) {
                            is AuthenticationRequiredException -> authBlocked = true
                            else -> transientFailure = true
                        }
                    }
                    .getOrNull()
            }
            readingSessionQueueStore.acknowledge(acknowledgedIds)
            when {
                authBlocked -> SyncAttemptResult.AuthenticationBlocked
                transientFailure -> SyncAttemptResult.TransientFailure
                else -> SyncAttemptResult.Success
            }
        }
    }

    override suspend fun canReachServer(serverUrl: String): Boolean = withContext(Dispatchers.IO) {
        checkServer(serverUrl) == ServerCheckResult.Reachable
    }

    override suspend fun checkServer(serverUrl: String): ServerCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(serverUrl.trimEnd('/') + "/")
                .get()
                .build()
            client.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
                .newCall(request)
                .execute()
                .use { response ->
                if (response.isRedirect) {
                    ServerCheckResult.Redirected
                } else if (response.isSuccessful) {
                    ServerCheckResult.Reachable
                } else {
                    ServerCheckResult.HttpFailure
                }
            }
        }.getOrElse { error ->
            when (error) {
                is IllegalArgumentException -> ServerCheckResult.MalformedUrl
                is UnknownHostException -> ServerCheckResult.UnreachableHost
                is SocketTimeoutException -> ServerCheckResult.Timeout
                is SSLException -> ServerCheckResult.TlsFailure
                is IOException -> ServerCheckResult.NetworkFailure
                else -> ServerCheckResult.NetworkFailure
            }
        }
    }

    private suspend fun postProgress(item: ProgressUpdate): ProgressPostResult = withContext(Dispatchers.IO) {
        if (item.serverUrl.isBlank() || item.serverUrl != getServerUrl().orEmpty()) {
            return@withContext ProgressPostResult.DEFERRED
        }
        val lastSynced = lastSyncedProgressStore.read(item.progressKey())
        if (lastSynced != null && item.isStaleComparedTo(lastSynced)) {
            return@withContext ProgressPostResult.ALREADY_SYNCED
        }

        if (item.mediaKind == MediaKind.AUDIO) {
            postAudiobookProgress(item)
            buildReadStatusPayload(item)?.let { statusPayload ->
                request(
                    "/api/v1/books/${item.bookId}/status",
                    "PATCH",
                    statusPayload.toString().toRequestBody(JSON)
                )
            }
            return@withContext ProgressPostResult.ACCEPTED
        }
        val fileId = item.fileId ?: return@withContext ProgressPostResult.INVALID
        val path = "/api/v1/books/files/$fileId/progress"

        val payload = buildProgressPayload(item) ?: return@withContext ProgressPostResult.INVALID
        val readStatusPayload = buildReadStatusPayload(item) ?: return@withContext ProgressPostResult.INVALID

        if (item.mediaKind == MediaKind.AUDIO) {
            request(path, "PATCH", payload.toString().toRequestBody(JSON))
        } else {
            val progressResult = postFileProgressWithRemap(item, payload)
            if (progressResult != ProgressPostResult.ACCEPTED) {
                return@withContext progressResult
            }
        }
        // BookOrbit's dashboard widget is status-backed, and some server versions can
        // accept file progress even when their automatic status update fails. Treat the
        // progress and status writes as one queued operation so a failed status write is
        // retried instead of silently leaving Currently Reading empty.
        request(
            "/api/v1/books/${item.bookId}/status",
            "PATCH",
            readStatusPayload.toString().toRequestBody(JSON)
        )
        ProgressPostResult.ACCEPTED
    }

    private suspend fun postAudiobookProgress(item: ProgressUpdate) {
        val assetId = item.audioAssetId
            ?: throw IllegalStateException("Audiobook progress is missing its manifest asset identity")
        val manifestRevision = item.audioManifestRevision
            ?: throw IllegalStateException("Audiobook progress is missing its manifest revision")
        val state = try {
            BookOrbitPayloadParser.parseAudiobookPlaybackState(
                request("/api/v1/audiobooks/${item.bookId}/playback-state", "GET", null)
            )
        } catch (error: HttpRequestException) {
            if (error.code == 404) null else throw error
        }
        val payload = JSONObject().apply {
            put("assetId", assetId)
            put("positionMs", item.positionMs)
            put("capturedAt", Instant.ofEpochMilli(item.updatedAtMillis).toString())
            put("operationId", item.id)
            put("baseRevision", state?.revision ?: 0)
            put("manifestRevision", manifestRevision)
        }
        request(
            "/api/v1/audiobooks/${item.bookId}/playback-state",
            "PUT",
            payload.toString().toRequestBody(JSON)
        )
    }

    private suspend fun postAnnotationMutation(item: AnnotationMutationPayload): AnnotationMutationPostResult =
        withContext(Dispatchers.IO) {
            if (item.serverUrl.isBlank() || item.serverUrl != getServerUrl().orEmpty()) return@withContext AnnotationMutationPostResult.DEFERRED
            try {
                when (item.op) {
                    AnnotationMutationOp.CREATE -> {
                        val created = BookOrbitPayloadParser.parseAnnotation(
                            request(annotationsPath(item.bookId), "POST", buildCreateAnnotationPayload(item).toString().toRequestBody(JSON))
                        )
                        annotationLocalIdMappingStore.remember(item.annotationId, created.id)
                    }
                    AnnotationMutationOp.UPDATE -> {
                        val id = annotationLocalIdMappingStore.resolve(item.annotationId)
                        if (id.startsWith(LOCAL_ANNOTATION_ID_PREFIX)) return@withContext AnnotationMutationPostResult.DEFERRED
                        request(annotationPath(item.bookId, id), "PATCH", buildUpdateAnnotationPayload(item).toString().toRequestBody(JSON))
                    }
                    AnnotationMutationOp.DELETE -> {
                        val id = annotationLocalIdMappingStore.resolve(item.annotationId)
                        if (id.startsWith(LOCAL_ANNOTATION_ID_PREFIX)) return@withContext AnnotationMutationPostResult.ACCEPTED
                        request(annotationPath(item.bookId, id), "DELETE", null)
                    }
                }
                AnnotationMutationPostResult.ACCEPTED
            } catch (error: HttpRequestException) {
                if (error.code in 400..499) AnnotationMutationPostResult.INVALID else throw error
            }
        }

    private fun enqueueAnnotationSyncWorker() {
        val request = OneTimeWorkRequestBuilder<AnnotationMutationSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInitialDelay(2, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("bookorbit-annotation-sync", ExistingWorkPolicy.KEEP, request)
    }

    private suspend fun postFileProgressWithRemap(
        item: ProgressUpdate,
        payload: JSONObject
    ): ProgressPostResult {
        val originalFileId = item.fileId ?: return ProgressPostResult.INVALID
        val body = payload.toString().toRequestBody(JSON)
        try {
            request("/api/v1/books/files/$originalFileId/progress", "POST", body)
            return ProgressPostResult.ACCEPTED
        } catch (error: HttpRequestException) {
            if (error.code != 404) throw error
        }

        val currentFileId = try {
            BookOrbitPayloadParser.parsePrimaryFileId(
                request("/api/v1/books/${item.bookId}", "GET", null)
            )
        } catch (error: HttpRequestException) {
            if (error.code == 404) return ProgressPostResult.INVALID
            throw error
        }
        if (currentFileId.isNullOrBlank() || currentFileId == originalFileId) {
            return ProgressPostResult.INVALID
        }

        return try {
            request(
                "/api/v1/books/files/$currentFileId/progress",
                "POST",
                payload.toString().toRequestBody(JSON)
            )
            ProgressPostResult.ACCEPTED
        } catch (error: HttpRequestException) {
            if (error.code == 404) ProgressPostResult.INVALID else throw error
        }
    }

    private suspend fun postReadingSession(item: ReadingSessionPayload): ReadingSessionPostResult =
        withContext(Dispatchers.IO) {
            if (item.serverUrl.isBlank() || item.serverUrl != getServerUrl().orEmpty()) {
                return@withContext ReadingSessionPostResult.DEFERRED
            }
            try {
                request(
                    path = readingSessionPath(item.fileId),
                    method = "POST",
                    body = buildReadingSessionPayload(item).toString().toRequestBody(JSON)
                )
                ReadingSessionPostResult.ACCEPTED
            } catch (error: HttpRequestException) {
                if (error.code in 400..499) {
                    ReadingSessionPostResult.INVALID
                } else {
                    throw error
                }
            }
        }

    private fun enqueueSyncWorker() {
        val request = OneTimeWorkRequestBuilder<ProgressSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15,
                TimeUnit.SECONDS
            )
            // Debounce rapid page callbacks into one replay of the latest compacted update.
            .setInitialDelay(2, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "bookorbit-progress-sync",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun enqueueReadingSessionWorker() {
        val request = OneTimeWorkRequestBuilder<ReadingSessionSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15,
                TimeUnit.SECONDS
            )
            .setInitialDelay(2, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "bookorbit-reading-session-sync",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    private data class LocalReaderResolution(
        val file: File?,
        val comicExtractionError: String? = null,
        val localFileError: String? = null,
        val streamLocator: String? = null
    )

    private suspend fun resolveReadableFile(book: BookSummary, allowRemoteCache: Boolean = true): LocalReaderResolution {
        val serverUrl = getServerUrl().orEmpty()
        val directLocator = book.localPath?.takeIf(String::isNotBlank)
        if (directLocator?.isContentLocator() == true) {
            return resolvePortableReaderFile(book, directLocator, serverUrl)
        }
        val direct = directLocator?.let(::File)?.takeIf(File::exists)
        if (direct != null && !direct.isReadableLocalReaderFile(book)) {
            return LocalReaderResolution(
                file = null,
                localFileError = providerErrorMessage(context, R.string.perror_bookorbit_local_reader_integrity, "The local reader file failed integrity checks.")
            )
        }
        if (direct != null) {
            return resolveLocalComicArchive(book, direct, serverUrl)
        }
        val fileId = book.fileId ?: return LocalReaderResolution(null)
        val downloadedLocator = downloadStore.find(serverUrl, fileId)?.localPath
        if (downloadedLocator?.isContentLocator() == true) {
            return resolvePortableReaderFile(book, downloadedLocator, serverUrl)
        }
        val downloaded = downloadedLocator?.let(::File)?.takeIf(File::exists)
        if (downloaded != null && !downloaded.isReadableLocalReaderFile(book)) {
            return LocalReaderResolution(
                file = null,
                localFileError = providerErrorMessage(context, R.string.perror_bookorbit_local_reader_integrity, "The local reader file failed integrity checks.")
            )
        }
        if (downloaded != null) {
            return resolveLocalComicArchive(book, downloaded, serverUrl)
        }
        if (
            allowRemoteCache &&
            book.mediaKind in setOf(MediaKind.AUDIO, MediaKind.COMIC) &&
            !legacyFullMediaCachesPruned
        ) {
            val shouldPrune = synchronized(this@BookOrbitRepository) {
                if (!legacyFullMediaCachesPruned) {
                    legacyFullMediaCachesPruned = true
                    true
                } else {
                    false
                }
            }
            if (shouldPrune) {
                appStorageManager.pruneLegacyFullMediaCaches()
            }
        }
        return LocalReaderResolution(
            if (shouldCacheReadableCopy(book, allowRemoteCache)) cacheReadableCopy(book) else null
        )
    }

    private fun resolvePortableReaderFile(
        book: BookSummary,
        locator: String,
        serverUrl: String
    ): LocalReaderResolution {
        if (!downloadedLocatorPassesIntegrity(context, book, locator)) {
            return LocalReaderResolution(
                file = null,
                localFileError = "The selected-folder reader file is unavailable or failed integrity checks."
            )
        }
        if (book.mediaKind == MediaKind.AUDIO) {
            return LocalReaderResolution(file = null, streamLocator = locator)
        }
        return try {
            val materialized = LocalDownloadAccess(context).materialize(
                locator = locator,
                fileId = book.fileId ?: book.id,
                formatHint = book.filename ?: book.format
            )
            resolveLocalComicArchive(book, materialized, serverUrl)
        } catch (error: Throwable) {
            LocalReaderResolution(
                file = null,
                localFileError = error.message ?: "The selected-folder reader file could not be opened."
            )
        }
    }

    /**
     * A downloaded CBR/CB7 is preserved as-is and is not directly renderable by Readium, so it is
     * normalized into a cached CBZ (see [ComicArchiveCache]) before it is handed to the reader.
     * Ordinary CBZ downloads and non-comic media pass through unchanged.
     */
    private fun resolveLocalComicArchive(
        book: BookSummary,
        rawLocal: File,
        serverUrl: String
    ): LocalReaderResolution {
        if (!shouldAttemptComicArchiveExtraction(book.mediaKind, rawLocal)) {
            return LocalReaderResolution(rawLocal)
        }
        if (ComicArchiveExtractor.detectKind(rawLocal) == null) {
            return LocalReaderResolution(null)
        }
        val identity = comicArchiveCacheIdentity(serverUrl, book)
        val cacheDir = File(context.cacheDir, "comic-extraction-cache")
        return when (val outcome = ComicArchiveCache.resolve(identity, rawLocal, cacheDir)) {
            is ComicArchiveCache.Outcome.Ready -> LocalReaderResolution(outcome.file)
            is ComicArchiveCache.Outcome.Failed -> LocalReaderResolution(
                null,
                providerErrorMessage(context, outcome.messageRes, outcome.message)
            )
        }
    }

    private fun shouldAttemptComicArchiveExtraction(mediaKind: MediaKind, rawLocal: File): Boolean {
        return mediaKind == MediaKind.COMIC && ComicArchiveExtractor.detectKind(rawLocal) != null
    }

    private fun comicArchiveCacheIdentity(serverUrl: String, book: BookSummary): String {
        return listOf(serverUrl, book.libraryId, book.id, book.fileId.orEmpty()).joinToString("|")
    }

    private fun ensureReaderCanOpen(
        book: BookSummary,
        localFile: File?,
        streamUrl: String?,
        comicPagesUrl: String? = null,
        comicExtractionError: String? = null,
        localFileError: String? = null
    ) {
        if (localFileError != null) {
            throw UserFacingException(localFileError)
        }
        when (book.mediaKind) {
            MediaKind.AUDIO -> {
                if (localFile == null && streamUrl.isNullOrBlank()) {
                    throw UserFacingException(
                        context.getString(R.string.perror_local_reader_audio_missing),
                        UserFacingReason.LOCAL_READER_UNAVAILABLE
                    )
                }
            }
            MediaKind.PDF -> {
                if (localFile == null) {
                    throw UserFacingException(
                        context.getString(R.string.perror_local_reader_pdf_unprepared),
                        UserFacingReason.LOCAL_READER_UNAVAILABLE
                    )
                }
            }
            MediaKind.EPUB -> {
                if (localFile == null) {
                    throw UserFacingException(
                        context.getString(R.string.perror_local_reader_epub_unprepared),
                        UserFacingReason.LOCAL_READER_UNAVAILABLE
                    )
                }
            }
            MediaKind.COMIC -> {
                if (comicExtractionError != null) {
                    throw UserFacingException(
                        comicExtractionError,
                        UserFacingReason.LOCAL_READER_UNAVAILABLE
                    )
                }
                val localComicReady = localFile?.let(ReaderFileValidator::canRenderComicLocally) == true
                if (!localComicReady && comicPagesUrl.isNullOrBlank()) {
                    throw UserFacingException(
                        context.getString(R.string.perror_local_reader_comic_unprepared),
                        UserFacingReason.LOCAL_READER_UNAVAILABLE
                    )
                }
            }
            MediaKind.UNKNOWN -> {
                if (localFile == null && streamUrl.isNullOrBlank()) {
                    throw UserFacingException(
                        context.getString(R.string.perror_local_reader_unknown_format),
                        UserFacingReason.LOCAL_READER_UNAVAILABLE
                    )
                }
            }
        }
    }

    private suspend fun cacheReadableCopy(book: BookSummary): File? {
        val serverUrl = getServerUrl().orEmpty()
        val fileId = book.fileId ?: return null
        val extension = readerCacheExtension(book)
        val targetDir = File(context.cacheDir, "reader-cache").apply { mkdirs() }
        val target = File(targetDir, ReaderCacheKey.build(serverUrl, fileId, extension))
        if (target.exists() && target.length() > 0L && ReaderFileValidator.isReadable(book.mediaKind, target)) {
            return target
        }
        if (target.exists()) {
            target.delete()
        }

        val staged = File(targetDir, ".${target.name}.${UUID.randomUUID()}.part")
        return try {
            val fetched = executeAuthenticated(
                requestFactory = {
                    Request.Builder()
                        .url(buildDownloadUrl(fileId))
                        .get()
                        .addSessionAccessToken()
                        .build()
                },
                action = "prepare a reader file"
            ) { response ->
                val body = response.body ?: return@executeAuthenticated false
                val expectedLength = body.contentLength().takeIf { it >= 0L }
                val copiedLength = body.byteStream().use { input ->
                    staged.outputStream().use { output -> input.copyTo(output) }
                }
                if (expectedLength != null && copiedLength != expectedLength) {
                    throw IOException("The reader file download ended before it was complete.")
                }
                true
            }
            if (!fetched) return null
            ensureNonEmptyFile(staged, providerErrorMessage(context, R.string.perror_bookorbit_empty_reader_file, "The server returned an empty reader file."))
            if (!ReaderFileValidator.isReadable(book.mediaKind, staged)) {
                throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_reader_integrity, "The reader file did not pass integrity checks."))
            }
            atomicReplaceDownloadedFile(staged, target)
            target
        } finally {
            if (staged.exists()) staged.delete()
        }
    }

    private fun buildDownloadUrl(fileId: String): String = "${serverBase()}/api/v1/books/files/$fileId/download"

    private suspend fun latestLocalProgress(
        serverUrl: String,
        bookId: String,
        fileId: String?,
        mediaKind: MediaKind
    ): LocalReaderProgress? {
        queueStore.latestFor(serverUrl, bookId, fileId, mediaKind)?.let { queued ->
            return LocalReaderProgress(queued, queued = true)
        }
        val key = ProgressKey(
            serverUrl = serverUrl,
            bookId = bookId,
            fileId = fileId,
            mediaKind = mediaKind
        )
        return lastSyncedProgressStore.read(key)?.let { synced ->
            LocalReaderProgress(synced, queued = false)
        }
    }

    /** Saves [serverProgressToRecordAsSynced]'s result, if any, as the last synced progress. */
    private suspend fun rememberServerProgressAsSynced(
        book: BookSummary,
        localProgress: LocalReaderProgress?,
        restoredProgress: ReaderProgressState,
        serverPageFetched: Boolean
    ) {
        val serverProgress = serverProgressToRecordAsSynced(
            book = book,
            localProgress = localProgress,
            restored = restoredProgress,
            serverPageFetched = serverPageFetched,
            nowMillis = System.currentTimeMillis()
        ) ?: return
        try {
            lastSyncedProgressStore.save(serverProgress)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Best effort: at worst a later upload of the older page is skipped, as before.
            Unit
        }
    }

    private fun serverBase(): String = runBlocking { getServerUrl() }.orEmpty()

    private fun catalogPath(
        path: String,
        query: String?,
        page: Int,
        sort: String,
        order: String = "asc",
        extra: List<Pair<String, String>> = emptyList()
    ): String {
        val encodedQuery = query?.trim()?.takeIf { it.isNotBlank() }
            ?.let { java.net.URLEncoder.encode(it, Charsets.UTF_8.name()) }
        return buildString {
            append(path)
            append("?page=")
            append(page.coerceAtLeast(0))
            append("&size=100&sort=")
            append(sort)
            append("&order=")
            append(order)
            if (encodedQuery != null) {
                append("&q=")
                append(encodedQuery)
            }
            extra.forEach { (key, value) ->
                append('&')
                append(key)
                append('=')
                append(java.net.URLEncoder.encode(value, Charsets.UTF_8.name()))
            }
        }
    }

    private suspend fun request(path: String, method: String, body: RequestBody?): String {
        val base = serverBase().ifBlank { throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_no_server, "No BookOrbit server is configured.")) }
        return executeAuthenticatedCancellable(
            requestFactory = {
                Request.Builder()
                    .url(base.trimEnd('/') + path)
                    .method(method, body)
                    .header("Accept", "application/json")
                    .addSessionAccessToken()
                    .build()
            },
            action = requestAction(path, method)
        ) { response ->
            response.body?.string().orEmpty()
        }
    }

    private suspend fun requestLogin(body: RequestBody) {
        val base = serverBase().ifBlank { throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_no_server, "No BookOrbit server is configured.")) }
        val request = Request.Builder()
            .url(base.trimEnd('/') + "/api/v1/auth/login")
            .post(body)
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            when {
                response.code == 401 || response.code == 403 -> throw InvalidCredentialsException()
                response.code == 429 -> throw LoginRateLimitedException()
                !response.isSuccessful -> throw HttpRequestException(response.code, "sign in")
                else -> {
                    val accessToken = extractAccessToken(responseBody)
                    context.dataStore.edit { prefs ->
                        if (accessToken.isNullOrBlank()) {
                            prefs.remove(Keys.ACCESS_TOKEN)
                        } else {
                            prefs[Keys.ACCESS_TOKEN] = accessToken
                        }
                    }
                }
            }
        }
    }

    private fun buildOidcProviderStatePath(providerSlug: String): String {
        if (!providerSlug.matches(Regex("^[A-Za-z0-9._~-]+$"))) {
            throw BookOrbitOidcException("The SSO provider is invalid.")
        }
        return "/api/v1/auth/oidc/$providerSlug/state"
    }

    private fun requestUnauthenticated(path: String, method: String, body: RequestBody?): String {
        val base = serverBase().ifBlank { throw UserFacingException(providerErrorMessage(context, R.string.perror_bookorbit_no_server, "No BookOrbit server is configured.")) }
        val request = Request.Builder()
            .url(base.trimEnd('/') + path)
            .method(method, body)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpRequestException(response.code, "complete server sign-in")
            }
            return responseBody
        }
    }

    private suspend fun requestBytes(
        url: String,
        initialScope: CatalogImageRequestScope
    ): CatalogImageResponse {
        val requestContext = currentCoroutineContext()
        fun requestFactory(scope: CatalogImageRequestScope): Request {
            val builder = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "image/*")
                .tag(CatalogImageRequestScope::class.java, scope)
                .tag(CredentialTrustLatch::class.java, CredentialTrustLatch(scope.serverUrl))
            scope.authorization?.let { builder.header("Authorization", it) }
            return builder.build()
        }

        requireCurrentCatalogImageScope(initialScope)
        var responseScope = initialScope
        var response = executeCancellable(requestFactory(responseScope), imageClient)
        val credentialsAllowed = response.request
            .tag(CredentialTrustLatch::class.java)
            ?.credentialsRemainAllowed == true
        if (credentialsAllowed && response.code in setOf(401, 403)) {
            response.close()
            refreshCatalogImageSession(responseScope, url)?.let { refreshedScope ->
                responseScope = refreshedScope
                response = executeCancellable(requestFactory(responseScope), imageClient)
            }
        }
        response.use {
            val responseCredentialsAllowed = it.request
                .tag(CredentialTrustLatch::class.java)
                ?.credentialsRemainAllowed == true
            if (responseCredentialsAllowed && it.code == 401) {
                throw AuthenticationRequiredException()
            }
            if (!it.isSuccessful) {
                throw HttpRequestException(code = it.code, action = "load a catalog image")
            }
            val body = it.body
            val bytes = if (body == null) {
                ByteArray(0)
            } else body.byteStream().use { input ->
                readBoundedCatalogImageBytes(
                    input = input,
                    declaredLength = body.contentLength(),
                    maxBytes = catalogImageResponseLimit(
                        url = it.request.url.toString(),
                        serverUrl = responseScope.serverUrl
                    ),
                    checkActive = { requestContext.ensureActive() },
                    context = context
                )
            }
            requireCurrentCatalogImageScope(responseScope)
            return CatalogImageResponse(bytes, responseScope)
        }
    }

    private suspend fun <T> executeAuthenticatedCancellable(
        requestFactory: () -> Request,
        action: String,
        onSuccess: (Response) -> T
    ): T {
        val tokenBeforeRequest = sessionAccessToken()
        var response = executeCancellable(requestFactory())
        if (response.code == 401 || response.code == 403) {
            response.close()
            if (refreshSession(tokenBeforeRequest)) {
                response = executeCancellable(requestFactory())
            }
        }
        response.use {
            if (it.code == 401) {
                throw AuthenticationRequiredException()
            }
            if (!it.isSuccessful) {
                throw HttpRequestException(code = it.code, action = action)
            }
            return onSuccess(it)
        }
    }

    private suspend fun executeCancellable(
        request: Request,
        callClient: OkHttpClient = client
    ): Response =
        suspendCancellableCoroutine { continuation ->
            val call = callClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) {
                        continuation.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

    private fun <T> executeAuthenticated(
        requestFactory: () -> Request,
        action: String,
        onSuccess: (Response) -> T
    ): T {
        val tokenBeforeRequest = sessionAccessToken()
        var response = client.newCall(requestFactory()).execute()
        if (response.code == 401 || response.code == 403) {
            response.close()
            if (refreshSession(tokenBeforeRequest)) {
                response = client.newCall(requestFactory()).execute()
            }
        }
        response.use {
            if (it.code == 401) {
                throw AuthenticationRequiredException()
            }
            if (!it.isSuccessful) {
                throw HttpRequestException(code = it.code, action = action)
            }
            return onSuccess(it)
        }
    }

    private fun refreshSession(expectedToken: String?): Boolean {
        return runCatching {
            synchronized(sessionRefreshLock) {
                val currentToken = sessionAccessToken()
                if (currentToken != expectedToken && !currentToken.isNullOrBlank()) {
                    // Another request completed the shared refresh while this request
                    // was waiting for the lock. Reuse its token for the retry.
                    return@synchronized true
                }
                val base = serverBase().ifBlank { return@synchronized false }
                val refreshPaths = listOf(
                    "/api/v1/auth/refresh",
                    "/api/v1/auth/token/renew"
                )
                for (path in refreshPaths) {
                    val request = Request.Builder()
                        .url(base.trimEnd('/') + path)
                        .post("{}".toRequestBody(JSON))
                        .header("Accept", "application/json")
                        .addSessionAccessToken()
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (response.code == 404 || response.code == 405) {
                            return@use
                        }
                        if (!response.isSuccessful) {
                            return@synchronized false
                        }
                        val accessToken = extractAccessToken(response.body?.string().orEmpty())
                        runBlocking {
                            context.dataStore.edit { prefs ->
                                if (accessToken.isNullOrBlank()) {
                                    prefs.remove(Keys.ACCESS_TOKEN)
                                } else {
                                    prefs[Keys.ACCESS_TOKEN] = accessToken
                                }
                            }
                        }
                        return@synchronized true
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    private fun requestAction(path: String, method: String): String {
        return when {
            path == "/api/v1/libraries" -> "load libraries"
            path.contains("/audio-progress") -> "sync listening progress"
            path.contains("/progress") && method == "DELETE" -> "clear reading progress"
            path.contains("/progress") -> "sync reading progress"
            path.endsWith("/status") && method == "PATCH" -> "sync reading status"
            path.contains("/annotations") && method == "POST" -> "create annotation"
            path.contains("/annotations") && method == "PATCH" -> "update annotation"
            path.contains("/annotations") && method == "DELETE" -> "delete annotation"
            path.contains("/books") && method == "POST" -> "load books"
            else -> "complete this request"
        }
    }

    private fun ensureNonEmptyFile(target: File, message: String) {
        if (target.length() > 0L) {
            return
        }
        target.delete()
        throw UserFacingException(message)
    }

    private suspend fun File.isReadableLocalReaderFile(book: BookSummary): Boolean {
        val readable = ReaderFileValidator.isReadable(book.mediaKind, this)
        if (!readable) {
            book.fileId?.let { fileId ->
                downloadStore.delete(getServerUrl().orEmpty(), fileId)
            }
        }
        return readable
    }

    private suspend fun clearCookies() = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { continuation ->
            val manager = CookieManager.getInstance()
            manager.removeSessionCookies(null)
            manager.removeAllCookies {
                manager.flush()
                if (continuation.isActive) {
                    continuation.resume(Unit)
                }
            }
        }
    }

    private fun IOException.isLikelyLocalStorageFailure(): Boolean {
        return this is FileNotFoundException ||
            this is FileSystemException ||
            this is AccessDeniedException ||
            this is NoSuchFileException ||
            message.orEmpty().contains("no space", ignoreCase = true) ||
            message.orEmpty().contains("not enough space", ignoreCase = true) ||
            message.orEmpty().contains("enospc", ignoreCase = true)
    }

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val SELECTED_LIBRARY_ID = stringPreferencesKey("selected_library_id")
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
    }

    private fun sessionAccessToken(): String? = runBlocking {
        context.dataStore.data.first()[Keys.ACCESS_TOKEN]
    }

    private fun Request.Builder.addSessionAccessToken(): Request.Builder {
        sessionAccessToken()
            ?.takeIf { it.isNotBlank() }
            ?.let { header("Authorization", "Bearer $it") }
        return this
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

enum class SyncAttemptResult {
    Success,
    AuthenticationBlocked,
    TransientFailure,
    Unsupported
}

enum class SessionState {
    Authenticated,
    Unauthenticated,
    Unavailable
}

enum class ServerCheckResult {
    Reachable,
    MalformedUrl,
    UnreachableHost,
    Timeout,
    TlsFailure,
    Redirected,
    HttpFailure,
    NetworkFailure
}

class AuthenticationRequiredException : IllegalStateException("Authentication required.")
enum class UserFacingReason {
    GENERIC,
    LOCAL_READER_UNAVAILABLE,
    CAPABILITY_UNAVAILABLE
}

class UserFacingException(
    message: String,
    val reason: UserFacingReason = UserFacingReason.GENERIC
) : IllegalStateException(message)
class InvalidCredentialsException : IOException("Invalid credentials.")
class LoginRateLimitedException : IOException("Login rate limited.")
class LoginVerificationException : IOException("The server did not confirm the new session.")
class HttpRequestException(
    val code: Int,
    val action: String
) : IOException("HTTP $code while trying to $action.")

internal data class LibraryJumpBucketsResponse(
    val buckets: List<LibraryJumpBucket>,
    val total: Int
)

private class WebViewCookieJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val manager = CookieManager.getInstance()
        cookies.forEach { manager.setCookie(url.toString(), it.toString()) }
        manager.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = CookieManager.getInstance().getCookie(url.toString()) ?: return emptyList()
        return raw.split(';').mapNotNull { Cookie.parse(url, it.trim()) }
    }
}

internal object BookOrbitPayloadParser {
    fun parseHomeShelfPreferences(payload: String): HomeShelfPreferences {
        val root = runCatching { JSONObject(payload) }.getOrNull() ?: return HomeShelfPreferences()
        val user = root.optJSONObject("user") ?: root
        val dashboardConfig = user.optJSONObject("settings")
            ?.optJSONObject("dashboardShelfConfig")
            ?: return HomeShelfPreferences(source = HomeShelfPreferenceSource.LOCAL_FALLBACK)
        val syncValue = dashboardConfig.opt("syncAcrossSessions")
        if (syncValue !is Boolean) return HomeShelfPreferences()
        if (!dashboardConfig.optBoolean("syncAcrossSessions")) {
            return HomeShelfPreferences(source = HomeShelfPreferenceSource.LOCAL_FALLBACK)
        }
        val scrollers = dashboardConfig.optJSONArray("scrollers") ?: JSONArray()
        val onDeckEnabled = (0 until scrollers.length()).any { index ->
            val scroller = scrollers.optJSONObject(index) ?: return@any false
            scroller.optString("type") == "up-next-in-series" &&
                scroller.opt("enabled") is Boolean &&
                scroller.optBoolean("enabled")
        }
        return HomeShelfPreferences(
            onDeckEnabled = onDeckEnabled,
            source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
        )
    }

    fun parseSmartScopes(payload: String): List<SmartScope> {
        val array = runCatching {
            when (val root = JSONTokener(payload).nextValue()) {
                is JSONArray -> root
                is JSONObject -> {
                    when (val data = root.opt("data")) {
                        is JSONArray -> data
                        is JSONObject -> data.catalogArray("items", "smartScopes", "scopes", "results")
                        else -> root.catalogArray("items", "smartScopes", "scopes", "results")
                    }
                }
                else -> JSONArray()
            }
        }.getOrElse {
            throw UserFacingException("The server returned malformed data while trying to load smart scopes.")
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.numberValue("id", "scopeId", "_id")?.toLong() ?: continue
                add(
                    SmartScope(
                        id = id,
                        name = item.stringValue("name", "title", "label") ?: "Smart scope $id",
                        bookCount = item.numberValue("bookCount", "booksCount", "totalBooks", "total")
                            ?.toInt()?.takeIf { it >= 0 },
                        description = item.stringValue("description", "summary")
                    )
                )
            }
        }
    }

    fun parseCollections(payload: String): List<BookCollection> {
        val array = runCatching {
            when (val root = JSONTokener(payload).nextValue()) {
                is JSONArray -> root
                is JSONObject -> {
                    val data = root.optJSONObject("data")
                    root.optJSONArray("data")
                        ?: root.optJSONArray("collections")
                        ?: root.optJSONArray("items")
                        ?: root.optJSONArray("results")
                        ?: data?.optJSONArray("collections")
                        ?: data?.optJSONArray("items")
                        ?: data?.optJSONArray("results")
                        ?: JSONArray()
                }
                else -> JSONArray()
            }
        }.getOrElse {
            throw UserFacingException("The server returned malformed data while trying to load collections.")
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id", "collectionId", "_id") ?: continue
                add(
                    BookCollection(
                        id = id,
                        name = item.stringValue("name", "title", "label") ?: "Collection $id",
                        bookCount = item.numberValue("bookCount", "booksCount", "totalBooks", "total")
                            ?.toInt()?.takeIf { it >= 0 },
                        description = item.stringValue("description", "summary")
                    )
                )
            }
        }
    }

    fun parseSmartScopeBooksPage(scopeId: Long, payload: String, downloads: Map<String, DownloadRecord>, serverBase: String): SeriesBooksPage {
        val root = extractObject(payload, "load smart scope $scopeId books")
        val books = parseBooks("", root.toString(), downloads, serverBase, isLocalOnlyOverride = false)
        return SeriesBooksPage(books, root.numberValue("total")?.toInt(), root.numberValue("page")?.toInt(), root.numberValue("size")?.toInt(), SeriesDetailInfo(scopeId.toString(), "Smart scope $scopeId", books.size, books.count { it.isRead }, books = books))
    }
    fun parsePrimaryFileId(payload: String): String? {
        return extractObject(payload, "resolve the current book file")
            .optJSONArray("files")
            .selectPrimaryFile()
            ?.stringValue("id", "_id", "fileId")
    }

    fun parseUserStatisticsSummary(payload: String): UserStatisticsSummary {
        val root = extractObject(payload, "load user statistics summary")
        return UserStatisticsSummary(
            trackedBooks = root.numberValue("trackedBooks")?.toInt()?.coerceAtLeast(0) ?: 0,
            startedBooks = root.numberValue("startedBooks")?.toInt()?.coerceAtLeast(0) ?: 0,
            inProgressBooks = root.numberValue("inProgressBooks")?.toInt()?.coerceAtLeast(0) ?: 0,
            completedBooks = root.numberValue("completedBooks")?.toInt()?.coerceAtLeast(0) ?: 0,
            meanProgressPercent = root.numberValue("meanProgressPercent")?.coerceIn(0.0, 100.0) ?: 0.0
        )
    }

    fun parseUserDailyReading(payload: String): List<UserDailyReadingStat> {
        val array = extractArray(payload, "load user daily reading")
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    UserDailyReadingStat(
                        day = item.stringValue("day") ?: continue,
                        readingSeconds = item.numberValue("readingSeconds")?.toLong()?.coerceAtLeast(0L) ?: 0L,
                        progressDelta = item.numberValue("progressDelta") ?: 0.0,
                        eventsCount = item.numberValue("eventsCount")?.toInt()?.coerceAtLeast(0) ?: 0
                    )
                )
            }
        }
    }

    fun parseAchievements(payload: String): AchievementCatalogue {
        val root = extractObject(payload, "load achievements")
        val categories = root.optJSONArray("categories") ?: JSONArray()
        val items = buildList {
            for (categoryIndex in 0 until categories.length()) {
                val category = categories.optJSONObject(categoryIndex) ?: continue
                val categoryKey = category.stringValue("key") ?: "other"
                val categoryLabel = category.stringValue("label") ?: categoryKey
                val achievements = category.optJSONArray("achievements") ?: continue
                for (achievementIndex in 0 until achievements.length()) {
                    val achievement = achievements.optJSONObject(achievementIndex) ?: continue
                    val key = achievement.stringValue("key") ?: continue
                    add(
                        AchievementItem(
                            key = key,
                            category = achievement.stringValue("category") ?: categoryKey,
                            categoryLabel = categoryLabel,
                            name = achievement.stringValue("name") ?: "Achievement",
                            description = achievement.stringValue("description").orEmpty(),
                            iconName = achievement.stringValue("iconName") ?: "award",
                            rarity = achievement.stringValue("rarity") ?: "common",
                            threshold = achievement.numberValue("threshold")?.toInt(),
                            hidden = achievement.booleanValue("hidden"),
                            earned = achievement.booleanValue("earned"),
                            awardedAt = achievement.stringValue("awardedAt"),
                            currentProgress = achievement.numberValue("currentProgress")?.toInt(),
                            sortOrder = achievement.numberValue("sortOrder")?.toInt() ?: 0
                        )
                    )
                }
            }
        }

        return AchievementCatalogue(
            items = items,
            totalEarned = root.numberValue("totalEarned")?.toInt()?.coerceAtLeast(0)
                ?: items.count { it.earned },
            totalAvailable = root.numberValue("totalAvailable")?.toInt()?.coerceAtLeast(0)
                ?: items.size
        )
    }

    fun parseLibraries(payload: String): List<LibrarySummary> {
        val array = extractArray(payload, "load libraries")
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                add(
                    LibrarySummary(
                        id = obj.stringValue("id", "_id", "libraryId")
                            ?: "library-$index",
                        name = obj.stringValue("name", "title", "label")
                            ?: "Library ${index + 1}",
                        description = obj.stringValue("description", "summary"),
                        coverAspectRatio = CoverAspectRatio.fromWireValue(
                            obj.stringValue("coverAspectRatio")
                        )
                    )
                )
            }
        }
    }

    fun parseBooks(
        libraryId: String,
        payload: String,
        downloads: Map<String, DownloadRecord>,
        serverBase: String,
        preferredFileId: String? = null,
        isLocalOnlyOverride: Boolean? = null
    ): List<BookSummary> {
        val array = extractArray(payload, "load books")
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val primaryFile = obj.optJSONArray("files").selectPrimaryFile(preferredFileId)
                val isServerMissing = primaryFile.isMissingResource() || obj.optJSONObject("file").isMissingResource() || obj.isMissingResource()
                val fileId = primaryFile?.stringValue("id", "_id", "fileId")
                    ?: obj.stringValue("fileId", "file_id")
                    ?: obj.optJSONObject("file")?.stringValue("id", "_id")
                    ?: obj.optJSONObject("bookFile")?.stringValue("id", "_id")
                val format = primaryFile?.stringValue("format", "mimeType", "mime_type", "extension")
                    ?: obj.stringValue("format", "mimeType", "mime_type", "extension")
                val availableFormats = normalizedAvailableFormats(
                    buildList {
                        val files = obj.optJSONArray("files")
                        if (files != null) {
                            for (fileIndex in 0 until files.length()) {
                                val file = files.optJSONObject(fileIndex) ?: continue
                                val fileFormat = file.stringValue("format", "mimeType", "mime_type", "extension")
                                val fileTitle = file.stringValue("name", "title", "path", "filename")
                                add(fileFormat to inferMediaKind(fileFormat, fileTitle))
                            }
                        } else {
                            add(format to inferMediaKind(format, obj.stringValue("title", "name")))
                        }
                    }
                )
                val availableFileFormatsById = buildMap {
                    val files = obj.optJSONArray("files") ?: return@buildMap
                    for (fileIndex in 0 until files.length()) {
                        val file = files.optJSONObject(fileIndex) ?: continue
                        val fileId = file.stringValue("id", "_id", "fileId") ?: continue
                        val fileFormat = file.stringValue("format", "mimeType", "mime_type", "extension")
                        val fileMediaKind = inferMediaKind(
                            fileFormat,
                            file.stringValue("name", "title", "path", "filename")
                        )
                        progressSourceFormatLabel(fileFormat, fileMediaKind)?.let { label ->
                            put(fileId, label)
                        }
                    }
                }
                val mediaKind = inferMediaKind(
                    format = format,
                    title = primaryFile?.stringValue("name", "title", "path", "filename")
                        ?: obj.stringValue("title", "name")
                )
                val bookId = obj.stringValue("id", "_id", "bookId") ?: "book-$index"
                val readingProgress = obj.optJSONObject("readingProgress")
                    ?: obj.optJSONObject("readProgress")
                    ?: obj.optJSONObject("userProgress")
                    ?: obj.optJSONObject("progress")
                val readStatus = obj.optJSONObject("readStatus")
                    ?: obj.optJSONObject("readingStatus")
                    ?: obj.optJSONObject("userBookStatus")
                val series = obj.optJSONObject("series")
                    ?: obj.optJSONArray("series")?.optJSONObject(0)
                val progressPercent = normalizeStoredProgressPercent(
                    readingProgress.progressPercent()
                        ?: obj.numberValue(
                            "readingProgress",
                            "readProgress",
                            "userProgress",
                            "progressPercent"
                        )?.toFloat()
                )
                val readStatusValue = readStatus?.stringValue("status", "state")
                    ?.trim()
                    ?.lowercase(Locale.US)
                val suppressUnreadReadingActivity = readStatusValue == "unread" &&
                    (progressPercent == null || progressPercent <= 0f)
                val progressLabel = if (suppressUnreadReadingActivity) {
                    null
                } else {
                    progressPercent
                        ?.takeIf { it > 0f }
                        ?.let { "${formatProgressValue(it)}%" }
                        ?: readingProgress.progressLabel()
                }
                val progressPositionMs = readingProgress.progressPositionMs()
                    .takeUnless { suppressUnreadReadingActivity }
                val progressPageIndex = readingProgress.progressPageIndex()
                    .takeUnless { suppressUnreadReadingActivity }
                val serverLastReadAtMillis = if (suppressUnreadReadingActivity) null else
                    obj.timestampValue("lastReadAt", "lastReadDate") ?: readingProgress.timestampValue("lastReadAt")
                val lastReadAtMillis = if (suppressUnreadReadingActivity) {
                    null
                } else {
                    serverLastReadAtMillis
                        ?: readingProgress.timestampValue("updatedAt", "finishedAt", "completedAt")
                        ?: readStatus.timestampValue("finishedAt", "startedAt", "updatedAt")
                }
                add(
                    BookSummary(
                        libraryId = obj.stringValue("libraryId", "library_id") ?: libraryId,
                        id = bookId,
                        fileId = fileId,
                        title = obj.stringValue("title", "name", "displayName") ?: "Untitled",
                        author = obj.authorDisplayName(),
                        language = obj.stringValue("language", "lang", "languageCode"),
                        format = format,
                        availableFormats = availableFormats,
                        mediaKind = mediaKind,
                        streamUrl = fileId?.let { "$serverBase/api/v1/books/files/$it/serve" },
                        downloadUrl = fileId?.let { "$serverBase/api/v1/books/files/$it/download" },
                        coverUrl = obj.resolveCoverUrl(serverBase = serverBase, bookId = bookId),
                        audiobookCoverUrl = obj.resolveAudiobookCoverUrl(
                            serverBase = serverBase,
                            primaryFile = primaryFile
                        ),
                        localPath = fileId?.let { downloads[it]?.localPath },
                        downloadedSourceUpdatedAtMillis = fileId?.let {
                            downloads[it]?.sourceUpdatedAtMillis
                        },
                        progressLabel = progressLabel,
                        progressPercent = progressPercent,
                        progressPositionMs = progressPositionMs,
                        progressPageIndex = progressPageIndex,
                        seriesId = series?.stringValue("id", "_id", "seriesId")
                            ?: obj.stringValue("seriesId", "series_id"),
                        seriesName = series?.stringValue("name", "title")
                            ?: obj.stringValue("seriesName", "series_name")
                            ?: obj.optString("series").takeIf { it.isNotBlank() },
                        seriesIndex = obj.numberValue("seriesIndex", "seriesNumber", "sequence")
                            ?: series?.numberValue("index", "number", "position"),
                        readStatus = BookReadStatus.fromWireValue(readStatusValue),
                        isRead = progressPercent?.let { it >= 99.5f } == true ||
                            readingProgress.booleanValue("completed", "isRead", "read") ||
                            readStatusValue == "read" ||
                            readStatusValue == "skimmed" ||
                            obj.booleanValue("isRead", "read"),
                        isServerMissing = isServerMissing,
                        isLocalOnlyOverride = isLocalOnlyOverride,
                        addedAtMillis = obj.timestampValue("createdAt", "addedAt", "dateAdded"),
                        updatedAtMillis = obj.timestampValue("updatedAt", "modifiedAt", "dateModified"),
                        lastReadAtMillis = lastReadAtMillis,
                        serverLastReadAtMillis = serverLastReadAtMillis,
                        availableFileFormatsById = availableFileFormatsById
                    )
                )
            }
        }.withCurrentDownloads(downloads)
    }

    internal fun progressSourceFormatLabel(format: String?, mediaKind: MediaKind): String? =
        if (mediaKind == MediaKind.AUDIO) {
            "Audiobook"
        } else {
            normalizedAvailableFormats(listOf(format to mediaKind)).firstOrNull()
        }

    fun parseLatestReadingActivity(payload: String): BookReadingActivity? {
        val entries = extractProgressArray(payload, "load reading activity")
        val activities = buildList {
            for (index in 0 until entries.length()) {
                val entry = entries.optJSONObject(index)
                    ?: throw UserFacingException("The server returned malformed reading activity.")
                val fileId = entry.stringValue("fileId", "file_id")
                    ?: throw UserFacingException("The server returned reading activity without a file ID.")
                if (!fileId.matches(Regex("[0-9]+"))) {
                    throw UserFacingException("The server returned an invalid reading activity file ID.")
                }
                val timestamp = entry.timestampValue("updatedAt", "lastReadAt") ?: continue
                val percentage = entry.progressPercent()?.let(::normalizeStoredProgressPercent) ?: continue
                add(
                    BookReadingActivity(
                        fileId = fileId,
                        lastReadAtMillis = timestamp,
                        progressPercent = percentage
                    )
                )
            }
        }
        val latestTimestamp = activities.mapNotNull(BookReadingActivity::lastReadAtMillis).maxOrNull() ?: return null
        return activities.filter { it.lastReadAtMillis == latestTimestamp }.singleOrNull()
    }

    fun parseReaderProgress(
        book: BookSummary,
        payload: String,
        availableFiles: List<BookFileOption> = emptyList()
    ): BookSummary {
        val progress = if (book.mediaKind == MediaKind.AUDIO) {
            extractObject(payload, "load audiobook progress")
        } else {
            extractProgressArray(payload, "load ebook progress")
                .let { entries ->
                    (0 until entries.length())
                        .asSequence()
                        .mapNotNull { entries.optJSONObject(it) }
                        .firstOrNull { entry ->
                            entry.stringValue("fileId", "file_id") == book.fileId
                        }

                }
                ?: return book
        }

        if (book.mediaKind == MediaKind.AUDIO) {
            val currentFileId = progress.stringValue("currentFileId", "current_file_id")
            if (currentFileId == null) return book
            if (currentFileId != book.fileId) {
                val matchedFile = availableFiles.firstOrNull {
                    it.mediaKind == MediaKind.AUDIO && it.fileId == currentFileId
                } ?: return book
                val resolvedBook = book.copy(
                    fileId = matchedFile.book.fileId,
                    streamUrl = matchedFile.book.streamUrl,
                    format = matchedFile.book.format
                )
                return resolvedBook.mergeReaderProgress(progress)
            }
        }
        return book.mergeReaderProgress(progress)
    }

    fun parseReadingActivityFileIds(payload: String): List<String> {
        val entries = try {
            when (val root = JSONTokener(payload).nextValue()) {
                is JSONArray -> root
                is JSONObject -> root.optJSONArray("data") ?: root.optJSONArray("items")
                    ?: root.optJSONArray("progress") ?: root.optJSONArray("results")
                    ?: throw UserFacingException("The server returned malformed reading activity.")
                else -> throw UserFacingException("The server returned malformed reading activity.")
            }
        } catch (error: org.json.JSONException) {
            throw UserFacingException("The server returned malformed reading activity.")
        }
        return buildList {
            for (index in 0 until entries.length()) {
                val entry = entries.optJSONObject(index)
                    ?: throw UserFacingException("The server returned malformed reading activity.")
                val id = entry.stringValue("fileId", "file_id")
                    ?: throw UserFacingException("The server returned a reading activity without a file ID.")
                if (!id.matches(Regex("[0-9]+"))) {
                    throw UserFacingException("The server returned an invalid reading activity file ID.")
                }
                add(id)
            }
        }.distinct()
    }

    fun parseFileLastReadAt(payload: String): Long? =
        extractObject(payload, "load file reading activity").timestampValue("lastReadAt")

    fun parseAudiobookManifest(payload: String): AudiobookManifest {
        val root = extractObject(payload, "load audiobook manifest")
        val assets = root.optJSONArray("assets")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    val asset = array.optJSONObject(index) ?: continue
                    val assetId = asset.stringValue("assetId", "asset_id") ?: continue
                    val format = asset.stringValue("format") ?: continue
                    add(
                        AudiobookManifestAsset(
                            assetId = assetId,
                            sequence = asset.numberValue("sequence")?.toInt() ?: index,
                            format = format,
                            durationMs = asset.numberValue("durationMs", "duration_ms")?.toLong(),
                            sizeBytes = asset.numberValue("sizeBytes", "size_bytes")?.toLong(),
                            etag = asset.stringValue("etag")
                        )
                    )
                }
            }
        }.orEmpty()
        val chapters = root.optJSONArray("chapters")?.let { array ->
            buildList {
                for (index in 0 until array.length()) {
                    val chapter = array.optJSONObject(index) ?: continue
                    val title = chapter.stringValue("title") ?: continue
                    val startMs = chapter.numberValue("startMs", "start_ms")?.toLong() ?: continue
                    add(AudiobookChapter(title = title, startMs = startMs))
                }
            }
        }.orEmpty()
        return AudiobookManifest(
            revision = root.stringValue("revision") ?: "",
            assets = assets,
            chapters = chapters,
            totalDurationMs = root.numberValue("totalDurationMs", "total_duration_ms")?.toLong() ?: 0L
        )
    }

    fun parseAudiobookPlaybackState(payload: String): AudiobookPlaybackState? {
        if (payload.trim() == "null") return null
        val root = extractObject(payload, "load audiobook playback state")
        return AudiobookPlaybackState(
            assetId = root.stringValue("assetId", "asset_id")
                ?: throw UserFacingException("BookOrbit returned no audiobook asset identity."),
            positionMs = root.numberValue("positionMs", "position_ms")?.toLong() ?: 0L,
            percentage = root.numberValue("percentage")?.toFloat()?.coerceIn(0f, 100f),
            capturedAtMillis = root.timestampValue("capturedAt", "captured_at"),
            revision = root.numberValue("revision")?.toInt() ?: 0,
            manifestRevision = root.stringValue("manifestRevision", "manifest_revision").orEmpty()
        )
    }

    fun parseAudiobookReadingActivity(
        playbackPayload: String,
        manifestPayload: String,
        audioFileIds: List<String>
    ): BookReadingActivity? {
        val state = parseAudiobookPlaybackState(playbackPayload) ?: return null
        val manifest = parseAudiobookManifest(manifestPayload)
        val assetIndex = manifest.assets.sortedBy(AudiobookManifestAsset::sequence)
            .indexOfFirst { it.assetId == state.assetId }
        val fileId = audioFileIds.getOrNull(assetIndex) ?: return null
        val progressPercent = state.percentage?.let(::normalizeStoredProgressPercent) ?: return null
        return BookReadingActivity(
            fileId = fileId,
            lastReadAtMillis = state.capturedAtMillis,
            progressPercent = progressPercent
        )
    }

    fun parseLibraryBooksPage(
        libraryId: String,
        payload: String,
        downloads: Map<String, DownloadRecord>,
        serverBase: String
    ): LibraryBooksPage {
        val root = extractObject(payload, "load books")
        return LibraryBooksPage(
            items = parseBooks(libraryId, root.toString(), downloads, serverBase),
            total = root.numberValue("total")?.toInt()?.takeIf { it >= 0 },
            seriesTotal = root.numberValue("seriesTotal", "totalSeries", "seriesCount")?.toInt()?.takeIf { it >= 0 },
            page = root.numberValue("page")?.toInt(),
            size = root.numberValue("size")?.toInt()
        )
    }

    fun parseLibraryJumpBuckets(payload: String): LibraryJumpBucketsResponse {
        val root = extractObject(payload, "load library jump targets")
        val array = root.optJSONArray("buckets") ?: JSONArray()
        val buckets = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.stringValue("key") ?: continue
                val targetIndex = item.numberValue("index")?.toInt()?.takeIf { it >= 0 } ?: continue
                add(
                    LibraryJumpBucket(
                        key = key,
                        label = item.stringValue("label") ?: key,
                        index = targetIndex
                    )
                )
            }
        }
        return LibraryJumpBucketsResponse(
            buckets = buckets,
            total = root.numberValue("total")?.toInt()?.coerceAtLeast(0) ?: 0
        )
    }

    fun parseCawpileRatingAvailability(
        appInfoPayload: String,
        authMePayload: String
    ): CawpileRatingAvailability {
        fun objectOrNested(payload: String, vararg keys: String): JSONObject {
            val root = runCatching { JSONObject(payload) }.getOrNull() ?: return JSONObject()
            var current = root
            for (key in keys) {
                val nested = current.optJSONObject(key) ?: continue
                current = nested
            }
            return current
        }

        val appInfo = objectOrNested(appInfoPayload, "data")
        val features = appInfo.optJSONArray("features") ?: JSONArray()
        val featureNames = buildSet {
            for (index in 0 until features.length()) {
                val value = features.opt(index)
                when (value) {
                    is String -> add(value)
                    is JSONObject -> value.stringValue("name", "id", "key")?.let(::add)
                }
            }
        }
        val authRoot = runCatching { JSONObject(authMePayload) }.getOrNull() ?: return CawpileRatingAvailability()
        val user = authRoot.optJSONObject("user")
            ?: authRoot.optJSONObject("data")?.optJSONObject("user")
            ?: authRoot.optJSONObject("data")
            ?: authRoot
        val settingEnabled = user.optJSONObject("settings")?.optBoolean("cawpileRatings", false) == true
        val enabled = "cawpile-ratings" in featureNames && settingEnabled
        return CawpileRatingAvailability(
            enabled = enabled,
            supportsHalfStarConversion = enabled && "cawpile-half-stars" in featureNames
        )
    }

    fun parseBookDetail(
        fallback: BookSummary,
        payload: String,
        downloads: Map<String, DownloadRecord>,
        serverBase: String
    ): BookDetailInfo {
        val obj = extractObject(payload, "load book details")
        val parsedBook = parseBooks(
            libraryId = fallback.libraryId,
            payload = JSONObject().put("items", JSONArray().put(obj)).toString(),
            downloads = downloads,
            serverBase = serverBase,
            preferredFileId = fallback.fileId
        ).singleOrNull()
        val book = parsedBook?.copy(
            fileId = parsedBook.fileId ?: fallback.fileId,
            author = parsedBook.author ?: fallback.author,
            format = parsedBook.format ?: fallback.format,
            mediaKind = parsedBook.mediaKind.takeUnless { it == MediaKind.UNKNOWN } ?: fallback.mediaKind,
            streamUrl = parsedBook.streamUrl ?: fallback.streamUrl,
            downloadUrl = parsedBook.downloadUrl ?: fallback.downloadUrl,
            coverUrl = parsedBook.coverUrl ?: fallback.coverUrl,
            coverAspectRatio = fallback.coverAspectRatio,
            localPath = parsedBook.localPath ?: fallback.localPath,
            progressLabel = parsedBook.progressLabel ?: fallback.progressLabel,
            progressPercent = parsedBook.progressPercent ?: fallback.progressPercent,
            progressPositionMs = parsedBook.progressPositionMs ?: fallback.progressPositionMs,
            progressPageIndex = parsedBook.progressPageIndex ?: fallback.progressPageIndex,
            seriesId = parsedBook.seriesId ?: fallback.seriesId,
            seriesName = parsedBook.seriesName ?: fallback.seriesName,
            seriesIndex = parsedBook.seriesIndex ?: fallback.seriesIndex,
            readStatus = parsedBook.readStatus ?: fallback.readStatus,
            isRead = parsedBook.isRead || fallback.isRead,
            isServerMissing = parsedBook.isServerMissing || fallback.isServerMissing
        ) ?: fallback
        val files = obj.optJSONArray("files")
        val publishedDate = obj.stringValue("publishedDate", "publicationDate")
            ?: obj.numberValue("publishedYear", "publicationYear")?.toInt()?.toString()
        val audioMetadata = obj.optJSONObject("audioMetadata")
        val audioChapters = audioMetadata.audioChapters()
        val detailFolderPath = obj.stringValue("folderPath", "folder_path")
            ?.replace('\\', '/')
            ?.trimEnd('/')
            ?.takeIf { it.isNotBlank() }
        val availableFiles = buildList {
            if (files != null) {
                for (index in 0 until files.length()) {
                    val file = files.optJSONObject(index) ?: continue
                    val fileId = file.stringValue("id", "_id", "fileId")
                        ?: continue
                    val fileBook = parseBooks(
                        libraryId = fallback.libraryId,
                        payload = JSONObject().put("items", JSONArray().put(obj)).toString(),
                        downloads = downloads,
                        serverBase = serverBase,
                        preferredFileId = fileId
                    ).singleOrNull() ?: continue
                    if (fileBook.mediaKind != MediaKind.UNKNOWN) {
                        add(
                            BookFileOption(
                                book = fileBook.copy(
                                    coverAspectRatio = if (fileBook.mediaKind == MediaKind.AUDIO && fileBook.audiobookCoverUrl != null) {
                                        CoverAspectRatio.SQUARE
                                    } else {
                                        book.coverAspectRatio
                                    },
                                    audioChapters = if (fileBook.mediaKind == MediaKind.AUDIO) {
                                        audioChapters
                                    } else {
                                        emptyList()
                                    }
                                ),
                                filename = file.stringValue("filename", "fileName", "name")
                                    ?: file.stringValue("absolutePath", "absolute_path", "path")
                                        ?.replace('\\', '/')
                                        ?.substringAfterLast('/'),
                                sizeBytes = file.numberValue("sizeBytes", "size")?.toLong(),
                                role = file.stringValue("role"),
                                updatedAtMillis = file.timestampValue(
                                    "updatedAt", "modifiedAt", "lastModifiedAt"
                                ),
                                durationMs = file.numberValue("durationSeconds", "duration")
                                    ?.toDouble()
                                    ?.takeIf { it.isFinite() && it > 0.0 }
                                    ?.times(1000.0)
                                    ?.coerceAtMost(Long.MAX_VALUE.toDouble())
                                    ?.roundToLong(),
                                groupingPath = detailFolderPath
                                    ?: file.stringValue("absolutePath", "absolute_path")
                                        ?.replace('\\', '/')
                                        ?.substringBeforeLast('/', "")
                                        ?.trimEnd('/')
                                        ?.takeIf { it.isNotBlank() }
                                    ?: file.stringValue(
                                        "groupingPath", "grouping_path", "folderPath", "folder_path",
                                        "relativePath", "relative_path", "relPath", "path"
                                    )
                                        ?.replace('\\', '/')
                                        ?.substringBeforeLast('/', "")
                                        ?.trimEnd('/')
                                        ?.takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }
        val summedAudioDurationSeconds = AudiobookTimeline
            .totalDurationMs(
                AudiobookTimeline.selectedPlaybackAudioFiles(
                    availableFiles,
                    book.fileId
                )
            )
            ?.let { totalMs ->
                totalMs / 1000L + if (totalMs % 1000L >= 500L) 1L else 0L
            }
        return BookDetailInfo(
            book = book.copy(audioChapters = audioChapters),
            libraryName = obj.stringValue("libraryName"),
            subtitle = obj.stringValue("subtitle"),
            synopsis = obj.stringValue("description", "synopsis", "summary"),
            publisher = obj.stringValue("publisher"),
            publishedDate = publishedDate,
            language = obj.stringValue("language"),
            pageCount = obj.numberValue("pageCount", "pages")?.toInt(),
            isbn10 = obj.stringValue("isbn10"),
            isbn13 = obj.stringValue("isbn13", "isbn"),
            genres = obj.stringList("genres"),
            tags = obj.stringList("tags"),
            userRating = (
                obj.numberValue("ratingExact")
                    ?: obj.numberValue("userRating", "rating")
                )?.takeIf { it.isFinite() && it in 0.5..5.0 && it * 2.0 % 1.0 == 0.0 },
            cawpile = obj.optJSONObject("cawpile").toCawpileRating(),
            narrators = obj.stringList("narrators"),
            fileCount = files?.length() ?: 0,
            availableFiles = availableFiles,
            totalSizeBytes = files.sumLong("sizeBytes", "size"),
            durationSeconds = if (book.mediaKind == MediaKind.AUDIO) {
                audioMetadata?.numberValue("durationSeconds", "duration")?.toLong()
                    ?: summedAudioDurationSeconds
            } else {
                files.maxLong("durationSeconds", "duration")
                    ?: audioMetadata?.numberValue("durationSeconds", "duration")?.toLong()
            },
            audioChapters = audioChapters,
            providerIds = obj.optJSONObject("providerIds").toProviderIds()
        )
    }

    private fun JSONObject?.toCawpileRating(): CawpileRating? {
        val root = this ?: return null
        val variant = CawpileVariant.fromWireValue(root.opt("variant") as? String) ?: return null
        val scores = root.optJSONObject("scores") ?: return null
        fun score(slot: String): Int? {
            val raw = scores.opt(slot) as? Number ?: return null
            val value = raw.toDouble()
            if (!value.isFinite() || value % 1.0 != 0.0 || value !in 1.0..10.0) return null
            return value.toInt()
        }
        val values = listOf("c", "a", "w", "p", "i", "l", "e").map { score(it) ?: return null }
        return runCatching {
            CawpileRating(
                variant = variant,
                scores = CawpileScores(
                    c = values[0], a = values[1], w = values[2], p = values[3],
                    i = values[4], l = values[5], e = values[6]
                )
            )
        }.getOrNull()
    }

    private fun JSONObject?.toProviderIds(): List<BookProviderId> {
        if (this == null) return emptyList()
        return buildList {
            for (key in keys()) {
                val value = opt(key) as? String ?: continue
                if (value.isBlank()) continue
                add(BookProviderId(key, value))
            }
        }
    }

    fun parseSeriesDetail(
        seriesId: String,
        payload: String,
        downloads: Map<String, DownloadRecord>,
        serverBase: String
    ): SeriesDetailInfo = parseSeriesBooksPage(
        seriesId = seriesId,
        payload = payload,
        downloads = downloads,
        serverBase = serverBase
    ).seriesInfo

    fun parseSeriesBooksPage(
        seriesId: String,
        payload: String,
        downloads: Map<String, DownloadRecord>,
        serverBase: String,
        libraryId: String = ""
    ): SeriesBooksPage {
        val root = extractObject(payload, "load series details")
        val books = parseBooks(
            libraryId = libraryId,
            payload = root.toString(),
            downloads = downloads,
            serverBase = serverBase
        ).sortedWith(compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }.thenBy { it.title })
        val info = root.optJSONObject("seriesInfo") ?: JSONObject()
        val responseTotal = root.numberValue("total")?.toInt()?.takeIf { it >= 0 }
        val metadataBookCount = info.numberValue("bookCount")?.toInt()?.takeIf { it >= 0 }
        val seriesInfo = SeriesDetailInfo(
            id = info.stringValue("id") ?: seriesId,
            name = info.stringValue("name", "title") ?: books.firstOrNull()?.seriesName ?: "Series",
            bookCount = responseTotal ?: metadataBookCount ?: books.size,
            readCount = info.numberValue("readCount")?.toInt() ?: books.count { it.isRead },
            authors = info.stringList("authors"),
            possibleGaps = info.numberList("possibleGaps"),
            books = books,
            responseTotal = responseTotal,
            metadataBookCount = metadataBookCount
        )
        return SeriesBooksPage(
            books = books,
            total = responseTotal,
            page = root.numberValue("page")?.toInt(),
            size = root.numberValue("size")?.toInt(),
            seriesInfo = seriesInfo
        )
    }

    fun parseSeriesCatalogPage(
        payload: String,
        serverBase: String
    ): SeriesCatalogPage {
        val root = extractObject(payload, "load series")
        val array = root.catalogArray("items", "series", "results")
        val items = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val info = item.optJSONObject("seriesInfo") ?: item
                val id = info.stringValue("id", "_id", "seriesId") ?: "series-$index"
                val coverBookId = info.stringList("coverBookIds").firstOrNull()
                    ?: item.stringList("coverBookIds").firstOrNull()
                val representativeThumbnailPath = coverBookId?.let { "/api/v1/books/$it/thumbnail" }
                add(
                    SeriesSummary(
                        id = id,
                        name = info.stringValue("name", "title", "displayName") ?: "Series ${index + 1}",
                        authors = info.stringList("authors").ifEmpty {
                            info.authorDisplayName()?.split(",")?.map(String::trim).orEmpty()
                        },
                        bookCount = info.numberValue("bookCount", "totalBooks", "booksCount")?.toInt() ?: 0,
                        readCount = info.numberValue("readCount", "booksRead")?.toInt() ?: 0,
                        coverUrl = info.resolveCatalogImageUrl(
                            serverBase = serverBase,
                            fallbackPath = representativeThumbnailPath,
                            keys = arrayOf("coverUrl", "cover", "coverImage")
                        ) ?: representativeThumbnailPath?.let { "$serverBase$it" },
                        coverBookId = coverBookId,
                        lastAddedAtMillis = info.numberValue("lastAddedAtMillis", "lastAddedAt")?.toLong(),
                        availableFormats = normalizedAvailableFormats(
                            buildList {
                                info.stringList("formats").forEach { add(it to MediaKind.UNKNOWN) }
                                info.stringValue("format")?.let { add(it to MediaKind.UNKNOWN) }
                            }
                        )
                    )
                )
            }
        }
        return SeriesCatalogPage(
            items = items,
            total = root.numberValue("total")?.toInt()?.takeIf { it >= 0 },
            page = root.numberValue("page")?.toInt(),
            size = root.numberValue("size")?.toInt()
        )
    }

    fun parseAuthorCatalogPage(
        payload: String,
        serverBase: String
    ): AuthorCatalogPage {
        val root = extractObject(payload, "load authors")
        val array = root.catalogArray("items", "authors", "results")
        val items = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id", "_id", "authorId") ?: "author-$index"
                add(
                    AuthorSummary(
                        id = id,
                        name = item.stringValue("name", "displayName", "fullName", "title") ?: "Author ${index + 1}",
                        bookCount = item.numberValue("bookCount", "booksCount", "totalBooks")?.toInt() ?: 0,
                        photoUrl = item.resolveCatalogImageUrl(
                            serverBase = serverBase,
                            fallbackPath = "/api/v1/authors/$id/photo",
                            keys = arrayOf("photoUrl", "photo", "avatarUrl", "avatar", "imageUrl")
                        )
                    )
                )
            }
        }
        return AuthorCatalogPage(
            items = items,
            total = root.numberValue("total")?.toInt()?.takeIf { it >= 0 },
            page = root.numberValue("page")?.toInt(),
            size = root.numberValue("size")?.toInt()
        )
    }

    fun parseAuthorBooksPage(
        authorId: String,
        payload: String,
        downloads: Map<String, DownloadRecord>,
        serverBase: String
    ): AuthorBooksPage {
        val root = extractObject(payload, "load author books")
        val authorObject = root.optJSONObject("author") ?: root.optJSONObject("authorInfo") ?: JSONObject()
        val author = AuthorSummary(
            id = authorObject.stringValue("id", "_id", "authorId") ?: authorId,
            // Some author-book responses omit the nested author object. Keep that as an unknown
            // name so callers can retain the authoritative name they already have instead of
            // replacing it with a generic placeholder.
            name = authorObject.stringValue("name", "displayName", "fullName", "title").orEmpty(),
            bookCount = authorObject.numberValue("bookCount", "booksCount", "totalBooks")?.toInt()
                ?: root.numberValue("total")?.toInt()
                ?: 0,
            photoUrl = authorObject.resolveCatalogImageUrl(
                serverBase = serverBase,
                fallbackPath = "/api/v1/authors/$authorId/photo",
                keys = arrayOf("photoUrl", "photo", "avatarUrl", "avatar", "imageUrl")
            )
        )
        return AuthorBooksPage(
            author = author,
            items = parseBooks(
                libraryId = "",
                payload = root.toString(),
                downloads = downloads,
                serverBase = serverBase
            ),
            total = root.numberValue("total")?.toInt()?.takeIf { it >= 0 },
            page = root.numberValue("page")?.toInt(),
            size = root.numberValue("size")?.toInt()
        )
    }

    fun parseBookReadingSessions(payload: String): BookReadingSessionsResult {
        val root = extractObject(payload, "load reading sessions")
        val array = root.catalogArray("items", "sessions", "results")
        val items = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id", "_id") ?: continue
                add(
                    BookReadingSession(
                        id = id,
                        startedAt = item.stringValue("startedAt"),
                        endedAt = item.stringValue("endedAt"),
                        durationSeconds = item.numberValue("durationSeconds")?.toLong(),
                        progressDelta = item.numberValue("progressDelta"),
                        endProgress = item.numberValue("endProgress"),
                        format = item.stringValue("format"),
                        source = item.stringValue("source")
                    )
                )
            }
        }
        val statsObject = root.optJSONObject("stats")
        val stats = statsObject?.let {
            BookReadingSessionStats(
                totalSessions = it.numberValue("totalSessions", "sessionCount", "count")?.toInt(),
                totalDurationSeconds = it.numberValue("totalDurationSeconds", "totalSeconds")?.toLong(),
                totalProgressDelta = it.numberValue("totalProgressDelta", "progressDelta")
            )
        }
        return BookReadingSessionsResult(
            items = items,
            total = root.numberValue("total")?.toInt()?.takeIf { it >= 0 },
            page = root.numberValue("page")?.toInt(),
            pageSize = root.numberValue("pageSize", "size")?.toInt(),
            stats = stats
        )
    }

    fun parseAnnotations(payload: String): BookAnnotationsPage {
        val root = extractObject(payload, "load annotations")
        val array = root.catalogArray("items", "annotations", "results")
        val items = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id", "_id") ?: continue
                val bookId = item.stringValue("bookId", "book_id") ?: continue
                add(BookAnnotation(
                    id = id,
                    bookId = bookId,
                    cfi = item.stringValue("cfi"),
                    jumpFileId = item.stringValue("jumpFileId", "jump_file_id", "fileId", "file_id"),
                    pageno = item.numberValue("pageno", "page")?.toInt(),
                    text = item.stringValue("text").orEmpty(),
                    color = item.stringValue("color"),
                    style = item.stringValue("style"),
                    note = item.stringValue("note"),
                    chapterTitle = item.stringValue("chapterTitle", "chapter_title"),
                    origin = item.stringValue("origin"),
                    positionStatus = item.stringValue("positionStatus", "position_status"),
                    chapterIndex = item.numberValue("chapterIndex", "chapter_index")?.toInt(),
                    createdAt = item.stringValue("createdAt", "created_at"),
                    bookTitle = item.stringValue("bookTitle", "book_title"),
                    author = item.stringValue("author"),
                    deletedAt = item.stringValue("deletedAt", "deleted_at"),
                    jumpFileFormat = item.stringValue("jumpFileFormat", "jump_file_format")
                ))
            }
        }
        return BookAnnotationsPage(items, root.numberValue("total")?.toInt(), root.numberValue("page")?.toInt(), root.numberValue("pageSize", "page_size")?.toInt())
    }

    fun parseAnnotation(payload: String): BookAnnotation {
        val root = extractObject(payload, "save annotation")
        val id = root.stringValue("id", "_id") ?: throw UserFacingException(
            "The server response was missing an annotation id."
        )
        val bookId = root.stringValue("bookId", "book_id") ?: throw UserFacingException(
            "The server response was missing a book id."
        )
        return BookAnnotation(
            id = id,
            bookId = bookId,
            cfi = root.stringValue("cfi"),
            jumpFileId = root.stringValue("jumpFileId", "jump_file_id", "fileId", "file_id"),
            pageno = root.numberValue("pageno", "page")?.toInt(),
            text = root.stringValue("text").orEmpty(),
            color = root.stringValue("color"),
            style = root.stringValue("style"),
            note = root.stringValue("note"),
            chapterTitle = root.stringValue("chapterTitle", "chapter_title"),
            origin = root.stringValue("origin"),
            positionStatus = root.stringValue("positionStatus", "position_status"),
            chapterIndex = root.numberValue("chapterIndex", "chapter_index")?.toInt(),
            createdAt = root.stringValue("createdAt", "created_at"),
            bookTitle = root.stringValue("bookTitle", "book_title"),
            author = root.stringValue("author"),
            deletedAt = root.stringValue("deletedAt", "deleted_at"),
            jumpFileFormat = root.stringValue("jumpFileFormat", "jump_file_format")
        )
    }

    fun parseReadingAttempts(payload: String): ReadingAttemptsResult {
        val root = extractObject(payload, "load reading attempts")
        val array = root.catalogArray("items", "attempts", "results")
        val items = buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id", "_id") ?: continue
                add(
                    ReadingAttempt(
                        id = id,
                        bookId = item.stringValue("bookId", "book_id"),
                        startedOn = item.stringValue("startedOn"),
                        endedOn = item.stringValue("endedOn"),
                        outcome = parseReadingAttemptOutcome(item.stringValue("outcome")),
                        origin = item.stringValue("origin"),
                        externalProvider = item.stringValue("externalProvider"),
                        externalId = item.stringValue("externalId"),
                        totalSessions = item.numberValue("totalSessions")?.toInt(),
                        totalSeconds = item.numberValue("totalSeconds")?.toLong(),
                        createdAt = item.stringValue("createdAt"),
                        updatedAt = item.stringValue("updatedAt")
                    )
                )
            }
        }
        return ReadingAttemptsResult(
            items = items,
            total = root.numberValue("total")?.toInt()?.takeIf { it >= 0 },
            page = root.numberValue("page")?.toInt(),
            pageSize = root.numberValue("pageSize", "size")?.toInt()
        )
    }

    private fun parseReadingAttemptOutcome(value: String?): ReadingAttemptOutcome? {
        return when (value?.trim()?.lowercase(Locale.US)) {
            "completed" -> ReadingAttemptOutcome.COMPLETED
            "skimmed" -> ReadingAttemptOutcome.SKIMMED
            "abandoned" -> ReadingAttemptOutcome.ABANDONED
            else -> null
        }
    }

    fun inferMediaKind(format: String?, title: String?): MediaKind {
        return readiumPublicationRoute(format, title).mediaKind()
    }

    private fun extractArray(payload: String, action: String): JSONArray {
        return runCatching {
            when (val root = JSONTokener(payload).nextValue()) {
                is JSONArray -> root
                is JSONObject -> root.optJSONArray("items")
                    ?: root.optJSONArray("data")
                    ?: root.optJSONArray("libraries")
                    ?: root.optJSONArray("books")
                    ?: root.optJSONArray("results")
                    ?: JSONArray()
                else -> JSONArray()
            }
        }.getOrElse {
            throw UserFacingException("The server returned malformed data while trying to $action.")
        }
    }

    private fun extractObject(payload: String, action: String): JSONObject {
        return runCatching {
            when (val root = JSONTokener(payload).nextValue()) {
                is JSONObject -> root.optJSONObject("data") ?: root
                else -> JSONObject()
            }
        }.getOrElse {
            throw UserFacingException("The server returned malformed data while trying to $action.")
        }
    }

    private fun JSONObject.catalogArray(vararg keys: String): JSONArray {
        return keys.asSequence()
            .mapNotNull { key -> optJSONArray(key) }
            .firstOrNull()
            ?: JSONArray()
    }

    private fun extractProgressArray(payload: String, action: String): JSONArray {
        return runCatching {
            when (val root = JSONTokener(payload).nextValue()) {
                is JSONArray -> root
                is JSONObject -> root.optJSONArray("data")
                    ?: root.optJSONArray("items")
                    ?: root.optJSONArray("progress")
                    ?: root.optJSONArray("results")
                    ?: JSONArray()
                else -> JSONArray()
            }
        }.getOrElse {
            throw UserFacingException("The server returned malformed data while trying to $action.")
        }
    }

    private fun BookSummary.mergeReaderProgress(progress: JSONObject): BookSummary {
        val percentage = progress.progressPercent()?.let(::normalizeStoredProgressPercent)
        val positionMs = progress.progressPositionMs()
        val pageIndex = progress.progressPageIndex()
        val label = when {
            percentage != null -> "${formatProgressValue(percentage)}%"
            pageIndex != null -> "Page ${pageIndex + 1}"
            positionMs != null -> formatDurationLabel(positionMs)
            else -> progressLabel
        }
        return copy(
            progressLabel = label,
            progressPercent = percentage ?: progressPercent,
            progressPositionMs = positionMs ?: progressPositionMs,
            progressPageIndex = pageIndex ?: progressPageIndex,
            serverProgressPercent = percentage,
            serverProgressPageIndex = pageIndex
        )
    }

    private fun JSONObject?.progressLabel(): String? {
        this ?: return null
        progressPercent()?.let { return "${formatProgressValue(normalizeProgressValue(it))}%" }
        progressPageIndex()?.let { return "Page ${it + 1}" }
        progressPositionMs()?.let { return formatDurationLabel(it) }
        opt("currentFileId")?.toString()?.takeIf { it.isNotBlank() }?.let { return "File $it" }
        return null
    }

    private fun JSONObject?.progressPercent(): Float? {
        this ?: return null
        val keys = listOf("percentage", "percent", "progressPercent", "progress", "completion")
        return keys.firstNotNullOfOrNull { key ->
            when (val value = opt(key)) {
                is Number -> value.toFloat()
                is String -> value.toFloatOrNull()
                else -> null
            }
        }
    }

    private fun JSONObject?.progressPositionMs(): Long? {
        this ?: return null
        val seconds = when (val value = opt("positionSeconds")) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        } ?: return null
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    /**
     * BookOrbit stores `pageNumber` one-based for every paged format: its own PDF and comic
     * readers save page + 1, and this app uploads page index + 1 the same way.
     */
    private fun JSONObject?.progressPageIndex(): Int? {
        this ?: return null
        val pageNumber = when (val value = opt("pageNumber")) {
            is Number -> value.toInt()
            is String -> value.toIntOrNull()
            else -> null
        } ?: return null
        return (pageNumber - 1).coerceAtLeast(0)
    }

    private fun JSONObject.stringValue(vararg keys: String): String? {
        keys.forEach { key ->
            when (val value = opt(key)) {
                is String -> if (value.isNotBlank()) return value
                is Number -> return value.toString()
                is JSONObject -> {
                    val nested = value.stringValue("id", "_id", "value", "name", "title")
                    if (!nested.isNullOrBlank()) {
                        return nested
                    }
                }
            }
        }
        return null
    }

    private fun JSONObject?.booleanValue(vararg keys: String): Boolean {
        this ?: return false
        keys.forEach { key ->
            when (val value = opt(key)) {
                is Boolean -> return value
                is Number -> return value.toInt() != 0
                is String -> {
                    when (value.trim().lowercase(Locale.US)) {
                        "true", "1", "yes" -> return true
                        "false", "0", "no" -> return false
                    }
                }
            }
        }
        return false
    }

    private fun JSONObject?.isMissingResource(): Boolean {
        this ?: return false
        if (booleanValue("missing", "isMissing")) return true
        return stringValue("status", "state", "availability", "resourceStatus", "fileStatus")
            ?.trim()
            ?.equals("missing", ignoreCase = true) == true
    }

    private fun JSONObject.numberValue(vararg keys: String): Double? {
        keys.forEach { key ->
            when (val value = opt(key)) {
                is Number -> return value.toDouble()
                is String -> value.toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun JSONObject.stringList(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                when (val value = array.opt(index)) {
                    is String -> value.takeIf { it.isNotBlank() }?.let(::add)
                    is Number -> add(value.toString())
                    is JSONObject -> value.stringValue("name", "title", "value", "label")?.let(::add)
                }
            }
        }.distinct()
    }

    private fun JSONObject?.audioChapters(): List<AudiobookChapter> {
        val array = this?.optJSONArray("chapters") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val chapter = array.optJSONObject(index) ?: continue
                val startMs = chapter.numberValue("startMs")?.toLong()
                    ?: chapter.numberValue("start")?.times(1_000.0)?.toLong()
                    ?: continue
                add(
                    AudiobookChapter(
                        title = chapter.stringValue("title", "name") ?: "Chapter ${index + 1}",
                        startMs = startMs.coerceAtLeast(0L)
                    )
                )
            }
        }.sortedBy(AudiobookChapter::startMs)
    }

    private fun JSONObject.numberList(key: String): List<Double> {
        val array = optJSONArray(key) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                when (val value = array.opt(index)) {
                    is Number -> add(value.toDouble())
                    is String -> value.toDoubleOrNull()?.let(::add)
                }
            }
        }
    }

    private fun JSONArray?.sumLong(vararg keys: String): Long? {
        this ?: return null
        var found = false
        var total = 0L
        for (index in 0 until length()) {
            val value = optJSONObject(index)?.numberValue(*keys)?.toLong() ?: continue
            found = true
            total += value
        }
        return total.takeIf { found }
    }

    private fun JSONArray?.maxLong(vararg keys: String): Long? {
        this ?: return null
        return (0 until length()).mapNotNull { index ->
            optJSONObject(index)?.numberValue(*keys)?.toLong()
        }.maxOrNull()
    }

    private fun JSONObject?.timestampValue(vararg keys: String): Long? {
        this ?: return null
        keys.forEach { key ->
            val parsed = when (val value = opt(key)) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull()
                    ?: runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
                else -> null
            }
            if (parsed != null) {
                return if (parsed in 1..9_999_999_999L) parsed * 1000L else parsed
            }
        }
        return null
    }

    private fun JSONObject.authorDisplayName(): String? {
        optJSONArray("authors")?.let { authors ->
            val values = buildList {
                for (authorIndex in 0 until authors.length()) {
                    when (val author = authors.opt(authorIndex)) {
                        is String -> author.takeIf { it.isNotBlank() }?.let(::add)
                        is Number -> add(author.toString())
                        is JSONObject -> author.stringValue("name", "author", "displayName", "fullName", "title")
                            ?.takeIf { it.isNotBlank() }
                            ?.let(::add)
                    }
                }
            }
            if (values.isNotEmpty()) {
                return values.joinToString(", ")
            }
        }
        return stringValue("author", "authorName", "creator")
    }

    private fun JSONObject.resolveCoverUrl(serverBase: String, bookId: String): String? {
        val explicit = stringValue("coverUrl", "cover", "coverImage")
            ?.takeIf {
                it.startsWith("http://", ignoreCase = true) ||
                    it.startsWith("https://", ignoreCase = true) ||
                    it.startsWith("/")
            }
            ?: optJSONObject("cover")?.stringValue("url", "href", "path")
            ?: optJSONObject("coverImage")?.stringValue("url", "href", "path")
        if (!explicit.isNullOrBlank()) {
            if (explicit.startsWith("http://", ignoreCase = true) || explicit.startsWith("https://", ignoreCase = true)) {
                return explicit
            }
            if (explicit.startsWith("/")) {
                return "$serverBase$explicit"
            }
            return "$serverBase/${explicit.trimStart('/')}"
        }

        val hasResolvableCover = booleanValue("hasCover", "has_cover") ||
            stringValue("coverSource", "cover_source") != null ||
            optJSONObject("cover") != null ||
            optJSONObject("coverImage") != null ||
            opt("coverFileId") != null ||
            opt("cover_file_id") != null
        return if (hasResolvableCover) {
            "$serverBase/api/v1/books/$bookId/cover"
        } else {
            null
        }
    }

    private fun JSONObject.resolveAudiobookCoverUrl(
        serverBase: String,
        primaryFile: JSONObject?
    ): String? {
        fun JSONObject.coverValue(): String? = sequenceOf(
            stringValue("audiobookCoverUrl", "audioCoverUrl"),
            optJSONObject("audiobookCover")?.stringValue("url", "href", "path"),
            optJSONObject("audioCover")?.stringValue("url", "href", "path")
        ).filterNotNull().firstOrNull { it.isNotBlank() }

        fun JSONObject.fileCoverValue(): String? = sequenceOf(
            stringValue("audiobookCoverUrl", "audioCoverUrl", "coverUrl", "cover", "coverImage"),
            optJSONObject("audiobookCover")?.stringValue("url", "href", "path"),
            optJSONObject("audioCover")?.stringValue("url", "href", "path"),
            optJSONObject("cover")?.stringValue("url", "href", "path"),
            optJSONObject("coverImage")?.stringValue("url", "href", "path")
        ).filterNotNull().firstOrNull { it.isNotBlank() }

        fun resolve(value: String): String = when {
            value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true) -> value
            else -> "$serverBase/${value.trimStart('/')}"
        }

        val direct = primaryFile?.fileCoverValue()
            ?: coverValue()
        if (direct != null) return resolve(direct)

        val covers = sequenceOf(this, primaryFile)
            .filterNotNull()
            .mapNotNull { it.optJSONArray("covers") ?: it.optJSONArray("coverImages") }
            .firstOrNull()
            ?: return null
        for (index in 0 until covers.length()) {
            val cover = covers.optJSONObject(index) ?: continue
            val label = cover.stringValue("mediaKind", "media_kind", "kind", "type", "format").orEmpty()
            if (!label.contains("audio", ignoreCase = true)) continue
            val value = cover.stringValue("url", "href", "path", "coverUrl", "imageUrl") ?: continue
            return resolve(value)
        }
        return null
    }

    private fun JSONObject.resolveCatalogImageUrl(
        serverBase: String,
        fallbackPath: String?,
        keys: Array<String>
    ): String? {
        val explicit = keys.asSequence()
            .mapNotNull { key ->
                when (val value = opt(key)) {
                    is String -> value.takeIf { it.isNotBlank() }
                    is JSONObject -> value.stringValue("url", "href", "path")
                    else -> null
                }
            }
            .firstOrNull()
        if (!explicit.isNullOrBlank()) {
            return if (explicit.startsWith("http://", ignoreCase = true) || explicit.startsWith("https://", ignoreCase = true)) {
                explicit
            } else {
                "$serverBase/${explicit.trimStart('/')}"
            }
        }
        val hasImageMetadata = keys.any { key -> has(key) && !isNull(key) }
        return if (hasImageMetadata && !fallbackPath.isNullOrBlank()) "$serverBase$fallbackPath" else null
    }

    private fun JSONArray?.selectPrimaryFile(preferredFileId: String? = null): JSONObject? {
        this ?: return null
        preferredFileId?.takeIf { it.isNotBlank() }?.let { requestedId ->
            for (index in 0 until length()) {
                val candidate = optJSONObject(index) ?: continue
                if (candidate.stringValue("id", "_id", "fileId") == requestedId) return candidate
            }
        }
        for (index in 0 until length()) {
            val candidate = optJSONObject(index) ?: continue
            if (candidate.optString("role").equals("primary", ignoreCase = true)) {
                return candidate
            }
        }
        return (0 until length())
            .asSequence()
            .mapNotNull { index -> optJSONObject(index) }
            .filter { it.stringValue("id", "_id", "fileId") != null }
            .maxByOrNull { candidate ->
                val mediaKind = inferMediaKind(
                    format = candidate.stringValue("format", "mimeType", "mime_type", "extension"),
                    title = candidate.stringValue("name", "title", "path", "filename")
                )
                when (mediaKind) {
                    MediaKind.EPUB -> 4
                    MediaKind.PDF -> 3
                    MediaKind.AUDIO -> 2
                    MediaKind.COMIC -> 1
                    MediaKind.UNKNOWN -> 0
                }
            }
    }

    private fun normalizeProgressValue(value: Float): Float {
        return value.coerceIn(0f, 100f)
    }

    private fun formatProgressValue(value: Float): String {
        return DecimalFormat("0.##").format(value.coerceIn(0f, 100f).toDouble())
    }

    private fun formatDurationLabel(positionMs: Long): String {
        val totalSeconds = (positionMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}

internal fun normalizeStoredServerUrl(serverUrl: String): String {
    return serverUrl.trim().trimEnd('/')
}

internal suspend fun loadCompleteSeriesPages(
    loadPage: suspend (Int) -> SeriesBooksPage
): List<SeriesBooksPage> {
    val pages = mutableListOf<SeriesBooksPage>()
    val accumulatedIds = linkedSetOf<String>()
    var targetTotal: Int? = null
    var fallbackTotal: Int? = null
    var pageNumber = 0

    while (true) {
        val page = loadPage(pageNumber)
        pages += page
        targetTotal = targetTotal ?: page.total?.takeIf { it >= 0 }
        fallbackTotal = fallbackTotal ?: page.seriesInfo.metadataBookCount ?: page.seriesInfo.bookCount

        val idsBeforePage = accumulatedIds.size
        page.books.forEach { book -> accumulatedIds += book.id }
        val addedIds = accumulatedIds.size - idsBeforePage

        if (page.books.isEmpty() || addedIds == 0) {
            break
        }

        val expectedTotal = targetTotal ?: fallbackTotal
        if (accumulatedIds.size >= expectedTotal) {
            break
        }
        pageNumber += 1
    }

    return pages
}

internal suspend fun loadCompleteSeriesCatalog(
    loadPage: suspend (Int) -> SeriesCatalogPage
): SeriesCatalogPage {
    val accumulated = linkedMapOf<String, SeriesSummary>()
    var targetTotal: Int? = null
    var firstPageSize: Int? = null
    var loadedItemCount = 0
    var pageNumber = 0

    while (true) {
        val page = loadPage(pageNumber)
        targetTotal = listOfNotNull(targetTotal, page.total?.takeIf { it >= 0 }).maxOrNull()
        firstPageSize = firstPageSize ?: page.size?.takeIf { it > 0 }
        loadedItemCount += page.items.size

        page.items.forEach { series -> accumulated.putIfAbsent(seriesCatalogItemKey(series), series) }

        if (page.items.isEmpty()) break
        if (targetTotal != null && loadedItemCount >= targetTotal) break
        if (targetTotal == null && firstPageSize != null && page.items.size < firstPageSize) break
        pageNumber += 1
    }

    return SeriesCatalogPage(
        items = accumulated.values.toList(),
        total = targetTotal ?: accumulated.size,
        page = 0,
        size = firstPageSize
    )
}

internal suspend fun loadCompleteAuthorCatalog(
    loadPage: suspend (Int) -> AuthorCatalogPage
): AuthorCatalogPage {
    val accumulated = linkedMapOf<String, AuthorSummary>()
    var targetTotal: Int? = null
    var firstPageSize: Int? = null
    var pageNumber = 0

    while (true) {
        val page = loadPage(pageNumber)
        targetTotal = listOfNotNull(targetTotal, page.total?.takeIf { it >= 0 }).maxOrNull()
        firstPageSize = firstPageSize ?: page.size?.takeIf { it > 0 }

        val countBeforePage = accumulated.size
        page.items.forEach { author -> accumulated.putIfAbsent(author.id, author) }
        val addedItems = accumulated.size - countBeforePage

        if (page.items.isEmpty() || addedItems == 0) break
        if (targetTotal != null && accumulated.size >= targetTotal) break
        if (targetTotal == null && firstPageSize != null && page.items.size < firstPageSize) break
        pageNumber += 1
    }

    return AuthorCatalogPage(
        items = accumulated.values.toList(),
        total = targetTotal ?: accumulated.size,
        page = 0,
        size = firstPageSize
    )
}

internal suspend fun loadCompleteLibraryPages(
    firstPage: LibraryBooksPage? = null,
    loadPage: suspend (Int) -> LibraryBooksPage
): List<LibraryBooksPage> {
    val initialPage = firstPage ?: loadPage(0)
    val initialPageSize = initialPage.size?.takeIf { it > 0 } ?: LIBRARY_PAGE_SIZE
    val initialTotal = initialPage.total?.takeIf { it >= 0 }
    val expectedPageCount = initialTotal?.let { total ->
        if (total == 0) 1 else ((total - 1) / initialPageSize) + 1
    }
    if (
        expectedPageCount != null &&
        expectedPageCount >= LIBRARY_PARALLEL_PAGE_THRESHOLD &&
        initialPage.items.isNotEmpty()
    ) {
        val remainingPages = (1 until expectedPageCount)
            .chunked(LIBRARY_MAX_CONCURRENT_PAGE_REQUESTS)
            .flatMap { pageBatch ->
                coroutineScope {
                    pageBatch
                        .map { pageNumber -> async { pageNumber to loadPage(pageNumber) } }
                        .awaitAll()
                        .sortedBy { (pageNumber, _) -> pageNumber }
                        .map { (_, page) -> page }
                }
            }
        return listOf(initialPage) + remainingPages
    }

    val pages = mutableListOf(initialPage)
    val accumulatedIds = linkedSetOf<String>()
    initialPage.items.forEach { book -> accumulatedIds += book.id }
    var targetTotal: Int? = initialTotal
    var pageNumber = 1

    if (
        initialPage.items.isEmpty() ||
        targetTotal?.let { accumulatedIds.size >= it } == true ||
        initialPage.items.size < initialPageSize
    ) {
        return pages
    }

    while (true) {
        val page = loadPage(pageNumber)
        pages += page
        targetTotal = listOfNotNull(targetTotal, page.total?.takeIf { it >= 0 }).maxOrNull()

        val idsBeforePage = accumulatedIds.size
        page.items.forEach { book -> accumulatedIds += book.id }
        val addedIds = accumulatedIds.size - idsBeforePage
        val pageSize = page.size?.takeIf { it > 0 } ?: LIBRARY_PAGE_SIZE

        if (
            page.items.isEmpty() ||
            addedIds == 0 ||
            targetTotal?.let { accumulatedIds.size >= it } == true ||
            page.items.size < pageSize
        ) {
            break
        }
        pageNumber += 1
    }

    return pages
}

internal fun mergeLibraryBooks(pages: List<LibraryBooksPage>): List<BookSummary> {
    val seenIds = mutableSetOf<String>()
    return pages.flatMap { page -> page.items }.filter { book -> seenIds.add(book.id) }
}

internal fun libraryCatalogPagesAreStable(
    pages: List<LibraryBooksPage>,
    mergedBooks: List<BookSummary>
): Boolean {
    val totals = pages.mapNotNull { it.total }
    return totals.distinct().size <= 1 && totals.lastOrNull()?.let { it == mergedBooks.size } != false
}

internal fun List<BookSummary>.withCurrentDownloads(
    downloads: Map<String, DownloadRecord>
): List<BookSummary> {
    val downloadsByBookId = downloads.values
        .filter { it.status == DownloadRecordStatus.COMPLETE }
        .groupBy { it.bookId }
    return map { book ->
        val download = book.fileId?.let(downloads::get)?.takeIf { it.status == DownloadRecordStatus.COMPLETE }
        val localPath = download?.localPath
        val downloadedFormats = normalizedAvailableFormats(
            downloadsByBookId[book.id].orEmpty().flatMap { record ->
                listOf(
                    record.mimeType to record.mediaKind,
                    record.localPath.substringAfterLast('/').substringAfterLast('.') to MediaKind.UNKNOWN
                )
            }
        ).filter { format ->
            val availableFormats = book.availableFormats.ifEmpty {
                normalizedAvailableFormats(listOf(book.format to book.mediaKind))
            }
            format in availableFormats
        }
        if (
            localPath == book.localPath &&
            download?.sourceUpdatedAtMillis == book.downloadedSourceUpdatedAtMillis &&
            downloadedFormats == book.downloadedFormats
        ) {
            book
        } else {
            book.copy(
                localPath = localPath,
                downloadedSourceUpdatedAtMillis = download?.sourceUpdatedAtMillis,
                downloadedFormats = downloadedFormats
            )
        }
    }
}

internal fun selectLocalBookMetadata(
    books: List<BookSummary>,
    record: DownloadRecord
): BookSummary? {
    val selected = books.firstOrNull { book -> book.fileId == record.fileId }
        ?: books.firstOrNull { book -> book.id == record.bookId }
    return selected?.copy(id = record.bookId, fileId = record.fileId)
}

internal fun downloadUpdateAvailable(book: BookSummary, record: DownloadRecord): Boolean {
    val currentSourceVersion = book.updatedAtMillis ?: return false
    val downloadedSourceVersion = record.sourceUpdatedAtMillis ?: return false
    return currentSourceVersion > downloadedSourceVersion
}

internal fun downloadedFilePassesIntegrity(book: BookSummary, file: File): Boolean {
    if (!file.exists() || file.length() <= 0L) return false
    return ReaderFileValidator.isReadable(book.mediaKind, file)
}

internal fun downloadedLocatorPassesIntegrity(
    context: Context,
    book: BookSummary,
    locator: String
): Boolean {
    if (!locator.isContentLocator()) return downloadedFilePassesIntegrity(book, File(locator))
    val access = LocalDownloadAccess(context)
    val length = access.length(locator)
    if (length <= 0L) return false
    val openInput = { access.openInput(locator) }
    return ReaderFileValidator.isReadable(book.mediaKind, length, openInput)
}

internal fun atomicReplaceDownloadedFile(staged: File, target: File) {
    require(staged.exists()) { "Staged download does not exist." }
    target.parentFile?.mkdirs()
    try {
        Files.move(
            staged.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(staged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

internal fun mergeSeriesBooks(pages: List<SeriesBooksPage>): List<BookSummary> {
    return pages
        .flatMap { it.books }
        .distinctBy { it.id }
        .sortedWith(compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }.thenBy { it.title })
}

internal fun mergeSeriesBooksWithLibraryOwnership(
    unscopedBooks: List<BookSummary>,
    libraryBooks: List<BookSummary>
): List<BookSummary> {
    val libraryBookById = libraryBooks.associateBy { it.id }
    return unscopedBooks.map { book ->
        libraryBookById[book.id]?.let { ownedBook ->
            book.copy(
                libraryId = ownedBook.libraryId,
                coverAspectRatio = ownedBook.coverAspectRatio
            )
        } ?: book
    }
}

internal fun List<BookSummary>.withCoverAspectRatios(
    ratiosByLibraryId: Map<String, CoverAspectRatio>
): List<BookSummary> = map { book ->
    ratiosByLibraryId[book.libraryId]
        ?.takeIf { it != book.coverAspectRatio }
        ?.let { book.copy(coverAspectRatio = it) }
        ?: book
}

private fun LibraryBooksPage.withCoverAspectRatios(
    ratiosByLibraryId: Map<String, CoverAspectRatio>
): LibraryBooksPage = copy(items = items.withCoverAspectRatios(ratiosByLibraryId))

private fun AuthorBooksPage.withCoverAspectRatios(
    ratiosByLibraryId: Map<String, CoverAspectRatio>
): AuthorBooksPage = copy(items = items.withCoverAspectRatios(ratiosByLibraryId))

internal fun coverThumbnailUrl(coverUrl: String): String {
    return if (coverUrl.matches(Regex(".*/api/v1/books/[^/]+/cover$"))) {
        coverUrl.removeSuffix("/cover") + "/thumbnail"
    } else {
        coverUrl
    }
}

internal fun bookCoverCandidateUrls(book: BookSummary, serverBase: String): List<String> {
    return buildList {
        if (book.mediaKind == MediaKind.AUDIO) {
            book.audiobookCoverUrl
                ?.takeIf { it.isNotBlank() }
                ?.let(::add)
            serverBase
                .trim()
                .trimEnd('/')
                .takeIf { it.isNotBlank() }
                ?.let { add("$it/api/v1/books/${book.id}/cover?medium=audio") }
        }
        book.coverUrl
            ?.takeIf { it.isNotBlank() }
            ?.let(::coverThumbnailUrl)
            ?.let(::add)
        serverBase
            .trim()
            .trimEnd('/')
            .takeIf { it.isNotBlank() }
            ?.let { add("$it/api/v1/books/${book.id}/thumbnail") }
    }.distinct()
}

internal fun shouldMaterializeDownloadedFileForCover(mediaKind: MediaKind): Boolean =
    mediaKind != MediaKind.AUDIO

internal fun coverCacheIdentity(url: String, updatedAtMillis: Long?): String {
    return updatedAtMillis?.let { "$url#updated=$it" } ?: url
}

internal fun resolveSelectedLibraryId(
    preferredId: String?,
    libraries: List<LibrarySummary>
): String? {
    val validPreferred = preferredId?.takeIf { candidate ->
        libraries.any { it.id == candidate }
    }
    return validPreferred ?: libraries.firstOrNull()?.id
}

internal fun normalizeStoredProgressPercent(value: Float?): Float? {
    value ?: return null
    return value.coerceIn(0f, 100f)
}

internal fun ProgressUpdate.isStaleComparedTo(other: ProgressUpdate): Boolean {
    return sameProgressAs(other)
}

private fun ProgressUpdate.sameProgressAs(other: ProgressUpdate): Boolean {
    return pageIndex == other.pageIndex &&
        positionMs == other.positionMs &&
        normalizedProgressPercent() == other.normalizedProgressPercent()
}

internal fun ProgressUpdate.normalizedProgressPercent(): Float {
    return normalizeStoredProgressPercent(progressPercent) ?: 0f
}

internal fun buildProgressPayload(item: ProgressUpdate): JSONObject? {
    val percentage = normalizeStoredProgressPercent(item.progressPercent) ?: return null
    return JSONObject().apply {
        put("percentage", percentage.toDouble())
        if (item.mediaKind == MediaKind.AUDIO) {
            put("currentFileId", item.fileId?.toIntOrNull() ?: return null)
            put("positionSeconds", item.positionMs / 1000.0)
        } else {
            // BookOrbit clears its stored page when a write leaves pageNumber out. PDFs and comics
            // reopen at the server's page, so they send it on every page, the first one included.
            if (item.mediaKind == MediaKind.PDF || item.mediaKind == MediaKind.COMIC) {
                put("pageNumber", item.pageIndex.coerceAtLeast(0) + 1)
            } else if (item.pageIndex > 0) {
                put("pageNumber", item.pageIndex + 1)
            }
            if (item.positionMs > 0L) {
                put("positionSeconds", item.positionMs / 1000.0)
            }
        }
    }
}

internal fun buildReadStatusPayload(item: ProgressUpdate): JSONObject? {
    val percentage = normalizeStoredProgressPercent(item.progressPercent) ?: return null
    return JSONObject().apply {
        put("status", if (percentage >= COMPLETED_PROGRESS_PERCENT) "read" else "reading")
    }
}

internal data class ProgressResetRequest(
    val path: String,
    val method: String,
    val payload: JSONObject? = null
)

internal fun buildProgressResetRequest(book: BookSummary): ProgressResetRequest? {
    if (book.mediaKind == MediaKind.AUDIO) {
        return ProgressResetRequest(
            path = "/api/v1/audiobooks/${book.id}/playback-state",
            method = "DELETE"
        )
    }
    val fileId = book.fileId ?: return null
    return ProgressResetRequest(
        path = "/api/v1/books/files/$fileId/progress",
        method = "DELETE"
    )
}

internal fun buildUnreadStatusPayload(): JSONObject = JSONObject().apply {
    put("status", "unread")
    put("startedAt", JSONObject.NULL)
    put("finishedAt", JSONObject.NULL)
}

internal fun buildBookReadingStatusPayload(status: BookReadStatus): JSONObject = JSONObject().apply {
    put("status", status.wireValue)
}
internal fun buildMarkedReadStatusPayload(): JSONObject = JSONObject().apply {
    put("status", "read")
}

internal fun ProgressUpdate.targetsServer(currentServerUrl: String): Boolean {
    return serverUrl.isNotBlank() && serverUrl == currentServerUrl
}

internal fun buildReaderStreamUrl(
    fileId: String?,
    serverBase: String,
    localOnly: Boolean
): String? {
    if (localOnly || fileId.isNullOrBlank()) {
        return null
    }
    return "${serverBase.trimEnd('/')}/api/v1/books/files/$fileId/serve"
}

internal fun buildAudiobookAssetUrl(
    serverBase: String,
    bookId: String,
    assetId: String
): String =
    "${serverBase.trimEnd('/')}/api/v1/audiobooks/$bookId/assets/$assetId/content"

internal fun buildComicPagesUrl(
    fileId: String?,
    serverBase: String,
    localOnly: Boolean,
    mediaKind: MediaKind
): String? {
    if (localOnly || mediaKind != MediaKind.COMIC || fileId.isNullOrBlank()) {
        return null
    }
    return "${serverBase.trimEnd('/')}/api/v1/cbz/files/$fileId/pages"
}

private fun BookSummary.hasZipComicHint(): Boolean = comicArchiveExtension() == "cbz"

internal fun shouldCacheReadableCopy(book: BookSummary, allowRemoteCache: Boolean): Boolean {
    if (!allowRemoteCache || book.fileId.isNullOrBlank()) {
        return false
    }
    return when (book.mediaKind) {
        MediaKind.EPUB,
        MediaKind.PDF -> true
        MediaKind.AUDIO -> false
        MediaKind.COMIC -> false
        MediaKind.UNKNOWN -> false
    }
}

internal fun sameHttpOrigin(requestUrl: String, serverUrl: String): Boolean {
    val request = requestUrl.toHttpUrlOrNull() ?: return false
    val server = serverUrl.toHttpUrlOrNull() ?: return false
    return request.scheme == server.scheme &&
        request.host == server.host &&
        request.port == server.port
}

internal class CredentialTrustLatch(credentialOrigin: String?) {
    internal val credentialOrigin = credentialOrigin.orEmpty()
    private val origin = credentialOrigin?.toHttpUrlOrNull()
    @Volatile
    private var initialized = false
    @Volatile
    private var beganOnCredentialOrigin = false
    @Volatile
    var credentialsRemainAllowed = false
        private set

    @Synchronized
    fun mayRetainCredentials(request: Request): Boolean {
        val sameOrigin = origin?.let { credentialOriginUrl ->
            request.url.scheme == credentialOriginUrl.scheme &&
                request.url.host == credentialOriginUrl.host &&
                request.url.port == credentialOriginUrl.port
        } == true
        if (!initialized) {
            initialized = true
            beganOnCredentialOrigin = sameOrigin
            credentialsRemainAllowed = sameOrigin
        }
        if (beganOnCredentialOrigin && origin?.scheme == "https" && request.url.scheme == "http") {
            throw IOException("Refusing an authenticated HTTPS redirect to insecure HTTP.")
        }
        if (!sameOrigin) credentialsRemainAllowed = false
        return sameOrigin && credentialsRemainAllowed
    }
}

internal fun originBoundRequest(
    request: Request,
    credentialOrigin: String?,
    trustLatch: CredentialTrustLatch = CredentialTrustLatch(credentialOrigin)
): Request {
    if (trustLatch.mayRetainCredentials(request)) return request
    return request.withoutCredentials()
}

internal fun Request.withoutCredentials(): Request =
    newBuilder()
        .removeHeader("Authorization")
        .removeHeader("Proxy-Authorization")
        .removeHeader("Cookie")
        .build()

internal fun readBoundedCatalogImageBytes(
    input: InputStream,
    declaredLength: Long,
    maxBytes: Long = MAX_COVER_IMAGE_RESPONSE_BYTES,
    checkActive: () -> Unit = {},
    context: Context? = null
): ByteArray {
    require(maxBytes in 1..Int.MAX_VALUE.toLong())
    if (declaredLength > maxBytes) {
        throw UserFacingException(
            context?.getString(R.string.perror_catalog_image_too_large)
                ?: "The image response is too large."
        )
    }
    val maximum = maxBytes.toInt()
    var output = ByteArray(minOf(DEFAULT_CATALOG_IMAGE_BUFFER_BYTES, maximum))
    var total = 0
    while (true) {
        checkActive()
        if (total == output.size) {
            if (total == maximum) {
                if (input.read() >= 0) {
                    throw UserFacingException(
                        context?.getString(R.string.perror_catalog_image_too_large)
                            ?: "The image response is too large."
                    )
                }
                break
            }
            output = output.copyOf(minOf(maximum, output.size * 2))
        }
        val read = input.read(output, total, output.size - total)
        if (read < 0) break
        if (read == 0) continue
        total += read
    }
    checkActive()
    return if (total == output.size) output else output.copyOf(total)
}

internal fun catalogImageResponseLimit(url: String, serverUrl: String): Long {
    val parsed = url.toHttpUrlOrNull() ?: return MAX_COVER_IMAGE_RESPONSE_BYTES
    if (!sameHttpOrigin(url, serverUrl)) return MAX_COVER_IMAGE_RESPONSE_BYTES
    val path = parsed.pathSegments
    val isBookOrbitComicPage = path.size == 7 &&
        path.take(4) == listOf("api", "v1", "cbz", "files") &&
        path[4].isNotBlank() &&
        path[5] == "pages" &&
        path[6].toIntOrNull()?.let { it >= 0 } == true
    val isKomgaComicPage = path.size == 6 &&
        path.take(3) == listOf("api", "v1", "books") &&
        path[3].isNotBlank() &&
        path[4] == "pages" &&
        path[5].toIntOrNull()?.let { it >= 0 } == true
    return if (isBookOrbitComicPage || isKomgaComicPage) {
        MAX_COMIC_PAGE_IMAGE_RESPONSE_BYTES
    } else {
        MAX_COVER_IMAGE_RESPONSE_BYTES
    }
}

private const val DEFAULT_CATALOG_IMAGE_BUFFER_BYTES = 8 * 1024

internal fun readerCacheExtension(book: BookSummary): String = when (book.mediaKind) {
    MediaKind.EPUB -> "epub"
    MediaKind.PDF -> "pdf"
    MediaKind.AUDIO -> "audio-v2.${audiobookFileExtension(book) ?: "bin"}"
    MediaKind.COMIC -> book.comicArchiveExtension() ?: "cbz"
    MediaKind.UNKNOWN -> "bin"
}

private fun audiobookFileExtension(book: BookSummary): String? {
    val suffixes = listOfNotNull(book.format, book.title).map { value ->
        value.trim().lowercase(Locale.US).substringAfterLast('/').substringAfterLast('.')
    }
    return suffixes.firstNotNullOfOrNull { suffix ->
        when (suffix) {
            "m4a", "m4b", "mp4", "aac", "aif", "aiff", "flac", "ogg", "oga", "opus", "wav", "webm" -> suffix
            "mp3", "mpeg" -> "mp3"
            "x-m4b" -> "m4b"
            else -> null
        }
    }
}

internal fun BookSummary.comicArchiveExtension(): String? {
    val token = listOfNotNull(format, title).joinToString(" ").lowercase(Locale.US)
    return when {
        token.contains("cb7") || token.contains("7z") -> "cb7"
        token.contains("cbr") || token.contains("rar") -> "cbr"
        token.contains("cbz") || token.contains("zip") -> "cbz"
        else -> null
    }
}

/** This device's latest progress for a book: [queued] when not uploaded yet, otherwise the last synced. */
internal data class LocalReaderProgress(
    val progress: ProgressUpdate,
    val queued: Boolean
)

/**
 * Formats whose reader opens at the page restored here. EPUB restores by CFI elsewhere and audio
 * by position, so they keep the further-progress rule.
 */
private val SERVER_PAGE_WINS_MEDIA_KINDS = setOf(MediaKind.PDF, MediaKind.COMIC)

/**
 * Whether the book's progress wins over this device's local progress, even when it's behind.
 *
 * That's the case for PDFs and comics when [serverPageFetched] (see [hasFreshServerPage]) and
 * this device has nothing unsent. The server already has this device's last sync, so any
 * difference was made on another device, including moving back. Progress still queued here may
 * be newer than the server's, so then the further one wins as before.
 */
internal fun serverProgressWinsOnOpen(
    mediaKind: MediaKind,
    localProgress: LocalReaderProgress?,
    serverPageFetched: Boolean
): Boolean = mediaKind in SERVER_PAGE_WINS_MEDIA_KINDS &&
    serverPageFetched &&
    localProgress != null &&
    !localProgress.queued

/**
 * Whether the book's progress was read from the server for this open, as the caller says with
 * [serverProgressFetched], and the server's entry named a page.
 *
 * Only the open itself knows it fetched: books in browser state and caches can carry server
 * fields from an earlier fetch. When the server's entry has no page, BookOrbit was written
 * without one and [BookSummary.progressPageIndex] is an older page cached here.
 */
internal fun BookSummary.hasFreshServerPage(serverProgressFetched: Boolean): Boolean =
    serverProgressFetched && serverProgressPercent != null && serverProgressPageIndex != null

/**
 * The progress a reader opens at, from the book's progress and this device's latest local
 * progress. [serverPageFetched] is [hasFreshServerPage] for this open.
 */
internal fun resolveRestoredReaderProgress(
    book: BookSummary,
    localProgress: LocalReaderProgress?,
    serverPageFetched: Boolean
): ReaderProgressState {
    val savedProgress = ReaderProgressState(
        positionMs = book.progressPositionMs ?: 0L,
        pageIndex = book.progressPageIndex ?: 0,
        progressPercent = normalizeStoredProgressPercent(book.progressPercent)
    )
    val queuedOrSyncedProgress = localProgress?.progress?.let {
        ReaderProgressState(
            positionMs = it.positionMs,
            pageIndex = it.pageIndex,
            progressPercent = normalizeStoredProgressPercent(it.progressPercent)
        )
    }
    return when {
        queuedOrSyncedProgress == null -> savedProgress
        serverProgressWinsOnOpen(book.mediaKind, localProgress, serverPageFetched) -> savedProgress
        queuedOrSyncedProgress.isAheadOf(savedProgress) -> queuedOrSyncedProgress
        else -> savedProgress
    }
}

/**
 * Whether a PDF or comic reader opens at [restored]'s page instead of the locator it saved on
 * this device. Only on an open that read the server's page ([serverPageFetched]), and then when
 * that page isn't this device's own latest one, so it came from elsewhere, or when this device
 * has no progress of its own for the book. Otherwise the restored page may be an older one cached
 * here, and the saved locator wins as before.
 */
internal fun readerFollowsInitialPage(
    mediaKind: MediaKind,
    restored: ReaderProgressState,
    localProgress: LocalReaderProgress?,
    serverPageFetched: Boolean
): Boolean = mediaKind in SERVER_PAGE_WINS_MEDIA_KINDS &&
    serverPageFetched &&
    (localProgress == null || restored.pageIndex != localProgress.progress.pageIndex)

/**
 * The server's progress to keep as this device's last synced progress, when it won over a
 * different page synced from here, or null.
 *
 * Progress equal to the last synced is dropped as already sent. Left as this device's older
 * page, reading from the server's page back to that one and closing there would never be
 * uploaded, and the server would keep the page set on the other device.
 */
internal fun serverProgressToRecordAsSynced(
    book: BookSummary,
    localProgress: LocalReaderProgress?,
    restored: ReaderProgressState,
    serverPageFetched: Boolean,
    nowMillis: Long
): ProgressUpdate? {
    if (localProgress == null) return null
    if (!serverProgressWinsOnOpen(book.mediaKind, localProgress, serverPageFetched)) return null
    val synced = localProgress.progress
    if (restored.pageIndex == synced.pageIndex) return null
    return synced.copy(
        positionMs = restored.positionMs,
        pageIndex = restored.pageIndex,
        progressPercent = restored.progressPercent,
        updatedAtMillis = nowMillis
    )
}

internal data class ReaderProgressState(
    val positionMs: Long,
    val pageIndex: Int,
    val progressPercent: Float?
)

internal fun ReaderProgressState.isAheadOf(other: ReaderProgressState): Boolean {
    if (pageIndex != other.pageIndex) {
        return pageIndex > other.pageIndex
    }
    if (positionMs != other.positionMs) {
        return positionMs > other.positionMs
    }
    return normalizedProgressPercent() > other.normalizedProgressPercent()
}

private fun ReaderProgressState.normalizedProgressPercent(): Float {
    return normalizeStoredProgressPercent(progressPercent) ?: 0f
}
