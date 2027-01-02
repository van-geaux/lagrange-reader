package com.vangeaux.lagrange

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import android.content.Context
import android.util.Log
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import com.vangeaux.lagrange.core.ReaderLifecycleModule
import com.vangeaux.lagrange.core.DownloadModule
import com.vangeaux.lagrange.core.LocalBooksModule
import com.vangeaux.lagrange.core.ReadingStatusModule
import com.vangeaux.lagrange.core.ReadingProgressModule
import com.vangeaux.lagrange.core.ReadingSessionModule
import com.vangeaux.lagrange.core.AnnotationModule
import com.vangeaux.lagrange.core.CollectionCatalogModule
import com.vangeaux.lagrange.core.AchievementModule
import com.vangeaux.lagrange.core.StatisticsModule
import com.vangeaux.lagrange.core.SmartScopeModule
import com.vangeaux.lagrange.core.AuthorModule
import com.vangeaux.lagrange.core.BookDetailModule
import com.vangeaux.lagrange.core.BookCoverModule
import com.vangeaux.lagrange.core.BookCatalogModule
import com.vangeaux.lagrange.core.ReaderModule
import com.vangeaux.lagrange.core.SeriesCatalogModule
import com.vangeaux.lagrange.core.HomeShelfModule
import com.vangeaux.lagrange.core.LibraryModule
import com.vangeaux.lagrange.core.LoginModule
import com.vangeaux.lagrange.core.ServerDetectionModule
import com.vangeaux.lagrange.core.ServerSelectionModule
import com.vangeaux.lagrange.core.CacheModule
import com.vangeaux.lagrange.core.ProviderFeatureAvailability
import com.vangeaux.lagrange.core.ProviderSessionModule
import com.vangeaux.lagrange.core.ServerHostedOidcModule
import com.vangeaux.lagrange.provider.*
import com.vangeaux.lagrange.provider.librarysource.LibrarySource
import com.vangeaux.lagrange.provider.librarysource.LibraryDefinition
import com.vangeaux.lagrange.provider.librarysource.LibraryDefinitionStore
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceCredentialsStore
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceKind
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceStore
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.LIBRARY_SOURCES_ROOT_TARGET
import com.vangeaux.lagrange.provider.librarysource.librarySourceServerProfile
import com.vangeaux.lagrange.provider.librarysource.librarySourceWebDavServerProfile
import com.vangeaux.lagrange.epubtts.EpubTtsModuleImpl

private const val HOME_LIBRARY_REFRESH_CONCURRENCY = 3
private const val REMOTE_ACTIVITY_LEAD_MILLIS = 60_000L
private const val SERVER_SIGN_IN_POLL_DELAY_MS = 1_000L

internal fun shouldRefreshAfterDownloadOutcome(
    logicalBookId: String,
    activeFileIds: Set<String>,
    booksByFileId: Map<String, BookSummary>
): Boolean = activeFileIds.none { fileId -> booksByFileId[fileId]?.id == logicalBookId }

internal fun providerIdForLogin(
    serverUrl: String,
    profiles: List<ServerProfile>
): String = profiles.firstOrNull { it.serverUrl == serverUrl }?.providerId
    ?: profiles.firstOrNull { it.providerId != PROVIDER_OPDS && serverUrlsMatch(it.serverUrl, serverUrl) }?.providerId
    ?: PROVIDER_BOOKORBIT

internal fun recoveredDownloadFilename(
    book: BookSummary,
    fileId: String,
    detail: BookDetailInfo?
): String? = book.filename?.takeIf { it.isNotBlank() }
    ?: detail?.availableFiles
        ?.firstOrNull { it.fileId == fileId }
        ?.filename
        ?.takeIf { it.isNotBlank() }

internal fun BrowserState.withQueuedDownloads(downloads: List<ScheduledDownload>): BrowserState {
    val fileIds = downloads.mapTo(linkedSetOf()) { it.fileId }
    val hasActiveTransfer = downloadingFileIds.isNotEmpty()
    val activeFileId = fileIds.firstOrNull().takeUnless { hasActiveTransfer }
    val queuedFileIds = if (hasActiveTransfer) fileIds else fileIds.drop(1)
    return copy(
        downloadingFileIds = downloadingFileIds + listOfNotNull(activeFileId),
        queuedDownloadFileIds = queuedDownloadFileIds + queuedFileIds,
        downloadProgressByFileId = downloadProgressByFileId - fileIds,
        failedDownloadFileIds = failedDownloadFileIds - fileIds,
        permissionDeniedDownloadFileIds = permissionDeniedDownloadFileIds - fileIds,
        downloadBooksByFileId = downloadBooksByFileId - fileIds +
            downloads.associate { it.fileId to it.book },
        message = null
    )
}

/**
 * The local-books revision, removal stamps and session generation for the whole process. The
 * local-books shelf cache lives as long as the process and is keyed on all three, but a
 * coordinator is created again with its activity, for example after a language change, so a new
 * coordinator carries on from here instead of starting them over and reusing old values.
 */
internal class LocalBooksRevisions {
    @Volatile
    var current = 0
        private set

    /** See [BrowserState.sessionGeneration]. */
    @Volatile
    var sessionGeneration = 0
        private set

    /**
     * Moves the session generation on, for a sign-out, a sign-in after an expired session or
     * another account signing in.
     */
    @Synchronized
    fun nextSessionGeneration() {
        sessionGeneration += 1
    }

    /** See [BrowserState.localCopyRemovedAtRevision]. */
    @Volatile
    var removedAt: Map<String, Int> = emptyMap()
        private set

    /** Moves the revision on, above [shown] too, and returns it. */
    @Synchronized
    fun next(shown: Int): Int {
        current = maxOf(current, shown) + 1
        return current
    }

    @Synchronized
    fun removed(fileIds: Collection<String>, revision: Int) {
        removedAt = removedAt + fileIds.associateWith { revision }
    }

    @Synchronized
    fun downloaded(fileId: String) {
        removedAt = removedAt - fileId
    }
}

internal val processLocalBooksRevisions = LocalBooksRevisions()

enum class ReleaseCheckStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR
}

class AppCoordinator internal constructor(
    private var repository: BookOrbitDataSource,
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val releaseChecker: suspend (String) -> ReleaseUpdate? = { null },
    private val readIgnoredReleaseTag: () -> String? = { null },
    private val saveIgnoredReleaseTag: (String) -> Unit = {},
    private val schedulerOverride: DownloadScheduler? = null,
    private val serverProfileStore: ServerProfileStore? = null,
    private val repositoryResolver: (suspend (String, String, BookOrbitDataSource) -> BookOrbitDataSource)? = null,
    private val readerLifecycleModule: ReaderLifecycleModule? = null,
    private val downloadModuleResolver: ((BookOrbitDataSource) -> DownloadModule)? = null,
    private val localBooksModuleResolver: ((BookOrbitDataSource) -> LocalBooksModule)? = null
    , private val readingStatusModuleResolver: ((BookOrbitDataSource) -> ReadingStatusModule)? = null,
    private val readingProgressModuleResolver: ((BookOrbitDataSource) -> ReadingProgressModule)? = null
    , private val readingSessionModuleResolver: ((BookOrbitDataSource) -> ReadingSessionModule)? = null
    , private val annotationModuleResolver: ((BookOrbitDataSource) -> AnnotationModule)? = null
    , private val achievementModuleResolver: ((BookOrbitDataSource) -> AchievementModule)? = null
    , private val statisticsModuleResolver: ((BookOrbitDataSource) -> StatisticsModule)? = null
    , private val smartScopeModuleResolver: ((BookOrbitDataSource) -> SmartScopeModule)? = null
    , private val collectionCatalogModuleResolver: ((BookOrbitDataSource) -> CollectionCatalogModule)? = null
    , private val authorModuleResolver: ((BookOrbitDataSource) -> AuthorModule)? = null
    , private val bookDetailModuleResolver: ((BookOrbitDataSource) -> BookDetailModule)? = null
    , private val bookCoverModuleResolver: ((BookOrbitDataSource) -> BookCoverModule)? = null
    , private val bookCatalogModuleResolver: ((BookOrbitDataSource) -> BookCatalogModule)? = null
    , private val homeShelfModuleResolver: ((BookOrbitDataSource) -> HomeShelfModule)? = null
    , private val libraryModuleResolver: ((BookOrbitDataSource) -> LibraryModule)? = null
    , private val loginModuleResolver: ((BookOrbitDataSource) -> LoginModule)? = null
    , private val serverDetectionModuleResolver: ((BookOrbitDataSource) -> ServerDetectionModule)? = null
    , private val readerModuleResolver: ((BookOrbitDataSource) -> ReaderModule)? = null
    , private val seriesCatalogModuleResolver: ((BookOrbitDataSource) -> SeriesCatalogModule)? = null
    , private val serverSelectionModuleResolver: ((BookOrbitDataSource) -> ServerSelectionModule)? = null
    , private val cacheModuleResolver: ((BookOrbitDataSource) -> CacheModule)? = null
    , private val featureAvailabilityResolver: ((BookOrbitDataSource) -> ProviderFeatureAvailability)? = null
    , private val providerSessionModuleResolver: ((BookOrbitDataSource) -> ProviderSessionModule)? = null
    , private val bookOrbitOidcModuleResolver: ((BookOrbitDataSource) -> ServerHostedOidcModule?)? = null
    , private val uiContext: Context? = null
    , private val savedLoginCredentialsStore: SavedLoginCredentialsRepository? = null
    , private val activeProfileIdProvider: (() -> String?)? = null
    /**
     * Server loss-friendly mode. The app reads the user setting (on by default); this test
     * default keeps the historical sign-in routing.
     */
    , private val serverLossFriendlyModeProvider: () -> Boolean = { false }
    /** True when the active profile still holds the account binding of an earlier sign-in. */
    , private val syncedAccountProvider: () -> Boolean = { false }
    /**
     * The active profile's account binding, or null when none is active. Server loss-friendly
     * mode compares it across a sign-in to tell when another account signed in.
     */
    , private val accountScopeProvider: () -> String? = { null }
    /**
     * Called after the server confirms the session (at startup, after a sign-in, and when a
     * refresh in server loss-friendly mode finds the session working again), so work that paused
     * for sign-in, such as automatic downloads, can resume. Receives the profile that was active
     * when the session was confirmed. Must be cheap when idle.
     */
    , private val sessionConfirmedListener: (suspend (profileId: String?) -> Unit)? = null
    , private val localBooksRevisions: LocalBooksRevisions = processLocalBooksRevisions
) {
    private val lastOpenedFormatStore = uiContext?.let(::LastOpenedFormatStore)
    private fun uiText(id: Int, fallback: String, vararg args: Any): String =
        uiContext?.getString(id, *args) ?: fallback
    // WorkManager (or any other durable executor) is the execution authority for downloads.
    // AppCoordinator only mutates its BrowserState UI projection from scheduler callbacks; the
    // default in-process scheduler preserves the historical in-memory behavior used by tests.
    private val downloadScheduler: DownloadScheduler = schedulerOverride ?: InProcessDownloadScheduler(
        downloadModule() ?: resolveProviderDownloadModule(repository)
    )

    private fun downloadModule(): DownloadModule? = downloadModuleResolver?.invoke(repository)
    private fun localBooksModule(): LocalBooksModule? = localBooksModuleResolver?.invoke(repository)
    private fun readingStatusModule(): ReadingStatusModule? = readingStatusModuleResolver?.invoke(repository)
    private fun readingProgressModule(): ReadingProgressModule? = readingProgressModuleResolver?.invoke(repository)

    private fun syncPendingProgressInBackground() {
        val progressModule = readingProgressModule()
        val progressRepository = repository
        scope.launch {
            try {
                progressModule?.syncPendingProgress() ?: progressRepository.syncPendingProgress()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                Unit
            }
        }
    }
    private fun readingSessionModule(): ReadingSessionModule? = readingSessionModuleResolver?.invoke(repository)
    private fun annotationModule(): AnnotationModule? = annotationModuleResolver?.invoke(repository)
    private fun achievementModule(): AchievementModule? = achievementModuleResolver?.invoke(repository)
    private fun statisticsModule(): StatisticsModule? = statisticsModuleResolver?.invoke(repository)
    private fun smartScopeModule(): SmartScopeModule? = smartScopeModuleResolver?.invoke(repository)
    private fun collectionCatalogModule(): CollectionCatalogModule? = collectionCatalogModuleResolver?.invoke(repository)
    private fun authorModule(): AuthorModule? = authorModuleResolver?.invoke(repository)
    private fun bookDetailModule(): BookDetailModule? = bookDetailModuleResolver?.invoke(repository)
    private fun bookCoverModule(): BookCoverModule? = bookCoverModuleResolver?.invoke(repository)
    private fun bookCatalogModule(): BookCatalogModule? = bookCatalogModuleResolver?.invoke(repository)
    private fun homeShelfModule(): HomeShelfModule? = homeShelfModuleResolver?.invoke(repository)
    private fun libraryModule(): LibraryModule? = libraryModuleResolver?.invoke(repository)
    private fun loginModule(): LoginModule? = loginModuleResolver?.invoke(repository)
    private fun serverDetectionModule(): ServerDetectionModule? = serverDetectionModuleResolver?.invoke(repository)
    private fun readerModule(): ReaderModule? = readerModuleResolver?.invoke(repository)
    private fun seriesCatalogModule(): SeriesCatalogModule? = seriesCatalogModuleResolver?.invoke(repository)
    private fun serverSelectionModule(): ServerSelectionModule? = serverSelectionModuleResolver?.invoke(repository)
    private fun cacheModule(): CacheModule? = cacheModuleResolver?.invoke(repository)
    private fun featureAvailability(): ProviderFeatureAvailability =
        featureAvailabilityResolver?.invoke(repository) ?: ProviderFeatureAvailability()
    fun libraryBookCatalogAvailable(): Boolean = featureAvailability().libraryBookCatalog
    fun libraryRecommendationsAvailable(): Boolean = featureAvailability().libraryRecommendations
    fun libraryCatalogNavigationAvailable(): Boolean = featureAvailability().libraryCatalogNavigation
    fun homeUsesLocalBooksAsHome(): Boolean = homeShelfModule()?.usesLocalBooksAsHome == true
    fun seriesCatalogAvailable(): Boolean = featureAvailability().seriesCatalog
    fun seriesDetailAvailable(): Boolean = featureAvailability().seriesDetail
    fun annotationsAvailable(): Boolean = featureAvailability().annotations
    private fun providerSessionModule(): ProviderSessionModule? = providerSessionModuleResolver?.invoke(repository)
    private fun bookOrbitOidcModule(): ServerHostedOidcModule? = bookOrbitOidcModuleResolver?.invoke(repository)
    fun achievementsAvailable(): Boolean = featureAvailability().achievements
    fun statisticsAvailable(): Boolean = featureAvailability().statistics
    fun smartScopesAvailable(): Boolean = featureAvailability().smartScopes
    fun collectionsAvailable(): Boolean = featureAvailability().collections
    fun authorsAvailable(): Boolean = featureAvailability().authors
    fun userRatingAvailable(): Boolean = featureAvailability().userRating
    fun extendedReadingStatusesAvailable(): Boolean = featureAvailability().extendedReadingStatuses
    fun serverHostedSignInAvailable(): Boolean = featureAvailability().serverHostedSignIn
    fun readingStatusOptions(): List<BookReadStatus> = featureAvailability().readingStatusOptions

    // fileIds this coordinator has re-attached to via DownloadScheduler.reconcile() (e.g. after
    // process death). Merged into every BrowserState until each fileId resolves, mirroring how
    // restoredInterruptedDownloads is merged in showBrowser().
    private var reconciledActiveDownloadsByFileId: Map<String, BookSummary> = emptyMap()
    private val epubImageLibraryDownloadCallbacks = mutableMapOf<String, (BookSummary) -> Unit>()
    private val completedDownloadBookIdsAwaitingRefresh = mutableSetOf<String>()

    private suspend fun saveActiveReader(book: BookSummary, launchMode: ReaderLaunchMode = ReaderLaunchMode.NORMAL) {
        val module = readerLifecycleModule
        if (module == null) {
            repository.saveActiveReader(book, launchMode)
        } else {
            module.saveActiveReader((serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty(), book, launchMode)
        }
    }

    private suspend fun clearActiveReader() {
        val module = readerLifecycleModule
        if (module == null) {
            repository.clearActiveReader()
        } else {
            module.clearActiveReader()
        }
    }

    private suspend fun restoreSharedReaderPosition(state: ReaderState): ReaderState {
        if (state.serverProgressAuthoritative) return state
        return readerLifecycleModule?.restoreEpubReaderPosition(
            (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty(),
            state
        ) ?: state
    }

    private suspend fun restoreActiveReaderStateThroughSharedLifecycle(localOnly: Boolean): ReaderState? {
        val lifecycle = readerLifecycleModule ?: return repository.restoreActiveReaderState(localOnly)
        val session = lifecycle.readActiveReaderSession((serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()) ?: return null
        val state = readerModule()?.restoreActiveReaderState(session, localOnly)
            ?: repository.restoreActiveReaderState(session, localOnly)
            ?: return null
        return restoreSharedReaderPosition(state)
    }
    suspend fun searchBooks(query: String): List<BookSummary> = loadWithSessionRecovery(emptyList()) {
        bookCatalogModule()?.searchBooks(query) ?: repository.searchBooks(query)
    }

    suspend fun librarySearchAvailable(): Boolean = loadWithSessionRecovery(false) {
        bookCatalogModule()?.isSearchAvailable() ?: true
    }

    internal suspend fun loadHomeLibraryArtworkBooks(libraryId: String, online: Boolean): List<BookSummary> {
        val catalog = bookCatalogModule()
        val cached = homeArtworkLookup {
            (if (catalog != null) catalog.loadCachedLibraryCatalog(libraryId)
            else repository.loadCachedLibraryCatalog(libraryId))?.items
        }.orEmpty()
        if (cached.size >= 4 || !online || !libraryBookCatalogAvailable()) return cached
        val page = homeArtworkLookup {
            (if (catalog != null) catalog.loadBooksPage(libraryId, 0)
            else repository.loadBooksPage(libraryId, 0)).items
        }.orEmpty()
        return cached + page
    }

    internal suspend fun loadHomeLibraryArtworkCover(book: BookSummary): ByteArray? = homeArtworkLookup {
        val covers = bookCoverModule()
        if (covers != null) covers.loadHomeBannerCover(book) else book.coverUrl?.let { repository.loadCatalogImage(it) }
    }

    private suspend fun <T> homeArtworkLookup(load: suspend () -> T?): T? = try {
        load()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    internal suspend fun loadCachedBookCover(book: BookSummary): ByteArray? = try {
        bookCoverModule()?.loadCachedBookCover(book)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    suspend fun loadBookCover(book: BookSummary): ByteArray? = loadWithSessionRecovery(null) {
        bookCoverModule()?.loadBookCover(book) ?: repository.loadBookCover(book)
    }

    suspend fun prepareEpubImageLibrarySource(
        book: BookSummary,
        allowRemoteCache: Boolean
    ): EpubImageLibrarySourceResult = loadWithSessionRecovery(
        EpubImageLibrarySourceResult.Error(
            uiText(R.string.error_unable_prepare_epub, "Unable to prepare the selected EPUB.")
        )
    ) {
        readerModule()?.prepareEpubImageLibrarySource(book, allowRemoteCache)
            ?: repository.prepareEpubImageLibrarySource(book, allowRemoteCache)
    }

    suspend fun loadLocalBooks(): List<BookSummary> = loadWithSessionRecovery(emptyList()) {
        localBooksModule()?.loadLocalBooks() ?: repository.loadLocalBooks()
    }

    /**
     * UI-facing local shelf load that distinguishes a successful empty shelf from a failed read.
     * An empty list is then safe to cache as a known-empty page instead of showing a skeleton
     * every time the user opens Downloads.
     */
    suspend fun loadLocalBooksForUi(): List<BookSummary>? = loadForUiCache {
        withContext(Dispatchers.IO) {
            localBooksModule()?.loadLocalBooks() ?: repository.loadLocalBooks()
        }
    }

    suspend fun loadLibraryBooksPage(libraryId: String, page: Int): LibraryBooksPage =
        loadWithSessionRecovery(LibraryBooksPage(page = page)) {
            bookCatalogModule()?.loadBooksPage(libraryId, page) ?: repository.loadBooksPage(libraryId, page)
        }

    suspend fun loadLibraryBooksPage(
        libraryId: String,
        page: Int,
        filter: BookBrowseFilter
    ): LibraryBooksPage = loadWithSessionRecovery(LibraryBooksPage(page = page)) {
        bookCatalogModule()?.loadBooksPage(libraryId, page, filter) ?: repository.loadBooksPage(libraryId, page, filter)
    }

    fun loadsCompleteLibraryOnBrowseOpen(): Boolean =
        bookCatalogModule()?.loadsCompleteLibraryOnBrowseOpen == true

    fun loadCompleteLibraryOnBrowseOpen() {
        val current = (_screen.value as? AppScreen.Browser)?.browserState ?: return
        val libraryId = current.selectedLibraryId ?: return
        val module = bookCatalogModule()?.takeIf { it.loadsCompleteLibraryOnBrowseOpen } ?: return
        if (current.isCatalogComplete || current.isCatalogSyncing || current.isLoadingBooks) return
        catalogLoadJob?.cancel()
        catalogLoadJob = scope.launch {
            showBrowser(current.copy(isCatalogSyncing = true, message = null))
            try {
                val completeBooks = loadWithSessionRecoveryOrThrow<List<BookSummary>?>(null) {
                    module.loadCompleteLibraryBooks(libraryId)
                }
                if (completeBooks == null) {
                    val active = (_screen.value as? AppScreen.Browser)?.browserState ?: return@launch
                    if (active.selectedLibraryId != libraryId || active.profileId != current.profileId) return@launch
                    showBrowser(active.copy(
                        isCatalogSyncing = false,
                        message = uiText(R.string.error_unable_load_selected_library, "Unable to load the selected library.")
                    ))
                    return@launch
                }
                val active = (_screen.value as? AppScreen.Browser)?.browserState ?: return@launch
                if (active.selectedLibraryId != libraryId || active.profileId != current.profileId) return@launch
                val books = mergeKnownProgress(completeBooks, libraryId)
                showBrowser(active.copy(
                    books = books,
                    homeBooks = active.homeBooks.replaceLibrary(libraryId, books),
                    booksTotal = books.size,
                    booksSeriesTotal = books.mapNotNull { it.seriesId }.distinct().size,
                    booksPage = 0,
                    booksPageSize = books.size,
                    isCatalogComplete = true,
                    hasLoadedCatalogPage = true,
                    isCatalogSyncing = false,
                    catalogRefreshedAtMillis = System.currentTimeMillis(),
                    isLoadingBooks = false,
                    message = null
                ))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val active = (_screen.value as? AppScreen.Browser)?.browserState ?: return@launch
                if (active.selectedLibraryId != libraryId || active.profileId != current.profileId) return@launch
                showBrowser(active.copy(isCatalogSyncing = false, message = userMessage(error, uiText(R.string.error_unable_load_selected_library, "Unable to load the selected library."))))
            }
        }
    }

    fun openCatalogFeedPath(path: List<CatalogNavigationTarget>) {
        val current = (_screen.value as? AppScreen.Browser)?.browserState ?: return
        val libraryId = current.selectedLibraryId ?: return
        val target = path.lastOrNull()
        val rootTargetId = current.catalogRootTargetId ?: libraryId
        val targetId = target?.targetId ?: rootTargetId
        val title = target?.title ?: if (targetId == rootTargetId) "Root" else current.libraries.firstOrNull { it.id == libraryId }?.name.orEmpty()
        loadCatalogFeed(
            current,
            targetId,
            title,
            path,
            keepRootActive = path.isEmpty() && rootTargetId == LIBRARY_SOURCES_ROOT_TARGET
        )
    }

    fun openCatalogFeed(targetId: String, title: String) {
        val current = (_screen.value as? AppScreen.Browser)?.browserState ?: return
        val target = CatalogNavigationTarget(targetId, title)
        val path = if (current.catalogNavigationEntries.any { it.targetId == targetId }) {
            listOf(target)
        } else {
            current.catalogNavigationStack + target
        }
        openCatalogFeedPath(path)
    }

    fun navigateBackCatalogFeed() {
        val current = (_screen.value as? AppScreen.Browser)?.browserState ?: return
        if (current.catalogNavigationStack.isEmpty()) return
        val stack = current.catalogNavigationStack.dropLast(1)
        val parent = stack.lastOrNull()
        val rootId = current.catalogRootTargetId ?: current.selectedLibraryId ?: return
        val targetId = parent?.targetId ?: rootId
        val title = parent?.title ?: "Root"
        loadCatalogFeed(
            current,
            targetId,
            title,
            stack,
            keepRootActive = stack.isEmpty() && rootId == LIBRARY_SOURCES_ROOT_TARGET
        )
    }

    private fun loadCatalogFeed(
        current: BrowserState,
        targetId: String,
        title: String,
        stack: List<CatalogNavigationTarget>,
        keepRootActive: Boolean = false
    ) {
        val libraryId = current.selectedLibraryId ?: return
        catalogLoadJob?.cancel()
        catalogLoadJob = scope.launch {
            showBrowser(current.copy(isLoadingBooks = true, isCatalogSyncing = false, message = null))
            runCatching { loadLibraryBooksPage(targetId, 0) }
                .onSuccess { page ->
                    val books = mergeKnownProgress(page.items, libraryId)
                    showBrowser(current.copy(
                        books = books,
                        homeBooks = if (stack.isEmpty() && targetId == libraryId) current.homeBooks.replaceLibrary(libraryId, books) else current.homeBooks,
                        booksTotal = page.total ?: books.size,
                        booksSeriesTotal = page.seriesTotal,
                        booksPage = page.page ?: 0,
                        booksPageSize = page.size,
                        isCatalogComplete = page.isComplete,
                        hasLoadedCatalogPage = true,
                        isCatalogSyncing = false,
                        catalogRefreshedAtMillis = page.refreshedAtMillis,
                        libraryJumpBuckets = page.jumpBuckets,
                        activeCatalogTargetId = when {
                            stack.isNotEmpty() -> targetId
                            targetId == current.catalogRootTargetId &&
                                (keepRootActive || current.activeCatalogTargetId == targetId) -> targetId
                            else -> null
                        },
                        catalogNavigationStack = stack,
                        catalogNavigationEntries = if (stack.isEmpty()) page.navigationEntries else current.catalogNavigationEntries,
                        catalogNavigationEntriesByTargetId = if (stack.isEmpty()) emptyMap() else current.catalogNavigationEntriesByTargetId + (targetId to page.navigationEntries),
                        catalogFeedTitle = page.title ?: title,
                        isRefreshing = false,
                        isLoadingBooks = false,
                        message = null
                    ))
                }
                .onFailure { error ->
                    showBrowser(current.copy(isRefreshing = false, isLoadingBooks = false, message = userMessage(error, "Unable to open this catalog feed.")))
                }
        }
    }

    fun loadMoreLibraryBooks() {
        val current = (_screen.value as? AppScreen.Browser)?.browserState ?: return
        val libraryId = current.selectedLibraryId ?: return
        val catalogTargetId = current.activeCatalogTargetId ?: current.catalogRootTargetId ?: libraryId
        if (current.isCatalogComplete || current.isCatalogSyncing) return
        catalogLoadJob?.cancel()
        catalogLoadJob = scope.launch {
            showBrowser(current.copy(isCatalogSyncing = true, message = null))
            runCatching {
                val nextPage = if (current.hasLoadedCatalogPage) current.booksPage + 1 else 0
                val page = loadLibraryBooksPage(catalogTargetId, nextPage)
                val merged = (current.books + page.items).distinctBy { it.id }
                val currentFeedEntries = if (current.catalogNavigationStack.isEmpty()) {
                    current.catalogNavigationEntries
                } else {
                    current.catalogNavigationEntriesByTargetId[catalogTargetId].orEmpty()
                }
                val mergedNavigationEntries = (currentFeedEntries + page.navigationEntries).distinctBy { it.targetId }
                showBrowser(
                    current.copy(
                        books = merged,
                        homeBooks = if (current.catalogNavigationStack.isEmpty() && catalogTargetId == libraryId) current.homeBooks.replaceLibrary(libraryId, merged) else current.homeBooks,
                        booksTotal = page.total ?: merged.size,
                        booksPage = page.page ?: nextPage,
                        booksPageSize = page.size,
                        isCatalogComplete = page.isComplete,
                        hasLoadedCatalogPage = true,
                        catalogNavigationEntries = if (current.catalogNavigationStack.isEmpty()) mergedNavigationEntries else current.catalogNavigationEntries,
                        catalogNavigationEntriesByTargetId = if (current.catalogNavigationStack.isEmpty()) emptyMap() else current.catalogNavigationEntriesByTargetId + (catalogTargetId to mergedNavigationEntries),
                        catalogFeedTitle = page.title ?: current.catalogFeedTitle,
                        isCatalogSyncing = false,
                        isRefreshing = false,
                        isLoadingBooks = false,
                        message = null
                    )
                )
            }.onFailure { error ->
                showBrowser(
                    current.copy(
                        isCatalogSyncing = false,
                        isRefreshing = false,
                        isLoadingBooks = false,
                        message = userMessage(
                            error,
                            uiText(R.string.error_unable_finish_refresh_library, "Unable to load more books.")
                        )
                    )
                )
            }
        }
    }

    internal suspend fun loadRecentBooksPage(
        libraryId: String,
        section: HomeSection,
        page: Int
    ): LibraryBooksPage = loadWithSessionRecovery(LibraryBooksPage(page = page)) {
        bookCatalogModule()?.loadRecentBooksPage(libraryId, section, page) ?: repository.loadRecentBooksPage(libraryId, section, page)
    }

    suspend fun loadBookDetail(book: BookSummary): BookDetailInfo? = loadWithSessionRecovery(null) {
        bookDetailModule()?.loadBookDetail(book) ?: repository.loadBookDetail(book)
    }

    suspend fun loadCachedBookDetail(book: BookSummary): BookDetailInfo? =
        bookDetailModule()?.loadCachedBookDetail(book) ?: repository.loadCachedBookDetail(book)

    internal suspend fun loadLocalReadingSessionHistory(book: BookSummary): List<LocalReadingSessionEvent> {
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        return localReadingSessionHistoryStore?.read(serverUrl, book).orEmpty()
    }

    internal suspend fun loadAudiobookSessionHistory(book: BookSummary): List<AudiobookSessionEvent> {
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        return if (book.fileId == null) {
            sessionHistoryStore?.readAcrossFiles(serverUrl, book).orEmpty()
        } else {
            sessionHistoryStore?.read(serverUrl, book).orEmpty()
        }
    }

    internal fun clearAudiobookSessionHistory(book: BookSummary) {
        scope.launch {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            if (book.fileId == null) {
                sessionHistoryStore?.clearAcrossFiles(serverUrl, book)
            } else {
                sessionHistoryStore?.clearBook(serverUrl, book)
            }
        }
    }

    suspend fun setBookUserRating(book: BookSummary, rating: Double?): BookDetailInfo? {
        return try {
            bookDetailModule()?.setBookUserRating(book, rating) ?: repository.setBookUserRating(book, rating)
        } catch (error: CancellationException) {
            throw error
        } catch (_: AuthenticationRequiredException) {
            recoverExpiredSession()
            null
        } catch (error: Throwable) {
            val message = when (error) {
                is HttpRequestException -> uiText(
                    R.string.error_unable_update_rating_http,
                    "Unable to update the rating for ${book.title} (HTTP ${error.code}).",
                    book.title,
                    error.code
                )
                is UserFacingException -> error.message ?: uiText(
                    R.string.error_unable_update_rating,
                    "Unable to update the rating for ${book.title}.",
                    book.title
                )
                else -> uiText(
                    R.string.error_unable_update_rating,
                    "Unable to update the rating for ${book.title}.",
                    book.title
                )
            }
            showBrowserMessage(message)
            null
        }
    }

    suspend fun setBookCawpile(book: BookSummary, rating: CawpileRating): BookDetailInfo? {
        return try {
            bookDetailModule()?.setBookCawpile(book, rating)
                ?: throw UserFacingException("The active provider does not support CAWPILE ratings.")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            showBrowserMessage(error.message ?: "Unable to update CAWPILE rating for ${book.title}.")
            null
        }
    }

    suspend fun clearBookCawpile(book: BookSummary): BookDetailInfo? {
        return try {
            bookDetailModule()?.clearBookCawpile(book)
                ?: throw UserFacingException("The active provider does not support CAWPILE ratings.")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            showBrowserMessage(error.message ?: "Unable to clear CAWPILE rating for ${book.title}.")
            null
        }
    }

    suspend fun loadSeriesDetail(seriesId: String): SeriesDetailInfo? =
        loadSeriesDetail(seriesId, libraryId = null)

    suspend fun loadSeriesDetail(seriesId: String, libraryId: String?): SeriesDetailInfo? =
        loadWithSessionRecovery(null) {
            val module = seriesCatalogModule()
            if (module != null) {
                module.loadSeriesDetail(seriesId, libraryId)
            } else {
                repository.loadSeriesDetail(seriesId)
            }
        }

    private suspend fun loadEpubSeriesBooks(current: BookSummary, offline: Boolean): List<BookSummary> {
        val seriesId = current.seriesId?.takeIf(String::isNotBlank) ?: return emptyList()
        if (current.mediaKind != MediaKind.EPUB || current.seriesIndex?.isFinite() != true) return emptyList()
        val localBooks = if (offline) loadLocalBooks() else emptyList()
        val cachedBooks = if (offline) {
            emptyList()
        } else {
            try {
                (bookCatalogModule()?.loadCachedLibraryCatalog(current.libraryId)
                    ?: repository.loadCachedLibraryCatalog(current.libraryId))?.items.orEmpty()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
        }
        val onlineBooks = if (offline) {
            emptyList()
        } else {
            try {
                loadSeriesDetail(seriesId, current.libraryId)?.books.orEmpty()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
        }
        val visibleBooks = if (offline) emptyList() else lastBrowserState?.let { browser ->
            browser.books + browser.homeBooks +
                browser.homeShelves.booksBySection.values.flatten() +
                browser.homeShelves.seriesBySection.values.flatten()
        }.orEmpty()
        return (listOf(current) + onlineBooks + visibleBooks + cachedBooks + localBooks)
            .distinctBy { Triple(it.id, it.fileId, it.libraryId) }
    }

    internal fun openAdjacentEpubVolume(current: ReaderState, direction: EpubSeriesVolumeDirection) {
        if (current.launchMode == ReaderLaunchMode.PREVIEW || current.book.mediaKind != MediaKind.EPUB) return
        val adjacent = adjacentEpubSeriesVolume(current.book, current.epubSeriesBooks, direction)
            ?: return
        openBook(
            adjacent,
            ReaderLaunchMode.NORMAL,
            openAtPublicationEnd = direction == EpubSeriesVolumeDirection.PREVIOUS,
            seriesBooksSeed = current.epubSeriesBooks
        )
    }

    suspend fun loadContinuousComicReaderSources(current: ReaderState): List<ContinuousComicReaderSource> {
        val offline = lastBrowserState?.isOfflineSnapshot == true
        val libraryId = current.book.libraryId
        val readerStates = continuousComicSeriesReaderStates(
            current = current,
            offline = offline,
            loadSeriesBooks = {
                current.book.seriesId?.let { loadSeriesDetail(it, current.book.libraryId)?.books }.orEmpty()
            },
            loadCachedBooks = {
                val cachedCatalog = bookCatalogModule()?.loadCachedLibraryCatalog(libraryId)
                    ?: repository.loadCachedLibraryCatalog(libraryId)
                val visibleBooks = lastBrowserState?.books.orEmpty()
                    .filter { it.libraryId == libraryId }
                cachedCatalog?.items.orEmpty() + visibleBooks
            },
            buildState = { candidate, localOnly ->
                readerModule()?.buildReaderState(candidate, localOnly)
                    ?: repository.buildReaderState(candidate, localOnly)
            }
        )
        return continuousComicReaderSources(readerStates)
    }

    internal fun openPreparedAdjacentComicReaderState(readerState: ReaderState) {
        scope.launch {
            try {
                saveActiveReader(readerState.book)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                Unit
            }
            _screen.value = AppScreen.Reader(readerState)
        }
    }

    internal suspend fun prepareAdjacentPaginatedComicVolume(
        current: ReaderState,
        direction: ComicVolumeNavigationDirection
    ): ReaderState? {
        if (current.launchMode == ReaderLaunchMode.PREVIEW || current.book.mediaKind != MediaKind.COMIC) return null
        val browser = lastBrowserState
        val offlineOpen = browser?.isOfflineSnapshot == true
        val sourcePreference = comicReaderSourcePreferenceFor(current.localFile != null)
        if (!offlineOpen) syncPendingProgressInBackground()
        val localCandidates = if (offlineOpen || sourcePreference == ComicReaderSourcePreference.LOCAL_ONLY) {
            loadLocalBooks()
        } else {
            emptyList()
        }
        val cachedCandidates = try {
            bookCatalogModule()?.loadCachedLibraryCatalog(current.book.libraryId)
                ?: repository.loadCachedLibraryCatalog(current.book.libraryId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }?.items.orEmpty()
        val liveSeriesCandidates = if (!offlineOpen) {
            current.book.seriesId?.takeIf(String::isNotBlank)
                ?.let { loadSeriesDetail(it, current.book.libraryId)?.books }.orEmpty()
        } else {
            emptyList()
        }
        val browserCandidates = browser?.let { state ->
            state.books + state.homeBooks +
                state.homeShelves.booksBySection.values.flatten() +
                state.homeShelves.seriesBySection.values.flatten()
        }.orEmpty()
        val candidates = if (sourcePreference == ComicReaderSourcePreference.LOCAL_ONLY) {
            (localCandidates + cachedCandidates + browserCandidates + liveSeriesCandidates).distinctBy { it.id }
        } else {
            (liveSeriesCandidates + browserCandidates + cachedCandidates + localCandidates).distinctBy { it.id }
        }
        return prepareAdjacentPaginatedComicReaderState(
            current = current,
            candidates = candidates,
            direction = direction,
            localOnly = offlineOpen
        ) { book, localOnly, preference ->
            val module = readerModule() ?: return@prepareAdjacentPaginatedComicReaderState null
            val progressBook = if (localOnly) {
                book
            } else {
                try {
                    module.loadReaderProgress(book, emptyList())
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    book
                }
            }
            try {
                module.buildComicReaderState(progressBook, localOnly, preference)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun loadSeriesCatalog(query: String?, page: Int): SeriesCatalogPage =
        loadWithSessionRecovery(SeriesCatalogPage()) {
            seriesCatalogModule()?.loadSeriesCatalog(SeriesCatalogFilter(query = query), page)
                ?: repository.loadSeriesCatalog(query, page)
        }

    suspend fun loadSeriesCatalog(filter: SeriesCatalogFilter, page: Int): SeriesCatalogPage =
        loadWithSessionRecovery(SeriesCatalogPage()) {
            seriesCatalogModule()?.loadSeriesCatalog(filter, page)
                ?: repository.loadSeriesCatalog(filter, page)
        }

    suspend fun loadSeriesCatalogForUiCache(
        filter: SeriesCatalogFilter,
        page: Int
    ): SeriesCatalogPage? = loadForUiCache {
        withContext(Dispatchers.IO) {
            seriesCatalogModule()?.loadSeriesCatalog(filter, page)
                ?: repository.loadSeriesCatalog(filter, page)
        }
    }

    suspend fun loadSmartScopes(): List<SmartScope> = loadWithSessionRecoveryOrThrow(emptyList()) {
        smartScopeModule()?.loadSmartScopes() ?: repository.loadSmartScopes()
    }

    suspend fun loadSmartScopeBooksPage(scopeId: Long, page: Int): LibraryBooksPage =
        loadWithSessionRecoveryOrThrow(LibraryBooksPage(page = page)) {
            smartScopeModule()?.loadBooksPage(scopeId, page)
                ?: repository.loadSmartScopeBooksPage(scopeId, page)
        }

    suspend fun loadCollections(): List<BookCollection> = loadWithSessionRecoveryOrThrow(emptyList()) {
        collectionCatalogModule()?.loadCollections() ?: repository.loadCollections()
    }

    suspend fun loadCollectionBooksPage(collectionId: String, page: Int): LibraryBooksPage =
        loadWithSessionRecoveryOrThrow(LibraryBooksPage(page = page)) {
            collectionCatalogModule()?.loadBooksPage(collectionId, page)
                ?: repository.loadCollectionBooksPage(collectionId, page)
        }

    suspend fun loadAuthorsCatalog(query: String?, page: Int): AuthorCatalogPage =
        loadWithSessionRecovery(AuthorCatalogPage()) {
            authorModule()?.loadAuthorsCatalog(query, page) ?: repository.loadAuthorsCatalog(query, page)
        }

    suspend fun loadAuthorsCatalogForUiCache(
        query: String?,
        page: Int
    ): AuthorCatalogPage? = loadForUiCache {
        withContext(Dispatchers.IO) {
            authorModule()?.loadAuthorsCatalog(query, page) ?: repository.loadAuthorsCatalog(query, page)
        }
    }

    suspend fun loadAuthorBooks(authorId: String, page: Int): AuthorBooksPage? =
        loadWithSessionRecovery(null) {
            authorModule()?.loadAuthorBooks(authorId, page) ?: repository.loadAuthorBooks(authorId, page)
        }

    suspend fun loadAnnotations(filter: AnnotationsFilter, page: Int): BookAnnotationsPage =
        loadWithSessionRecovery(BookAnnotationsPage()) {
            annotationModule()?.loadAnnotations(filter, page) ?: repository.loadAnnotations(filter, page)
        }

    suspend fun loadAnnotationsForUiCache(
        filter: AnnotationsFilter,
        page: Int
    ): BookAnnotationsPage? = loadForUiCache {
        withContext(Dispatchers.IO) {
            annotationModule()?.loadAnnotations(filter, page) ?: repository.loadAnnotations(filter, page)
        }
    }

    suspend fun loadAchievements(): AchievementCatalogue = loadWithSessionRecovery(
        AchievementCatalogue(status = AchievementCatalogueStatus.ERROR)
    ) {
        achievementModule()?.loadAchievements() ?: repository.loadAchievements()
    }

    suspend fun loadUserStatistics(): UserStatistics = loadWithSessionRecovery(
        UserStatistics(status = UserStatisticsStatus.ERROR)
    ) {
        statisticsModule()?.loadUserStatistics() ?: repository.loadUserStatistics()
    }

    suspend fun loadReadingDayDetail(day: String): UserReadingDayDetail = loadWithSessionRecovery(
        UserReadingDayDetail(day, null, 0L, 0L, emptyList(), ReadingDayDetailStatus.ERROR)
    ) {
        statisticsModule()?.loadReadingDay(day)
            ?: UserReadingDayDetail(day, null, 0L, 0L, emptyList(), ReadingDayDetailStatus.UNSUPPORTED)
    }

    suspend fun loadBookReadingSessions(bookId: String): BookReadingSessionsResult = loadWithSessionRecovery(
        BookReadingSessionsResult(status = ServerReadingHistoryStatus.ERROR)
    ) {
        readingSessionModule()?.loadBookReadingSessions(bookId) ?: repository.loadBookReadingSessions(bookId)
    }

    suspend fun loadBookReadingAttempts(bookId: String): ReadingAttemptsResult = loadWithSessionRecovery(
        ReadingAttemptsResult(status = ServerReadingHistoryStatus.ERROR)
    ) {
        readingSessionModule()?.loadBookReadingAttempts(bookId) ?: repository.loadBookReadingAttempts(bookId)
    }

    suspend fun loadCatalogImage(url: String): ByteArray? = loadWithSessionRecovery(null) {
        bookCoverModule()?.loadCatalogImage(url) ?: repository.loadCatalogImage(url)
    }

    suspend fun loadStorageUsage(): StorageUsage = cacheModule()?.loadStorageUsage() ?: repository.loadStorageUsage()

    fun offlineCacheAvailable(): Boolean = cacheModule()?.offlineCacheAvailable ?: true

    suspend fun clearAppCache() {
        cacheModule()?.clearAppCache() ?: repository.clearAppCache()
    }

    suspend fun loadOfflineCacheStatus(): OfflineCacheStatus = cacheModule()?.loadOfflineCacheStatus() ?: repository.loadOfflineCacheStatus()

    suspend fun startOfflineCacheUpdate(): Boolean = cacheModule()?.startOfflineCacheUpdate() ?: repository.startOfflineCacheUpdate()

    suspend fun cancelOfflineCacheUpdate() = cacheModule()?.cancelOfflineCacheUpdate() ?: repository.cancelOfflineCacheUpdate()

    suspend fun clearOfflineCache() = cacheModule()?.clearOfflineCache() ?: repository.clearOfflineCache()

    fun reconfigureBackgroundRefresh() {
        scope.launch { cacheModule()?.reconfigureBackgroundRefresh() ?: repository.reconfigureBackgroundRefresh() }
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Loading)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()
    private val _fullAudioPlayerBook = MutableStateFlow<BookSummary?>(null)
    val fullAudioPlayerBook: StateFlow<BookSummary?> = _fullAudioPlayerBook.asStateFlow()
    private val _releaseUpdate = MutableStateFlow<ReleaseUpdate?>(null)
    val releaseUpdate: StateFlow<ReleaseUpdate?> = _releaseUpdate.asStateFlow()
    private val _releaseCheckStatus = MutableStateFlow(ReleaseCheckStatus.IDLE)
    val releaseCheckStatus: StateFlow<ReleaseCheckStatus> = _releaseCheckStatus.asStateFlow()
    private var lastBrowserState: BrowserState? = null
    /**
     * Stamped on every browser state shown; see [BrowserState.sessionGeneration]. Kept for the
     * whole process, so a recreated coordinator never reuses an earlier account's generation.
     */
    private val sessionGeneration: Int get() = localBooksRevisions.sessionGeneration
    /**
     * Stamped on every browser state shown as [BrowserState.localBooksRevision], with the removal
     * stamps. It only goes up, for the whole process, so a state rebuilt from scratch or from a
     * snapshot, or by a recreated coordinator, can't bring back an older revision that screens
     * already cached the local-books shelf under.
     */
    private val localBooksRevision: Int get() = localBooksRevisions.current
    private var restoredInterruptedDownloads: Map<String, DownloadRecord> = emptyMap()
    private var loginRefreshInFlight = false
    private var loginSubmitInFlight = false
    private var serverSignInVerificationJob: Job? = null
    private var oidcJob: Job? = null
    private var oidcAvailabilityJob: Job? = null
    private var catalogLoadJob: Job? = null
    private var manualBrowserRefreshInFlight = false
    private val latestProgressByTarget = mutableMapOf<BookProgressKey, PendingProgress>()
    private val queuedProgressByTarget = mutableMapOf<BookProgressKey, PendingProgress>()
    private val readingActivityMutex = Mutex()
    private val localReadingActivity = mutableMapOf<ReadingActivityKey, Long>()
    private val remoteReadingBaselines = mutableMapOf<ReadingActivityKey, Long>()
    private var readingShelfOrder = emptyList<ReadingActivityKey>()
    private var readingActivityServerUrl: String? = null
    private var readingActivityScopeKey: String? = null
    private val sharedReadingActivityStore by lazy { uiContext?.let(::ReadingActivityStore) }
    private var pendingPostLoginDestination: PostLoginDestination? = null
    private var autoLoginAttemptedProfileId: String? = null
    private var allowCachedLoginFallback = true
    private var acceptAudioProgress = true
    private var audioPlaybackOpener: (suspend (ReaderState, Boolean) -> Boolean)? = null
    private var audioPlaybackReconfigurer: ((BookOrbitDataSource) -> Unit)? = null
    private var audioPlaybackCloser: (suspend () -> Unit)? = null
    private var epubTtsPlaybackCloser: (suspend () -> Unit)? = null
    private var audioSessionHistoryOpener: ((BookSummary, Long) -> Unit)? = null
    private var releaseCheckInFlight = false
    private var dismissedReleaseTag: String? = null
    private var sessionHistoryStore: AudiobookSessionHistoryStore? = null
    private var localReadingSessionHistoryStore: LocalReadingSessionHistoryStore? = null

    internal fun setLocalReadingSessionHistoryStore(store: LocalReadingSessionHistoryStore) {
        localReadingSessionHistoryStore = store
    }

    internal fun configuredLibrarySourceRoots(): List<LibrarySource> =
        uiContext?.let { LibrarySourceStore(it).readAll() }.orEmpty()

    internal fun configuredLibraryDefinitions(): List<LibraryDefinition> {
        val roots = configuredLibrarySourceRoots()
        return uiContext?.let { LibraryDefinitionStore(it).readAll(roots) }.orEmpty()
    }

    internal fun addLibraryDefinition(library: LibraryDefinition) {
        val context = uiContext ?: return
        val roots = LibrarySourceStore(context).readAll()
        val root = roots.firstOrNull { it.id == library.rootId } ?: return
        val normalized = runCatching {
            library.copy(relativePath = com.vangeaux.lagrange.provider.librarysource.safeLibraryDefinitionPath(library.relativePath))
        }.getOrNull() ?: return
        LibraryDefinitionStore(context).upsert(normalized, roots)
        val profiles = serverProfileStore ?: return
        val profile = if (root.kind == LibrarySourceKind.WEBDAV) {
            profiles.readAll().firstOrNull { it.librarySourceId == root.id }
                ?: librarySourceWebDavServerProfile(root)
        } else {
            profiles.readAll().firstOrNull { it.providerId == PROVIDER_LIBRARY_SOURCE }
                ?: librarySourceServerProfile()
        }
        profiles.upsert(profile.copy(selectedLibraryId = normalized.id), makeActive = false)
        switchToServerProfile(profile.id)
    }

    internal fun removeLibraryDefinition(libraryId: String) {
        val context = uiContext ?: return
        val roots = LibrarySourceStore(context).readAll()
        val store = LibraryDefinitionStore(context)
        if (store.readAll(roots).none { it.id == libraryId }) return
        store.remove(libraryId, roots)
        val profiles = serverProfileStore ?: return
        val active = profiles.active() ?: return
        if (active.selectedLibraryId == libraryId) {
            profiles.updateSelectedLibrary(active.id, null)
            switchToServerProfile(active.id)
        }
    }

    fun configuredServerProfiles(): List<ServerProfile> = serverProfileStore?.readAll().orEmpty()

    private fun legacyLibrarySourceMigrationTarget(): ServerProfile? {
        val context = uiContext ?: return null
        val profiles = serverProfileStore ?: return null
        val sources = LibrarySourceStore(context).readAll()
        val previousActive = profiles.active()
        profiles.reconcileLibrarySources(sources)
        val active = profiles.readAll().firstOrNull { it.id == previousActive?.id }
            ?.takeIf { it.providerId == PROVIDER_LIBRARY_SOURCE } ?: return null
        val webDavSources = sources.filter { it.kind == LibrarySourceKind.WEBDAV }
        val selectedWebDav = webDavSources.firstOrNull { it.id == previousActive?.selectedLibraryId }
        val targetSource = selectedWebDav ?: webDavSources.singleOrNull().takeIf {
            sources.none { source -> source.kind == LibrarySourceKind.LOCAL_FOLDER }
        }
        val sourceId = targetSource?.id ?: return null
        return profiles.readAll().firstOrNull { it.librarySourceId == sourceId }
    }

    internal fun addLibrarySource(source: LibrarySource, username: String?, password: String?) {
        val context = uiContext ?: return
        val sourceStore = LibrarySourceStore(context)
        val libraryStore = LibraryDefinitionStore(context)
        val previousRoots = sourceStore.readAll()
        val existingLibraryIds = libraryStore.readAll(previousRoots).mapTo(mutableSetOf()) { it.id }
        val profilesBefore = serverProfileStore?.readAll().orEmpty()
        val previousLocalSelection = profilesBefore.firstOrNull { it.providerId == PROVIDER_LIBRARY_SOURCE }?.selectedLibraryId
        if (source.kind == LibrarySourceKind.WEBDAV && !username.isNullOrBlank() && !password.isNullOrBlank()) {
            LibrarySourceCredentialsStore(context).write(source.id, username, password)
        }
        sourceStore.upsert(source)
        val profiles = serverProfileStore ?: return
        val rootsAfter = sourceStore.readAll()
        profiles.reconcileLibrarySources(rootsAfter)
        val validLibraryIds = libraryStore.readAll(rootsAfter).mapTo(existingLibraryIds) { it.id }
        val profile = if (source.kind == LibrarySourceKind.WEBDAV) {
            profiles.readAll().firstOrNull { it.librarySourceId == source.id }
                ?: librarySourceWebDavServerProfile(source)
        } else {
            profiles.readAll().firstOrNull { it.id == librarySourceServerProfile().id }
                ?: librarySourceServerProfile()
        }
        profiles.upsert(
            profile.copy(
                displayName = if (source.kind == LibrarySourceKind.LOCAL_FOLDER) profile.displayName else source.name,
                selectedLibraryId = if (source.kind == LibrarySourceKind.LOCAL_FOLDER) {
                    previousLocalSelection?.takeIf { it in validLibraryIds }
                } else {
                    null
                },
                lastUsedAtMillis = System.currentTimeMillis()
            ),
            makeActive = false
        )
        switchToServerProfile(profile.id)
    }

    fun cancelServerSetup(profileId: String) {
        if (serverProfileStore?.readAll()?.any { it.id == profileId } == true) {
            switchToServerProfile(profileId)
        }
    }

    fun editServerProfile(profileId: String) {
        val store = serverProfileStore ?: return
        val profile = store.readAll().firstOrNull { it.id == profileId } ?: return
        _screen.value = AppScreen.ServerSetup(
            serverUrl = profile.serverUrl,
            serverName = profile.displayName,
            providerId = profile.providerId,
            returnProfileId = store.activeId() ?: profile.id,
            editingProfileId = profile.id
        )
    }

    fun switchToServerProfile(profileId: String) {
        val profile = serverProfileStore?.readAll()?.firstOrNull { it.id == profileId } ?: return
        changeServer(profile.serverUrl, profile.providerId, profile.displayName, profile.id)
    }

    fun removeServerProfile(profileId: String) {
        val profile = serverProfileStore?.readAll()?.firstOrNull { it.id == profileId }
        if (profile?.providerId == com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV) {
            val sourceId = profile.librarySourceId
                ?: profile.id.removePrefix("webdav-source-").takeIf { it != profile.id }
            if (sourceId != null) {
                uiContext?.let { context ->
                    val sourceStore = LibrarySourceStore(context)
                    val rootsBeforeRemoval = sourceStore.readAll()
                    LibraryDefinitionStore(context).removeRoot(sourceId, rootsBeforeRemoval)
                    sourceStore.remove(sourceId)
                    LibrarySourceCredentialsStore(context).clear(sourceId)
                    serverProfileStore.reconcileLibrarySources(sourceStore.readAll())
                }
            }
        }
        savedLoginCredentialsStore?.clear(profileId)
        if (autoLoginAttemptedProfileId == profileId) autoLoginAttemptedProfileId = null
        serverProfileStore?.remove(profileId)
    }

    fun forgetSavedLoginCredentials() {
        savedLoginCredentialsStore?.clearAll()
        autoLoginAttemptedProfileId = null
    }

    fun setRememberLoginCredentials(remember: Boolean) {
        if (remember) return
        activeLoginProfileId()?.let { profileId -> savedLoginCredentialsStore?.clear(profileId) }
        autoLoginAttemptedProfileId = null
    }

    fun setAudioPlaybackOpener(opener: (suspend (ReaderState, Boolean) -> Boolean)?) {
        audioPlaybackOpener = opener
    }

    internal fun setAudioPlaybackReconfigurer(reconfigurer: (BookOrbitDataSource) -> Unit) {
        audioPlaybackReconfigurer = reconfigurer
    }

    internal fun setAudioPlaybackCloser(closer: suspend () -> Unit) {
        audioPlaybackCloser = closer
    }

    internal fun setEpubTtsPlaybackCloser(closer: suspend () -> Unit) {
        epubTtsPlaybackCloser = closer
    }

    private suspend fun closeAccountBoundPlayback() {
        runCatching { audioPlaybackCloser?.invoke() }
        EpubTtsModuleImpl.invalidateAccount()
        runCatching { epubTtsPlaybackCloser?.invoke() }
    }

    internal fun setSessionHistoryStore(store: AudiobookSessionHistoryStore) {
        sessionHistoryStore = store
    }

    fun setAudioSessionHistoryOpener(opener: ((BookSummary, Long) -> Unit)?) {
        audioSessionHistoryOpener = opener
    }

    fun openAudiobookSessionHistory(book: BookSummary, positionMs: Long) {
        audioSessionHistoryOpener?.invoke(book, positionMs)
    }

    fun checkForAppUpdate(forceShow: Boolean = false) {
        if (releaseCheckInFlight) return
        releaseCheckInFlight = true
        if (forceShow) _releaseCheckStatus.value = ReleaseCheckStatus.CHECKING
        scope.launch {
            try {
                val update = releaseChecker(BuildConfig.VERSION_NAME)
                val ignoredTag = readIgnoredReleaseTag()
                if (forceShow) {
                    _releaseUpdate.value = update
                    _releaseCheckStatus.value = if (update == null) {
                        ReleaseCheckStatus.UP_TO_DATE
                    } else {
                        ReleaseCheckStatus.UPDATE_AVAILABLE
                    }
                } else if (
                    update != null &&
                    update.tagName != dismissedReleaseTag &&
                    update.tagName != ignoredTag
                ) {
                    _releaseUpdate.value = update
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                if (forceShow) _releaseCheckStatus.value = ReleaseCheckStatus.ERROR
                // Release checks are optional and must not interrupt app startup.
            } finally {
                releaseCheckInFlight = false
            }
        }
    }

    fun dismissReleaseUpdate() {
        _releaseUpdate.value?.let { update -> dismissedReleaseTag = update.tagName }
        _releaseUpdate.value = null
    }

    fun ignoreReleaseUpdate() {
        _releaseUpdate.value?.let { update ->
            dismissedReleaseTag = update.tagName
            saveIgnoredReleaseTag(update.tagName)
        }
        _releaseUpdate.value = null
    }

    fun bootstrap() {
        checkForAppUpdate()
        scope.launch {
            _screen.value = AppScreen.Loading
            legacyLibrarySourceMigrationTarget()?.let { target ->
                switchToServerProfile(target.id)
                return@launch
            }
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl())
            if (serverUrl.isNullOrBlank()) {
                _screen.value = AppScreen.ServerSetup()
                return@launch
            }

            if (serverProfileStore?.active() == null) {
                serverProfileStore?.upsert(
                    ServerProfile(
                        id = serverProfileId(serverUrl),
                        serverUrl = serverUrl,
                        displayName = serverUrl,
                        lastUsedAtMillis = System.currentTimeMillis()
                    )
                )
            }

            // Provider sessions may keep credentials in runtime-only state. Restore the
            // active profile before validating the session so a process restart can use
            // the same offline fallback path as a warm process.
            val sessionModule = providerSessionModule()
            val restoredProfileSession =
                sessionModule?.restoreCurrentProfileSession() ?: true
            // Server loss-friendly mode: a synced account that was never signed out on purpose
            // keeps its offline library even when the provider has no session to restore.
            val canUseLocalAccountState = restoredProfileSession || lossFriendlyAvailable()
            if (!canUseLocalAccountState) {
                allowCachedLoginFallback = false
            }

            if (canUseLocalAccountState) {
                try {
                    loadLocalReadingActivity(serverUrl)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("ReadingActivity", "Unable to load reading activity", error)
                }
            }

            val localAudioState = if (canUseLocalAccountState) {
                restoreActiveReaderStateThroughSharedLifecycle(localOnly = true)
            } else {
                null
            }?.let { readerState ->
                if (readerState.book.mediaKind != MediaKind.AUDIO) {
                    _screen.value = AppScreen.Reader(readerState)
                    return@launch
                }
                readerState
            }

            val startupCache = if (canUseLocalAccountState && allowCachedLoginFallback) {
                cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState()
            } else {
                null
            }
            startupSessionCheckInFlight = startupCache != null
            if (startupCache != null) {
                showBrowser(
                    startupCache.copy(
                        isRefreshing = false,
                        isLoadingLibraries = false,
                        isLoadingBooks = false,
                        isCatalogSyncing = false,
                        isOfflineSnapshot = true,
                        message = null
                    )
                )
            } else {
                _screen.value = AppScreen.Startup(uiText(R.string.notif_connecting, "Connecting…"))
            }

            if (startupCache == null) {
                val loginProviderId = providerIdForLogin(
                    repository.getServerUrl().orEmpty(),
                    configuredServerProfiles()
                )
                val providerLabel = uiContext?.getString(
                    R.string.provider_server_label,
                    serverProviderDisplayName(loginProviderId)
                ) ?: providerServerLabel(loginProviderId)
                _screen.value = AppScreen.Startup(
                    uiText(
                        R.string.setup_connecting,
                        "Connecting to $providerLabel…",
                        providerLabel
                    )
                )
            }
            val sessionState = try {
                loginModule()?.getSessionState() ?: repository.getSessionState()
            } finally {
                startupSessionCheckInFlight = false
            }
            if (startupCache != null) {
                val currentBrowser = (_screen.value as? AppScreen.Browser)?.browserState
                    ?: return@launch
                if (currentBrowser.selectedLibraryId != startupCache.selectedLibraryId) {
                    // A user selection made while the session check was running owns
                    // the screen now; do not restart the old cached destination.
                    return@launch
                }
            }
            when (sessionState) {
                SessionState.Authenticated -> {
                    allowCachedLoginFallback = true
                    markAuthenticatedSession()
                    restoreActiveReaderStateThroughSharedLifecycle(localOnly = false)?.let { readerState ->
                        if (readerState.book.mediaKind != MediaKind.AUDIO) {
                            _screen.value = AppScreen.Reader(readerState)
                            return@launch
                        }
                        restoreAudioInBackground(readerState)
                    } ?: localAudioState?.let(::restoreAudioInBackground)
                    loadBrowser()
                }
                SessionState.Unauthenticated -> {
                    allowCachedLoginFallback = false
                    if (trySavedCredentialLogin(PostLoginDestination.Browser)) return@launch
                    if (routeSessionLossToOfflineLibrary(OfflineSessionNotice.SIGNED_OUT)) {
                        localAudioState?.let(::restoreAudioInBackground)
                        return@launch
                    }
                    showLogin(
                        message = uiText(
                            R.string.error_session_saved_expired,
                            "Your saved session is no longer authenticated. Sign in to continue."
                        ),
                        destination = PostLoginDestination.Browser
                    )
                }
                SessionState.Unavailable -> {
                    localAudioState?.let(::restoreAudioInBackground)
                    val cached = if (canUseLocalAccountState && allowCachedLoginFallback) {
                        cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState()
                    } else {
                        null
                    }
                    if (cached != null) {
                        // The session check could not reach the server.
                        lossFriendlyServerUnreachable = true
                        showBrowser(
                            cached.copy(
                                isOfflineSnapshot = true,
                                offlineSessionNotice = OfflineSessionNotice.SERVER_UNREACHABLE,
                                // The loss-friendly banner already explains the offline state.
                                message = if (lossFriendlyAvailable()) {
                                    null
                                } else {
                                    uiText(
                                        R.string.error_cached_snapshot_server_unavailable,
                                        "Showing the last cached library snapshot while the server is unavailable."
                                    )
                                }
                            )
                        )
                    } else if (
                        !routeSessionLossToOfflineLibrary(OfflineSessionNotice.SERVER_UNREACHABLE)
                    ) {
                        showLogin(
                            message = uiText(
                                R.string.error_server_unavailable_retry_login,
                                "The server is unavailable. Keep the login page open or retry when the connection recovers."
                            ),
                            destination = PostLoginDestination.Browser
                        )
                    }
                }
            }
        }
    }

    fun saveServer(
        serverUrl: String,
        serverName: String = "",
        providerId: String = PROVIDER_BOOKORBIT,
        targetProfileId: String? = null
    ) {
        scope.launch {
            val currentServerUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            if (currentServerUrl.isNotBlank()) {
                // A server is still configured (e.g. a switch that failed its reachability check):
                // go through the full switch so its session and state are cleared before another
                // server is used, instead of carrying its credentials over.
                changeServer(serverUrl, providerId, serverName, targetProfileId)
                return@launch
            }
            val targetRepository = repositoryResolver?.invoke(serverUrl, providerId, repository) ?: repository
            serverSetupFailure(serverUrl, targetRepository.checkServer(serverUrl), providerId, serverName)?.let { failure ->
                _screen.value = failure.copy(
                    returnProfileId = ( _screen.value as? AppScreen.ServerSetup)?.returnProfileId,
                    editingProfileId = targetProfileId
                )
                return@launch
            }
            repository = targetRepository
            targetRepository.setServerUrl(serverUrl)
            audioPlaybackReconfigurer?.invoke(repository)
            val existingProfile = targetProfileId?.let { id ->
                serverProfileStore?.readAll()?.firstOrNull { it.id == id }
            }
            val profileScopeUnchanged = existingProfile != null &&
                existingProfile.providerId == providerId &&
                (if (providerId == PROVIDER_OPDS) existingProfile.serverUrl == serverUrl
                else serverUrlsMatch(existingProfile.serverUrl, serverUrl))
            serverProfileStore?.upsert(
                ServerProfile(
                    id = existingProfile?.id ?: targetProfileId ?: newServerProfileId(),
                    serverUrl = serverUrl,
                    providerId = providerId,
                    displayName = serverName.trim().ifBlank { serverUrl },
                    selectedLibraryId = existingProfile?.selectedLibraryId.takeIf { profileScopeUnchanged },
                    lastUsedAtMillis = System.currentTimeMillis(),
                    localPersistenceScopeId = existingProfile?.localPersistenceScopeId.takeIf { profileScopeUnchanged },
                    librarySourceId = existingProfile?.librarySourceId.takeIf { profileScopeUnchanged }
                )
            )
            if (providerId == PROVIDER_OPDS) {
                continueOpdsConnection()
                return@launch
            }
            showLogin(
                message = uiText(
                    R.string.error_connect_complete_sign_in,
                    "Connect to the server and complete sign in."
                ),
                destination = PostLoginDestination.Browser
            )
        }
    }

    fun changeServer(
        serverUrl: String,
        providerId: String = PROVIDER_BOOKORBIT,
        serverName: String = "",
        targetProfileId: String? = null
    ) {
        scope.launch {
            awaitSavedCredentialLogin()
            autoLoginAttemptedProfileId = null
            val oldServerUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            val oldProviderId = serverProfileStore?.active()?.providerId ?: PROVIDER_BOOKORBIT
            if (oldServerUrl.isNotBlank() &&
                (if (providerId == PROVIDER_OPDS && oldProviderId == PROVIDER_OPDS) oldServerUrl == serverUrl
                else serverUrlsMatch(oldServerUrl, serverUrl)) &&
                oldProviderId == providerId &&
                (targetProfileId == null || serverProfileStore?.activeId() == targetProfileId)
            ) {
                if (targetProfileId != null) {
                    serverProfileStore?.readAll()?.firstOrNull { it.id == targetProfileId }?.let { profile ->
                        serverProfileStore.upsert(
                            profile.copy(
                                serverUrl = serverUrl,
                                displayName = serverName.trim().ifBlank { serverUrl },
                                lastUsedAtMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
                // Already on this server (e.g. tapping it on the login screen while offline):
                // reconnect with the usual offline fallback. Switching would clear its session,
                // caches and unsynced progress before the server is even reachable.
                bootstrap()
                return@launch
            }
            // Remove the old provider's browser composition immediately. Keeping the
            // old Browser screen mounted while the target is validated lets stale
            // catalog/local-book state remain visible during the switch.
            _screen.value = AppScreen.Startup(
                uiText(R.string.error_switching_server, "Switching server…")
            )
            // Validate the target before touching the current server's state: an unreachable
            // or mistyped server must leave the current session, caches and queues intact.
            val targetRepository = repositoryResolver?.invoke(serverUrl, providerId, repository) ?: repository
            val checkResult = targetRepository.checkServer(serverUrl)
            val setupFailure = serverSetupFailure(serverUrl, checkResult, providerId, serverName)
            // With no server configured, a saved profile that is merely unreachable (offline) is
            // still restored, so its downloads and offline library are usable without a network.
            // The provider must match too: another provider at the same address must not take over
            // that profile's session and cached state.
            val restoreOffline = setupFailure != null && oldServerUrl.isBlank() &&
                checkResult.isConnectivityFailure() &&
                serverProfileStore?.readAll()?.any {
                    (if (providerId == PROVIDER_OPDS) it.serverUrl == serverUrl else serverUrlsMatch(it.serverUrl, serverUrl)) &&
                        it.providerId == providerId
                } == true
            if (setupFailure != null && !restoreOffline) {
                _screen.value = setupFailure.copy(
                    returnProfileId = serverProfileStore?.activeId(),
                    editingProfileId = targetProfileId
                )
                return@launch
            }
            acceptAudioProgress = false
            // Give the current provider one last authenticated request before its
            // profile session is persisted. BookOrbit can renew an expired access
            // token from this request; saving first would preserve the stale token
            // while the user is using another provider.
            runCatching { repository.getSessionState() }
            providerSessionModule()?.saveCurrentProfileSession()
            _fullAudioPlayerBook.value = null
            closeAccountBoundPlayback()
            resetTransientState(clearBrowserState = true)
            allowCachedLoginFallback = false
            sessionHistoryStore?.clearServer(oldServerUrl)
            localReadingSessionHistoryStore?.clearServer(oldServerUrl)
            serverSelectionModule()?.clearServer() ?: repository.clearServer()
            repository = targetRepository
            targetRepository.setServerUrl(serverUrl)
            audioPlaybackReconfigurer?.invoke(repository)
            val existingTargetProfile = targetProfileId?.let { id ->
                serverProfileStore?.readAll()?.firstOrNull { it.id == id }
            }
            val profileScopeUnchanged = existingTargetProfile != null &&
                existingTargetProfile.providerId == providerId &&
                (if (providerId == PROVIDER_OPDS) existingTargetProfile.serverUrl == serverUrl
                else serverUrlsMatch(existingTargetProfile.serverUrl, serverUrl))
            serverProfileStore?.upsert(
                ServerProfile(
                    id = existingTargetProfile?.id ?: targetProfileId ?: newServerProfileId(),
                    serverUrl = serverUrl,
                    providerId = providerId,
                    displayName = serverName.trim().ifBlank { serverUrl },
                    selectedLibraryId = existingTargetProfile?.selectedLibraryId.takeIf { profileScopeUnchanged },
                    lastUsedAtMillis = System.currentTimeMillis(),
                    localPersistenceScopeId = existingTargetProfile?.localPersistenceScopeId.takeIf { profileScopeUnchanged },
                    librarySourceId = existingTargetProfile?.librarySourceId.takeIf { profileScopeUnchanged }
                )
            )
            if (restoreOffline) {
                // Startup restores the profile session and falls back to offline content; this is
                // the user's own saved profile, so its offline library may be shown.
                allowCachedLoginFallback = true
                // The account transition is complete; offline startup never reaches loadBrowser(),
                // which is otherwise what re-enables progress reporting.
                acceptAudioProgress = true
                bootstrap()
                return@launch
            }
            val restoredProfileSession = providerSessionModule()?.restoreCurrentProfileSession() == true
            val restoredSessionState = if (restoredProfileSession) {
                repository.getSessionState()
            } else {
                SessionState.Unauthenticated
            }
            if (providerId == PROVIDER_OPDS) {
                continueOpdsConnection()
                return@launch
            }
            when (restoredSessionState) {
                SessionState.Authenticated -> {
                    allowCachedLoginFallback = true
                    resumeAfterLogin()
                }
                SessionState.Unauthenticated -> {
                    if (restoredProfileSession) loginModule()?.clearSession() ?: repository.clearSession()
                    if (trySavedCredentialLogin(PostLoginDestination.Browser)) return@launch
                    showLogin(
                        message = uiText(
                            R.string.error_server_changed_sign_in,
                            "Server changed. Sign in to access your libraries."
                        ),
                        destination = PostLoginDestination.Browser
                    )
                }
                SessionState.Unavailable -> showLogin(
                    message = uiText(
                            R.string.error_server_changed_sign_in,
                            "Server changed. Sign in to access your libraries."
                        ),
                    destination = PostLoginDestination.Browser
                )
            }
        }
    }

    fun clearServer() {
        scope.launch {
            awaitSavedCredentialLogin()
            acceptAudioProgress = false
            oidcJob?.cancel()
            oidcJob = null
            val oldServerUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            _fullAudioPlayerBook.value = null
            closeAccountBoundPlayback()
            resetTransientState(clearBrowserState = true)
            if (oldServerUrl.isNotBlank() && serverProfileStore?.readAll()?.none {
                    serverUrlsMatch(it.serverUrl, oldServerUrl)
                } == true
            ) {
                serverProfileStore?.upsert(
                    ServerProfile(
                        id = serverProfileId(oldServerUrl),
                        serverUrl = oldServerUrl,
                        providerId = serverProfileStore.active()?.providerId ?: PROVIDER_BOOKORBIT,
                        displayName = oldServerUrl,
                        lastUsedAtMillis = System.currentTimeMillis()
                    ),
                    makeActive = true
                )
            }
            val returnProfileId = serverProfileStore?.readAll()
                ?.firstOrNull { serverUrlsMatch(it.serverUrl, oldServerUrl) }
                ?.id
            sessionHistoryStore?.clearServer(oldServerUrl)
            localReadingSessionHistoryStore?.clearServer(oldServerUrl)
            serverSelectionModule()?.clearServer() ?: repository.clearServer()
            _screen.value = AppScreen.ServerSetup(returnProfileId = returnProfileId)
        }
    }

    fun refreshLoginState() {
        scope.launch {
            if (loginRefreshInFlight || _screen.value !is AppScreen.Login) {
                return@launch
            }
            loginRefreshInFlight = true
            try {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl())
            if (serverUrl.isNullOrBlank()) {
                _screen.value = AppScreen.ServerSetup()
                return@launch
            }
            when (loginModule()?.getSessionState() ?: repository.getSessionState()) {
                SessionState.Authenticated -> {
                    allowCachedLoginFallback = true
                    resumeAfterLogin()
                }
                SessionState.Unauthenticated -> {
                    val cached = if (allowCachedLoginFallback) {
                        cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState()
                    } else {
                        null
                    }
                    if (cached != null) {
                        showBrowser(
                            cached.copy(
                                isOfflineSnapshot = true,
                                message = uiText(
                                    R.string.error_cached_snapshot_waiting_session,
                                    "Showing the last cached library snapshot while waiting for an authenticated session."
                                )
                            )
                        )
                    } else {
                        showLogin(
                            message = uiText(
                                R.string.error_waiting_authenticated_session,
                                "Waiting for an authenticated session."
                            ),
                            destination = pendingPostLoginDestination ?: PostLoginDestination.Browser
                        )
                    }
                }
                SessionState.Unavailable -> {
                    val cached = if (allowCachedLoginFallback) {
                        cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState()
                    } else {
                        null
                    }
                    if (cached != null) {
                        showBrowser(
                            cached.copy(
                                isOfflineSnapshot = true,
                                message = uiText(
                                    R.string.error_cached_snapshot_server_unavailable,
                                    "Showing the last cached library snapshot while the server is unavailable."
                                )
                            )
                        )
                    } else {
                        showLogin(
                            message = uiText(
                                R.string.error_waiting_connection_recover,
                                "Waiting for the server connection to recover."
                            ),
                            destination = pendingPostLoginDestination ?: PostLoginDestination.Browser
                        )
                    }
                }
            }
            } finally {
                loginRefreshInFlight = false
            }
        }
    }

    private fun activeLoginProfileId(): String? =
        activeProfileIdProvider?.invoke() ?: serverProfileStore?.active()?.id

    private fun currentSavedLoginCredentials(): SavedLoginCredentials? =
        activeLoginProfileId()?.let { profileId -> savedLoginCredentialsStore?.read(profileId) }

    private fun updateSavedLoginCredentials(
        username: String,
        password: String,
        rememberPassword: Boolean
    ) {
        val profileId = activeLoginProfileId() ?: return
        if (!rememberPassword) {
            savedLoginCredentialsStore?.clear(profileId)
            return
        }
        if (username.isBlank() || password.isBlank()) return
        runCatching {
            val written = savedLoginCredentialsStore?.write(
                profileId,
                SavedLoginCredentials(username = username.trim(), password = password)
            )
            if (written == false) {
                Log.w("AppCoordinator", "Saved login credentials were not persisted")
            }
        }.onFailure { error ->
            Log.w("AppCoordinator", "Unable to save login credentials", error)
        }
    }

    /**
     * Attempts a saved-credential sign-in once per profile. The helper returns false only when
     * there is no saved credential to try; once an attempt is made it always handles the result
     * (successful resume or a prefilled login screen).
     */
    private suspend fun trySavedCredentialLogin(destination: PostLoginDestination): Boolean {
        val profileId = activeLoginProfileId() ?: return false
        val store = savedLoginCredentialsStore ?: return false
        if (autoLoginAttemptedProfileId == profileId) return false
        val credentials = store.read(profileId) ?: return false
        autoLoginAttemptedProfileId = profileId
        return savedCredentialLoginLock.withLock {
            savedCredentialLogin(profileId, store, credentials, destination)
        }
    }

    /**
     * Held while a saved-credential sign-in runs. Server loss-friendly mode keeps the offline
     * library on screen meanwhile, so the user can sign out or leave the server; those wait for
     * it, or a late answer would sign the account back in or land on the next server.
     */
    private val savedCredentialLoginLock = Mutex()

    private suspend fun awaitSavedCredentialLogin() {
        savedCredentialLoginLock.withLock { }
    }

    private suspend fun savedCredentialLogin(
        profileId: String,
        store: SavedLoginCredentialsRepository,
        credentials: SavedLoginCredentials,
        destination: PostLoginDestination
    ): Boolean {
        pendingPostLoginDestination = destination
        rememberAccountBeforeSignIn()
        // Server loss-friendly mode: an automatic sign-in attempt must never wipe a synced
        // account's session, queues or offline library, whatever the failure.
        val protectSyncedAccount = lossFriendlyAvailable()
        // Keep the offline library on screen while the background attempt runs.
        val keepCurrentScreen = protectSyncedAccount && _screen.value is AppScreen.Browser
        if (!keepCurrentScreen) {
            _screen.value = AppScreen.Startup(
                uiText(R.string.login_using_saved_credentials, "Signing in with saved credentials...")
            )
        }
        return try {
            loginModule()?.login(credentials.username, credentials.password)
                ?: repository.login(
                    username = credentials.username,
                    password = credentials.password
                )
            providerSessionModule()?.saveCurrentProfileSession()
            val confirmedState = loginModule()?.getSessionState() ?: repository.getSessionState()
            if (confirmedState == SessionState.Authenticated) {
                allowCachedLoginFallback = true
                resumeAfterLogin()
            } else if (protectSyncedAccount) {
                val rejected = confirmedState == SessionState.Unauthenticated
                if (rejected) store.clear(profileId) else autoLoginAttemptedProfileId = null
                val routed = routeSessionLossToOfflineLibrary(
                    notice = if (rejected) {
                        OfflineSessionNotice.SIGNED_OUT
                    } else {
                        OfflineSessionNotice.SERVER_UNREACHABLE
                    },
                    message = if (rejected) {
                        uiText(
                            R.string.error_offline_session_saved_password_rejected,
                            "The saved password was rejected. Showing your offline library. Sign in again to reconnect."
                        )
                    } else {
                        null
                    },
                    destination = destination
                )
                if (!routed) {
                    showLogin(
                        // Only a rejected session means the password was rejected; otherwise
                        // the server did not confirm the sign-in.
                        message = if (rejected) {
                            uiText(
                                R.string.login_saved_credentials_failed,
                                "The saved password was rejected. Enter it again."
                            )
                        } else {
                            uiText(
                                R.string.error_login_not_confirmed,
                                "The server did not confirm the new sign-in. Check the server and try again."
                            )
                        },
                        destination = destination,
                        savedUsernameOverride = credentials.username,
                        savedPasswordOverride = if (rejected) "" else null
                    )
                }
            } else {
                store.clear(profileId)
                loginModule()?.clearSession() ?: repository.clearSession()
                showLogin(
                    message = uiText(
                        R.string.login_saved_credentials_failed,
                        "The saved password was rejected. Enter it again."
                    ),
                    destination = destination,
                    savedUsernameOverride = credentials.username,
                    savedPasswordOverride = ""
                )
            }
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: InvalidCredentialsException) {
            store.clear(profileId)
            if (protectSyncedAccount) {
                val routed = routeSessionLossToOfflineLibrary(
                    notice = OfflineSessionNotice.SIGNED_OUT,
                    message = uiText(
                        R.string.error_offline_session_saved_password_rejected,
                        "The saved password was rejected. Showing your offline library. Sign in again to reconnect."
                    ),
                    destination = destination
                )
                if (routed) return true
            } else {
                runCatching { loginModule()?.clearSession() ?: repository.clearSession() }
            }
            showLogin(
                message = uiText(
                    R.string.login_saved_credentials_failed,
                    "The saved password was rejected. Enter it again."
                ),
                destination = destination,
                savedUsernameOverride = credentials.username
            )
            true
        } catch (error: Throwable) {
            if (protectSyncedAccount) {
                // Network or server trouble is not a password rejection, so the saved password
                // stays and a later Sign in or retry may try it again. The previous session was
                // already rejected, so the user is signed out.
                autoLoginAttemptedProfileId = null
                if (routeSessionLossToOfflineLibrary(OfflineSessionNotice.SIGNED_OUT, destination = destination)) {
                    return true
                }
            } else {
                runCatching { loginModule()?.clearSession() ?: repository.clearSession() }
            }
            showLogin(
                message = userMessage(
                    error,
                    uiText(R.string.error_unable_sign_in, "Unable to sign in.")
                ),
                destination = destination
            )
            true
        }
    }

    fun submitLogin(username: String, password: String) {
        submitLoginInternal(username, password, rememberPassword = null)
    }

    fun submitLogin(username: String, password: String, rememberPassword: Boolean) {
        submitLoginInternal(username, password, rememberPassword)
    }

    private fun submitLoginInternal(
        username: String,
        password: String,
        rememberPassword: Boolean?
    ) {
        scope.launch {
            val current = _screen.value as? AppScreen.Login ?: return@launch
            if (loginSubmitInFlight) {
                return@launch
            }
            loginSubmitInFlight = true
            _screen.value = current.copy(isSubmitting = true, message = null)
            try {
                loginModule()?.login(username, password) ?: repository.login(username = username, password = password)
                providerSessionModule()?.saveCurrentProfileSession()
                when (loginModule()?.getSessionState() ?: repository.getSessionState()) {
                    SessionState.Authenticated -> {
                        rememberPassword?.let { remember ->
                            updateSavedLoginCredentials(username, password, remember)
                        }
                        autoLoginAttemptedProfileId = null
                        allowCachedLoginFallback = true
                        resumeAfterLogin()
                    }
                    SessionState.Unauthenticated,
                    SessionState.Unavailable -> throw LoginVerificationException()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                showLogin(
                    message = userMessage(
                        error,
                        uiText(R.string.error_unable_sign_in, "Unable to sign in.")
                    ),
                    destination = pendingPostLoginDestination ?: PostLoginDestination.Browser
                )
            } finally {
                loginSubmitInFlight = false
            }
        }
    }

    fun openOidcSignIn() {
        val current = _screen.value as? AppScreen.Login ?: return
        if (current.oidcSignIn != null || current.isSubmitting) return
        oidcJob?.cancel()
        _screen.value = current.copy(
            serverSignIn = null,
            oidcSignIn = OidcSignInState(isLoading = true)
        )
        oidcJob = scope.launch {
            try {
                val providers = bookOrbitOidcModule()?.loadProviders()
                    ?: throw UserFacingException(
                        uiText(R.string.error_sso_unavailable, "SSO is not available for this provider.")
                    )
                updateOidcState { it.copy(providers = providers, isLoading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateOidcState {
                    it.copy(isLoading = false, error = userMessage(
                        error,
                        uiText(R.string.error_unable_load_sso_providers, "Unable to load SSO providers.")
                    ))
                }
            }
        }
    }

    fun retryOidcSignIn() {
        closeOidcSignIn()
        openOidcSignIn()
    }

    fun closeOidcSignIn() {
        oidcJob?.cancel()
        oidcJob = null
        val current = _screen.value as? AppScreen.Login ?: return
        _screen.value = current.copy(oidcSignIn = null)
    }

    fun selectOidcProvider(provider: BookOrbitOidcProvider) {
        val current = _screen.value as? AppScreen.Login ?: return
        val state = current.oidcSignIn ?: return
        if (state.isLoading || state.isExchanging) return
        oidcJob?.cancel()
        _screen.value = current.copy(
            oidcSignIn = state.copy(isLoading = true, error = null, transaction = null)
        )
        oidcJob = scope.launch {
            try {
                val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
                val module = bookOrbitOidcModule()
                    ?: throw UserFacingException(
                        uiText(R.string.error_sso_unavailable, "SSO is not available for this provider.")
                    )
                val transaction = module.createTransaction(
                    provider = provider,
                    serverUrl = serverUrl,
                    profileId = activeProfileIdProvider?.invoke()
                ) ?: throw BookOrbitOidcException(
                    uiText(
                        R.string.error_sso_missing_authorization_endpoint,
                        "The SSO server did not provide an authorization endpoint."
                    )
                )
                updateOidcState { it.copy(isLoading = false, transaction = transaction) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateOidcState {
                    it.copy(
                        isLoading = false,
                        transaction = null,
                        error = userMessage(
                            error,
                            uiText(R.string.error_unable_start_sso, "Unable to start SSO sign-in.")
                        )
                    )
                }
            }
        }
    }

    fun handleOidcCallback(callbackUrl: String) {
        val current = _screen.value as? AppScreen.Login ?: return
        val state = current.oidcSignIn ?: return
        val transaction = state.transaction ?: return
        if (state.isExchanging) return
        oidcJob?.cancel()
        _screen.value = current.copy(
            oidcSignIn = state.copy(transaction = null, isExchanging = true, error = null)
        )
        oidcJob = scope.launch {
            try {
                val callback = BookOrbitOidc.parseAndValidateCallback(
                    callbackUrl = callbackUrl,
                    expectedRedirectUri = transaction.redirectUri,
                    expectedState = transaction.state
                ).getOrThrow()
                bookOrbitOidcModule()?.exchangeCallback(transaction, callback)
                    ?: throw UserFacingException(
                        uiText(R.string.error_sso_unavailable, "SSO is not available for this provider.")
                    )
                providerSessionModule()?.saveCurrentProfileSession()
                when (loginModule()?.getSessionState() ?: repository.getSessionState()) {
                    SessionState.Authenticated -> {
                        allowCachedLoginFallback = true
                        resumeAfterLogin()
                    }
                    SessionState.Unauthenticated,
                    SessionState.Unavailable -> throw LoginVerificationException()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateOidcState {
                    it.copy(isExchanging = false, error = userMessage(
                            error,
                            uiText(R.string.error_unable_complete_sso, "Unable to complete SSO sign-in.")
                        ))
                }
            }
        }
    }

    private fun updateOidcState(transform: (OidcSignInState) -> OidcSignInState) {
        val current = _screen.value as? AppScreen.Login ?: return
        val state = current.oidcSignIn ?: return
        _screen.value = current.copy(oidcSignIn = transform(state))
    }

    fun onBrowserSessionAction() {
        scope.launch {
            val current = lastBrowserState
            if (current?.isOfflineSnapshot == true) {
                allowCachedLoginFallback = false
                showLogin(
                    message = uiText(
                    R.string.error_sign_in_again_refresh,
                    "Sign in again to refresh libraries or open online content."
                ),
                    destination = PostLoginDestination.Browser
                )
                return@launch
            }
            signOut()
        }
    }

    fun beginSignIn() {
        scope.launch {
            allowCachedLoginFallback = false
            // Server loss-friendly mode: signing in finishes what the lost session interrupted,
            // such as opening or downloading a book.
            val destination = pendingPostLoginDestination.takeIf { lossFriendlySignedOut && lossFriendlyAvailable() }
                ?: PostLoginDestination.Browser
            showLogin(
                message = uiText(
                    R.string.error_sign_in_refresh_libraries,
                    "Sign in to refresh your libraries and online content."
                ),
                destination = destination
            )
        }
    }

    fun signOut() {
        scope.launch {
            awaitSavedCredentialLogin()
            acceptAudioProgress = false
            oidcJob?.cancel()
            oidcJob = null
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            _fullAudioPlayerBook.value = null
            closeAccountBoundPlayback()
            sessionHistoryStore?.clearServer(serverUrl)
            localReadingSessionHistoryStore?.clearServer(serverUrl)
            resetTransientState(clearBrowserState = true)
            allowCachedLoginFallback = false
            loginModule()?.clearSession() ?: repository.clearSession()
            activeLoginProfileId()?.let { profileId -> savedLoginCredentialsStore?.clear(profileId) }
            autoLoginAttemptedProfileId = null
            showLogin(
                message = uiText(
                    R.string.error_signed_out,
                    "Signed out. Sign in to access your libraries."
                ),
                destination = PostLoginDestination.Browser
            )
        }
    }

    fun openServerSignIn() {
        scope.launch {
            val current = _screen.value as? AppScreen.Login ?: return@launch
            oidcJob?.cancel()
            oidcJob = null
            // In server loss-friendly mode the synced account binding and its offline library
            // stay until a sign-in succeeds; the server already rejected the old session.
            // beginInteractiveSignIn() still drops the old credentials, so they cannot ride
            // along with the new web session.
            if (serverHostedSignInAvailable() && !lossFriendlyAvailable()) {
                loginModule()?.clearSession()
            }
            runCatching { repository.beginInteractiveSignIn() }
            _screen.value = current.copy(serverSignIn = ServerSignInState())
            startServerSignInWatcher()
        }
    }

    fun closeServerSignIn() {
        scope.launch {
            val current = _screen.value as? AppScreen.Login ?: return@launch
            serverSignInVerificationJob?.cancel()
            serverSignInVerificationJob = null
            runCatching { repository.cancelInteractiveSignIn() }
            _screen.value = current.copy(serverSignIn = null)
        }
    }

    fun retryServerSignIn() {
        scope.launch {
            val current = _screen.value as? AppScreen.Login ?: return@launch
            if (current.serverSignIn == null) {
                return@launch
            }
            serverSignInVerificationJob?.cancel()
            serverSignInVerificationJob = null
            _screen.value = current.copy(serverSignIn = ServerSignInState())
            startServerSignInWatcher()
        }
    }

    fun verifyServerSignIn() {
        startServerSignInWatcher()
    }

    private fun startServerSignInWatcher() {
        val current = _screen.value as? AppScreen.Login ?: return
        if (current.serverSignIn == null || serverSignInVerificationJob?.isActive == true) {
            return
        }
        val watcher = scope.launch(start = CoroutineStart.LAZY) {
            try {
                while (true) {
                    val latest = _screen.value as? AppScreen.Login ?: break
                    if (latest.serverSignIn == null) {
                        break
                    }
                    if ((loginModule()?.getSessionState() ?: repository.getSessionState()) == SessionState.Authenticated) {
                        runCatching { repository.completeInteractiveSignIn() }
                        allowCachedLoginFallback = true
                        resumeAfterLogin()
                        break
                    }
                    delay(SERVER_SIGN_IN_POLL_DELAY_MS)
                }
            } finally {
                if (serverSignInVerificationJob === kotlinx.coroutines.currentCoroutineContext()[Job]) {
                    serverSignInVerificationJob = null
                }
            }
        }
        serverSignInVerificationJob = watcher
        watcher.start()
    }

    fun loadBrowser() {
        loadBrowser(userInitiated = false)
    }

    fun refreshBrowser() {
        val nested = (_screen.value as? AppScreen.Browser)?.browserState
        val nestedTarget = nested?.catalogNavigationStack?.lastOrNull()
        if (nested != null && nested.activeCatalogTargetId != null && nestedTarget != null) {
            if (manualBrowserRefreshInFlight) return
            manualBrowserRefreshInFlight = true
            loadCatalogFeed(nested.copy(isRefreshing = true), nestedTarget.targetId, nestedTarget.title, nested.catalogNavigationStack)
            catalogLoadJob?.invokeOnCompletion { manualBrowserRefreshInFlight = false }
            return
        }
        if (nested?.catalogRootTargetId != null) {
            if (manualBrowserRefreshInFlight) return
            manualBrowserRefreshInFlight = true
            loadCatalogFeed(nested.copy(isRefreshing = true), nested.catalogRootTargetId, "Root", emptyList())
            catalogLoadJob?.invokeOnCompletion { manualBrowserRefreshInFlight = false }
            return
        }
        if (manualBrowserRefreshInFlight) return
        manualBrowserRefreshInFlight = true
        loadBrowser(userInitiated = true)
    }

    private fun loadBrowser(userInitiated: Boolean) {
        catalogLoadJob?.cancel()
        catalogLoadJob = scope.launch {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            acceptAudioProgress = true
            showStartup(uiText(R.string.error_loading_libraries, "Loading libraries…"))
            restoredInterruptedDownloads = runCatching {
                repository.loadInterruptedDownloads().associateBy { it.fileId }
            }.getOrDefault(emptyMap())
            val reconciledDownloads = runCatching {
                downloadScheduler.reconcile(
                    scope = scope,
                    serverUrl = serverUrl,
                    bookForFileId = { fileId -> findKnownBook(fileId) },
                    onProgress = { fileId, progress -> updateDownloadProgress(fileId, progress) },
                    onOutcome = { fileId, outcome -> handleDownloadOutcome(fileId, findKnownBook(fileId), outcome) }
                )
            }.getOrDefault(emptyMap())
            reconciledActiveDownloadsByFileId = reconciledDownloads.mapValues { (fileId, book) ->
                if (!book.filename.isNullOrBlank()) {
                    book
                } else {
                    val detail = runCatching { bookDetailModule()?.loadBookDetail(book) ?: repository.loadBookDetail(book) }.getOrNull()
                    book.copy(filename = recoveredDownloadFilename(book, fileId, detail))
                }
            }
            var previous = lastBrowserState
            val providerHomeModule = homeShelfModule()
            val suppressCachedHomeFallback = providerHomeModule?.deferInitialCatalogLoad == true
            if (previous == null) {
                (cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState())?.let { cached ->
                    previous = cached
                }
            }
            previous?.let { previousState ->
                showBrowser(
                    previousState.copy(
                        isRefreshing = userInitiated,
                        isLoadingLibraries = true,
                        isLoadingBooks = true,
                        homeShelves = if (suppressCachedHomeFallback) {
                            HomeShelfData(
                                isServerProvided = true,
                                hiddenSections = setOf(
                                    HomeSection.WANT_TO_READ,
                                    HomeSection.RECENTLY_ADDED_BOOKS,
                                    HomeSection.RECENTLY_RELEASED_BOOKS,
                                    HomeSection.RECENTLY_READ
                                ),
                                deferInitialCatalogLoad = true
                            )
                        } else {
                            previousState.homeShelves
                        },
                        isOfflineSnapshot = false,
                        message = null
                    )
                )
            }
            runCatching {
                // Server loss-friendly mode: while the offline library stands in for a lost
                // session or an unreachable server, a library response proves nothing (Komga
                // answers library requests from its cache after a 401 or a network error), so
                // the server is asked about the session first.
                val sessionChecked =
                    lossFriendlyAvailable() && (lossFriendlySignedOut || lossFriendlyServerUnreachable)
                if (sessionChecked) {
                    when (sessionStateOrUnavailable()) {
                        // A web sign-in can finish without resumeAfterLogin(); compare accounts here
                        // too. The previous account's library must not stand in if this load fails.
                        SessionState.Authenticated -> if (discardPreviousAccountStateIfChanged()) previous = null
                        SessionState.Unauthenticated -> throw AuthenticationRequiredException()
                        SessionState.Unavailable -> throw SessionCheckUnreachableException()
                    }
                }
                loadLocalReadingActivity(serverUrl)
                val libraries = libraryModule()?.loadLibraries() ?: repository.loadLibraries()
                // Only a session the server confirmed resumes work that paused for sign-in.
                markAuthenticatedSession(resumePausedWork = sessionChecked)
                val selectedLibrary = resolveSelectedLibraryId(
                    preferredId = serverSelectionModule()?.getSelectedLibraryId() ?: repository.getSelectedLibraryId(),
                    libraries = libraries
                )

                // Flush queued reader progress before loading the first page. This makes
                // the first Home render reflect progress that was created in an earlier
                // session instead of showing Continue reading only after a second open.
                showStartup(uiText(R.string.error_syncing_reading_progress, "Syncing reading progress…"))
                val progressBeforeSync = latestProgressByTarget.toMap()
                val queuedBeforeSync = queuedProgressByTarget.toMap()
                val progressSyncResult = runCatching {
                    readingProgressModule()?.syncPendingProgress() ?: repository.syncPendingProgress()
                }.getOrElse { error ->
                    if (isCapabilityUnavailableError(error)) {
                        SyncAttemptResult.TransientFailure
                    } else {
                        throw error
                    }
                }
                val pendingProgressCount = runCatching {
                    readingProgressModule()?.pendingProgressCount() ?: repository.pendingProgressCount()
                }.getOrElse { error ->
                    if (isCapabilityUnavailableError(error)) 0 else throw error
                }
                if (selectedLibrary == null) {
                    val catalog = bookCatalogModule()
                    val rootTargetId = catalog?.catalogRootTargetId
                    if (catalog != null && rootTargetId != null) {
                        val rootPage = catalog.loadBooksPage(rootTargetId, 0)
                        showBrowser(
                            catalogBrowserState(
                                serverUrl = serverUrl,
                                libraries = libraries,
                                libraryId = rootTargetId,
                                page = rootPage,
                                homeBooks = emptyList(),
                                pendingProgressCount = pendingProgressCount,
                                isRefreshing = false,
                                isCatalogSyncing = false
                            ).copy(selectedLibraryId = null)
                        )
                    } else {
                        showBrowser(
                            BrowserState(
                                serverUrl = serverUrl,
                                libraries = libraries,
                                selectedLibraryId = null,
                                books = emptyList(),
                                isRefreshing = false,
                                isLoadingLibraries = false,
                                isLoadingBooks = false,
                                localFilePathOverrides = lastBrowserState?.localFilePathOverrides.orEmpty(),
                                debugPendingProgressCount = pendingProgressCount,
                                isOfflineSnapshot = false
                            )
                        )
                    }
                    return@runCatching
                }

                serverSelectionModule()?.setSelectedLibraryId(selectedLibrary) ?: repository.setSelectedLibraryId(selectedLibrary)
                val homeShelves = runCatching {
                    providerHomeModule?.loadHomeShelves()
                }.getOrElse {
                    HomeShelfData(deferInitialCatalogLoad = providerHomeModule?.deferInitialCatalogLoad == true)
                } ?: HomeShelfData()
                // Dashboard settings are optional. Load them concurrently so a failed
                // preference request cannot hold up the first library render.
                val homeShelfPreferencesRequest = async {
                    runCatching {
                        providerHomeModule?.loadHomeShelfPreferences()
                    }.getOrNull() ?: HomeShelfPreferences()
                }
                val cachedHomeBooks = providerHomeModule?.loadCachedHomeBooks() ?: repository.loadCachedHomeBooks()
                var homeBooks = cachedHomeBooks.onlyFrom(libraries)
                val cachedCatalog = repository.loadCachedLibraryCatalog(selectedLibrary)
                val deferInitialCatalogLoad = homeShelves.deferInitialCatalogLoad
                if (!deferInitialCatalogLoad) {
                    showStartup(uiText(R.string.error_loading_your_library, "Loading your library…"))
                }
                val firstPage = if (deferInitialCatalogLoad) {
                    cachedCatalog ?: LibraryBooksPage(page = 0, size = 0, total = null, isComplete = false)
                } else {
                    cachedCatalog ?: (bookCatalogModule()?.loadBooksPage(selectedLibrary, 0) ?: repository.loadBooksPage(selectedLibrary, 0))
                }

                homeBooks = homeBooks.replaceLibrary(selectedLibrary, firstPage.items)
                showBrowser(
                    catalogBrowserState(
                        serverUrl = serverUrl,
                        libraries = libraries,
                        libraryId = selectedLibrary,
                        page = firstPage,
                        homeBooks = homeBooks,
                        homeShelves = homeShelves,
                        pendingProgressCount = pendingProgressCount,
                        isRefreshing = userInitiated && !deferInitialCatalogLoad,
                        isCatalogSyncing = !deferInitialCatalogLoad
                    )
                )

                val homeShelfPreferences = homeShelfPreferencesRequest.await()
                lastBrowserState
                    ?.takeIf { it.serverUrl == serverUrl && it.selectedLibraryId == selectedLibrary }
                    ?.takeIf { it.homeShelfPreferences != homeShelfPreferences }
                    ?.let { current ->
                        showBrowser(current.copy(homeShelfPreferences = homeShelfPreferences))
                    }

                if (deferInitialCatalogLoad) {
                    return@runCatching
                }
                val refreshedCatalog = bookCatalogModule()?.refreshLibraryCatalog(
                    libraryId = selectedLibrary,
                    firstPage = firstPage.takeUnless { it.isComplete }
                ) ?: repository.refreshLibraryCatalog(
                    libraryId = selectedLibrary,
                    firstPage = firstPage.takeUnless { it.isComplete }
                )
                if (progressSyncResult == SyncAttemptResult.Success && pendingProgressCount == 0) {
                    // Once the server has accepted every current-server update and the
                    // complete fresh catalog has loaded, its progress is authoritative.
                    progressBeforeSync.forEach { (key, progress) ->
                        if (latestProgressByTarget[key] == progress) latestProgressByTarget.remove(key)
                    }
                    queuedBeforeSync.forEach { (key, progress) ->
                        if (queuedProgressByTarget[key] == progress) queuedProgressByTarget.remove(key)
                    }
                }
                if (progressSyncResult == SyncAttemptResult.Success && pendingProgressCount == 0) {
                    reconcileServerReadingActivity(serverUrl, refreshedCatalog.items)
                }
                homeBooks = homeBooks.replaceLibrary(selectedLibrary, refreshedCatalog.items)
                rememberReadingShelfOrder(serverUrl, mergeKnownProgress(homeBooks, null))
                val remainingLibraries = libraries.filterNot { it.id == selectedLibrary }
                showBrowser(
                    catalogBrowserState(
                        serverUrl = serverUrl,
                        libraries = libraries,
                        libraryId = selectedLibrary,
                        page = refreshedCatalog,
                        homeBooks = homeBooks,
                        homeShelves = homeShelves,
                        homeShelfPreferences = homeShelfPreferences,
                        pendingProgressCount = pendingProgressCount,
                        isRefreshing = userInitiated && libraries.size > 1,
                        isCatalogSyncing = remainingLibraries.isNotEmpty()
                    )
                )
                val failedLibraries = mutableListOf<String>()
                remainingLibraries.chunked(HOME_LIBRARY_REFRESH_CONCURRENCY).forEach { batch ->
                    val outcomes = coroutineScope {
                        batch.map { library ->
                            async {
                                try {
                                    library to (bookCatalogModule()?.refreshLibraryCatalog(library.id)
                                        ?: repository.refreshLibraryCatalog(library.id))
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: AuthenticationRequiredException) {
                                    throw error
                                } catch (_: Throwable) {
                                    library to null
                                }
                            }
                        }.awaitAll()
                    }
                    outcomes.forEach { (library, refreshed) ->
                        if (refreshed == null) {
                            failedLibraries += library.name
                        } else {
                            if (progressSyncResult == SyncAttemptResult.Success && pendingProgressCount == 0) {
                                reconcileServerReadingActivity(serverUrl, refreshed.items)
                            }
                            homeBooks = homeBooks.replaceLibrary(library.id, refreshed.items)
                            rememberReadingShelfOrder(serverUrl, mergeKnownProgress(homeBooks, null))
                            lastBrowserState?.let { current ->
                                showBrowser(
                                    current.copy(
                                        homeBooks = mergeKnownProgress(homeBooks, null)
                                    )
                                )
                            }
                        }
                    }
                }
                val current = lastBrowserState
                if (current != null) {
                    showBrowser(
                        current.copy(
                            isRefreshing = false,
                            isCatalogSyncing = false,
                            message = failedLibraries.takeIf { it.isNotEmpty() }?.let { failed ->
                                uiText(
                                    R.string.error_home_cached_results,
                                    "Home is showing cached results for ${failed.joinToString()}.",
                                    failed.joinToString()
                                )
                            }
                        )
                    )
                }
            }.onFailure { error ->

                // A sign-out, a server change or a newer load cancelled this one and owns the
                // screen now; a cached snapshot must not be drawn over it.
                if (error is CancellationException) return@onFailure
                if (error is AuthenticationRequiredException) {
                    if (routeSessionLossToOfflineLibrary(OfflineSessionNotice.SIGNED_OUT)) {
                        return@onFailure
                    }
                    showLogin(
                        message = uiText(
                        R.string.error_session_expired_browsing,
                        "Your session expired. Sign in again to continue browsing."
                    ),
                        destination = PostLoginDestination.Browser
                    )
                    return@onFailure
                }
                val interruptedCatalog = lastBrowserState?.takeIf { it.isCatalogSyncing }
                if (interruptedCatalog != null) {
                    showBrowser(
                        interruptedCatalog.copy(
                            isRefreshing = false,
                            isLoadingLibraries = false,
                            isLoadingBooks = false,
                            isCatalogSyncing = false,
                            message = userMessage(
                                error,
                                uiText(
                                    R.string.error_unable_finish_refresh_catalog,
                                    "Unable to finish refreshing the library catalog."
                                )
                            )
                        )
                    )
                    return@onFailure
                }
                val cached = (cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState())
                if (cached != null) {
                    val refreshDetail = userMessage(
                        error,
                        uiText(R.string.error_refresh_failed, "Refresh failed.")
                    )
                    // Server loss-friendly mode: only a failure to reach the server earns the
                    // "Server unavailable" banner. A banner replaces the snapshot message.
                    val unreachable = isServerUnreachableError(error)
                    // Any other failure came from a server that answered.
                    lossFriendlyServerUnreachable = unreachable
                    val lossFriendlyBanner = lossFriendlyAvailable() && (lossFriendlySignedOut || unreachable)
                    showBrowser(
                        cached.copy(
                            homeShelves = if (providerHomeModule?.deferInitialCatalogLoad == true) {
                                HomeShelfData(
                                    isServerProvided = true,
                                    hiddenSections = setOf(
                                        HomeSection.WANT_TO_READ,
                                        HomeSection.RECENTLY_ADDED_BOOKS,
                                        HomeSection.RECENTLY_RELEASED_BOOKS,
                                        HomeSection.RECENTLY_READ
                                    ),
                                    deferInitialCatalogLoad = true
                                )
                            } else {
                                cached.homeShelves
                            },
                            localFilePathOverrides = lastBrowserState?.localFilePathOverrides.orEmpty(),
                            isOfflineSnapshot = true,
                            message = if (lossFriendlyBanner) {
                                null
                            } else {
                                uiText(
                                    R.string.error_cached_snapshot_refresh_failed,
                                    "Showing the last cached library snapshot. $refreshDetail",
                                    refreshDetail
                                )
                            }
                        )
                    )
                } else if (previous != null) {
                    val previousState = requireNotNull(previous)
                    showBrowser(
                        previousState.copy(
                            isRefreshing = false,
                            isLoadingLibraries = false,
                            isLoadingBooks = false,
                            message = userMessage(
                                error,
                                uiText(R.string.error_unable_refresh_libraries, "Unable to refresh libraries.")
                            )
                        )
                    )
                } else {
                    showBrowser(
                        BrowserState(
                            serverUrl = serverUrl,
                            libraries = emptyList(),
                            selectedLibraryId = null,
                            books = emptyList(),
                            isRefreshing = false,
                            isLoadingLibraries = false,
                            isLoadingBooks = false,
                            localFilePathOverrides = lastBrowserState?.localFilePathOverrides.orEmpty(),
                            message = userMessage(
                                error,
                                uiText(R.string.error_unable_load_libraries, "Unable to load libraries.")
                            )
                        )
                    )
                }
            }
        }
        if (userInitiated) {
            catalogLoadJob?.invokeOnCompletion {
                manualBrowserRefreshInFlight = false
            }
        }
    }

    fun selectLibrary(libraryId: String) {
        catalogLoadJob?.cancel()
        catalogLoadJob = scope.launch {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            val currentBrowser = _screen.value as? AppScreen.Browser
            val loadingState = currentBrowser?.browserState?.copy(
                selectedLibraryId = libraryId,
                books = emptyList(),
                isRefreshing = false,
                isLoadingLibraries = false,
                isLoadingBooks = true,
                message = null
            )
            if (loadingState != null) {
                showBrowser(loadingState)
            }
            runCatching {
                serverSelectionModule()?.setSelectedLibraryId(libraryId) ?: repository.setSelectedLibraryId(libraryId)
                serverProfileStore?.activeId()?.let { profileId ->
                    serverProfileStore.updateSelectedLibrary(profileId, libraryId)
                }
                val libraries = currentBrowser?.browserState?.libraries
                    ?: (libraryModule()?.loadLibraries() ?: repository.loadLibraries())
                val pendingProgressCount = readingProgressModule()?.pendingProgressCount() ?: repository.pendingProgressCount()
                val cachedCatalog = repository.loadCachedLibraryCatalog(libraryId)
                val firstPage = cachedCatalog ?: (bookCatalogModule()?.loadBooksPage(libraryId, 0) ?: repository.loadBooksPage(libraryId, 0))
                val initialHomeBooks = currentBrowser?.browserState?.homeBooks
                    .orEmpty()
                    .replaceLibrary(libraryId, firstPage.items)
                showBrowser(
                    catalogBrowserState(
                        serverUrl = serverUrl,
                        libraries = libraries,
                        libraryId = libraryId,
                        page = firstPage,
                        homeBooks = initialHomeBooks,
                        pendingProgressCount = pendingProgressCount,
                        isRefreshing = true,
                        isCatalogSyncing = true
                    )
                )
                val refreshedCatalog = bookCatalogModule()?.refreshLibraryCatalog(
                    libraryId = libraryId,
                    firstPage = firstPage.takeUnless { it.isComplete }
                ) ?: repository.refreshLibraryCatalog(
                    libraryId = libraryId,
                    firstPage = firstPage.takeUnless { it.isComplete }
                )
                showBrowser(
                    catalogBrowserState(
                        serverUrl = serverUrl,
                        libraries = libraries,
                        libraryId = libraryId,
                        page = refreshedCatalog,
                        homeBooks = initialHomeBooks.replaceLibrary(libraryId, refreshedCatalog.items),
                        pendingProgressCount = pendingProgressCount,
                        isRefreshing = false,
                        isCatalogSyncing = false
                    )
                )
            }.onFailure { error ->
                if (error is AuthenticationRequiredException) {
                    if (
                        routeSessionLossToOfflineLibrary(
                            notice = OfflineSessionNotice.SIGNED_OUT,
                            destination = PostLoginDestination.SelectLibrary(libraryId)
                        )
                    ) {
                        return@onFailure
                    }
                    showLogin(
                        message = uiText(
                            R.string.error_session_expired_library,
                            "Your session expired. Sign in again to continue in this library."
                        ),
                        destination = PostLoginDestination.SelectLibrary(libraryId)
                    )
                    return@onFailure
                }
                val interruptedCatalog = lastBrowserState?.takeIf { state ->
                    state.selectedLibraryId == libraryId && state.isCatalogSyncing
                }
                if (interruptedCatalog != null) {
                    showBrowser(
                        interruptedCatalog.copy(
                            isRefreshing = false,
                            isLoadingBooks = false,
                            isCatalogSyncing = false,
                            message = userMessage(
                                error,
                                uiText(
                                    R.string.error_unable_finish_refresh_library,
                                    "Unable to finish refreshing the selected library."
                                )
                            )
                        )
                    )
                    return@onFailure
                }
                val cachedForLibrary = repository.loadCachedBrowserState(libraryId)
                showBrowser(
                    (cachedForLibrary ?: loadingState ?: BrowserState(
                        serverUrl = serverUrl,
                        libraries = emptyList(),
                        selectedLibraryId = libraryId,
                        books = emptyList()
                    )).copy(
                        selectedLibraryId = libraryId,
                        isLoadingBooks = false,
                        localFilePathOverrides = lastBrowserState?.localFilePathOverrides.orEmpty(),
                        isOfflineSnapshot = cachedForLibrary != null,
                        message = if (cachedForLibrary != null) {
                            val cachedDetail = userMessage(
                                error,
                                uiText(
                                    R.string.error_unable_load_selected_library,
                                    "Unable to load the selected library."
                                )
                            )
                            uiText(
                                R.string.error_cached_books_library,
                                "Showing cached books for this library. $cachedDetail",
                                cachedDetail
                            )
                        } else {
                            userMessage(
                                error,
                                uiText(
                                    R.string.error_unable_load_selected_library,
                                    "Unable to load the selected library."
                                )
                            )
                        }
                    )
                )
            }
        }
    }

    fun openBook(book: BookSummary) {
        openBook(book, openFullAudioPlayerOnStart = true)
    }

    fun openBook(book: BookSummary, openFullAudioPlayerOnStart: Boolean) {
        openBook(
            book = book,
            launchMode = ReaderLaunchMode.NORMAL,
            openFullAudioPlayerOnStart = openFullAudioPlayerOnStart
        )
    }

    fun continueBook(book: BookSummary) {
        continueBook(book, openFullAudioPlayerOnStart = true)
    }

    fun continueBook(book: BookSummary, openFullAudioPlayerOnStart: Boolean) {
        scope.launch {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            val providerId = serverProfileStore?.active()?.providerId ?: PROVIDER_BOOKORBIT
            val last = lastOpenedFormatStore?.read("$providerId|$serverUrl", book)
            val format = continueFormatCandidate(providerId, book, last)
            openBook(
                book = if (format == null) book else book.withContinueFormat(format),
                launchMode = ReaderLaunchMode.NORMAL,
                openFullAudioPlayerOnStart = openFullAudioPlayerOnStart
            )
        }
    }

    fun previewBook(book: BookSummary) {
        openBook(book, ReaderLaunchMode.PREVIEW)
    }

    fun openAnnotation(annotation: BookAnnotation) {
        openBook(
            book = annotation.toBookSummary(uiContext),
            launchMode = ReaderLaunchMode.PREVIEW,
            position = ReaderOpenPosition(
                cfi = annotation.cfi,
                pageIndex = annotation.pageno,
                text = annotation.text,
                chapterIndex = annotation.chapterIndex,
                annotationId = annotation.id,
                color = annotation.color,
                style = annotation.style
            )
        )
    }

    /**
     * Persists a note/color/style edit through the existing durable update-mutation queue
     * (see [BookOrbitDataSource.updateAnnotation]), so the change survives offline use.
     */
    suspend fun updateAnnotation(
        annotation: BookAnnotation,
        note: String?,
        color: String?,
        style: String?
    ): Boolean = try {
        (annotationModule()?.updateAnnotation(annotation.bookId, annotation.id, note = note, color = color, style = style)
            ?: repository.updateAnnotation(annotation.bookId, annotation.id, note = note, color = color, style = style))
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: AuthenticationRequiredException) {
        recoverExpiredSession()
        false
    } catch (_: Throwable) {
        false
    }

    /**
     * Moves an active annotation to trash through the existing durable delete-mutation queue
     * (soft delete via the book-scoped endpoint), so the change survives offline use.
     */
    suspend fun trashAnnotation(annotation: BookAnnotation): Boolean = try {
        annotationModule()?.deleteAnnotation(annotation.bookId, annotation.id)
            ?: repository.deleteAnnotation(annotation.bookId, annotation.id)
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: AuthenticationRequiredException) {
        recoverExpiredSession()
        false
    } catch (_: Throwable) {
        false
    }

    /**
     * Restores a trashed annotation. This is online-only: [BookOrbitDataSource.restoreAnnotation]
     * is not queued, so a failure here is surfaced as `false` instead of a fake success.
     */
    suspend fun restoreAnnotation(annotation: BookAnnotation): Boolean = try {
        annotationModule()?.restoreAnnotation(annotation.id) ?: repository.restoreAnnotation(annotation.id)
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: AuthenticationRequiredException) {
        recoverExpiredSession()
        false
    } catch (_: Throwable) {
        false
    }

    /**
     * Permanently purges a trashed annotation. Online-only, like [restoreAnnotation]; server
     * conflicts (e.g. purging an annotation that is not trashed) surface as `false`.
     */
    suspend fun purgeAnnotation(annotation: BookAnnotation): Boolean = try {
        annotationModule()?.purgeAnnotation(annotation.id) ?: repository.purgeAnnotation(annotation.id)
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: AuthenticationRequiredException) {
        recoverExpiredSession()
        false
    } catch (_: Throwable) {
        false
    }

    private fun openBook(
        book: BookSummary,
        launchMode: ReaderLaunchMode,
        position: ReaderOpenPosition? = null,
        openAtPublicationEnd: Boolean = false,
        seriesBooksSeed: List<BookSummary>? = null,
        openFullAudioPlayerOnStart: Boolean = true
    ) {
        scope.launch {
            if (book.mediaKind != MediaKind.AUDIO) {
                _screen.value = AppScreen.ReaderLoading(book, launchMode)
            }
            var presentationStarted = false
            suspend fun presentReaderState(
                preparedState: ReaderState,
                audioFiles: List<BookFileOption>,
                epubSeriesBooks: List<BookSummary> = emptyList()
            ) {
                val readerState = if (launchMode == ReaderLaunchMode.PREVIEW) {
                    preparedState.copy(
                        lastKnownPosition = 0L,
                        pageIndex = position?.pageIndex ?: 0,
                        initialCfi = position?.cfi,
                        annotationText = position?.text,
                        annotationChapterIndex = position?.chapterIndex,
                        annotationId = position?.annotationId,
                        annotationColor = position?.color,
                        annotationStyle = position?.style,
                        progressPercent = null,
                        audioFiles = audioFiles,
                        launchMode = ReaderLaunchMode.PREVIEW,
                        epubSeriesBooks = emptyList(),
                        openAtPublicationEnd = false
                    )
                } else {
                    preparedState.copy(
                        launchMode = ReaderLaunchMode.NORMAL,
                        audioFiles = audioFiles,
                        epubSeriesBooks = epubSeriesBooks.takeIf { book.mediaKind == MediaKind.EPUB }.orEmpty(),
                        openAtPublicationEnd = openAtPublicationEnd && book.mediaKind == MediaKind.EPUB
                    )
                }
                if (book.mediaKind == MediaKind.AUDIO) {
                    val opener = audioPlaybackOpener
                        ?: throw UserFacingException(
                        uiText(R.string.error_audiobook_unavailable, "Audiobook playback is unavailable.")
                    )
                    if (launchMode == ReaderLaunchMode.NORMAL) {
                        lastOpenedFormatStore?.record(activeFormatScope(), readerState.book)
                    }
                    saveActiveReader(readerState.book, launchMode)
                    if (!opener(readerState, true)) {
                        clearActiveReader()
                        throw UserFacingException(AUDIO_OPEN_CANCELLED_MESSAGE)
                    }
                    _fullAudioPlayerBook.value = readerState.book.takeIf { openFullAudioPlayerOnStart }
                } else {
                    if (launchMode == ReaderLaunchMode.NORMAL) {
                        lastOpenedFormatStore?.record(activeFormatScope(), readerState.book)
                        saveActiveReader(readerState.book)
                    }
                    _screen.value = AppScreen.Reader(readerState)
                }
            }
            runCatching {
                val offlineOpen = lastBrowserState?.isOfflineSnapshot == true
                val syncResult = if (launchMode == ReaderLaunchMode.NORMAL && !offlineOpen) {
                    readingProgressModule()?.syncPendingProgress() ?: repository.syncPendingProgress()
                } else {
                    null
                }
                val detailForOpen: BookDetailInfo? = when {
                    book.mediaKind == MediaKind.AUDIO && offlineOpen -> {
                        bookDetailModule()?.loadCachedBookDetail(book) ?: repository.loadCachedBookDetail(book)
                    }
                    book.mediaKind == MediaKind.AUDIO -> {
                        runCatching { bookDetailModule()?.loadBookDetail(book) ?: repository.loadBookDetail(book) }.getOrNull()
                            ?: (bookDetailModule()?.loadCachedBookDetail(book) ?: repository.loadCachedBookDetail(book))
                    }
                    launchMode == ReaderLaunchMode.NORMAL && !offlineOpen -> {
                        runCatching { bookDetailModule()?.loadBookDetail(book) ?: repository.loadBookDetail(book) }.getOrNull()
                    }
                    else -> null
                }
                val readerBook = if (book.mediaKind == MediaKind.AUDIO) {
                    detailForOpen?.let { detail ->
                        val chapters = detail.audioChapters
                            .ifEmpty { detail.book.audioChapters }
                            .ifEmpty { book.audioChapters }
                        book.copy(
                            audiobookCoverUrl = detail.book.audiobookCoverUrl ?: book.audiobookCoverUrl,
                            audioChapters = chapters
                        )
                    } ?: book
                } else {
                    detailForOpen?.book?.copy(
                        fileId = book.fileId ?: detailForOpen.book.fileId,
                        localPath = book.localPath ?: detailForOpen.book.localPath
                    ) ?: book
                }
                val epubSeriesBooks = if (launchMode == ReaderLaunchMode.NORMAL && book.mediaKind == MediaKind.EPUB) {
                    (listOf(readerBook) + seriesBooksSeed.orEmpty() + loadEpubSeriesBooks(readerBook, offlineOpen))
                        .distinctBy { Triple(it.id, it.fileId, it.libraryId) }
                } else {
                    emptyList()
                }
                val audioFiles = if (book.mediaKind == MediaKind.AUDIO) {
                    if (offlineOpen) {
                        AudiobookTimeline.selectedLocalPlaybackAudioFiles(
                            detailForOpen?.availableFiles.orEmpty(),
                            book.fileId
                        )
                    } else {
                        AudiobookTimeline.selectedPlaybackAudioFiles(
                            detailForOpen?.availableFiles.orEmpty(),
                            book.fileId
                        )
                    }
                } else {
                    emptyList()
                }
                val fetchServerProgress = launchMode == ReaderLaunchMode.NORMAL &&
                    !offlineOpen &&
                    syncResult != SyncAttemptResult.TransientFailure &&
                    syncResult != SyncAttemptResult.AuthenticationBlocked
                // A book carried over from an earlier reader session or the browser must not pass as
                // fresh server progress, so only this fetch can set its server fields.
                val unfetchedBook = readerBook.copy(serverProgressPercent = null, serverProgressPageIndex = null)
                val progressBook = if (fetchServerProgress) {
                    readerModule()?.loadReaderProgress(unfetchedBook, audioFiles)
                        ?: repository.loadReaderProgress(unfetchedBook, audioFiles)
                } else {
                    unfetchedBook
                }
                val preparedState = readerModule()?.buildReaderState(
                    book = progressBook,
                    localOnly = offlineOpen,
                    serverProgressFetched = fetchServerProgress
                ) ?: repository.buildReaderState(
                    book = progressBook,
                    localOnly = offlineOpen,
                    serverProgressFetched = fetchServerProgress
                )
                if (preparedState.followInitialPage) {
                    forgetRememberedProgress(preparedState.book.progressKey())
                }
                val audioTotalDurationMs = detailForOpen
                    ?.durationSeconds
                    ?.takeIf { it > 0L }
                    ?.let { seconds -> seconds.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L }
                val sharedState = restoreSharedReaderPosition(preparedState)
                presentationStarted = true
                presentReaderState(
                    sharedState.copy(audioTotalDurationMs = audioTotalDurationMs),
                    audioFiles,
                    epubSeriesBooks
                )
            }.onFailure { error ->
                if (error.message == AUDIO_OPEN_CANCELLED_MESSAGE) {
                    return@onFailure
                }
                val reopenDestination =
                    PostLoginDestination.OpenBook(book, launchMode, openAtPublicationEnd, seriesBooksSeed)
                // Server loss-friendly mode: a lost session moves to the offline library and
                // still opens a downloaded copy instead of stopping at the sign-in screen.
                var retryLocalAfterSessionLoss = false
                if (error is AuthenticationRequiredException) {
                    if (
                        !routeSessionLossToOfflineLibrary(
                            notice = OfflineSessionNotice.SIGNED_OUT,
                            destination = reopenDestination
                        )
                    ) {
                        showLogin(
                            message = uiText(
                                R.string.error_session_expired_reopen_book,
                                "Your session expired. Sign in again to reopen ${book.title}.",
                                book.title
                            ),
                            destination = reopenDestination
                        )
                        return@onFailure
                    }
                    retryLocalAfterSessionLoss = true
                }
                val offlineOpen = lastBrowserState?.isOfflineSnapshot == true
                val canRetryLocal = launchMode == ReaderLaunchMode.NORMAL &&
                    !presentationStarted &&
                    (!offlineOpen || retryLocalAfterSessionLoss)
                val finalError = if (canRetryLocal) {
                    val localAttempt = try {
                        val state = repository.buildReaderState(
                            book = book.copy(serverProgressPercent = null),
                            localOnly = true
                        )
                        val sharedState = restoreSharedReaderPosition(state)
                        presentReaderState(
                            sharedState,
                            emptyList(),
                            loadEpubSeriesBooks(book, offline = true)
                        )
                        Result.success(Unit)
                    } catch (error: Throwable) {
                        Result.failure(error)
                    }
                    if (localAttempt.isSuccess) {
                        return@onFailure
                    }
                    localAttempt.exceptionOrNull()
                        ?.takeUnless(::isMissingLocalReaderError)
                        ?: error
                } else {
                    error
                }
                if (finalError is AuthenticationRequiredException) {
                    val offlineLibraryShown = retryLocalAfterSessionLoss ||
                        routeSessionLossToOfflineLibrary(
                            notice = OfflineSessionNotice.SIGNED_OUT,
                            destination = reopenDestination
                        )
                    val offlineBrowser = lastBrowserState
                    if (offlineLibraryShown && offlineBrowser != null) {
                        navigateToBrowser(
                            offlineBrowser.copy(
                                message = uiText(
                                    R.string.error_offline_session_open_book_sign_in,
                                    "Sign in again to open ${book.title}. Only books downloaded to this device can open while you are signed out.",
                                    book.title
                                )
                            )
                        )
                        return@onFailure
                    }
                    showLogin(
                        message = uiText(
                            R.string.error_session_expired_reopen_book,
                            "Your session expired. Sign in again to reopen ${book.title}.",
                            book.title
                        ),
                        destination = reopenDestination
                    )
                    return@onFailure
                }
                val fallback = lastBrowserState
                if (fallback != null) {
                    navigateToBrowser(
                        fallback.copy(
                            message = userMessage(
                                finalError,
                                uiText(
                                    R.string.error_unable_open_book,
                                    "Unable to open ${book.title}.",
                                    book.title
                                )
                            )
                        )
                    )
                } else {
                    loadBrowser()
                }
            }
        }
    }

    private fun restoreAudioInBackground(readerState: ReaderState) {
        val opener = audioPlaybackOpener ?: return
        scope.launch {
            if (!opener(readerState, false)) {
                clearActiveReader()
            }
        }
    }

    fun downloadBook(book: BookSummary, expandGroup: Boolean = true) {
        val requestedFileId = book.fileId ?: run {
            showBrowserMessage(
                uiText(
                    R.string.error_download_no_file,
                    "This title cannot be downloaded because it does not expose a file."
                )
            )
            return
        }
        scope.launch {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            val isPerFileRetry = requestedFileId in lastBrowserState?.failedDownloadFileIds.orEmpty()
            val files = runCatching {
                if (isPerFileRetry || !expandGroup) listOf(book) else {
                    downloadModule()?.loadAudiobookDownloadFiles(book)
                        ?: repository.loadAudiobookDownloadFiles(book)
                }
            }
                .getOrElse { error ->
                    showBrowserMessage(
                        userMessage(
                            error,
                            uiText(
                                R.string.error_unable_inspect_audiobook_files,
                                "Unable to inspect the audiobook files."
                            )
                        )
                    )
                    return@launch
                }
            val downloads = mutableListOf<ScheduledDownload>()
            files.distinctBy { it.fileId }.forEach { file ->
                val fileId = file.fileId ?: return@forEach
                if (fileId in (lastBrowserState?.downloadingFileIds ?: emptySet())) return@forEach
                restoredInterruptedDownloads -= fileId
                reconciledActiveDownloadsByFileId -= fileId
                downloads += ScheduledDownload(book = file, fileId = fileId)
            }
            lastBrowserState?.let { current -> showBrowser(current.withQueuedDownloads(downloads)) }
            val booksByFileId = downloads.associate { it.fileId to it.book }
            if (downloadModule()?.handlesDownloadsDirectly == true) {
                downloads.forEach { download ->
                    launch {
                        val outcome = runCatching {
                            downloadModule()!!.downloadBook(download.book) { progress ->
                                updateDownloadProgress(download.fileId, progress)
                            }
                        }.fold(
                            onSuccess = { DownloadOutcome.Success(it) },
                            onFailure = { error ->
                                if (error is CancellationException) {
                                    DownloadOutcome.Canceled
                                } else if (error is AuthenticationRequiredException) {
                                    DownloadOutcome.AuthRequired
                                } else if (error is HttpRequestException && error.code == 403) {
                                    DownloadOutcome.PermissionDenied
                                } else {
                                    DownloadOutcome.Failed(error)
                                }
                            }
                        )
                        handleDownloadOutcome(download.fileId, booksByFileId[download.fileId], outcome)
                    }
                }
                return@launch
            }
            downloadScheduler.startBatch(
                    scope = scope,
                    serverUrl = serverUrl,
                    downloads = downloads,
                    cellularConsentGranted = true,
                    onProgress = { fileId, progress -> updateDownloadProgress(fileId, progress) },
                    onOutcome = { fileId, outcome ->
                        handleDownloadOutcome(fileId, booksByFileId[fileId], outcome)
                    }
                )
        }
    }

    fun downloadSingleFile(book: BookSummary) {
        downloadBook(book, expandGroup = false)
    }

    fun downloadBookForEpubImageLibrary(book: BookSummary, onSuccess: (BookSummary) -> Unit) {
        val fileId = book.fileId ?: run {
            showBrowserMessage(
                uiText(
                    R.string.error_download_no_file,
                    "This title cannot be downloaded because it does not expose a file."
                )
            )
            return
        }
        epubImageLibraryDownloadCallbacks[fileId] = onSuccess
        downloadBook(book)
    }

    private suspend fun handleDownloadOutcome(fileId: String, book: BookSummary?, outcome: DownloadOutcome) {
        reconciledActiveDownloadsByFileId -= fileId
        when (outcome) {
            is DownloadOutcome.Success -> {
                restoredInterruptedDownloads -= fileId
                removeDownloadBook(fileId)
                updateDownloadState(
                    fileId = fileId,
                    isDownloading = false,
                    failed = false,
                    message = null
                )
                if (book != null) {
                    completedDownloadBookIdsAwaitingRefresh += book.id
                    updateLocalFileState(
                        fileId = fileId,
                        localPath = outcome.download.locator,
                        downloadedSourceUpdatedAtMillis = book.updatedAtMillis
                    )
                    epubImageLibraryDownloadCallbacks.remove(fileId)?.invoke(
                        book.copy(localPath = outcome.download.locator)
                    )
                }
            }
            DownloadOutcome.Canceled -> {
                epubImageLibraryDownloadCallbacks.remove(fileId)
                restoredInterruptedDownloads -= fileId
                removeDownloadBook(fileId)
                scope.launch { repository.clearInterruptedDownload(fileId) }
                updateDownloadState(
                    fileId = fileId,
                    isDownloading = false,
                    failed = false,
                    message = uiText(R.string.error_download_canceled, "Download canceled.")
                )
            }
            DownloadOutcome.PermissionDenied -> {
                epubImageLibraryDownloadCallbacks.remove(fileId)
                updateDownloadState(
                    fileId = fileId,
                    isDownloading = false,
                    failed = false,
                    permissionDenied = true,
                    message = book?.let { deniedBook ->
                        uiText(
                            R.string.error_download_permission_denied,
                            "You don’t have permission to download ${deniedBook.title}.",
                            deniedBook.title
                        )
                    } ?: uiText(
                        R.string.error_download_permission_denied_this_title,
                        "You don’t have permission to download this title."
                    )
                )
            }
            DownloadOutcome.AuthRequired -> {
                updateDownloadState(
                    fileId = fileId,
                    isDownloading = false,
                    failed = false,
                    message = null
                )
                val expiredMessage = book?.let { expiredBook ->
                    uiText(
                        R.string.error_session_expired_downloading_book,
                        "Your session expired. Sign in again to continue downloading ${expiredBook.title}.",
                        expiredBook.title
                    )
                } ?: uiText(
                    R.string.error_session_expired_downloading,
                    "Your session expired. Sign in again to continue downloading."
                )
                val downloadDestination =
                    book?.let(PostLoginDestination::DownloadBook) ?: PostLoginDestination.Browser
                // Server loss-friendly mode: a download worker's 401 must not replace an open
                // reader or the offline library with the sign-in screen, and like other
                // secondary requests it confirms the session once before signing anyone out.
                if (lossFriendlyAvailable()) {
                    val alreadySignedOut =
                        lossFriendlySignedOut && lastBrowserState?.isOfflineSnapshot == true
                    when (if (alreadySignedOut) SessionState.Unauthenticated else confirmSessionOnce()) {
                        // The session is fine, or another 401 is already confirming it (and
                        // decides what to show), or the profile changed. Either way this
                        // download failed; it stays retryable.
                        null, SessionState.Authenticated -> {
                            markDownloadFailedAfterAuthError(fileId, book)
                            return
                        }
                        // The session loss stopped this download, so it stays failed and
                        // retryable on the offline library and after signing in again.
                        SessionState.Unauthenticated -> {
                            markDownloadFailedAfterAuthError(fileId, book)
                            if (
                                routeSessionLossToOfflineLibrary(
                                    notice = OfflineSessionNotice.SIGNED_OUT,
                                    message = expiredMessage,
                                    destination = downloadDestination
                                )
                            ) {
                                return
                            }
                        }
                        SessionState.Unavailable -> {
                            markDownloadFailedAfterAuthError(fileId, book)
                            if (routeSessionLossToOfflineLibrary(OfflineSessionNotice.SERVER_UNREACHABLE)) {
                                return
                            }
                        }
                    }
                }
                showLogin(
                    message = expiredMessage,
                    destination = downloadDestination
                )
            }
            is DownloadOutcome.Failed -> {
                epubImageLibraryDownloadCallbacks.remove(fileId)
                updateDownloadState(
                    fileId = fileId,
                    isDownloading = false,
                    failed = true,
                    message = book?.let { failedBook ->
                        userMessage(
                            outcome.error,
                            uiText(
                                R.string.error_download_failed,
                                "Download failed for ${failedBook.title}.",
                                failedBook.title
                            )
                        )
                    } ?: userMessage(
                        outcome.error,
                        uiText(R.string.error_download_failed_this_title, "Download failed for this title.")
                    )
                )
            }
        }
        if (
            book != null &&
            book.id in completedDownloadBookIdsAwaitingRefresh &&
            shouldRefreshAfterDownloadOutcome(
                logicalBookId = book.id,
                activeFileIds = (lastBrowserState?.downloadingFileIds.orEmpty() +
                    lastBrowserState?.queuedDownloadFileIds.orEmpty()),
                booksByFileId = lastBrowserState?.downloadBooksByFileId.orEmpty()
            )
        ) {
            completedDownloadBookIdsAwaitingRefresh -= book.id
            val current = lastBrowserState
            val nestedTarget = current?.catalogNavigationStack?.lastOrNull()
            if (current != null && current.catalogNavigationStack.isNotEmpty() && nestedTarget != null) {
                loadCatalogFeed(current, nestedTarget.targetId, nestedTarget.title, current.catalogNavigationStack)
            } else if (current?.catalogRootTargetId != null) {
                loadCatalogFeed(current, current.catalogRootTargetId, "Root", emptyList())
            } else {
                loadBrowser()
            }
        }
    }

    fun cancelDownload(book: BookSummary) {
        val fileId = book.fileId ?: return
        epubImageLibraryDownloadCallbacks.remove(fileId)
        restoredInterruptedDownloads -= fileId
        reconciledActiveDownloadsByFileId -= fileId
        updateDownloadState(
            fileId = fileId,
            isDownloading = false,
            failed = false,
            message = uiText(R.string.error_download_canceled, "Download canceled.")
        )
        scope.launch {
            val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
            downloadScheduler.cancel(serverUrl, fileId)
            repository.clearInterruptedDownload(fileId)
        }
    }

    fun clearFailedDownload(book: BookSummary) {
        book.fileId?.let(::clearFailedDownload)
    }

    fun clearFailedDownload(fileId: String) {
        val current = lastBrowserState ?: return
        if (fileId !in current.failedDownloadFileIds && fileId !in current.permissionDeniedDownloadFileIds) return
        restoredInterruptedDownloads -= fileId
        scope.launch { repository.clearInterruptedDownload(fileId) }
        showBrowser(current.copy(
            failedDownloadFileIds = current.failedDownloadFileIds - fileId,
            permissionDeniedDownloadFileIds = current.permissionDeniedDownloadFileIds - fileId,
            downloadBooksByFileId = current.downloadBooksByFileId - fileId,
            downloadMetadataByFileId = current.downloadMetadataByFileId - fileId
        ))
    }

    fun clearAllFailedDownloads() {
        val current = lastBrowserState ?: return
        val failed = current.failedDownloadFileIds
        val permissionDenied = current.permissionDeniedDownloadFileIds
        if (failed.isEmpty() && permissionDenied.isEmpty()) return
        restoredInterruptedDownloads -= failed
        restoredInterruptedDownloads -= permissionDenied
        scope.launch {
            (failed + permissionDenied).forEach { fileId -> repository.clearInterruptedDownload(fileId) }
        }
        showBrowser(current.copy(
            failedDownloadFileIds = emptySet(),
            permissionDeniedDownloadFileIds = emptySet(),
            downloadBooksByFileId = current.downloadBooksByFileId - failed - permissionDenied,
            downloadMetadataByFileId = current.downloadMetadataByFileId - failed - permissionDenied
        ))
    }

    fun dismissBrowserMessage() {
        val current = lastBrowserState ?: return
        if (current.message == null) return
        showBrowser(current.copy(message = null))
    }

    fun deleteLocalCopy(book: BookSummary) {
        scope.launch {
            runCatching {
                downloadModule()?.deleteLocalCopies(book) ?: repository.deleteLocalCopies(book)
            }.onSuccess {
                it.forEach { fileId -> updateLocalFileState(fileId, null) }
            }.onFailure { error ->
                showBrowserMessage(
                    userMessage(
                        error,
                        uiText(R.string.error_unable_remove_local_copy, "Unable to remove the local copy.")
                    )
                )
            }
        }
    }

    fun deleteSingleLocalCopy(book: BookSummary) {
        val fileId = book.fileId ?: return
        scope.launch {
            runCatching {
                downloadModule()?.deleteLocalCopy(book) ?: repository.deleteLocalCopy(book)
            }.onSuccess {
                updateLocalFileState(fileId, null)
            }.onFailure { error ->
                showBrowserMessage(
                    userMessage(
                        error,
                        uiText(R.string.error_unable_remove_local_file, "Unable to remove the local file.")
                    )
                )
            }
        }
    }

    fun deleteLocalCopies(books: List<BookSummary>) {
        if (books.isEmpty()) return
        scope.launch {
            val deletedFileIds = mutableSetOf<String>()
            var failureCount = 0
            books.forEach { book ->
                try {
                    downloadModule()?.deleteLocalCopy(book) ?: repository.deleteLocalCopy(book)
                    book.fileId?.let(deletedFileIds::add)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    failureCount += 1
                }
            }
            val message = when {
                failureCount == 0 -> null
                deletedFileIds.isEmpty() -> uiText(
                    R.string.error_unable_remove_local_copies,
                    "Unable to remove the selected local copies."
                )
                else -> uiText(
                    R.string.error_removed_some_local_copies,
                    "Removed ${deletedFileIds.size} of ${books.size} local copies. $failureCount could not be removed.",
                    deletedFileIds.size,
                    books.size,
                    failureCount
                )
            }
            if (deletedFileIds.isNotEmpty()) {
                clearLocalFileStates(deletedFileIds, message)
            } else if (message != null) {
                showBrowserMessage(message)
            }
        }
    }

    fun removeFromCurrentlyReading(book: BookSummary) {
        resetBookReadingState(
            book = book,
            successMessage = uiText(
                R.string.error_removed_from_currently_reading,
                "Removed ${book.title} from Currently reading and reset its progress.",
                book.title
            ),
            failureMessage = uiText(
                R.string.error_unable_remove_from_currently_reading,
                "Unable to remove ${book.title} from Currently reading.",
                book.title
            ),
            missingBookIsAlreadyRemoved = true
        )
    }

    fun setBookReadingStatus(book: BookSummary, status: BookReadStatus) {
        when (status) {
            BookReadStatus.READ -> markBookAsRead(book)
            BookReadStatus.UNREAD -> markBookAsUnread(book)
            else -> scope.launch {
                try {
                    readingStatusModule()?.setBookReadingStatus(book, status) ?: repository.setBookReadingStatus(book, status)
                    removeLocalReadingActivity(book)
                    latestProgressByTarget.entries.removeAll { (key, _) -> key.bookId == book.id }
                    queuedProgressByTarget.entries.removeAll { (key, _) -> key.bookId == book.id }
                    val current = lastBrowserState ?: return@launch
                    val completedAtMillis = if (status.isCompletedStatus()) {
                        System.currentTimeMillis()
                    } else {
                        null
                    }
                    val updatedBook = { currentBook: BookSummary ->
                        if (currentBook.id == book.id) {
                            currentBook.copy(
                                readStatus = status,
                                isRead = status.isCompletedStatus(),
                                progressPercent = if (status.isCompletedStatus()) 100f else currentBook.progressPercent,
                                progressPageIndex = if (status.isCompletedStatus()) {
                                    currentBook.readerPageCount?.minus(1)?.coerceAtLeast(0)
                                } else {
                                    currentBook.progressPageIndex
                                },
                                lastReadAtMillis = completedAtMillis
                            )
                        } else {
                            currentBook
                        }
                    }
                    showBrowser(
                        current.copy(
                            books = current.books.map(updatedBook),
                            homeBooks = current.homeBooks.map(updatedBook),
                            debugPendingProgressCount = readingProgressModule()?.pendingProgressCount() ?: repository.pendingProgressCount(),
                            message = uiText(
                            R.string.error_marked_as_status,
                            "Marked ${book.title} as ${status.displayLabel()}.",
                            book.title,
                            status.displayLabel()
                        )
                        )
                    )
                    refreshProviderHomeShelves()
                } catch (_: AuthenticationRequiredException) {
                    recoverExpiredSession()
                } catch (error: Throwable) {
                    showBrowserMessage(
                        userMessage(
                            error,
                            uiText(
                                R.string.error_unable_update_reading_status,
                                "Unable to update ${book.title}'s reading status.",
                                book.title
                            )
                        )
                    )
                }
            }
        }
    }
    fun markBookAsRead(book: BookSummary) {
        scope.launch {
            try {
                readingStatusModule()?.markBookAsRead(book) ?: repository.markBookAsRead(book)
                removeLocalReadingActivity(book)
                latestProgressByTarget.entries.removeAll { (key, _) -> key.bookId == book.id }
                queuedProgressByTarget.entries.removeAll { (key, _) -> key.bookId == book.id }
                val current = lastBrowserState ?: return@launch
                val markedAtMillis = System.currentTimeMillis()
                showBrowser(
                    current.copy(
                        books = current.books.map { currentBook ->
                            if (currentBook.id == book.id) {
                                currentBook.copy(
                                    readStatus = BookReadStatus.READ,
                                    isRead = true,
                                    progressLabel = "100%",
                                    progressPercent = 100f,
                                    progressPageIndex = currentBook.readerPageCount?.minus(1)?.coerceAtLeast(0),
                                    lastReadAtMillis = markedAtMillis
                                )
                            } else {
                                currentBook
                            }
                        },
                        homeBooks = current.homeBooks.map { currentBook ->
                            if (currentBook.id == book.id) {
                                currentBook.copy(
                                    readStatus = BookReadStatus.READ,
                                    isRead = true,
                                    progressLabel = "100%",
                                    progressPercent = 100f,
                                    progressPageIndex = currentBook.readerPageCount?.minus(1)?.coerceAtLeast(0),
                                    lastReadAtMillis = markedAtMillis
                                )
                            } else {
                                currentBook
                            }
                        },
                        debugPendingProgressCount = readingProgressModule()?.pendingProgressCount() ?: repository.pendingProgressCount(),
                        message = uiText(
                        R.string.error_marked_as_read,
                        "Marked ${book.title} as read.",
                        book.title
                    )
                    )
                )
                refreshProviderHomeShelves()
            } catch (_: AuthenticationRequiredException) {
                recoverExpiredSession()
            } catch (error: Throwable) {
                showBrowserMessage(
                userMessage(
                    error,
                    uiText(
                        R.string.error_unable_mark_as_read,
                        "Unable to mark ${book.title} as read.",
                        book.title
                    )
                )
            )
            }
        }
    }

    fun markBookAsUnread(book: BookSummary) {
        resetBookReadingState(
            book = book,
            successMessage = uiText(
                R.string.error_marked_as_unread,
                "Marked ${book.title} as unread and reset its progress.",
                book.title
            ),
            failureMessage = uiText(
                R.string.error_unable_mark_as_unread,
                "Unable to mark ${book.title} as unread.",
                book.title
            )
        )
    }

    private fun resetBookReadingState(
        book: BookSummary,
        successMessage: String,
        failureMessage: String,
        missingBookIsAlreadyRemoved: Boolean = false
    ) {
        scope.launch {
            try {
                try {
                    readingStatusModule()?.resetBookReadingState(book) ?: repository.resetBookReadingState(book)
                } catch (error: HttpRequestException) {
                    // A missing book is already absent from the remote reading state. Keep
                    // ordinary unread resets strict, but let shelf removal finish locally.
                    if (!missingBookIsAlreadyRemoved || error.code != 404) throw error
                }
                removeLocalReadingActivity(book)
                readerLifecycleModule?.clearEpubReaderPosition(
                    (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty(),
                    book
                )
                latestProgressByTarget.entries.removeAll { (key, _) -> key.bookId == book.id }
                queuedProgressByTarget.entries.removeAll { (key, _) -> key.bookId == book.id }
                val current = lastBrowserState ?: return@launch
                showBrowser(
                    current.copy(
                        books = current.books.map { currentBook ->
                            if (currentBook.id == book.id) currentBook.withReadingStateReset() else currentBook
                        },
                        homeBooks = current.homeBooks.map { currentBook ->
                            if (currentBook.id == book.id) currentBook.withReadingStateReset() else currentBook
                        },
                        homeShelves = current.homeShelves.copy(
                            booksBySection = current.homeShelves.booksBySection.mapValues { (_, books) ->
                                books.map { currentBook ->
                                    if (currentBook.id == book.id) currentBook.withReadingStateReset() else currentBook
                                }
                            },
                            seriesBySection = current.homeShelves.seriesBySection.mapValues { (_, books) ->
                                books.map { currentBook ->
                                    if (currentBook.id == book.id) currentBook.withReadingStateReset() else currentBook
                                }
                            }
                        ),
                        debugPendingProgressCount = readingProgressModule()?.pendingProgressCount() ?: repository.pendingProgressCount(),
                        message = successMessage
                    )
                )
                refreshProviderHomeShelves()
            } catch (_: AuthenticationRequiredException) {
                recoverExpiredSession()
            } catch (error: Throwable) {
                showBrowserMessage(userMessage(error, failureMessage))
            }
        }
    }

    private suspend fun refreshProviderHomeShelves() {
        val shelves = runCatching { homeShelfModule()?.loadHomeShelves() }.getOrNull() ?: return
        if (
            !shelves.isServerProvided &&
            shelves.booksBySection.isEmpty() &&
            shelves.seriesBySection.isEmpty() &&
            shelves.hiddenSections.isEmpty()
        ) return
        val current = lastBrowserState ?: return
        showBrowser(current.copy(homeShelves = mergeKnownProgress(shelves)))
    }

    private fun findKnownBook(fileId: String): BookSummary? {
        val current = lastBrowserState ?: return null
        return current.downloadBooksByFileId[fileId]
            ?: current.books.firstOrNull { it.fileId == fileId }
            ?: current.homeBooks.firstOrNull { it.fileId == fileId }
    }

    private fun removeDownloadBook(fileId: String) {
        val current = lastBrowserState ?: return
        if (fileId !in current.downloadBooksByFileId) return
        showBrowser(current.copy(downloadBooksByFileId = current.downloadBooksByFileId - fileId))
    }

    private fun updateDownloadState(
        fileId: String,
        isDownloading: Boolean,
        failed: Boolean,
        permissionDenied: Boolean = false,
        message: String?
    ) {
        val current = lastBrowserState ?: return
        val downloading = current.downloadingFileIds.toMutableSet()
        val queued = current.queuedDownloadFileIds.toMutableSet()
        val progressByFile = current.downloadProgressByFileId.toMutableMap()
        val failedDownloads = current.failedDownloadFileIds.toMutableSet()
        val permissionDeniedDownloads = current.permissionDeniedDownloadFileIds.toMutableSet()
        if (isDownloading) {
            downloading += fileId
            queued -= fileId
        } else {
            downloading -= fileId
            queued -= fileId
            if (downloading.isEmpty()) {
                current.queuedDownloadFileIds.firstOrNull { it != fileId }?.let { next ->
                    downloading += next
                    queued -= next
                }
            }
            progressByFile -= fileId
        }
        if (failed) {
            failedDownloads += fileId
        } else {
            failedDownloads -= fileId
        }
        if (permissionDenied) {
            permissionDeniedDownloads += fileId
        } else {
            permissionDeniedDownloads -= fileId
        }
        showBrowser(
            current.copy(
                downloadingFileIds = downloading,
                queuedDownloadFileIds = queued,
                downloadProgressByFileId = progressByFile,
                failedDownloadFileIds = failedDownloads,
                permissionDeniedDownloadFileIds = permissionDeniedDownloads,
                downloadMetadataByFileId = current.downloadMetadataByFileId,
                message = message
            )
        )
    }

    private fun updateDownloadProgress(fileId: String, progress: Float?) {
        val current = lastBrowserState ?: return
        if (fileId !in current.downloadingFileIds) return
        // Workers report several times a second. Whole percents are all the UI shows, and on an
        // e-ink panel every browser update redraws, and refreshes, the whole library screen.
        val clamped = progress?.coerceIn(0f, 1f)
        if (shownDownloadPercent(clamped) == shownDownloadPercent(current.downloadProgressByFileId[fileId])) return
        val progressByFile = current.downloadProgressByFileId.toMutableMap()
        if (clamped == null) {
            progressByFile -= fileId
        } else {
            progressByFile[fileId] = clamped
        }
        showBrowser(current.copy(downloadProgressByFileId = progressByFile))
    }

    private fun showBrowserMessage(message: String) {
        val current = lastBrowserState ?: return
        showBrowser(current.copy(message = message))
    }

    private suspend fun <T> loadWithSessionRecovery(
        fallback: T,
        block: suspend () -> T
    ): T {
        return try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: AuthenticationRequiredException) {
            recoverExpiredSession()
            fallback
        } catch (_: Throwable) {
            fallback
        }
    }

    private suspend fun <T> loadForUiCache(block: suspend () -> T): T? =
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: AuthenticationRequiredException) {
            recoverExpiredSession()
            null
        } catch (_: Throwable) {
            null
        }

    private suspend fun <T> loadWithSessionRecoveryOrThrow(
        fallback: T,
        block: suspend () -> T
    ): T {
        return try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: AuthenticationRequiredException) {
            recoverExpiredSession()
            fallback
        }
    }

    // region Server loss-friendly mode

    /**
     * Set when server loss-friendly mode has moved a lost session onto the offline library. Cleared
     * only by a confirmed authenticated session, so fresh cache loads keep the signed-out notice.
     */
    private var lossFriendlySignedOut = false

    /**
     * True while bootstrap shows the cached library before the session check returns, so the
     * default "server unavailable" banner does not flash (an extra full refresh on e-ink).
     */
    private var startupSessionCheckInFlight = false

    /**
     * Set when the offline library is shown because the server could not be reached, which is
     * the only case that earns the "Server unavailable" banner. Cleared by a confirmed session.
     */
    private var lossFriendlyServerUnreachable = false

    /**
     * Account binding of the profile when a sign-in started in server loss-friendly mode, whose
     * queued progress and offline library were kept. Compared once the sign-in is confirmed.
     */
    private var accountScopeBeforeSignIn: String? = null

    private fun lossFriendlyModeEnabled(): Boolean =
        runCatching { serverLossFriendlyModeProvider() }.getOrDefault(false)

    private fun hasSyncedAccount(): Boolean =
        runCatching { syncedAccountProvider() }.getOrDefault(false)

    private fun currentAccountScope(): String? =
        runCatching { accountScopeProvider() }.getOrNull()?.takeIf(String::isNotBlank)

    /** The mode is on and the active profile's account was synced here and not signed out. */
    private fun lossFriendlyAvailable(): Boolean = lossFriendlyModeEnabled() && hasSyncedAccount()

    /**
     * Ends the offline states of server loss-friendly mode. [resumePausedWork] is false when only
     * a library response, not the server's session check or a sign-in, showed the session works.
     */
    private fun markAuthenticatedSession(resumePausedWork: Boolean = true) {
        lossFriendlySignedOut = false
        lossFriendlyServerUnreachable = false
        if (!resumePausedWork) return
        sessionConfirmedListener?.let { listener ->
            // Capture the profile now: a quick profile switch must not resume another one.
            val profileId = activeLoginProfileId()
            scope.launch {
                try {
                    listener(profileId)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("AppCoordinator", "Unable to resume work after the session was confirmed", error)
                }
            }
        }
    }

    /**
     * Remembers whose local state server loss-friendly mode kept before a sign-in, so a different
     * account signing in on this profile does not inherit it. The first capture wins until a
     * sign-in is confirmed or the profile changes.
     */
    private fun rememberAccountBeforeSignIn() {
        if (accountScopeBeforeSignIn == null && lossFriendlyModeEnabled()) {
            accountScopeBeforeSignIn = currentAccountScope()
        }
    }

    /**
     * Called once a sign-in is confirmed. When another account signed in on this profile, drops
     * what sign-out would have cleared for the previous one (queued and in-memory progress, the
     * cached library, local reading activity and its playback) before Home loads. The same
     * account keeps everything. Returns true when it dropped them.
     */
    private suspend fun discardPreviousAccountStateIfChanged(): Boolean {
        val previous = accountScopeBeforeSignIn ?: return false
        accountScopeBeforeSignIn = null
        val current = currentAccountScope() ?: return false
        if (current == previous) return false
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        _fullAudioPlayerBook.value = null
        closeAccountBoundPlayback()
        sessionHistoryStore?.clearServer(serverUrl)
        localReadingSessionHistoryStore?.clearServer(serverUrl)
        lastBrowserState = null
        // Screens keyed on the session generation drop what they cached for the previous account.
        localBooksRevisions.nextSessionGeneration()
        latestProgressByTarget.clear()
        queuedProgressByTarget.clear()
        localReadingActivity.clear()
        remoteReadingBaselines.clear()
        readingShelfOrder = emptyList()
        readingActivityServerUrl = null
        readingActivityScopeKey = null
        // A book to open or download belonged to the previous account.
        pendingPostLoginDestination = null
        try {
            repository.discardPreviousAccountState()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("AppCoordinator", "Unable to discard the previous account's local state", error)
        }
        return true
    }

    /** Asks the server about the session; any failure to get an answer counts as unavailable. */
    private suspend fun sessionStateOrUnavailable(): SessionState = try {
        loginModule()?.getSessionState() ?: repository.getSessionState()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        SessionState.Unavailable
    }

    /** A failure to reach the server at all, as opposed to an error the server returned. */
    private fun isServerUnreachableError(error: Throwable): Boolean =
        error is IOException &&
            error !is HttpRequestException &&
            error !is InvalidCredentialsException &&
            error !is LoginRateLimitedException &&
            error !is LoginVerificationException

    private fun downloadFailedMessage(book: BookSummary?): String =
        book?.let { failedBook ->
            uiText(
                R.string.error_download_failed,
                "Download failed for ${failedBook.title}.",
                failedBook.title
            )
        } ?: uiText(R.string.error_download_failed_this_title, "Download failed for this title.")

    /** A download stopped by a 401 stays failed and retryable, whether or not the session ended. */
    private fun markDownloadFailedAfterAuthError(fileId: String, book: BookSummary?) {
        epubImageLibraryDownloadCallbacks.remove(fileId)
        updateDownloadState(
            fileId = fileId,
            isDownloading = false,
            failed = true,
            message = downloadFailedMessage(book)
        )
    }

    /**
     * Derives the banner only from coordinator state, so a notice copied along with an older
     * browser state can never outlive the session condition that produced it.
     */
    private fun withOfflineSessionNotice(state: BrowserState): BrowserState {
        // The mode covers only the active profile's synced account; anything else keeps the
        // historical presentation.
        if (!lossFriendlyAvailable()) {
            return if (state.offlineSessionNotice == null) state else state.copy(offlineSessionNotice = null)
        }
        // While a lost session or an unreachable server is shown offline, reload states
        // (closeReader, loadBrowser, selectLibrary) must not look online: that would hide the
        // banner while a retry runs and offer the destructive "Log out" on the Me page in place
        // of "Sign in". Only a confirmed session ends these states.
        val offline = state.isOfflineSnapshot || lossFriendlySignedOut || lossFriendlyServerUnreachable
        val notice = when {
            !offline -> null
            lossFriendlySignedOut -> OfflineSessionNotice.SIGNED_OUT
            startupSessionCheckInFlight -> null
            // Other failures (a server error, an unexpected response) keep their own message.
            lossFriendlyServerUnreachable -> OfflineSessionNotice.SERVER_UNREACHABLE
            else -> null
        }
        return if (offline == state.isOfflineSnapshot && notice == state.offlineSessionNotice) {
            state
        } else {
            state.copy(isOfflineSnapshot = offline, offlineSessionNotice = notice)
        }
    }

    /** Shows something worth opening: libraries from a synced catalog or books on this device. */
    private fun BrowserState.hasOfflineContent(): Boolean =
        libraries.isNotEmpty() || books.isNotEmpty() || homeBooks.isNotEmpty()

    private suspend fun loadLossFriendlyCachedState(): BrowserState? = try {
        cacheModule()?.loadCachedBrowserState() ?: repository.loadCachedBrowserState()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("AppCoordinator", "Unable to load the offline library for loss-friendly mode", error)
        null
    }

    /**
     * Moves an involuntary session loss onto the synced offline library instead of the sign-in
     * screen. Returns false when the mode is off, the account was never synced here (or was
     * signed out on purpose), or nothing is cached; callers then keep the historical sign-in.
     * Never clears the session, queues, caches or account binding.
     */
    private suspend fun routeSessionLossToOfflineLibrary(
        notice: OfflineSessionNotice,
        message: String? = null,
        destination: PostLoginDestination = PostLoginDestination.Browser
    ): Boolean {
        if (!lossFriendlyAvailable()) return false
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        val base = lastBrowserState?.takeIf { current ->
            serverUrl.isBlank() || current.serverUrl.isBlank() || serverUrlsMatch(current.serverUrl, serverUrl)
        }?.takeIf { it.hasOfflineContent() }
            ?: loadLossFriendlyCachedState()?.takeIf { it.hasOfflineContent() }
            ?: return false
        when (notice) {
            OfflineSessionNotice.SIGNED_OUT -> lossFriendlySignedOut = true
            OfflineSessionNotice.SERVER_UNREACHABLE -> lossFriendlyServerUnreachable = true
        }
        // The offline library belongs to this account; keep it reachable for later refreshes.
        allowCachedLoginFallback = true
        // Every caller has finished any account transition. Offline routing never reaches
        // loadBrowser(), which is otherwise what re-enables progress recording.
        acceptAudioProgress = true
        pendingPostLoginDestination = destination
        showBrowser(
            base.copy(
                isRefreshing = false,
                isLoadingLibraries = false,
                isLoadingBooks = false,
                isCatalogSyncing = false,
                isOfflineSnapshot = true,
                message = message ?: base.message
            )
        )
        return true
    }

    /** Single-flight guard so a burst of image/detail/download 401s confirms the session only once. */
    private val sessionLossCheckInFlight = AtomicBoolean(false)

    /**
     * Confirms the session after a stray 401. Returns null when another 401 is already
     * confirming it, which decides what to show, or when the profile changed during the check,
     * so the answer no longer applies to the active profile.
     */
    private suspend fun confirmSessionOnce(): SessionState? {
        if (!sessionLossCheckInFlight.compareAndSet(false, true)) return null
        try {
            val profileId = activeLoginProfileId()
            val state = sessionStateOrUnavailable()
            return state.takeIf { activeLoginProfileId() == profileId }
        } finally {
            sessionLossCheckInFlight.set(false)
        }
    }

    /**
     * Server loss-friendly handling of a 401 from a secondary request (covers, details, ratings).
     * One stray 401 must not sign a valid session out, so the session is confirmed first.
     * Returns true when the loss was handled without the sign-in screen.
     */
    private suspend fun handleSecondarySessionLoss(): Boolean {
        if (!lossFriendlyAvailable()) return false
        if (lossFriendlySignedOut && lastBrowserState?.isOfflineSnapshot == true) return true
        return when (confirmSessionOnce()) {
            null, SessionState.Authenticated -> true
            SessionState.Unauthenticated ->
                routeSessionLossToOfflineLibrary(OfflineSessionNotice.SIGNED_OUT)
            SessionState.Unavailable ->
                routeSessionLossToOfflineLibrary(OfflineSessionNotice.SERVER_UNREACHABLE)
        }
    }

    /** Sign-in screen action: open the synced offline library while signed out. */
    fun openOfflineLibrary() {
        scope.launch {
            if (_screen.value !is AppScreen.Login) return@launch
            if (!routeSessionLossToOfflineLibrary(OfflineSessionNotice.SIGNED_OUT)) {
                (_screen.value as? AppScreen.Login)?.let { current ->
                    _screen.value = current.copy(
                        offlineLibraryAvailable = false,
                        message = uiText(
                            R.string.error_offline_session_library_unavailable,
                            "No offline library is saved on this device for this account yet."
                        )
                    )
                }
            }
        }
    }

    // endregion

    private suspend fun recoverExpiredSession() {
        if (_screen.value is AppScreen.Login) {
            return
        }
        if (handleSecondarySessionLoss()) {
            return
        }
        allowCachedLoginFallback = false
        showLogin(
            message = uiText(
            R.string.error_session_expired_continue,
            "Your session expired. Sign in again to continue."
        ),
            destination = PostLoginDestination.Browser
        )
    }

    private fun isMissingLocalReaderError(error: Throwable): Boolean =
        error is UserFacingException && (
            error.reason == UserFacingReason.LOCAL_READER_UNAVAILABLE ||
                legacyMissingLocalReaderMessage(error.message.orEmpty())
            )

    /** Keeps compatibility with callers/tests that construct plain [UserFacingException]s. */
    private fun legacyMissingLocalReaderMessage(message: String): Boolean =
        message.contains("Download it first or reconnect to the server.") ||
            message.contains("missing both a local file and a playable stream.") ||
            message.contains("does not expose a readable local file or stream.")

    private fun isCapabilityUnavailableError(error: Throwable): Boolean =
        error is UserFacingException && (
            error.reason == UserFacingReason.CAPABILITY_UNAVAILABLE ||
                error.message?.contains("not available") == true
            )

    private fun userMessage(error: Throwable, fallback: String): String {
        return when (error) {
            is AuthenticationRequiredException -> uiText(R.string.error_session_expired, "Your session expired. Sign in again.")
            is InvalidCredentialsException -> uiText(R.string.error_invalid_credentials, "The username or password was not accepted.")
            is LoginRateLimitedException -> uiText(
                R.string.error_login_rate_limited,
                "The server is rate limiting sign-in attempts. Try again shortly."
            )
            is LoginVerificationException -> uiText(
                R.string.error_login_not_confirmed,
                "The server did not confirm the new sign-in. Check the server and try again."
            )
            is UserFacingException -> {
                val message = error.message.orEmpty()
                when {
                    message == AUDIO_OPEN_CANCELLED_MESSAGE -> uiText(
                        R.string.notif_audio_open_cancelled,
                        AUDIO_OPEN_CANCELLED_MESSAGE
                    )
                    // Parser errors are produced without a Context; localize them here, where
                    // the coordinator's UI context is available, keeping the English fallback.
                    message == "BookOrbit returned no audiobook asset identity." -> uiText(
                        R.string.perror_audiobook_asset_identity_missing,
                        message
                    )
                    message == "The server returned malformed data while trying to load smart scopes." -> uiText(
                        R.string.perror_smart_scopes_malformed,
                        message
                    )
                    message.startsWith("The server returned malformed data while trying to ") -> uiText(
                        R.string.perror_malformed_data,
                        message
                    )
                    else -> error.message ?: fallback
                }
            }
            is HttpRequestException -> when {
                error.code == 404 -> uiText(R.string.error_not_found, "The server could not find the requested content.")
                error.code == 429 -> uiText(R.string.error_rate_limited, "The server is rate limiting requests. Try again shortly.")
                error.code in 500..599 -> uiText(
                    R.string.error_server_failed_action,
                    "The server failed while trying to ${error.action}.",
                    error.action
                )
                else -> uiText(
                    R.string.error_server_could_not_action,
                    "The server could not ${error.action}.",
                    error.action
                )
            }
            is UnknownHostException -> uiText(R.string.error_host_unresolved, "The server host could not be resolved.")
            is SocketTimeoutException -> uiText(R.string.error_timeout, "The server took too long to respond.")
            is SSLException -> uiText(R.string.error_tls_invalid, "The server's TLS configuration could not be validated.")
            is IOException -> uiText(R.string.error_network_interrupted, "A network error interrupted the request.")
            else -> fallback
        }
    }

    private fun logProgressWarning(message: String, error: Throwable) {
        runCatching { Log.w("ProgressSync", message, error) }
    }

    fun onProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) {
        recordProgress(book, position, pageIndex, progressPercent, markCompletedComicAsRead = false)
    }

    fun onContinuousComicProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) {
        recordProgress(book, position, pageIndex, progressPercent, markCompletedComicAsRead = true)
    }

    private fun recordProgress(
        book: BookSummary,
        position: Long,
        pageIndex: Int,
        progressPercent: Float?,
        markCompletedComicAsRead: Boolean
    ) {
        val isEpub = book.mediaKind == MediaKind.EPUB
        if (isEpub) {
            ProgressSyncDiagnostics.log(
                "coordinator_received percent=${progressPercent ?: "missing"} " +
                    "locator_cfi_present=${epubBookmarkCfiFromLocatorJson(book.readerLocatorJson.orEmpty()) != null} " +
                    "accepting_progress=$acceptAudioProgress"
            )
        }
        if (!acceptAudioProgress) return
        if ((_screen.value as? AppScreen.Reader)?.readerState?.launchMode == ReaderLaunchMode.PREVIEW) {
            if (isEpub) ProgressSyncDiagnostics.log("coordinator_skipped reason=preview")
            return
        }
        val key = book.progressKey()
        val observedAt = System.currentTimeMillis()
        val activityServerUrl = lastBrowserState?.serverUrl
        if (!activityServerUrl.isNullOrBlank()) {
            useReadingActivityServer(activityServerUrl)
        }
        val activityBooks = lastBrowserState?.let { browser ->
            browser.homeBooks + browser.homeShelves.booksBySection[HomeSection.CURRENTLY_READING].orEmpty()
        }.orEmpty()
        val orderingAt = if (!activityServerUrl.isNullOrBlank()) {
            nextReadingActivityOrder(observedAt, activityBooks, localReadingActivity.values)
        } else observedAt
        val progress = PendingProgress(
            book = book,
            position = position,
            pageIndex = pageIndex,
            progressPercent = progressPercent,
            observedAtMillis = observedAt,
            orderingAtMillis = orderingAt
        )
        // Keep this assignment outside the coroutine. A reader can be closed immediately
        // after a page callback, and closeReader must still be able to flush this update.
        latestProgressByTarget[key] = progress
        if (!activityServerUrl.isNullOrBlank()) {
            localReadingActivity[book.readingActivityKey()] = progress.orderingAtMillis
            remoteReadingBaselines.remove(book.readingActivityKey())
        }
        scope.launch {
            saveActiveReader(
                book.copy(
                    progressPositionMs = position.takeIf { it > 0L } ?: book.progressPositionMs,
                    progressPageIndex = if (book.mediaKind == MediaKind.EPUB) pageIndex else {
                        pageIndex.takeIf { it > 0 } ?: book.progressPageIndex
                    },
                    progressPercent = progressPercent ?: book.progressPercent,
                    readStatus = readingStatusAfterProgress(progressPercent)
                )
            )
            lastBrowserState?.let { browser ->
                lastBrowserState = browser.copy(
                    books = mergeKnownProgress(browser.books, browser.selectedLibraryId),
                    homeBooks = mergeKnownProgress(browser.homeBooks, null),
                    homeShelves = mergeKnownProgress(browser.homeShelves)
                )
            }
            if (!activityServerUrl.isNullOrBlank()) {
                lastBrowserState?.let { rememberReadingShelfOrder(activityServerUrl, it.homeBooks) }
            }
            val shouldQueueProgress =
                acceptAudioProgress &&
                    ProgressQueuePolicy.shouldQueue(progress.toSnapshot(), queuedProgressByTarget[key]?.toSnapshot())
            if (isEpub) {
                ProgressSyncDiagnostics.log(
                    "coordinator_decision percent=${progress.progressPercent ?: progress.book.progressPercent ?: "missing"} " +
                        "should_queue=$shouldQueueProgress"
                )
            }
            var completionProgressReady = !shouldQueueProgress
            if (shouldQueueProgress) {
                if (!activityServerUrl.isNullOrBlank()) {
                    persistReadingActivitySafely(activityServerUrl, progress)
                }
                try {
                    queueProgress(key, progress)
                    completionProgressReady = true
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    logProgressWarning("Unable to queue reading progress", error)
                }
            }
            val isCompletedComic = markCompletedComicAsRead && book.mediaKind == MediaKind.COMIC &&
                progressPercent?.let { it >= 99.5f } == true
            if (completionProgressReady && isCompletedComic) {
                try {
                    val syncResult = readingProgressModule()?.syncPendingProgress() ?: repository.syncPendingProgress()
                    if (syncResult == SyncAttemptResult.Success) markBookAsRead(book)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    logProgressWarning("Unable to sync completed comic before marking it read", error)
                }
            }
        }
    }

    fun onPreviewProgress(book: BookSummary, position: Long, pageIndex: Int, progressPercent: Float?) {
        val reader = _screen.value as? AppScreen.Reader ?: return
        if (reader.readerState.launchMode != ReaderLaunchMode.PREVIEW) {
            onProgress(book, position, pageIndex, progressPercent)
            return
        }
        _screen.value = AppScreen.Reader(
            reader.readerState.copy(launchMode = ReaderLaunchMode.NORMAL)
        )
        onProgress(book, position, pageIndex, progressPercent)
    }

    fun minimizeAudioReader() {
        val reader = (_screen.value as? AppScreen.Reader)?.readerState ?: return
        if (reader.book.mediaKind != MediaKind.AUDIO) return
        lastBrowserState?.let { browser ->
            navigateToBrowser(
                browser.copy(
                    books = mergeKnownProgress(browser.books, browser.selectedLibraryId),
                    homeBooks = mergeKnownProgress(browser.homeBooks, null)
                )
            )
        } ?: loadBrowser()
    }

    fun openAudioPlayer(book: BookSummary) {
        _fullAudioPlayerBook.value = book
    }

    fun closeAudioPlayer() {
        _fullAudioPlayerBook.value = null
    }

    fun onAudioPlaybackProgress(
        book: BookSummary,
        position: Long,
        progressPercent: Float?,
        launchMode: ReaderLaunchMode
    ) {
        if (launchMode == ReaderLaunchMode.PREVIEW) return
        onProgress(book, position, 0, progressPercent)
    }

    fun onAudioPlaybackClosed(book: BookSummary, launchMode: ReaderLaunchMode) {
        scope.launch {
            if (launchMode == ReaderLaunchMode.NORMAL) {
                val key = book.progressKey()
                latestProgressByTarget[key]?.let { progress ->
                    lastBrowserState?.serverUrl?.takeIf(String::isNotBlank)?.let { serverUrl ->
                        persistReadingActivitySafely(serverUrl, progress)
                    }
                    if (ProgressQueuePolicy.isMeaningfullyDifferent(
                            progress.toSnapshot(),
                            queuedProgressByTarget[key]?.toSnapshot()
                        )
                    ) {
                        queueProgress(key, progress)
                    }
                }
                syncPendingProgressInBackground()
            }
            clearActiveReader()
        }
    }

    fun onAudioPlaybackFailed(book: BookSummary, message: String) {
        scope.launch {
            clearActiveReader()
            val browser = lastBrowserState
            if (browser != null) {
                navigateToBrowser(
                    browser.copy(
                        books = mergeKnownProgress(browser.books, browser.selectedLibraryId),
                        homeBooks = mergeKnownProgress(browser.homeBooks, null),
                        message = uiText(
                            R.string.error_unable_open_with_readium,
                            "Unable to open ${book.title} with Readium. $message",
                            book.title,
                            message
                        )
                    )
                )
            } else {
                loadBrowser()
            }
        }
    }

    fun closeReader() {
        val reader = _screen.value as? AppScreen.Reader
        lastBrowserState?.let { browser ->
            navigateToBrowser(
                browser.copy(
                    books = mergeKnownProgress(browser.books, browser.selectedLibraryId),
                    homeBooks = mergeKnownProgress(browser.homeBooks, null),
                    homeShelves = mergeKnownProgress(browser.homeShelves),
                    isRefreshing = true,
                    isLoadingLibraries = true,
                    isLoadingBooks = true,
                    isOfflineSnapshot = false,
                    message = null
                )
            )
        } ?: run {
            _screen.value = AppScreen.Loading
        }
        scope.launch {
            if (reader?.readerState?.launchMode != ReaderLaunchMode.PREVIEW) {
                try {
                    try {
                        flushReaderProgress(reader)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        logProgressWarning("Unable to flush reader progress while closing", error)
                    }
                    // Try to publish before clearing the active reader. WorkManager remains
                    // the fallback for offline/transient failures.
                    try {
                        readingProgressModule()?.syncPendingProgress() ?: repository.syncPendingProgress()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        logProgressWarning("Unable to sync queued progress while closing", error)
                    }
                } finally {
                    withContext(NonCancellable) {
                        try {
                            clearActiveReader()
                        } catch (error: Exception) {
                            logProgressWarning("Unable to clear active reader while closing", error)
                        }
                    }
                }
            }
            loadBrowser()
        }
    }

    private fun catalogBrowserState(
        serverUrl: String,
        libraries: List<LibrarySummary>,
        libraryId: String,
        page: LibraryBooksPage,
        homeBooks: List<BookSummary>? = null,
        homeShelves: HomeShelfData? = null,
        homeShelfPreferences: HomeShelfPreferences? = null,
        pendingProgressCount: Int,
        isRefreshing: Boolean,
        isCatalogSyncing: Boolean,
        hasLoadedCatalogPage: Boolean = true
    ): BrowserState {
        val transient = lastBrowserState
        val catalogRootTargetId = bookCatalogModule()?.catalogRootTargetId
        return BrowserState(
            serverUrl = serverUrl,
            libraries = libraries,
            selectedLibraryId = libraryId,
            books = mergeKnownProgress(page.items, libraryId),
            homeBooks = mergeKnownProgress(homeBooks ?: transient?.homeBooks.orEmpty(), null),
            homeShelves = mergeKnownProgress(
                homeShelves ?: transient?.homeShelves ?: HomeShelfData()
            ),
            homeShelfPreferences = homeShelfPreferences
                ?: transient?.homeShelfPreferences
                ?: HomeShelfPreferences(),
            booksTotal = page.total,
            booksSeriesTotal = page.seriesTotal,
            booksPage = page.page ?: 0,
            booksPageSize = page.size,
            isCatalogComplete = page.isComplete,
            hasLoadedCatalogPage = hasLoadedCatalogPage,
            isCatalogSyncing = isCatalogSyncing,
            catalogRefreshedAtMillis = page.refreshedAtMillis,
            libraryJumpBuckets = page.jumpBuckets,
            catalogNavigationEntries = if (catalogRootTargetId != null && libraryId != catalogRootTargetId) {
                libraries.map { library -> CatalogNavigationEntry(library.id, library.name, library.id) }
            } else {
                page.navigationEntries
            },
            catalogNavigationEntriesByTargetId = if (catalogRootTargetId != null && libraryId != catalogRootTargetId) {
                mapOf(libraryId to page.navigationEntries)
            } else {
                emptyMap()
            },
            catalogFeedTitle = page.title,
            activeCatalogTargetId = libraryId.takeIf { catalogRootTargetId != null && it != catalogRootTargetId },
            catalogRootTargetId = catalogRootTargetId,
            catalogNavigationStack = if (catalogRootTargetId != null && libraryId != catalogRootTargetId) {
                listOf(CatalogNavigationTarget(libraryId, libraries.firstOrNull { it.id == libraryId }?.name.orEmpty()))
            } else {
                emptyList()
            },
            isRefreshing = isRefreshing,
            isLoadingLibraries = false,
            isLoadingBooks = false,
            downloadingFileIds = transient?.downloadingFileIds.orEmpty(),
            queuedDownloadFileIds = transient?.queuedDownloadFileIds.orEmpty(),
            downloadProgressByFileId = transient?.downloadProgressByFileId.orEmpty(),
            failedDownloadFileIds = transient?.failedDownloadFileIds.orEmpty(),
            downloadBooksByFileId = transient?.downloadBooksByFileId.orEmpty(),
            downloadMetadataByFileId = transient?.downloadMetadataByFileId
                ?: restoredInterruptedDownloads,
            localFilePathOverrides = transient?.localFilePathOverrides.orEmpty(),
            localBooksRevision = transient?.localBooksRevision ?: 0,
            debugPendingProgressCount = pendingProgressCount,
            isOfflineSnapshot = false
        )
    }

    private fun showBrowser(state: BrowserState) {
        val profileScopedState = withOfflineSessionNotice(state).withLocalReadingActivity().copy(
            profileId = serverProfileStore?.activeId() ?: state.profileId,
            sessionGeneration = sessionGeneration,
            localBooksRevision = localBooksRevision,
            localCopyRemovedAtRevision = localBooksRevisions.removedAt
        )
        val restored = restoredInterruptedDownloads
        val reconciledDownloads = reconciledActiveDownloadsByFileId
        val next = if (restored.isEmpty() && reconciledDownloads.isEmpty()) {
            profileScopedState
        } else {
            profileScopedState.copy(
                downloadingFileIds = state.downloadingFileIds + reconciledDownloads.keys,
                downloadBooksByFileId = state.downloadBooksByFileId + reconciledDownloads,
                failedDownloadFileIds = state.failedDownloadFileIds + restored.keys,
                downloadMetadataByFileId = state.downloadMetadataByFileId + restored
            )
        }
        lastBrowserState = next

        if (
            _screen.value is AppScreen.ReaderLoading ||
            _screen.value is AppScreen.Reader
        ) {
            return
        }
        _screen.value = AppScreen.Browser(browserState = next)
    }

    private fun navigateToBrowser(state: BrowserState) {
        val removedAt = localBooksRevisions.removedAt
        val next = withOfflineSessionNotice(state).withLocalReadingActivity().let { scoped ->
            if (
                scoped.sessionGeneration == sessionGeneration &&
                scoped.localBooksRevision == localBooksRevision &&
                scoped.localCopyRemovedAtRevision == removedAt
            ) {
                scoped
            } else {
                scoped.copy(
                    sessionGeneration = sessionGeneration,
                    localBooksRevision = localBooksRevision,
                    localCopyRemovedAtRevision = removedAt
                )
            }
        }
        lastBrowserState = next
        _screen.value = AppScreen.Browser(browserState = next)
    }

    private fun updateLocalFileState(
        fileId: String,
        localPath: String?,
        downloadedSourceUpdatedAtMillis: Long? = null
    ) {
        val current = lastBrowserState ?: return
        val nextOverrides = current.localFilePathOverrides + (fileId to localPath)
        val revision = nextLocalBooksRevision(current)
        if (localPath == null) {
            localBooksRevisions.removed(listOf(fileId), revision)
        } else {
            localBooksRevisions.downloaded(fileId)
        }
        showBrowser(
            current.copy(
                books = current.books.map { book ->
                    if (book.fileId == fileId) {
                        book.copy(
                            localPath = localPath,
                            downloadedSourceUpdatedAtMillis = downloadedSourceUpdatedAtMillis
                        )
                    } else {
                        book
                    }
                },
                homeBooks = current.homeBooks.map { book ->
                    if (book.fileId == fileId) {
                        book.copy(
                            localPath = localPath,
                            downloadedSourceUpdatedAtMillis = downloadedSourceUpdatedAtMillis
                        )
                    } else {
                        book
                    }
                },
                localFilePathOverrides = nextOverrides,
                localBooksRevision = revision
            )
        )
    }

    /**
     * Moves [localBooksRevision] on and returns it. It goes above [shown]'s revision too, so the
     * local-books shelf reloads even for a state that reached the screen without being stamped.
     */
    private fun nextLocalBooksRevision(shown: BrowserState): Int =
        localBooksRevisions.next(shown.localBooksRevision)

    private fun clearLocalFileStates(fileIds: Set<String>, message: String?) {
        val current = lastBrowserState ?: return
        val nextOverrides = current.localFilePathOverrides + fileIds.associateWith { null }
        val revision = nextLocalBooksRevision(current)
        localBooksRevisions.removed(fileIds, revision)
        showBrowser(
            current.copy(
                books = current.books.map { book ->
                    if (book.fileId in fileIds) book.copy(localPath = null) else book
                },
                homeBooks = current.homeBooks.map { book ->
                    if (book.fileId in fileIds) book.copy(localPath = null) else book
                },
                localFilePathOverrides = nextOverrides,
                localBooksRevision = revision,
                message = message ?: current.message
            )
        )
    }

    private fun mergeKnownProgress(books: List<BookSummary>, libraryId: String?): List<BookSummary> {
        val merged = books.map { book ->
            val progress = latestProgressByTarget[book.progressKey()]
                ?: latestProgressByTarget.values.firstOrNull { it.book.id == book.id }
                ?: return@map book
            book.copy(
                progressPositionMs = progress.position.takeIf { it > 0L } ?: book.progressPositionMs,
                progressPageIndex = progress.pageIndex.takeIf { it > 0 } ?: book.progressPageIndex,
                progressPercent = progress.progressPercent ?: book.progressPercent,
                progressLabel = progress.progressPercent?.let { "${it}%" } ?: book.progressLabel,
                lastReadAtMillis = progress.orderingAtMillis,
                readStatus = readingStatusAfterProgress(progress.progressPercent),
                isRead = progress.progressPercent?.let { it >= 99.5f } ?: book.isRead
            )
        }
        val existingIds = merged.mapTo(mutableSetOf()) { it.id }
        val recentBooks = latestProgressByTarget.values
            .asSequence()
            .filter { progress ->
                progress.book.id !in existingIds &&
                    (libraryId == null || progress.book.libraryId == libraryId)
            }
            .sortedByDescending { it.orderingAtMillis }
            .map { progress ->
                progress.book.copy(
                    progressPositionMs = progress.position.takeIf { it > 0L } ?: progress.book.progressPositionMs,
                    progressPageIndex = progress.pageIndex.takeIf { it > 0 } ?: progress.book.progressPageIndex,
                    progressPercent = progress.progressPercent ?: progress.book.progressPercent,
                    progressLabel = progress.progressPercent?.let { "${it}%" } ?: progress.book.progressLabel,
                    lastReadAtMillis = progress.orderingAtMillis,
                    readStatus = readingStatusAfterProgress(progress.progressPercent),
                    isRead = progress.progressPercent?.let { it >= 99.5f } ?: progress.book.isRead
                )
            }
            .toList()
        return applyLocalReadingActivity(merged + recentBooks)
    }

    /**
     * Returns the same list, and the same book instances, when nothing changed. This runs on every
     * browser update, and fresh instances defeat Compose skipping and turn every list comparison
     * into a deep one.
     */
    private fun applyLocalReadingActivity(books: List<BookSummary>): List<BookSummary> {
        val ranks = readingShelfOrder.withIndex().associate { it.value to it.index }
        var changed = false
        val updated = books.map { book ->
            val tieOrder = ranks[book.readingActivityKey()]
            val orderedBook = if (book.currentlyReadingTieOrder == tieOrder) {
                book
            } else {
                book.copy(currentlyReadingTieOrder = tieOrder)
            }
            applyPersistedReadingActivity(listOf(orderedBook), localReadingActivity).single()
                .also { if (it !== book) changed = true }
        }
        return if (changed) updated else books
    }

    private fun BrowserState.withLocalReadingActivity(): BrowserState {
        if (readingActivityServerUrl != serverUrl || readingActivityScopeKey != activityScopeKey(serverUrl)) return this
        val activityBooks = applyLocalReadingActivity(books)
        val activityHomeBooks = applyLocalReadingActivity(homeBooks)
        if (activityBooks === books && activityHomeBooks === homeBooks) return this
        return copy(books = activityBooks, homeBooks = activityHomeBooks)
    }

    private fun mergeKnownProgress(shelves: HomeShelfData): HomeShelfData = shelves.copy(
        booksBySection = shelves.booksBySection.mapValues { (section, books) ->
            val merged = mergeKnownProgress(books, null)
            if (section == HomeSection.CURRENTLY_READING) orderCurrentlyReadingByActivity(merged) else merged
        },
        seriesBySection = shelves.seriesBySection.mapValues { (_, books) ->
            mergeKnownProgress(books, null)
        }
    )

    private fun readingStatusAfterProgress(progressPercent: Float?): BookReadStatus = when {
        progressPercent != null && progressPercent >= 99.5f -> BookReadStatus.READ
        else -> BookReadStatus.READING
    }

    private fun List<BookSummary>.onlyFrom(libraries: List<LibrarySummary>): List<BookSummary> {
        val libraryIds = libraries.mapTo(mutableSetOf()) { it.id }
        return filter { it.libraryId in libraryIds }
    }

    private fun List<BookSummary>.replaceLibrary(
        libraryId: String,
        replacement: List<BookSummary>
    ): List<BookSummary> {
        return (filterNot { it.libraryId == libraryId } + replacement)
            .distinctBy { it.id }
    }

    private fun resetTransientState(clearBrowserState: Boolean) {
        catalogLoadJob?.cancel()
        catalogLoadJob = null
        downloadScheduler.cancelAll()
        reconciledActiveDownloadsByFileId = emptyMap()
        latestProgressByTarget.clear()
        queuedProgressByTarget.clear()
        localReadingActivity.clear()
        remoteReadingBaselines.clear()
        readingShelfOrder = emptyList()
        readingActivityServerUrl = null
        readingActivityScopeKey = null
        pendingPostLoginDestination = null
        loginRefreshInFlight = false
        loginSubmitInFlight = false
        serverSignInVerificationJob?.cancel()
        serverSignInVerificationJob = null
        allowCachedLoginFallback = true
        // A signed-out notice belongs to the profile/session that lost it.
        lossFriendlySignedOut = false
        lossFriendlyServerUnreachable = false
        accountScopeBeforeSignIn = null
        // The next account may share this profile's server URL and ID; screens must not reuse
        // what they cached for the previous one.
        localBooksRevisions.nextSessionGeneration()
        if (clearBrowserState) {
            lastBrowserState = null
        }
    }

    private suspend fun showLogin(
        message: String,
        destination: PostLoginDestination,
        savedUsernameOverride: String? = null,
        savedPasswordOverride: String? = null
    ) {
        pendingPostLoginDestination = destination
        rememberAccountBeforeSignIn()
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        val savedCredentials = currentSavedLoginCredentials()
        val savedUsername = savedUsernameOverride ?: savedCredentials?.username
        val savedPassword = savedPasswordOverride ?: savedCredentials?.password
        val loginScreen = AppScreen.Login(
            serverUrl = serverUrl,
            providerId = providerIdForLogin(serverUrl, serverProfileStore?.readAll().orEmpty()),
            message = message,
            savedUsername = savedUsername,
            savedPassword = savedPassword,
            rememberCredentials = savedUsername != null && !savedPassword.isNullOrBlank(),
            offlineLibraryAvailable = hasSyncedAccount()
        )
        oidcAvailabilityJob?.cancel()
        oidcAvailabilityJob = null
        _screen.value = loginScreen
        if (loginScreen.providerId == PROVIDER_AUDIOBOOKSHELF) {
            val expectedProfileId = activeLoginProfileId()
            oidcAvailabilityJob = scope.launch {
                val available = try {
                    bookOrbitOidcModule()?.loadProviders()?.any { it.enabled } == true
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    false
                }
                val latest = _screen.value as? AppScreen.Login ?: return@launch
                if (latest.serverUrl != loginScreen.serverUrl ||
                    latest.providerId != loginScreen.providerId ||
                    activeLoginProfileId() != expectedProfileId
                ) {
                    return@launch
                }
                _screen.value = latest.copy(oidcSignInAvailable = available)
            }
        }
    }

    private fun showStartup(message: String) {
        if (_screen.value is AppScreen.Startup) {
            _screen.value = AppScreen.Startup(message)
        }
    }

    private fun ServerCheckResult.isConnectivityFailure(): Boolean =
        this == ServerCheckResult.UnreachableHost ||
            this == ServerCheckResult.Timeout ||
            this == ServerCheckResult.NetworkFailure

    private suspend fun continueOpdsConnection() {
        when (loginModule()?.getSessionState() ?: repository.getSessionState()) {
            SessionState.Authenticated -> {
                allowCachedLoginFallback = true
                loadBrowser()
            }
            SessionState.Unauthenticated -> {
                allowCachedLoginFallback = false
                if (!trySavedCredentialLogin(PostLoginDestination.Browser)) {
                    showLogin(
                        message = uiText(
                            R.string.opds_login_required,
                            "This feed requires authentication. Sign in with the OPDS account credentials."
                        ),
                        destination = PostLoginDestination.Browser
                    )
                }
            }
            SessionState.Unavailable -> {
                allowCachedLoginFallback = true
                showLogin(
                    message = uiText(
                        R.string.error_server_unavailable_retry_login,
                        "The server is unavailable. Keep the login page open or retry when the connection recovers."
                    ),
                    destination = PostLoginDestination.Browser
                )
            }
        }
    }

    private fun serverSetupFailure(
        serverUrl: String,
        result: ServerCheckResult,
        providerId: String = PROVIDER_BOOKORBIT,
        serverName: String = ""
    ): AppScreen.ServerSetup? {
        val message = when (result) {
            ServerCheckResult.Reachable -> return null
            ServerCheckResult.MalformedUrl -> uiText(
                R.string.setup_invalid_server_url,
                invalidServerUrlMessage()
            )
            ServerCheckResult.UnreachableHost -> uiText(
                R.string.setup_error_host_unresolved,
                "The server host could not be resolved."
            )
            ServerCheckResult.Timeout -> uiText(
                R.string.setup_error_timeout,
                "The server took too long to respond. Retry or check the network."
            )
            ServerCheckResult.TlsFailure -> uiText(
                R.string.setup_error_tls,
                "The server TLS certificate could not be validated."
            )
            ServerCheckResult.Redirected -> uiText(
                R.string.setup_error_redirected,
                "The server redirected this URL. Enter the final base URL directly."
            )
            ServerCheckResult.HttpFailure -> uiText(
                R.string.setup_error_http,
                "The server responded, but the base URL did not open correctly."
            )
            ServerCheckResult.NetworkFailure -> uiText(
                R.string.setup_error_network,
                "Unable to reach that server. Check the URL and try again."
            )
        }
        return AppScreen.ServerSetup(
            serverUrl = serverUrl,
            serverName = serverName,
            message = message,
            providerId = providerId
        )
    }

    private suspend fun resumeAfterLogin() {
        // A sign-in after an expired session skips sign-out, and it may be another account on the
        // same server and profile; screens must not reuse what they cached for the last one.
        localBooksRevisions.nextSessionGeneration()
        discardPreviousAccountStateIfChanged()
        markAuthenticatedSession()
        val destination = pendingPostLoginDestination
        pendingPostLoginDestination = null
        when (destination) {
            PostLoginDestination.Browser, null -> loadBrowser()
            is PostLoginDestination.SelectLibrary -> selectLibrary(destination.libraryId)
            is PostLoginDestination.OpenBook -> openBook(
                destination.book,
                destination.launchMode,
                openAtPublicationEnd = destination.openAtPublicationEnd,
                seriesBooksSeed = destination.seriesBooksSeed
            )
            is PostLoginDestination.DownloadBook -> downloadBook(destination.book)
        }
    }

    /**
     * Forgets the progress this session remembered for a file whose open followed the server's
     * page over this device's own. Remembered as queued, a close back on that older page would
     * look unchanged and never be queued, and the server would keep the other device's page.
     * Progress not yet sent stays in the provider's queue; at worst a page is uploaded twice.
     * Only that file's entries go, so another file of the book, such as its audiobook, keeps a
     * position it hasn't queued yet.
     */
    private fun forgetRememberedProgress(key: BookProgressKey) {
        latestProgressByTarget.remove(key)
        queuedProgressByTarget.remove(key)
    }

    private suspend fun flushReaderProgress(reader: AppScreen.Reader?) {
        reader ?: return
        val key = reader.readerState.book.progressKey()
        val progress = latestProgressByTarget[key] ?: return
        lastBrowserState?.serverUrl?.takeIf(String::isNotBlank)?.let { serverUrl ->
            persistReadingActivitySafely(serverUrl, progress)
        }
        if (ProgressQueuePolicy.isMeaningfullyDifferent(progress.toSnapshot(), queuedProgressByTarget[key]?.toSnapshot())) {
            queueProgress(key, progress)
        }
    }

    private suspend fun queueProgress(key: BookProgressKey, progress: PendingProgress) {
        val book = progress.book
        val isEpub = book.mediaKind == MediaKind.EPUB
        val percent = progress.progressPercent ?: book.progressPercent
        val cfiPresent = epubBookmarkCfiFromLocatorJson(book.readerLocatorJson.orEmpty()) != null
        if (isEpub) {
            ProgressSyncDiagnostics.log("coordinator_queue_start percent=${percent ?: "missing"} locator_cfi_present=$cfiPresent")
        }
        try {
            (readingProgressModule() ?: resolveProviderReadingProgressModule(repository)).queueProgress(
                book = book,
                position = progress.position,
                pageIndex = progress.pageIndex,
                progressPercent = progress.progressPercent
            )
            queuedProgressByTarget[key] = progress
            if (readingProgressModule()?.refreshesLocalBooksHomeAfterProgress == true) {
                lastBrowserState?.let { browser ->
                    showBrowser(browser.copy(localBooksRevision = nextLocalBooksRevision(browser)))
                }
            }
            if (isEpub) ProgressSyncDiagnostics.log("coordinator_queue_complete percent=${percent ?: "missing"}")
        } catch (error: Exception) {
            if (isEpub) ProgressSyncDiagnostics.log("coordinator_queue_failed class=${error.javaClass.simpleName}")
            throw error
        }
    }

    private fun PendingProgress.toSnapshot(): ProgressSnapshot {
        return ProgressSnapshot(
            mediaKind = book.mediaKind,
            positionMs = position,
            pageIndex = pageIndex,
            progressPercent = progressPercent,
            observedAtMillis = observedAtMillis
        )
    }

    private fun BookSummary.progressKey(): BookProgressKey {
        return BookProgressKey(
            bookId = id,
            fileId = fileId,
            mediaKind = mediaKind
        )
    }

    private suspend fun activeFormatScope(): String {
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        val providerId = serverProfileStore?.active()?.providerId ?: PROVIDER_BOOKORBIT
        return "$providerId|$serverUrl"
    }

    private fun BookSummary.readingActivityKey() = ReadingActivityKey(libraryId, id)

    private fun activityScopeKey(serverUrl: String): String? =
        uiContext?.let { context ->
            resolveEpubReaderScope(context, serverUrl)?.let(::epubReaderPersistenceScopePrefix)
        } ?: serverUrl.takeIf { repository.supportsLocalReadingActivity }

    private fun useReadingActivityServer(serverUrl: String) {
        val scopeKey = activityScopeKey(serverUrl)
        if (readingActivityServerUrl != serverUrl || readingActivityScopeKey != scopeKey) {
            localReadingActivity.clear()
            remoteReadingBaselines.clear()
            readingShelfOrder = emptyList()
            readingActivityServerUrl = serverUrl
            readingActivityScopeKey = scopeKey
        }
    }

    private suspend fun loadLocalReadingActivity(serverUrl: String) {
        readingActivityMutex.withLock {
            useReadingActivityServer(serverUrl)
            if (repository.supportsLocalReadingActivity) {
                repository.loadReadingActivityValues(serverUrl).forEach { (key, value) ->
                    val current = localReadingActivity[key]
                    if (current == null || value.timestamp >= current) {
                        localReadingActivity[key] = value.timestamp
                        if (value.localBaseline == null) remoteReadingBaselines.remove(key)
                        else remoteReadingBaselines[key] = value.localBaseline
                    }
                }
                readingShelfOrder = repository.loadReadingShelfOrder(serverUrl)
            } else {
                val scopeKey = readingActivityScopeKey ?: return@withLock
                sharedReadingActivityStore?.read(scopeKey)?.forEach { (key, timestamp) ->
                    localReadingActivity[key] = timestamp
                }
            }
        }
    }

    private suspend fun reconcileServerReadingActivity(serverUrl: String, books: List<BookSummary>) {
        if (!repository.supportsLocalReadingActivity) return
        if (repository.pendingProgressCount() != 0) return
        readingActivityMutex.withLock {
            if (readingActivityServerUrl != serverUrl || readingActivityScopeKey != activityScopeKey(serverUrl)) return@withLock
            books.forEach { book ->
                if (book.readStatus != BookReadStatus.READING && book.readStatus != BookReadStatus.REREADING) {
                    return@forEach
                }
                val key = book.readingActivityKey()
                if (latestProgressByTarget.values.any { it.book.readingActivityKey() == key }) return@forEach
                val local = localReadingActivity[key] ?: return@forEach
                val baseline = remoteReadingBaselines[key] ?: local
                val remote = book.serverLastReadAtMillis ?: return@forEach
                if (baseline > Long.MAX_VALUE - REMOTE_ACTIVITY_LEAD_MILLIS ||
                    remote < baseline + REMOTE_ACTIVITY_LEAD_MILLIS || remote <= local) return@forEach
                localReadingActivity[key] = remote
                remoteReadingBaselines[key] = baseline
                val recorded = repository.recordRemoteReadingActivity(serverUrl, key, local, remote)
                if (readingActivityServerUrl == serverUrl && readingActivityScopeKey == activityScopeKey(serverUrl) &&
                    localReadingActivity[key] == remote) {
                    if (recorded == null) {
                        localReadingActivity[key] = local
                        if (baseline == local) remoteReadingBaselines.remove(key)
                        else remoteReadingBaselines[key] = baseline
                    } else {
                        localReadingActivity[key] = recorded.timestamp
                        if (recorded.localBaseline == null) remoteReadingBaselines.remove(key)
                        else remoteReadingBaselines[key] = recorded.localBaseline
                    }
                }
            }
        }
    }

    private suspend fun rememberReadingShelfOrder(serverUrl: String, books: List<BookSummary>) {
        if (!repository.supportsLocalReadingActivity) return
        try {
            readingActivityMutex.withLock {
                if (readingActivityServerUrl != serverUrl || readingActivityScopeKey != activityScopeKey(serverUrl)) return@withLock
                val visibleOrder = currentlyReadingBooks(applyLocalReadingActivity(books), limit = null)
                    .map { it.readingActivityKey() }
                    .distinct()
                val visibleKeys = visibleOrder.toSet()
                val previousKeys = readingShelfOrder.toSet()
                val visible = visibleOrder.iterator()
                val nextOrder = buildList {
                    readingShelfOrder.forEach { key ->
                        if (key !in visibleKeys) {
                            add(key)
                        } else {
                            var next: ReadingActivityKey
                            do {
                                next = visible.next()
                                add(next)
                            } while (next !in previousKeys)
                        }
                    }
                    while (visible.hasNext()) add(visible.next())
                }
                if (nextOrder != readingShelfOrder) {
                    repository.saveReadingShelfOrder(serverUrl, nextOrder)
                    readingShelfOrder = nextOrder
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("ReadingActivity", "Unable to save reading shelf order", error)
        }
    }

    private suspend fun persistReadingActivity(serverUrl: String, progress: PendingProgress) {
        readingActivityMutex.withLock {
            val key = progress.book.readingActivityKey()
            if (readingActivityServerUrl != serverUrl || readingActivityScopeKey != activityScopeKey(serverUrl) ||
                localReadingActivity[key] != progress.orderingAtMillis) return@withLock
            if (repository.supportsLocalReadingActivity) {
                repository.recordReadingActivity(serverUrl, key, progress.orderingAtMillis)
            } else {
                val scopeKey = readingActivityScopeKey ?: return@withLock
                sharedReadingActivityStore?.record(scopeKey, key, progress.orderingAtMillis)
            }
        }
    }

    private suspend fun persistReadingActivitySafely(serverUrl: String, progress: PendingProgress) {
        try {
            persistReadingActivity(serverUrl, progress)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("ReadingActivity", "Unable to save reading activity", error)
        }
    }

    private suspend fun removeLocalReadingActivity(book: BookSummary) {
        val serverUrl = (serverSelectionModule()?.getServerUrl() ?: repository.getServerUrl()).orEmpty()
        readingActivityMutex.withLock {
            val key = book.readingActivityKey()
            if (repository.supportsLocalReadingActivity) {
                repository.removeReadingActivity(serverUrl, key)
            } else {
                readingActivityScopeKey?.takeIf { it == activityScopeKey(serverUrl) }
                    ?.let { sharedReadingActivityStore?.remove(it, key) }
            }
            if (readingActivityServerUrl == serverUrl && readingActivityScopeKey == activityScopeKey(serverUrl)) {
                localReadingActivity.remove(key)
                remoteReadingBaselines.remove(key)
            }
        }
    }

    private data class BookProgressKey(
        val bookId: String,
        val fileId: String?,
        val mediaKind: MediaKind
    )

    private data class PendingProgress(
        val book: BookSummary,
        val position: Long,
        val pageIndex: Int,
        val progressPercent: Float?,
        val observedAtMillis: Long,
        val orderingAtMillis: Long
    )

    private sealed interface PostLoginDestination {
        data object Browser : PostLoginDestination
        data class SelectLibrary(val libraryId: String) : PostLoginDestination
        data class OpenBook(
            val book: BookSummary,
            val launchMode: ReaderLaunchMode = ReaderLaunchMode.NORMAL,
            val openAtPublicationEnd: Boolean = false,
            val seriesBooksSeed: List<BookSummary>? = null
        ) : PostLoginDestination
        data class DownloadBook(val book: BookSummary) : PostLoginDestination
    }

}

/**
 * The whole percent the UI shows for a download, truncated the way the progress labels and bars
 * do. Workers report several times a second, and only a change in this value is worth a browser
 * update. A report within the same whole percent isn't stored, so the stored progress is the
 * reported value from when the shown percent last changed, and labels and bars show the same
 * percent as they would with every report.
 */
internal fun shownDownloadPercent(progress: Float?): Int? =
    progress?.let { (it.coerceIn(0f, 1f) * 100).toInt() }

/**
 * Server loss-friendly mode asked the server about the session and could not reach it. It is an
 * IOException without a message, so a refresh treats it as an unreachable server.
 */
private class SessionCheckUnreachableException : IOException()
