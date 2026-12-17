package com.vangeaux.lagrange



import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewConfiguration
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.os.BundleCompat
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager.widget.ViewPager

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.image.ImageNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import com.github.chrisbanes.photoview.PhotoView
import org.readium.r2.shared.DelicateReadiumApi
import org.readium.r2.shared.publication.Href
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.LocalizedString
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Manifest
import org.readium.r2.shared.publication.Metadata
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpContainer
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.streamer.PublicationOpener
import com.vangeaux.lagrange.provider.resolveActiveProviderAuthenticatedMediaModule
import org.readium.r2.streamer.parser.DefaultPublicationParser

private const val STATE_CONTINUOUS_BOOK_ID = "comic_continuous_book_id"
private const val STATE_CONTINUOUS_FILE_ID = "comic_continuous_file_id"
private const val STATE_CONTINUOUS_LOCAL_PAGE = "comic_continuous_local_page"
private const val STATE_CONTINUOUS_PROGRESS_RESULTS = "comic_continuous_progress_results"
private const val STATE_CONTINUOUS_SOURCE_DESCRIPTORS = "comic_continuous_source_descriptors"

private const val MAX_CONTINUOUS_COMIC_PAGE_BYTES = 64L * 1024L * 1024L
internal fun continuousComicCacheBudgetBytes(
    maxMemoryBytes: Long = Runtime.getRuntime().maxMemory()
): Int =
    (maxMemoryBytes / 2L)
        .coerceIn(1L, Int.MAX_VALUE.toLong())
        .toInt()

internal sealed interface ReadiumComicOpenResult {
    data class Opened(val publication: Publication) : ReadiumComicOpenResult
    data class Error(val message: String) : ReadiumComicOpenResult
}

internal suspend fun openReadiumComic(
    context: Context,
    file: File
): ReadiumComicOpenResult = withContext(Dispatchers.IO) {
    if (!file.isFile || file.length() <= 0L) {
        return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_error_file_unavailable))
    }
    if (!ReaderFileValidator.canRenderComicLocally(file)) {
        return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_error_requires_cbz))
    }

    val appContext = context.applicationContext
    val httpClient = DefaultHttpClient()
    val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)
    val asset = assetRetriever.retrieve(file, MediaType.CBZ).getOrNull()
        ?: return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_could_not_read))
    val publicationParser = DefaultPublicationParser(
        context = appContext,
        httpClient = httpClient,
        assetRetriever = assetRetriever,
        pdfFactory = null
    )
    val publication = PublicationOpener(publicationParser).open(
        asset = asset,
        allowUserInteraction = false
    ).getOrNull()
        ?: return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_could_not_open))
    if (!publication.conformsTo(Publication.Profile.DIVINA)) {
        publication.close()
        return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_not_image_publication))
    }
    ReadiumComicOpenResult.Opened(publication)
}

@OptIn(DelicateReadiumApi::class)
internal suspend fun openReadiumRemoteComic(
    context: Context,
    title: String,
    pagesUrl: String,
    pageCount: Int,
    pageMediaType: MediaType,
    httpClient: HttpClient? = null
): ReadiumComicOpenResult = withContext(Dispatchers.IO) {
    if (pageCount <= 0) {
        return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_server_no_pages))
    }
    val normalizedPagesUrl = pagesUrl.trimEnd('/')
    val firstPageUrl = comicPageUrl(normalizedPagesUrl, 0)
    val baseUrlValue = firstPageUrl.substringBefore('?').substringBeforeLast('/') + "/"
    val baseUrl = AbsoluteUrl(baseUrlValue)
        ?: return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_page_url_invalid))
    val pageUrls = (0 until pageCount).mapNotNull { pageIndex ->
        AbsoluteUrl(comicPageUrl(normalizedPagesUrl, pageIndex))
    }
    if (pageUrls.size != pageCount) {
        return@withContext ReadiumComicOpenResult.Error(context.getString(R.string.comic_some_page_url_invalid))
    }
    val client = httpClient ?: resolveActiveProviderAuthenticatedMediaModule(context.applicationContext).let { media ->
        AuthenticatedReadiumHttpClient(
            delegate = DefaultHttpClient(),
            headersProvider = { url -> media.requestHeaders(url.toString()) },
            recoverAuthentication = media::recoverAuthentication
        )
    }
    val manifest = Manifest(
        metadata = Metadata(
            identifier = normalizedPagesUrl,
            conformsTo = setOf(Publication.Profile.DIVINA),
            localizedTitle = LocalizedString(title)
        ),
        readingOrder = pageUrls.map { pageUrl ->
            Link(href = Href(pageUrl), mediaType = pageMediaType)
        }
    )
    val publication = Publication(
        manifest,
        HttpContainer(baseUrl, pageUrls.toSet(), client)
    )
    if (!publication.conformsTo(Publication.Profile.DIVINA)) {
        publication.close()
        return@withContext ReadiumComicOpenResult.Error(
            context.getString(R.string.comic_remote_not_image_publication)
        )
    }
    ReadiumComicOpenResult.Opened(publication)
}

internal fun comicPageUrl(pagesUrl: String, pageIndex: Int): String {
    if (pagesUrl.contains("{page1}")) return pagesUrl.replace("{page1}", (pageIndex + 1).toString())
    if (pagesUrl.contains("{page}")) return pagesUrl.replace("{page}", pageIndex.toString())
    val normalized = pagesUrl.trimEnd('/')
    val queryIndex = normalized.indexOf('?')
    return if (queryIndex < 0) {
        "$normalized/$pageIndex"
    } else {
        normalized.substring(0, queryIndex) + "/$pageIndex" + normalized.substring(queryIndex)
    }
}

internal data class ReadiumComicProgressResult(
    val pageIndex: Int,
    val pageCount: Int,
    val percent: Float?,
    val bookId: String? = null,
    val fileId: String? = null
) : java.io.Serializable

internal suspend fun readContinuousComicPageBytes(resource: Resource): ByteArray? {
    val declaredLength = resource.length().getOrNull()
    if (declaredLength != null && declaredLength !in 1..MAX_CONTINUOUS_COMIC_PAGE_BYTES) {
        return null
    }
    val requestedLength = declaredLength ?: (MAX_CONTINUOUS_COMIC_PAGE_BYTES + 1L)
    return resource.read(0L until requestedLength).getOrNull()
        ?.takeIf { bytes -> bytes.isNotEmpty() && bytes.size.toLong() <= MAX_CONTINUOUS_COMIC_PAGE_BYTES }
}

private data class PaginatedComicSwipeStart(
    val x: Float,
    val y: Float,
    val pageIndex: Int
)

class ReadiumComicReaderActivity : FragmentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    private var publication: Publication? = null
    private var navigator: ImageNavigatorFragment? = null
    private var progressView: ProgressBar? = null
    private var adjacentVolumeLoadingView: FrameLayout? = null
    private val readerContainerId: Int = R.id.readium_reader_container
    private lateinit var rootView: FrameLayout
    private lateinit var readerViewport: FrameLayout
    private lateinit var readerContainer: FrameLayout
    private lateinit var viewOnlyBannerView: ComposeView
    private lateinit var chromeView: ComposeView
    private lateinit var optionsView: ComposeView
    private lateinit var footerView: ComposeView
    private lateinit var headerView: ComposeView
    private lateinit var tapZoneTutorialView: ComposeView

    private lateinit var readerKey: String
    private lateinit var libraryId: String
    private val readerPreferenceOwner by lazy { resolveReaderPreferenceOwner(this) }
    private var displayTitle by mutableStateOf("")
    private lateinit var displayAuthor: String
    private lateinit var readingSessionReporter: ReadingSessionReporter
    private var isPreview: Boolean = false
    private var adjacentVolumeDialog: AlertDialog? = null
    private var adjacentVolumePreparation: Job? = null
    private var swipeStartPageIndex: Int? = null
    private var readingDirection by mutableStateOf(LibraryReadingDirection.LEFT_TO_RIGHT)
    private var readerPreferences by mutableStateOf(LibraryReaderPreferences())
    private var showTapZoneTutorialAfterChanges by mutableStateOf(true)
    private var appThemeMode = AppThemeMode.FOLLOW_SYSTEM
    private val continuousComicPageCache = object : LruCache<String, Bitmap>(
        continuousComicCacheBudgetBytes()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val continuousComicPageAspectRatios = mutableMapOf<String, Float>()
    private val continuousComicPageLoadLocks = ConcurrentHashMap<String, Mutex>()
    private var continuousListState: LazyListState? = null
    private var continuousComicRowScroller: ((Int, Boolean) -> Unit)? = null
    private var continuousComicView: ComposeView? = null
    private val continuousPublications = mutableMapOf<String, Publication>()
    private var continuousSourceDescriptors = emptyList<ContinuousComicSourceDescriptor>()
    private val continuousLoadedSourceIndices = mutableSetOf<Int>()
    private val continuousAttemptedSourceIndices = mutableSetOf<Int>()
    private val continuousLoadingDirections = mutableSetOf<Int>()
    private var continuousSourceListLoaded = false
    private var continuousSourceListLoading = false
    private var continuousStreamPages by mutableStateOf(emptyList<ContinuousComicStreamPage>())
    private var continuousProgressTracker: ContinuousComicProgressTracker? = null
    private var currentStreamPageIndex = 0
    private var pendingContinuousBookChange by mutableStateOf<ContinuousComicBookChangeRequest?>(null)
    private var pendingContinuousBookPullDirection: Int? = null
    private var restoredContinuousPage: Triple<String, String?, Int>? = null
    private var restoredContinuousSourceDescriptors = emptyList<ContinuousComicSourceDescriptor>()
    private var restoredInitialSourceDescriptor: ContinuousComicSourceDescriptor? = null
    private var restoredContinuousProgressResults = emptyList<ReadiumComicProgressResult>()
    private val continuousSessionReporters = mutableMapOf<String, ReadingSessionReporter>()
    private val continuousSessionProgress = mutableMapOf<String, Float>()
    private var continuousActiveSourceKey: String? = null
    private val windowTracker by lazy { ReaderWindowTracker(this) }
    private var comicSpreadView: ComposeView? = null
    private var spreadNavigator: ComicSpreadNavigator? = null
    private var spreadActive = false
    private var spreadFirstPage by mutableStateOf<Int?>(null)
    private var wideComicPages by mutableStateOf(emptySet<Int>())
    private var observedPaginatedSwipeStart: PaginatedComicSwipeStart? = null
    private var navigatorLocationJob: Job? = null
    private var currentPage by mutableStateOf(0)
    private var currentPageCount by mutableStateOf(1)
    private var comicPageViewer by mutableStateOf<Pair<Int, Bitmap>?>(null)
    private var tapZoneTutorialHasShown = false
    private var tapZoneTutorialHideJob: Job? = null
    private var restoredLocator: Locator? = null
    private var followInitialPage = false
    private var readingSessionEnded = false
    private var publicationLoaded = false

    private val locatorStore by lazy { ReadiumComicLocatorStore(this) }
    private val widePageStore by lazy { ComicWidePageStore(this) }

    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = volumeButtonNavigationAction(
            event.keyCode,
            reverse = readerPreferences.reverseVolumeButtonNavigation
        )
        val audioPlaybackController =
            (application as BookOrbitApplication).audioPlaybackController
        if (action == null || !volumeButtonNavigationEnabled(
                readerEnabled = readerPreferences.volumeButtonPageNavigation,
                audiobookSessionActive = audioPlaybackController.hasActiveAudiobookSession()
            )
        ) {
            return super.dispatchKeyEvent(event)
        }
        if (!canNavigateWithVolumeButtons()) return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (event.repeatCount > 0) return true
        if (spreadNavigator != null) {
            if (isPreview) {
                val step = if (action == VolumeButtonNavigationAction.PREVIOUS) -1 else 1
                spreadNavigator?.step(step)
            } else {
                val spreadTapAction = when (action) {
                    VolumeButtonNavigationAction.PREVIOUS -> ContinuousComicTapAction.PREVIOUS
                    VolumeButtonNavigationAction.NEXT -> ContinuousComicTapAction.NEXT
                }
                handleSpreadTap(spreadTapAction)
            }
            return true
        }
        val navigationIndex = if (continuousListState != null) currentStreamPageIndex else currentPage
        val navigationCount = if (continuousListState != null) continuousStreamPages.size else currentPageCount
        val target = volumeButtonNavigationTarget(action, navigationIndex, navigationCount)
        if (target != null) {
            goToPage(target)
        } else if (
            continuousListState == null && !isPreview && !spreadActive && navigator != null
        ) {
            volumeButtonBoundaryTurn(action, currentPage, currentPageCount)
                ?.let(::requestAdjacentVolume)
        }
        return true
    }

    private fun canNavigateWithVolumeButtons(): Boolean =
        !isFinishing && !isDestroyed &&
            publication != null &&
            ::readerContainer.isInitialized &&
            readerContainer.isShown &&
            !areReaderControlsVisible() &&
            !isTapZoneTutorialVisible()

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                observedPaginatedSwipeStart = if (canObservePaginatedBoundarySwipe()) {
                    val visibleBounds = Rect()
                    if (readerContainer.getGlobalVisibleRect(visibleBounds) &&
                        visibleBounds.contains(event.rawX.toInt(), event.rawY.toInt())
                    ) {
                        PaginatedComicSwipeStart(
                            x = event.rawX,
                            y = event.rawY,
                            pageIndex = currentPage
                        )
                    } else {
                        null
                    }
                } else {
                    null
                }
            }
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_CANCEL -> observedPaginatedSwipeStart = null
        }

        val handled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val start = observedPaginatedSwipeStart
            observedPaginatedSwipeStart = null
            if (start != null && canObservePaginatedBoundarySwipe()) {
                val boundaryDirection = paginatedComicBoundarySwipeDirection(
                    startPageIndex = start.pageIndex,
                    pageCount = currentPageCount,
                    horizontalOffset = event.rawX - start.x,
                    verticalOffset = event.rawY - start.y,
                    readingDirection = readingDirection,
                    pagingTouchSlop = ViewConfiguration.get(this).scaledTouchSlop
                )
                boundaryDirection?.let { direction ->
                    requestAdjacentVolume(
                        when (direction) {
                            ComicVolumeNavigationDirection.PREVIOUS -> ComicPageTurnDirection.PREVIOUS
                            ComicVolumeNavigationDirection.NEXT -> ComicPageTurnDirection.NEXT
                        }
                    )
                }
            }
        }
        return handled
    }

    private fun canObservePaginatedBoundarySwipe(): Boolean =
        !isPreview && !isFinishing && !isDestroyed &&
            publication != null && navigator != null && !spreadActive &&
            spreadNavigator == null && continuousListState == null &&
            ::readerContainer.isInitialized && readerContainer.isShown &&
            !areReaderControlsVisible() && !isTapZoneTutorialVisible() &&
            adjacentVolumeDialog?.isShowing != true &&
            adjacentVolumePreparation?.isActive != true

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        if (savedInstanceState != null) {
            supportFragmentManager.fragmentFactory = ImageNavigatorFragment.createDummyFactory()
        }
        super.onCreate(savedInstanceState)
        restoredLocator = savedInstanceState?.readReaderLocator()
        val restoredBookId = savedInstanceState?.getString(STATE_CONTINUOUS_BOOK_ID)
        val restoredFileId = savedInstanceState?.getString(STATE_CONTINUOUS_FILE_ID)
        val restoredLocalPage = savedInstanceState?.getInt(STATE_CONTINUOUS_LOCAL_PAGE, -1) ?: -1
        restoredContinuousPage = restoredBookId?.takeIf(String::isNotBlank)
            ?.let { Triple(it, restoredFileId, restoredLocalPage.coerceAtLeast(0)) }
        restoredContinuousSourceDescriptors = decodeContinuousComicSourceDescriptors(
            savedInstanceState?.getString(STATE_CONTINUOUS_SOURCE_DESCRIPTORS).orEmpty()
        )
        restoredInitialSourceDescriptor = restoredContinuousPage?.let { (bookId, fileId, _) ->
            continuousComicRestorationTarget(
                descriptors = restoredContinuousSourceDescriptors,
                bookId = bookId,
                fileId = fileId,
                pageIndex = restoredLocalPage
            )?.descriptor
        }
        @Suppress("DEPRECATION")
        val savedProgressResults = savedInstanceState?.getSerializable(STATE_CONTINUOUS_PROGRESS_RESULTS)
        restoredContinuousProgressResults = continuousComicProgressResultsFromPayload(
            payload = savedProgressResults,
            fallback = null
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        AppPreferencesStore(this).read().let { preferences ->
            requestedOrientation = requestedOrientationForLock(
                enabled = preferences.lockOrientation,
                lockedOrientation = preferences.lockedOrientation
            )
        }

        displayTitle = restoredInitialSourceDescriptor?.title ?: intent.getStringExtra(EXTRA_TITLE).orEmpty()
        displayAuthor = restoredInitialSourceDescriptor?.author ?: intent.getStringExtra(EXTRA_AUTHOR).orEmpty()
        readerKey = restoredInitialSourceDescriptor?.readerKey
            ?: intent.getStringExtra(EXTRA_READER_KEY).orEmpty()
        // Pairing depends on every wide page before the current one, but only nearby pages are
        // decoded on open; remembered wide pages keep the same facing pages after reopening.
        wideComicPages = widePageStore.read(readerKey)
        libraryId = restoredInitialSourceDescriptor?.libraryId
            ?: intent.getStringExtra(EXTRA_LIBRARY_ID).orEmpty()
        val appPreferences = AppPreferencesStore(this).read()
        showTapZoneTutorialAfterChanges = appPreferences.showComicTapZoneTutorialAfterChanges
        appThemeMode = appPreferences.themeMode
        readerPreferences = readerPreferenceOwner?.let { owner ->
            appPreferences.readerPreferencesFor(owner, libraryId)
        } ?: LibraryReaderPreferences()
        readingDirection = readerPreferences.readingDirection
        isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
        followInitialPage = readerFollowsInitialPageOnCreate(
            requestedByIntent = intent.getBooleanExtra(EXTRA_FOLLOW_INITIAL_PAGE, false),
            savedState = savedInstanceState?.getBoolean(STATE_READER_FOLLOW_INITIAL_PAGE)
        )
        if (forgetsSavedLocatorOnCreate(followInitialPage, isPreview)) {
            locatorStore.remove(readerKey)
        }
        readingSessionReporter = ViewModelProvider(this)[ReadingSessionReporterViewModel::class.java].reporter(
            context = this,
            fileId = restoredInitialSourceDescriptor?.fileId ?: intent.getStringExtra(EXTRA_FILE_ID),
            enabled = !isPreview
        )
        windowTracker.start()
        windowTracker.observeSpreadChanges(::computeComicSpread) {
            if (publication != null && computeComicSpread() != spreadActive) rebuildPublication()
        }
        configureSystemBars()
        createReaderViews()
        restoreReaderUi(savedInstanceState)
        discardRestoredNavigatorIfNeeded(savedInstanceState)
        installBackHandler()

        val file = intent.getStringExtra(EXTRA_FILE_PATH)?.let(::File)
        val pagesUrl = intent.getStringExtra(EXTRA_PAGES_URL)
        val pageCount = intent.getIntExtra(EXTRA_PAGE_COUNT, 0)
        val pageMediaType = intent.getStringExtra(EXTRA_PAGE_MEDIA_TYPE)
            ?.let(MediaType::invoke)
        lifecycleScope.launch {
            val result = restoredInitialSourceDescriptor?.let { descriptor ->
                try {
                    openContinuousDescriptor(descriptor)?.let(ReadiumComicOpenResult::Opened)
                        ?: ReadiumComicOpenResult.Error(getString(R.string.comic_reader_source_unavailable))
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (_: Exception) {
                    ReadiumComicOpenResult.Error(getString(R.string.comic_reader_source_unavailable))
                }
            } ?: when {
                file != null -> openReadiumComic(this@ReadiumComicReaderActivity, file)
                !pagesUrl.isNullOrBlank() && pageCount > 0 && pageMediaType != null ->
                    openReadiumRemoteComic(
                        context = this@ReadiumComicReaderActivity,
                        title = displayTitle,
                        pagesUrl = pagesUrl,
                        pageCount = pageCount,
                        pageMediaType = pageMediaType
                    )
                else -> ReadiumComicOpenResult.Error(
                    getString(R.string.comic_reader_source_unavailable)
                )
            }
            when (result) {
                is ReadiumComicOpenResult.Error -> showError(result.message)
                is ReadiumComicOpenResult.Opened -> prepareAndAttachPublicationWhenResumed(
                    publication = result.publication,
                    prepare = { Unit }
                ) {
                    showPublication(
                        result.publication,
                        requestedLocator = restoredLocator,
                        showTutorial = !tapZoneTutorialHasShown
                    )
                }
            }
        }
    }

    private fun createReaderViews() {
        rootView = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        readerViewport = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        rootView.addView(
            readerViewport,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        readerContainer = FrameLayout(this).apply {
            id = readerContainerId
            setBackgroundColor(Color.BLACK)
            setPadding(0, 0, 0, 0)
        }
        readerViewport.addView(
            readerContainer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        viewOnlyBannerView = ComposeView(this).apply {
            visibility = if (isPreview) View.VISIBLE else View.GONE
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    ViewOnlyModeBanner(
                        onConfirmReadMode = ::enableReadMode,
                        progressPercent = if (currentPageCount <= 1) 100f else {
                            currentPage.toFloat() / (currentPageCount - 1).toFloat() * 100f
                        },
                        pageIndex = currentPage,
                        pageCount = currentPageCount
                    )
                }
            }
            addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                val topMargin = (view.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0
                readerContainer.setPadding(
                    readerContainer.paddingLeft,
                    effectiveReaderTopSpace(
                        0,
                        occupiedPreviewBannerBottom(topMargin, view.height),
                        view.visibility == View.VISIBLE && isPreview
                    ),
                    readerContainer.paddingRight,
                    readerContainer.paddingBottom
                )
                if (::headerView.isInitialized) syncReaderHeader()
            }
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val decorLocation = IntArray(2)
                val viewportLocation = IntArray(2)
                window.decorView.getLocationOnScreen(decorLocation)
                readerViewport.getLocationOnScreen(viewportLocation)
                val visibleFrame = Rect()
                window.decorView.getWindowVisibleDisplayFrame(visibleFrame)
                val statusBarTop = readerHeaderTopMargin(
                    viewportTopOnScreen = viewportLocation[1],
                    decorTopOnScreen = decorLocation[1],
                    statusBarTopInset = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top,
                    statusBarHeight = readerStatusBarHeight(this@ReadiumComicReaderActivity),
                    visibleDisplayFrameTop = visibleFrame.top,
                    statusBarVisible = !AppPreferencesStore(this@ReadiumComicReaderActivity).read().hideStatusBarWhileReading
                )
                (view.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
                    if (params.topMargin != statusBarTop) {
                        params.topMargin = statusBarTop
                        view.layoutParams = params
                    }
                }
                insets
            }
        }
        readerViewport.addView(viewOnlyBannerView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ))
        progressView = ProgressBar(this).also { progress ->
            readerViewport.addView(
                progress,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        footerView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    ComicReaderProgressFooter(
                        currentPage = currentPage,
                        pageCount = currentPageCount,
                        spreadFirstPage = spreadFirstPage,
                        modifier = Modifier.fillMaxSize(),
                        showBorder = readerPreferences.showHeaderFooterBorders &&
                            readerPreferences.showPageProgress
                    )
                }
            }
        }
        readerViewport.addView(
            footerView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP),
                Gravity.BOTTOM
            )
        )
        headerView = ComposeView(this).apply {
            visibility = if (readerPreferences.showHeader) View.VISIBLE else View.GONE
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    ReaderBookHeader(
                        title = displayTitle,
                        author = displayAuthor,
                        textColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f),
                        showBorder = readerPreferences.showHeaderFooterBorders,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                updateReaderHeaderTopMargin(view, insets)
                insets
            }
        }
        readerViewport.addView(
            headerView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP),
                Gravity.TOP
            )
        )
        chromeView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    ModernReaderChromeBackdrop(modifier = Modifier.fillMaxSize()) {
                        ReaderLightweightChrome(
                        title = if (isPreview) getString(R.string.reader_preview_title, displayTitle) else displayTitle,
                        theme = EpubReaderTheme.Dark,
                        positionKind = getString(R.string.reader_page_kind),
                        positionTitles = List(currentPageCount.coerceAtLeast(1)) { index -> getString(R.string.reader_page_number, index + 1) },
                        currentPosition = currentPage,
                        onBackToReading = ::hideChrome,
                        onCloseBook = ::finishReader,
                        onOpenSettings = ::showOptions,
                        onPositionSelected = ::goToReaderPosition,
                        modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        readerViewport.addView(
            chromeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        optionsView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        EpubReaderDismissScrim(onDismiss = ::hideOptions)
                        ComicReaderOptionsBottomSheet(
                            title = if (isPreview) getString(R.string.reader_preview_title, displayTitle) else displayTitle,
                            currentPage = currentPage,
                            pageCount = currentPageCount,
                            preferences = readerPreferences,
                            onContinueReading = ::continueReading,
                            onCloseBook = ::finishReader,
                            onPreferencesChange = ::applyReaderPreferences,
                            showTapZoneTutorialAfterChanges = showTapZoneTutorialAfterChanges,
                            onShowTapZoneTutorialAfterChangesChange = ::updateShowTapZoneTutorialAfterChanges,
                            onApplyToAllLibraries = ::applyCurrentPreferencesToAllLibraries,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        )
                    }
                }
            }
        }
        readerViewport.addView(
            optionsView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        tapZoneTutorialView = ComposeView(this).apply {
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    ReaderTapZoneTutorial(
                        onDismiss = ::hideTapZoneTutorial,
                        readingDirection = readingDirection,
                        tapZoneLayout = readerPreferences.tapZoneLayout,
                        tapZoneInvertMode = readerPreferences.tapZoneInvertMode,
                        highContrast = isColorEinkTheme(appThemeMode),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        readerViewport.addView(
            tapZoneTutorialView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val comicPageViewerView = ComposeView(this).apply {
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    comicPageViewer?.let { (pageIndex, bitmap) ->
                        ComicPageImageViewer(
                            title = displayTitle,
                            pageIndex = pageIndex,
                            bitmap = bitmap,
                            onDismiss = { comicPageViewer = null }
                        )
                    }
                }
            }
        }
        readerViewport.addView(comicPageViewerView, FrameLayout.LayoutParams(1, 1))
        optionsView.bringToFront()
        addReadiumAudioPlayerOverlay(rootView, readerViewport)
        adjacentVolumeLoadingView = FrameLayout(this).apply {
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setBackgroundColor(Color.argb(178, 0, 0, 0))
            val loadingContent = LinearLayout(this@ReadiumComicReaderActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(
                    ProgressBar(this@ReadiumComicReaderActivity).apply {
                        isIndeterminate = true
                    },
                    LinearLayout.LayoutParams(dpToPx(40), dpToPx(40))
                )
                addView(
                    TextView(this@ReadiumComicReaderActivity).apply {
                        text = getString(R.string.comic_volume_loading)
                        textSize = 16f
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        setPadding(0, dpToPx(16), 0, 0)
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            addView(
                loadingContent,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        rootView.addView(
            adjacentVolumeLoadingView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(rootView)
        syncProgressFooter()
        syncReaderHeader()
    }

    private fun updateReaderHeaderTopMargin(view: View, insets: WindowInsetsCompat) {
        val bannerBottom = if (isPreview && viewOnlyBannerView.visibility == View.VISIBLE) {
            val bannerParams = viewOnlyBannerView.layoutParams as? FrameLayout.LayoutParams
            occupiedPreviewBannerBottom(bannerParams?.topMargin ?: 0, viewOnlyBannerView.height)
        } else 0
        val decorLocation = IntArray(2)
        val viewportLocation = IntArray(2)
        window.decorView.getLocationOnScreen(decorLocation)
        readerViewport.getLocationOnScreen(viewportLocation)
        val visibleFrame = Rect()
        window.decorView.getWindowVisibleDisplayFrame(visibleFrame)
        val topInset = readerHeaderTopMargin(
            viewportTopOnScreen = viewportLocation[1],
            decorTopOnScreen = decorLocation[1],
            statusBarTopInset = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.statusBars()
            ).top,
            statusBarHeight = readerStatusBarHeight(this),
            visibleDisplayFrameTop = visibleFrame.top,
            statusBarVisible = !AppPreferencesStore(this).read().hideStatusBarWhileReading
        )
        (view.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            val topMargin = maxOf(topInset, bannerBottom)
            if (params.topMargin != topMargin) {
                params.topMargin = topMargin
                view.layoutParams = params
            }
            updateReaderContainerTopPadding(bannerBottom, topMargin)
        }
    }

    private fun syncReaderHeader() {
        if (!::headerView.isInitialized) return
        headerView.visibility = if (readerPreferences.showHeader) View.VISIBLE else View.GONE
        val bannerBottom = if (isPreview && viewOnlyBannerView.visibility == View.VISIBLE) {
            val bannerParams = viewOnlyBannerView.layoutParams as? FrameLayout.LayoutParams
            occupiedPreviewBannerBottom(bannerParams?.topMargin ?: 0, viewOnlyBannerView.height)
        } else 0
        val headerTopMargin =
            (headerView.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0
        updateReaderContainerTopPadding(bannerBottom, headerTopMargin)
        ViewCompat.getRootWindowInsets(window.decorView)?.let { insets ->
            updateReaderHeaderTopMargin(headerView, insets)
        }
    }

    private fun updateReaderContainerTopPadding(bannerBottom: Int, headerTopMargin: Int) {
        val topPadding = readerHeaderReservedTopSpace(
            headerTopMargin = headerTopMargin,
            headerHeight = dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP),
            previewBannerBottom = bannerBottom,
            showHeader = readerPreferences.showHeader
        )
        if (readerContainer.paddingTop != topPadding) {
            readerContainer.setPadding(
                readerContainer.paddingLeft,
                topPadding,
                readerContainer.paddingRight,
                readerContainer.paddingBottom
            )
        }
    }

    private fun syncProgressFooter() {
        if (!::footerView.isInitialized) return
        val controlsVisible = ::chromeView.isInitialized && chromeView.visibility == View.VISIBLE
        footerView.visibility = if (readerPreferences.showPageProgress || controlsVisible) {
            View.VISIBLE
        } else {
            View.GONE
        }
        if (controlsVisible) footerView.bringToFront()
        readerContainer.setPadding(
            readerContainer.paddingLeft,
            readerContainer.paddingTop,
            readerContainer.paddingRight,
            if (readerPreferences.showPageProgress) {
                dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP)
            } else {
                0
            }
        )
        syncReaderHeader()
    }

    private fun restoreReaderUi(savedInstanceState: Bundle?) {
        savedInstanceState ?: return
        tapZoneTutorialHasShown = savedInstanceState.getBoolean(STATE_READER_TUTORIAL_SHOWN)
        chromeView.visibility = if (
            savedInstanceState.getBoolean(STATE_READER_CHROME_VISIBLE)
        ) View.VISIBLE else View.GONE
        optionsView.visibility = if (
            savedInstanceState.getBoolean(STATE_READER_OPTIONS_VISIBLE)
        ) View.VISIBLE else View.GONE
        syncProgressFooter()
    }

    private fun discardRestoredNavigatorIfNeeded(savedInstanceState: Bundle?) {
        if (readerRestoreAction(savedInstanceState != null) != ReaderRestoreAction.REOPEN) return
        supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG)?.let { restored ->
            supportFragmentManager.beginTransaction().remove(restored).commitNow()
        }
    }

    private fun installBackHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        optionsView.visibility == View.VISIBLE -> hideOptions()
                        chromeView.visibility == View.VISIBLE -> hideChrome()
                        else -> finishReader()
                    }
                }
            }
        )
    }

    private fun showPublication(
        openedPublication: Publication,
        requestedLocator: Locator? = null,
        showTutorial: Boolean = true
    ) {
        if (isFinishing || isDestroyed) {
            openedPublication.close()
            return
        }
        if (openedPublication.readingOrder.isEmpty()) {
            openedPublication.close()
            showError(getString(R.string.comic_no_readable_images))
            return
        }
        publication = openedPublication
        readingSessionReporter.start(
            intent.getFloatExtra(EXTRA_INITIAL_PERCENT, Float.NaN).takeUnless(Float::isNaN)
        )
        currentPageCount = openedPublication.readingOrder.size.coerceAtLeast(1)
        publicationLoaded = true
        val initialLocator = requestedLocator ?: initialLocator(openedPublication)
        if (readerPreferences.comicLayoutMode == ReaderLayoutMode.CONTINUOUS) {
            spreadActive = false
            showContinuousPublication(openedPublication, initialLocator)
            progressView?.visibility = View.GONE
            if (showTutorial && showTapZoneTutorialAfterChanges) {
                showTapZoneTutorial(continuous = true)
            }
            return
        }
        spreadActive = computeComicSpread()
        if (spreadActive) {
            showSpreadPublication(openedPublication, initialLocator)
            progressView?.visibility = View.GONE
            if (showTutorial && showTapZoneTutorialAfterChanges) showTapZoneTutorial()
            return
        }
        val fragmentFactory = ImageNavigatorFragment.createFactory(
            publication = openedPublication,
            initialLocator = initialLocator
        )
        supportFragmentManager.fragmentFactory = fragmentFactory
        val fragment = fragmentFactory.instantiate(
            classLoader,
            ImageNavigatorFragment::class.java.name
        ) as ImageNavigatorFragment
        supportFragmentManager.beginTransaction()
            .replace(readerContainerId, fragment, NAVIGATOR_TAG)
            .commitNow()
        findComicPager(fragment.view)?.let { pager ->
            pager.addOnPageChangeListener(
                object : ViewPager.SimpleOnPageChangeListener() {
                    override fun onPageSelected(position: Int) {
                        updatePaginatedPage(position, openedPublication)
                    }
                }
            )
            updatePaginatedPage(pager.currentItem, openedPublication)
        }
        fragment.publicationView.layoutDirection = if (
            readingDirection == LibraryReadingDirection.RIGHT_TO_LEFT
        ) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        fragment.addInputListener(
            LibraryDirectionalNavigationAdapter(
                navigator = fragment,
                readingDirection = { readingDirection },
                tapZoneLayout = { readerPreferences.tapZoneLayout },
                tapZoneInvertMode = { readerPreferences.tapZoneInvertMode },
                onMenu = ::toggleChrome,
                onBoundaryTurnCancelled = ::requestAdjacentVolume,
                onSwipeStarted = { swipeStartPageIndex = currentPage },
                onSwipeFinished = ::handlePaginatedSwipeFinished
            )
        )
        installPaginatedComicLongPress(fragment, openedPublication)
        navigator = fragment
        navigatorLocationJob?.cancel()
        navigatorLocationJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                fragment.currentLocator.collect(::persistLocation)
            }
        }
        progressView?.visibility = View.GONE
        if (showTutorial && showTapZoneTutorialAfterChanges) showTapZoneTutorial()
    }

    private fun installPaginatedComicLongPress(
        fragment: ImageNavigatorFragment,
        openedPublication: Publication
    ) {
        fun attach(pageFragment: Fragment) {
            val photoView = findComicPhotoView(pageFragment.view) ?: return
            val pageIndex = pageFragment.arguments?.let { arguments ->
                BundleCompat.getParcelable(arguments, "link", Link::class.java)
            }?.let { pageLink ->
                paginatedComicPageIndex(
                    pageHref = pageLink.url().toString(),
                    readingOrderHrefs = openedPublication.readingOrder.map { link ->
                        link.url().toString()
                    }
                )
            } ?: return
            photoView.setOnLongClickListener {
                openPaginatedComicPage(openedPublication, pageIndex, photoView.width)
                true
            }
        }

        fragment.childFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(
                    fragmentManager: FragmentManager,
                    pageFragment: Fragment,
                    view: View,
                    savedInstanceState: Bundle?
                ) {
                    attach(pageFragment)
                }
            },
            true
        )
        fragment.childFragmentManager.fragments.forEach(::attach)
    }

    private fun findComicPhotoView(view: View?): PhotoView? = when (view) {
        is PhotoView -> view
        is ViewGroup -> (0 until view.childCount)
            .firstNotNullOfOrNull { index -> findComicPhotoView(view.getChildAt(index)) }
        else -> null
    }

    private fun findComicPager(view: View?): ViewPager? = when (view) {
        is ViewPager -> view
        is ViewGroup -> (0 until view.childCount)
            .firstNotNullOfOrNull { index -> findComicPager(view.getChildAt(index)) }
        else -> null
    }

    private fun openPaginatedComicPage(
        openedPublication: Publication,
        pageIndex: Int,
        targetWidthPx: Int
    ) {
        lifecycleScope.launch {
            val link = openedPublication.readingOrder.getOrNull(pageIndex)
            val bitmap = link?.let { pageLink ->
                val resource = openedPublication.get(pageLink) ?: return@let null
                try {
                    readContinuousComicPageBytes(resource)?.let { bytes ->
                        decodeContinuousComicPage(bytes, targetWidthPx.coerceAtLeast(1))
                    }
                } finally {
                    resource.close()
                }
            }
            if (bitmap != null) {
                comicPageViewer = pageIndex to bitmap
            } else {
                Toast.makeText(
                    this@ReadiumComicReaderActivity,
                    getString(R.string.comic_page_open_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showContinuousPublication(
        openedPublication: Publication,
        initialLocator: Locator
    ) {
        val restoredDescriptor = restoredInitialSourceDescriptor
        val currentBookId = restoredDescriptor?.bookId
            ?: intent.getStringExtra(EXTRA_READER_KEY).orEmpty().substringBefore('|')
        val currentFileId = restoredDescriptor?.fileId ?: intent.getStringExtra(EXTRA_FILE_ID)
        val currentKey = continuousComicSourceKey(currentBookId, currentFileId)
        continuousPublications[currentKey] = openedPublication
        continuousSessionReporters[currentKey] = readingSessionReporter
        continuousActiveSourceKey = currentKey

        val descriptors = (
            restoredContinuousSourceDescriptors.takeIf { it.isNotEmpty() }
                ?: decodeContinuousComicSourceDescriptors(
                    intent.getStringExtra(EXTRA_CONTINUOUS_SOURCES).orEmpty()
                )
            ).toMutableList()
        if (descriptors.none { continuousComicSourceKey(it.bookId, it.fileId) == currentKey }) {
            val currentFilePath = restoredDescriptor?.localFilePath ?: intent.getStringExtra(EXTRA_FILE_PATH)
            val currentPagesUrl = restoredDescriptor?.pagesUrl ?: intent.getStringExtra(EXTRA_PAGES_URL)
            descriptors += ContinuousComicSourceDescriptor(
                bookId = currentBookId,
                fileId = currentFileId,
                libraryId = restoredDescriptor?.libraryId ?: libraryId,
                title = restoredDescriptor?.title ?: displayTitle,
                author = restoredDescriptor?.author ?: displayAuthor,
                readerKey = restoredDescriptor?.readerKey ?: readerKey,
                localFilePath = currentFilePath,
                pagesUrl = currentPagesUrl,
                archiveExtension = restoredDescriptor?.archiveExtension
                    ?: currentFilePath?.substringAfterLast('.', "cbz"),
                pageCount = openedPublication.readingOrder.size,
                pageMediaType = restoredDescriptor?.pageMediaType
                    ?: intent.getStringExtra(EXTRA_PAGE_MEDIA_TYPE),
                initialPage = 0
            )
        }
        continuousSourceDescriptors = descriptors
        continuousSourceListLoaded = descriptors.size > 1
        continuousSourceListLoading = false
        continuousLoadedSourceIndices.clear()
        continuousAttemptedSourceIndices.clear()
        continuousLoadingDirections.clear()
        val currentDescriptorIndex = descriptors.indexOfFirst {
            continuousComicSourceKey(it.bookId, it.fileId) == currentKey
        }
        if (currentDescriptorIndex >= 0) {
            continuousLoadedSourceIndices += currentDescriptorIndex
            continuousAttemptedSourceIndices += currentDescriptorIndex
        }

        val localPage = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(initialLocator.href.removeFragment())
        }.coerceAtLeast(0)
        val restoredPage = restoredContinuousPage?.takeIf { (bookId, fileId, _) ->
            bookId == currentBookId && fileId == currentFileId
        }?.third?.coerceIn(0, openedPublication.readingOrder.lastIndex.coerceAtLeast(0))
        val initialPage = restoredPage ?: localPage
        val currentBook = ContinuousComicStreamBook(
            currentBookId,
            currentFileId,
            openedPublication.readingOrder.size
        )
        continuousStreamPages = continuousComicStreamPages(listOf(currentBook))
        continuousProgressTracker = ContinuousComicProgressTracker(
            initialPages = continuousStreamPages,
            restoredProgress = restoredContinuousProgressResults,
            initialStreamIndex = initialPage
        )
        restoredContinuousProgressResults = emptyList()
        currentStreamPageIndex = initialPage
        currentPage = initialPage
        currentPageCount = openedPublication.readingOrder.size.coerceAtLeast(1)
        continuousSessionProgress[currentKey] = currentProgressPercent()
        showContinuousStream(initialPage)
        updateContinuousStreamPage(initialPage, requestAdjacent = false)
    }

    private suspend fun openContinuousDescriptor(
        descriptor: ContinuousComicSourceDescriptor
    ): Publication? {
        val localFile = descriptor.localFilePath?.let(::File)
        val sourceBook = BookSummary(
            libraryId = descriptor.libraryId,
            id = descriptor.bookId,
            fileId = descriptor.fileId,
            title = descriptor.title,
            author = descriptor.author,
            format = descriptor.archiveExtension ?: "CBZ",
            mediaKind = MediaKind.COMIC
        )
        val preparation = prepareReadiumComic(
            book = sourceBook,
            localFile = localFile,
            pagesUrl = descriptor.pagesUrl,
            providedPageCount = descriptor.pageCount.takeIf { it > 0 },
            pageLoader = ::loadAuthenticatedComicBytes
        )
        val result = when (preparation) {
            is ReadiumComicPreparationResult.Local -> openReadiumComic(this, preparation.file)
            is ReadiumComicPreparationResult.Remote -> openReadiumRemoteComic(
                context = this,
                title = descriptor.title,
                pagesUrl = preparation.pagesUrl,
                pageCount = preparation.pageCount,
                pageMediaType = preparation.pageMediaType
            )
            is ReadiumComicPreparationResult.Error -> return null
        }
        return (result as? ReadiumComicOpenResult.Opened)?.publication
    }

    private suspend fun loadAuthenticatedComicBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val absoluteUrl = AbsoluteUrl(url) ?: return@withContext null
        val media = resolveActiveProviderAuthenticatedMediaModule(applicationContext)
        val client = AuthenticatedReadiumHttpClient(
            delegate = DefaultHttpClient(),
            headersProvider = { requestUrl -> media.requestHeaders(requestUrl.toString()) },
            recoverAuthentication = media::recoverAuthentication
        )
        val response = client.stream(org.readium.r2.shared.util.http.HttpRequest(absoluteUrl)).getOrNull()
            ?: return@withContext null
        response.body.use { body -> body.readBytes() }
    }

    private fun showContinuousStream(initialPage: Int) {
        continuousComicView?.let(readerContainer::removeView)
        continuousComicView = ComposeView(this).apply {
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    val readerItems = remember(continuousStreamPages, continuousSourceDescriptors) {
                        continuousComicReaderItems(
                            pages = continuousStreamPages,
                            titlesBySource = continuousSourceDescriptors.associate { descriptor ->
                                (descriptor.bookId to descriptor.fileId) to descriptor.title
                            }
                        )
                    }
                    ContinuousComicReader(
                        readerItems = readerItems,
                        initialPage = initialPage,
                        pageGapDp = readerPreferences.comicPageGapDp,
                        readingDirection = readingDirection,
                        tapZoneLayout = readerPreferences.tapZoneLayout,
                        tapZoneInvertMode = readerPreferences.tapZoneInvertMode,
                        cachedPage = ::cachedContinuousStreamPage,
                        cachedPageAspectRatio = ::cachedContinuousStreamPageAspectRatio,
                        loadPage = { streamIndex, targetWidthPx -> loadContinuousStreamPage(streamIndex, targetWidthPx) },
                        onPageChanged = { streamIndex -> updateContinuousStreamPage(streamIndex) },
                        onTap = ::handleContinuousTap,
                        onLongPress = { streamIndex, bitmap -> comicPageViewer = streamIndex to bitmap },
                        onListStateAvailable = { continuousListState = it },
                        onScrollToRowAvailable = { continuousComicRowScroller = it },
                        automaticNavigation = readerPreferences.continuousAutoNavigation || isPreview,
                        bookChangeRequest = pendingContinuousBookChange,
                        onBookBoundaryPull = ::handleContinuousComicBookPull,
                        onBookChangeConfirmed = ::confirmContinuousComicBookChange,
                        onBookChangeDismissed = ::dismissContinuousComicBookChange,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }.also { view -> readerContainer.addView(view, FrameLayout.LayoutParams(-1, -1)) }
        progressView?.visibility = View.GONE
    }

    private fun requestAdjacentContinuousSources(page: ContinuousComicStreamPage) {
        val sourceIndex = continuousSourceDescriptors.indexOfFirst { descriptor ->
            descriptor.bookId == page.bookId && descriptor.fileId == page.fileId
        }
        if (sourceIndex < 0) return
        val needsPrevious = page.pageIndex <= 1 && sourceIndex == continuousLoadedSourceIndices.minOrNull()
        val needsNext = page.pageIndex >= page.pageCount - 2 &&
            sourceIndex == continuousLoadedSourceIndices.maxOrNull()
        val loaderToken = intent.getStringExtra(EXTRA_CONTINUOUS_SOURCE_LOADER_TOKEN)
        if (!continuousSourceListLoaded && !loaderToken.isNullOrBlank() && (needsPrevious || needsNext)) {
            loadContinuousSourceList(loaderToken)
            return
        }
        if (needsPrevious) {
            val hasPreviousSource = continuousComicAdjacentSourceIndex(
                loadedIndices = continuousLoadedSourceIndices,
                attemptedIndices = continuousAttemptedSourceIndices,
                sourceCount = continuousSourceDescriptors.size,
                direction = -1
            ) != null
            if (
                continuousComicBoundaryAction(
                    automaticNavigation = readerPreferences.continuousAutoNavigation,
                    manualPull = false,
                    hasAdjacentSource = hasPreviousSource
                ) == ContinuousComicBoundaryAction.LOAD_AUTOMATICALLY
            ) {
                loadAdjacentContinuousSource(direction = -1)
            }
        }
        if (needsNext) {
            val hasNextSource = continuousComicAdjacentSourceIndex(
                loadedIndices = continuousLoadedSourceIndices,
                attemptedIndices = continuousAttemptedSourceIndices,
                sourceCount = continuousSourceDescriptors.size,
                direction = 1
            ) != null
            if (
                continuousComicBoundaryAction(
                    automaticNavigation = readerPreferences.continuousAutoNavigation,
                    manualPull = false,
                    hasAdjacentSource = hasNextSource
                ) == ContinuousComicBoundaryAction.LOAD_AUTOMATICALLY
            ) {
                loadAdjacentContinuousSource(direction = 1)
            }
        }
    }

    private fun loadContinuousSourceList(loaderToken: String) {
        if (continuousSourceListLoaded || continuousSourceListLoading || isPreview) return
        continuousSourceListLoading = true
        lifecycleScope.launch {
            try {
                val sources = ContinuousComicSourceLoaderRegistry.load(loaderToken) ?: return@launch
                val currentDescriptor = continuousSourceDescriptors.firstOrNull { descriptor ->
                    continuousComicSourceKey(descriptor.bookId, descriptor.fileId) == continuousActiveSourceKey
                } ?: return@launch
                val currentBook = BookSummary(
                    libraryId = currentDescriptor.libraryId,
                    id = currentDescriptor.bookId,
                    fileId = currentDescriptor.fileId,
                    title = currentDescriptor.title,
                    author = currentDescriptor.author,
                    format = currentDescriptor.archiveExtension ?: "CBZ",
                    mediaKind = MediaKind.COMIC
                )
                val currentPreparation = when {
                    !currentDescriptor.localFilePath.isNullOrBlank() ->
                        ReadiumComicPreparationResult.Local(File(currentDescriptor.localFilePath))
                    !currentDescriptor.pagesUrl.isNullOrBlank() -> {
                        val pageCount = currentDescriptor.pageCount.takeIf { it > 0 } ?: return@launch
                        val mediaType = currentDescriptor.pageMediaType?.let(MediaType::invoke) ?: return@launch
                        ReadiumComicPreparationResult.Remote(
                            currentDescriptor.pagesUrl,
                            pageCount,
                            mediaType
                        )
                    }
                    else -> return@launch
                }
                val updatedDescriptors = continuousComicSourceDescriptors(
                    sources = sources,
                    currentBook = currentBook,
                    currentPreparation = currentPreparation
                )
                if (updatedDescriptors.isEmpty()) return@launch

                val loadedKeys = continuousLoadedSourceIndices.mapNotNull { index ->
                    continuousSourceDescriptors.getOrNull(index)?.let { descriptor ->
                        continuousComicSourceKey(descriptor.bookId, descriptor.fileId)
                    }
                }.toSet()
                val attemptedKeys = continuousAttemptedSourceIndices.mapNotNull { index ->
                    continuousSourceDescriptors.getOrNull(index)?.let { descriptor ->
                        continuousComicSourceKey(descriptor.bookId, descriptor.fileId)
                    }
                }.toSet()
                continuousSourceDescriptors = updatedDescriptors
                continuousLoadedSourceIndices.clear()
                continuousAttemptedSourceIndices.clear()
                updatedDescriptors.forEachIndexed { index, descriptor ->
                    val key = continuousComicSourceKey(descriptor.bookId, descriptor.fileId)
                    if (key in loadedKeys) continuousLoadedSourceIndices += index
                    if (key in attemptedKeys) continuousAttemptedSourceIndices += index
                }
                continuousSourceListLoaded = true
                pendingContinuousBookPullDirection?.let { direction ->
                    pendingContinuousBookPullDirection = null
                    requestContinuousComicBookChange(direction)
                }
                continuousComicPageAt(continuousStreamPages, currentStreamPageIndex)
                    ?.let(::requestAdjacentContinuousSources)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                // Keep the selected source available and retry catalog discovery at a later boundary.
            } finally {
                continuousSourceListLoading = false
            }
        }
    }

    private fun handleContinuousComicBookPull(direction: Int) {
        if (isPreview || readerPreferences.continuousAutoNavigation) return
        if (!continuousSourceListLoaded) {
            val loaderToken = intent.getStringExtra(EXTRA_CONTINUOUS_SOURCE_LOADER_TOKEN)
            if (loaderToken.isNullOrBlank()) {
                Toast.makeText(this, R.string.comic_no_adjacent_book, Toast.LENGTH_SHORT).show()
            } else {
                pendingContinuousBookPullDirection = direction
                loadContinuousSourceList(loaderToken)
            }
            return
        }
        requestContinuousComicBookChange(direction)
    }

    private fun requestContinuousComicBookChange(direction: Int) {
        if (isPreview || readerPreferences.continuousAutoNavigation) return
        val activePage = continuousComicPageAt(continuousStreamPages, currentStreamPageIndex) ?: return
        val currentSourceIndex = continuousSourceDescriptors.indexOfFirst { descriptor ->
            descriptor.bookId == activePage.bookId && descriptor.fileId == activePage.fileId
        }
        val request = continuousComicBookChangeRequest(
            automaticNavigation = readerPreferences.continuousAutoNavigation,
            manualPull = true,
            descriptors = continuousSourceDescriptors,
            currentSourceIndex = currentSourceIndex,
            direction = direction
        )
        if (request == null) {
            Toast.makeText(this, R.string.comic_no_adjacent_book, Toast.LENGTH_SHORT).show()
            return
        }
        pendingContinuousBookChange = request
    }

    private fun confirmContinuousComicBookChange() {
        val request = pendingContinuousBookChange ?: return
        val targetIndex = confirmedContinuousComicBookChange(request, confirmed = true) ?: return
        pendingContinuousBookChange = null
        loadAdjacentContinuousSource(
            direction = request.direction,
            requestedSourceIndex = targetIndex,
            scrollOnOpen = true
        )
    }

    private fun dismissContinuousComicBookChange() {
        pendingContinuousBookChange?.let { confirmedContinuousComicBookChange(it, confirmed = false) }
        pendingContinuousBookChange = null
    }

    private fun loadAdjacentContinuousSource(
        direction: Int,
        requestedSourceIndex: Int? = null,
        scrollOnOpen: Boolean = false
    ) {
        if (!continuousLoadingDirections.add(direction)) return
        lifecycleScope.launch {
            try {
                while (!isFinishing && !isDestroyed) {
                    val sourceIndex = requestedSourceIndex ?: continuousComicAdjacentSourceIndex(
                        loadedIndices = continuousLoadedSourceIndices,
                        attemptedIndices = continuousAttemptedSourceIndices,
                        sourceCount = continuousSourceDescriptors.size,
                        direction = direction
                    ) ?: break
                    if (sourceIndex !in continuousSourceDescriptors.indices) break
                    if (sourceIndex in continuousLoadedSourceIndices) {
                        if (scrollOnOpen && !readerPreferences.continuousAutoNavigation && !isPreview) {
                            rebuildContinuousStreamPages(focusedSourceIndex = sourceIndex)
                            showManualContinuousSourceBoundary(sourceIndex, direction)
                        } else if (scrollOnOpen) {
                            scrollToContinuousSourceBoundary(sourceIndex, direction)
                        }
                        break
                    }
                    continuousAttemptedSourceIndices += sourceIndex
                    val descriptor = continuousSourceDescriptors[sourceIndex]
                    val key = continuousComicSourceKey(descriptor.bookId, descriptor.fileId)
                    val opened = if (key in continuousPublications) {
                        continuousPublications[key]
                    } else {
                        try {
                            openContinuousDescriptor(descriptor)
                        } catch (error: kotlinx.coroutines.CancellationException) {
                            throw error
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    if (opened == null) {
                        if (requestedSourceIndex != null) break
                        continue
                    }
                    continuousPublications[key] = opened
                    continuousLoadedSourceIndices += sourceIndex
                    if (scrollOnOpen && !readerPreferences.continuousAutoNavigation && !isPreview) {
                        rebuildContinuousStreamPages(focusedSourceIndex = sourceIndex)
                        showManualContinuousSourceBoundary(sourceIndex, direction)
                    } else {
                        rebuildContinuousStreamPages()
                        if (scrollOnOpen) scrollToContinuousSourceBoundary(sourceIndex, direction)
                    }
                    break
                }
            } finally {
                continuousLoadingDirections -= direction
            }
        }
    }

    private fun rebuildContinuousStreamPages(focusedSourceIndex: Int? = null) {
        val activePage = continuousComicPageAt(continuousStreamPages, currentStreamPageIndex)
        val loadedBooks = continuousLoadedSourceIndices.sorted().mapNotNull { sourceIndex ->
            val descriptor = continuousSourceDescriptors.getOrNull(sourceIndex) ?: return@mapNotNull null
            val key = continuousComicSourceKey(descriptor.bookId, descriptor.fileId)
            val source = continuousPublications[key] ?: return@mapNotNull null
            ContinuousComicStreamBook(descriptor.bookId, descriptor.fileId, source.readingOrder.size)
        }
        val allPages = continuousComicStreamPages(loadedBooks)
        val shouldIsolateSource = !readerPreferences.continuousAutoNavigation && !isPreview
        val visibleSourceIndex = if (shouldIsolateSource) {
            focusedSourceIndex ?: activePage?.let { page ->
                continuousSourceDescriptors.indexOfFirst { descriptor ->
                    descriptor.bookId == page.bookId && descriptor.fileId == page.fileId
                }.takeIf { it >= 0 }
            } ?: continuousActiveSourceKey?.let { activeKey ->
                continuousSourceDescriptors.indexOfFirst { descriptor ->
                    continuousComicSourceKey(descriptor.bookId, descriptor.fileId) == activeKey
                }.takeIf { it >= 0 }
            }
        } else {
            null
        }
        val visibleSource = visibleSourceIndex?.let { index ->
            continuousSourceDescriptors.getOrNull(index)?.let { descriptor ->
                descriptor.bookId to descriptor.fileId
            }
        }
        val updatedPages = continuousComicVisibleStreamPages(
            pages = allPages,
            automaticNavigation = !shouldIsolateSource,
            activeSource = visibleSource
        )
        continuousProgressTracker?.updatePages(updatedPages)
        continuousStreamPages = updatedPages
        activePage?.let { page ->
            val activeIndex = updatedPages.indexOfFirst { candidate ->
                candidate.bookId == page.bookId && candidate.fileId == page.fileId &&
                    candidate.pageIndex == page.pageIndex
            }
            if (activeIndex >= 0) {
                currentStreamPageIndex = activeIndex
            } else if (focusedSourceIndex != null) {
                currentStreamPageIndex = 0
            }
        }
    }

    private fun showManualContinuousSourceBoundary(sourceIndex: Int, direction: Int) {
        val descriptor = continuousSourceDescriptors.getOrNull(sourceIndex) ?: return
        val source = continuousPublications[continuousComicSourceKey(descriptor.bookId, descriptor.fileId)]
            ?: return
        val pageIndex = if (direction > 0) 0 else source.readingOrder.lastIndex
        val streamIndex = continuousComicInitialPage(
            pages = continuousStreamPages,
            bookId = descriptor.bookId,
            fileId = descriptor.fileId,
            pageIndex = pageIndex
        ) ?: return
        currentStreamPageIndex = streamIndex
        showContinuousStream(streamIndex)
        updateContinuousStreamPage(streamIndex, requestAdjacent = false)
    }

    private fun scrollToContinuousSourceBoundary(sourceIndex: Int, direction: Int) {
        val descriptor = continuousSourceDescriptors.getOrNull(sourceIndex) ?: return
        val publication = continuousPublications[continuousComicSourceKey(descriptor.bookId, descriptor.fileId)]
            ?: return
        val localPageIndex = if (direction > 0) 0 else publication.readingOrder.lastIndex
        val streamPageIndex = continuousComicInitialPage(
            pages = continuousStreamPages,
            bookId = descriptor.bookId,
            fileId = descriptor.fileId,
            pageIndex = localPageIndex
        ) ?: return
        val readerItems = continuousComicReaderItems(
            pages = continuousStreamPages,
            titlesBySource = continuousSourceDescriptors.associate { (it.bookId to it.fileId) to it.title }
        )
        val rowIndex = continuousComicReaderRowIndexForStreamPage(readerItems, streamPageIndex) ?: return
        continuousComicView?.post {
            continuousComicRowScroller?.invoke(rowIndex, true)
        }
    }

    private fun continuousComicSourceKey(bookId: String, fileId: String?): String =
        "$bookId|${fileId.orEmpty()}"

    private suspend fun loadContinuousStreamPage(streamIndex: Int, targetWidthPx: Int): Bitmap? {
        val page = continuousComicPageAt(continuousStreamPages, streamIndex) ?: return null
        val key = continuousComicSourceKey(page.bookId, page.fileId)
        val source = continuousPublications[key] ?: return null
        return loadContinuousComicPage(source, page.pageIndex, targetWidthPx, key)
    }

    private fun cachedContinuousStreamPage(streamIndex: Int, targetWidthPx: Int): Bitmap? {
        val page = continuousComicPageAt(continuousStreamPages, streamIndex) ?: return null
        val key = continuousComicSourceKey(page.bookId, page.fileId)
        return synchronized(continuousComicPageCache) {
            continuousComicPageCache.get(continuousComicCacheKey(key, page.pageIndex, targetWidthPx))
        }
    }

    private fun cachedContinuousStreamPageAspectRatio(
        streamIndex: Int,
        targetWidthPx: Int
    ): Float? {
        val page = continuousComicPageAt(continuousStreamPages, streamIndex) ?: return null
        val key = continuousComicSourceKey(page.bookId, page.fileId)
        return synchronized(continuousComicPageCache) {
            continuousComicPageAspectRatios[continuousComicCacheKey(key, page.pageIndex, targetWidthPx)]
        }
    }

    private fun updateContinuousStreamPage(streamIndex: Int, requestAdjacent: Boolean = true) {
        val page = continuousComicPageAt(continuousStreamPages, streamIndex) ?: return
        val previousStreamIndex = currentStreamPageIndex
        val key = continuousComicSourceKey(page.bookId, page.fileId)
        val source = continuousPublications[key] ?: return
        val link = source.readingOrder.getOrNull(page.pageIndex) ?: return
        currentStreamPageIndex = streamIndex
        currentPage = page.pageIndex
        currentPageCount = page.pageCount.coerceAtLeast(1)
        displayTitle = continuousComicDisplayTitle(page, continuousSourceDescriptors, displayTitle)
        val pagePercent = page.progressPercent()
        val switchedSource = continuousActiveSourceKey != key
        val previousSourceIndex = continuousActiveSourceKey?.let { activeKey ->
            continuousSourceDescriptors.indexOfFirst { descriptor ->
                continuousComicSourceKey(descriptor.bookId, descriptor.fileId) == activeKey
            }.takeIf { it >= 0 }
        }
        val currentSourceIndex = continuousSourceDescriptors.indexOfFirst { descriptor ->
            continuousComicSourceKey(descriptor.bookId, descriptor.fileId) == key
        }.takeIf { it >= 0 }
        val advancedToNextSource = if (switchedSource && previousSourceIndex != null && currentSourceIndex != null) {
            continuousComicSourceSwitchIsForward(previousSourceIndex, currentSourceIndex)
        } else {
            streamIndex > previousStreamIndex
        }
        if (switchedSource) {
            continuousActiveSourceKey?.let { previousKey ->
                if (advancedToNextSource) continuousSessionProgress[previousKey] = 100f
                continuousSessionReporters[previousKey]?.end(
                    if (advancedToNextSource) 100f else continuousSessionProgress[previousKey]
                )
            }
            continuousActiveSourceKey = key
        }
        source.locatorFromLink(link)?.let { locator ->
            if (!isPreview) locatorStore.save(key, locator)
            val reporter = continuousSessionReporters.getOrPut(key) {
                ReadingSessionReporter(this, page.fileId, !isPreview).also { it.start(pagePercent) }
            }
            if (switchedSource && continuousSessionProgress.containsKey(key)) {
                reporter.start(pagePercent)
            }
            continuousSessionProgress[key] = pagePercent
            reporter.activity(pagePercent)
            continuousProgressTracker?.recordPage(streamIndex)
            updateContinuousResult(page)
        }
        if (requestAdjacent) requestAdjacentContinuousSources(page)
    }

    private fun updateContinuousResult(page: ContinuousComicStreamPage) {
        setContinuousResult(page)
    }

    private fun setContinuousResult(
        page: ContinuousComicStreamPage,
        reason: ReaderCompletionReason? = null,
        handoffToken: String? = null
    ) {
        val progressResults = continuousComicProgressResultPayload(
            continuousProgressTracker?.progressPages().orEmpty()
        )
        setResult(Activity.RESULT_OK, Intent().apply {
            reason?.let { putExtra(EXTRA_READER_COMPLETION_REASON, it.name) }
            handoffToken?.let { putExtra(EXTRA_PAGINATED_VOLUME_HANDOFF_TOKEN, it) }
            putExtra(EXTRA_RESULT_PAGE, page.pageIndex)
            putExtra(EXTRA_RESULT_PAGE_COUNT, page.pageCount.coerceAtLeast(1))
            putExtra(EXTRA_RESULT_PERCENT, page.progressPercent())
            putExtra(EXTRA_RESULT_BOOK_ID, page.bookId)
            putExtra(EXTRA_RESULT_FILE_ID, page.fileId)
            if (progressResults.isNotEmpty()) {
                putExtra(EXTRA_RESULT_PROGRESS_RESULTS, ArrayList(progressResults))
            }
        })
    }

    private fun computeComicSpread(): Boolean = shouldUseTwoPageSpread(
        mode = readerPreferences.twoPageSpread,
        window = windowTracker.state.value,
        layoutMode = readerPreferences.comicLayoutMode
    )

    private fun showSpreadPublication(
        openedPublication: Publication,
        initialLocator: Locator
    ) {
        val initialPage = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(initialLocator.href.removeFragment())
        }.coerceAtLeast(0)
        currentPage = initialPage
        comicSpreadView = ComposeView(this).apply {
            setContent {
                // Observed so a hinge change re-measures the gutter without rebuilding the reader.
                val windowState by windowTracker.state.collectAsState()
                // Hinge bounds are in window coordinates; the gutter is measured inside the reader.
                var readerLeftPx by remember { mutableIntStateOf(0) }
                BookOrbitTheme {
                    ComicSpreadReader(
                        pageCount = openedPublication.readingOrder.size,
                        initialPage = initialPage,
                        coverAlone = readerPreferences.comicSpreadCoverAlone,
                        shift = readerPreferences.comicSpreadShift,
                        widePages = wideComicPages,
                        readingDirection = readingDirection,
                        tapZoneLayout = readerPreferences.tapZoneLayout,
                        tapZoneInvertMode = readerPreferences.tapZoneInvertMode,
                        gutterForWidth = { widthPx ->
                            // Pages meet with no gap; only a separating hinge pushes them apart.
                            readerSpreadGutterPx(
                                widthPx,
                                windowTracker.state.value.hinge?.inReaderCoordinates(readerLeftPx),
                                minimumGapPx = 0
                            )
                        },
                        gutterKey = windowState.hinge to readerLeftPx,
                        animateNavigation = {
                            !AppPreferencesStore(this@ReadiumComicReaderActivity).read().reduceMotion
                        },
                        cachedPage = ::cachedContinuousComicPage,
                        loadPage = { pageIndex, targetWidthPx ->
                            loadContinuousComicPage(openedPublication, pageIndex, targetWidthPx)
                        },
                        onSpreadChanged = { spread -> updateSpread(spread, openedPublication) },
                        onBoundarySwipe = ::requestAdjacentVolume,
                        pagingTouchSlop = ViewConfiguration.get(this@ReadiumComicReaderActivity).scaledTouchSlop,
                        onTap = ::handleSpreadTap,
                        onLongPress = { pageIndex, bitmap -> comicPageViewer = pageIndex to bitmap },
                        onNavigatorAvailable = { spreadNavigator = it },
                        modifier = Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                            readerLeftPx = coordinates.positionInWindow().x.roundToInt()
                        }
                    )
                }
            }
        }.also { view ->
            readerContainer.addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    private fun updateSpread(spread: ComicSpread, openedPublication: Publication) {
        spreadFirstPage = spread.firstPage.takeIf { spread.isPair }
        currentPage = comicSpreadProgressPage(spread)
            .coerceIn(0, openedPublication.readingOrder.lastIndex)
        val resumeLink = openedPublication.readingOrder.getOrNull(comicSpreadResumePage(spread)) ?: return
        openedPublication.locatorFromLink(resumeLink)?.let(::persistLocation)
    }

    private fun handleSpreadTap(action: ContinuousComicTapAction) {
        when (action) {
            ContinuousComicTapAction.PREVIOUS -> {
                if (resumePageIndex() == 0) requestAdjacentVolume(ComicPageTurnDirection.PREVIOUS)
                else spreadNavigator?.step(-1)
            }
            ContinuousComicTapAction.NEXT -> {
                if (currentPage >= currentPageCount - 1) requestAdjacentVolume(ComicPageTurnDirection.NEXT)
                else spreadNavigator?.step(1)
            }
            ContinuousComicTapAction.MENU -> toggleChrome()
        }
    }

    /** First page of the visible spread, or the current page outside spread mode. */
    private fun resumePageIndex(): Int = spreadFirstPage ?: currentPage

    private suspend fun loadContinuousComicPage(
        openedPublication: Publication,
        pageIndex: Int,
        targetWidthPx: Int,
        sourceKey: String = readerKey
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = continuousComicCacheKey(sourceKey, pageIndex, targetWidthPx)
        synchronized(continuousComicPageCache) {
            continuousComicPageCache.get(cacheKey)
        }?.let { cached ->
            return@withContext cached
        }
        continuousComicPageLoadLocks.computeIfAbsent(cacheKey) { Mutex() }.withLock {
            synchronized(continuousComicPageCache) {
                continuousComicPageCache.get(cacheKey)
            }?.let { cached ->
                return@withLock cached
            }
            val link = openedPublication.readingOrder.getOrNull(pageIndex)
                ?: return@withLock null
            val resource = openedPublication.get(link) ?: return@withLock null
            try {
                val bytes = readContinuousComicPageBytes(resource)
                    ?: return@withLock null
                val decoded = decodeContinuousComicPage(bytes, targetWidthPx)
                if (decoded != null) {
                    val aspectRatio = decoded.width.toFloat() / decoded.height.coerceAtLeast(1)
                    synchronized(continuousComicPageCache) {
                        continuousComicPageAspectRatios[cacheKey] = aspectRatio
                        continuousComicPageCache.put(cacheKey, decoded)
                    }
                    if (isWideComicPage(aspectRatio)) {
                        runOnUiThread {
                            if (pageIndex !in wideComicPages) {
                                wideComicPages = wideComicPages + pageIndex
                                widePageStore.save(readerKey, wideComicPages)
                            }
                        }
                    }
                }
                decoded
            } finally {
                resource.close()
            }
        }
    }

    private fun continuousComicCacheKey(sourceKey: String, pageIndex: Int, targetWidthPx: Int): String =
        "$sourceKey:$pageIndex:$targetWidthPx"

    private fun cachedContinuousComicPage(pageIndex: Int, targetWidthPx: Int): Bitmap? =
        synchronized(continuousComicPageCache) {
            continuousComicPageCache.get(continuousComicCacheKey(readerKey, pageIndex, targetWidthPx))
        }

    private fun cachedContinuousComicPageAspectRatio(
        pageIndex: Int,
        targetWidthPx: Int
    ): Float? = synchronized(continuousComicPageCache) {
        continuousComicPageAspectRatios[continuousComicCacheKey(readerKey, pageIndex, targetWidthPx)]
    }

    private fun trimContinuousComicPageCache(targetBytes: Int) {
        synchronized(continuousComicPageCache) {
            continuousComicPageCache.trimToSize(targetBytes.coerceAtLeast(0))
        }
    }

    private fun updateContinuousPage(index: Int) {
        val openedPublication = publication ?: return
        val link = openedPublication.readingOrder.getOrNull(index) ?: return
        val locator = openedPublication.locatorFromLink(link) ?: return
        updateLocation(locator)
    }

    private fun handleContinuousTap(action: ContinuousComicTapAction) {
        when (action) {
            ContinuousComicTapAction.PREVIOUS -> continuousComicStreamNavigationTarget(
                currentStreamPageIndex, -1, continuousStreamPages.size
            )?.let(::goToPage)
            ContinuousComicTapAction.NEXT -> continuousComicStreamNavigationTarget(
                currentStreamPageIndex, 1, continuousStreamPages.size
            )?.let(::goToPage)
            ContinuousComicTapAction.MENU -> toggleChrome()
        }
    }

    private fun initialLocator(openedPublication: Publication): Locator {
        val followRequestedPage = followInitialPage
        // Only this first open follows the app's page; a recreated reader keeps its own place.
        followInitialPage = false
        if (!isPreview) {
            locatorStore.read(readerKey)?.let { stored ->
                if (opensAtSavedLocator(
                        followInitialPage = followRequestedPage,
                        savedLocatorIsValid = openedPublication.readingOrder.any { link ->
                            link.url().isEquivalent(stored.href.removeFragment())
                        }
                    )
                ) {
                    return stored
                }
            }
        }
        val requestedPage = if (isPreview) 0 else {
            intent.getIntExtra(EXTRA_INITIAL_PAGE, 0)
        }.coerceIn(0, openedPublication.readingOrder.lastIndex)
        return requireNotNull(
            openedPublication.locatorFromLink(openedPublication.readingOrder[requestedPage])
        )
    }

    private fun updateLocation(locator: Locator) {
        val openedPublication = publication ?: return
        val directIndex = openedPublication.readingOrder.indexOfFirst { link ->
            link.url().isEquivalent(locator.href.removeFragment())
        }
        val index = directIndex.takeIf { it >= 0 }
            ?: comicPageIndexFromLocator(
                pageHref = locator.href.toString(),
                readingOrderHrefs = openedPublication.readingOrder.map { link -> link.url().toString() },
                locatorPosition = locator.locations.position
            )
            ?: currentPage
        currentPage = index.coerceIn(0, openedPublication.readingOrder.lastIndex)
        persistLocation(locator)
    }

    private fun handlePaginatedSwipeFinished(horizontalOffset: Float) {
        val startPage = swipeStartPageIndex
        swipeStartPageIndex = null
        val pageTurn = comicPageTurnDirectionForSwipe(
            horizontalOffset = horizontalOffset,
            readingDirection = readingDirection,
            pagingTouchSlop = ViewConfiguration.get(this).scaledTouchSlop
        ) ?: return
        startPage?.let { comicVolumeNavigationDirectionAtBoundary(it, currentPageCount, pageTurn) }
            ?: return
        requestAdjacentVolume(pageTurn)
    }

    private fun requestAdjacentVolume(pageTurn: ComicPageTurnDirection) {
        if (
            isPreview || adjacentVolumeDialog?.isShowing == true ||
            adjacentVolumePreparation?.isActive == true
        ) return
        val direction = when (pageTurn) {
            ComicPageTurnDirection.PREVIOUS -> ComicVolumeNavigationDirection.PREVIOUS
            ComicPageTurnDirection.NEXT -> ComicVolumeNavigationDirection.NEXT
        }
        showAdjacentVolumeLoading(true)
        adjacentVolumePreparation = lifecycleScope.launch {
            try {
                val request = try {
                    paginatedComicVolumeHandoffs.prepare(readerKey, direction)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                } ?: return@launch
                if (isFinishing || isDestroyed) {
                    paginatedComicVolumeHandoffs.dismiss(readerKey, request.token)
                    return@launch
                }
                val dialog = AlertDialog.Builder(this@ReadiumComicReaderActivity)
                    .setTitle(R.string.browse_continue_reading)
                    .setMessage(request.title)
                    .setNegativeButton(R.string.common_cancel) { _, _ ->
                        paginatedComicVolumeHandoffs.dismiss(readerKey, request.token)
                        adjacentVolumeDialog = null
                    }
                    .setPositiveButton(R.string.common_continue) { _, _ ->
                        endReadingSession()
                        updateResult(ReaderCompletionReason.ADJACENT_VOLUME, request.token)
                        finish()
                    }
                    .create()
                adjacentVolumeDialog = dialog
                dialog.setOnCancelListener {
                    paginatedComicVolumeHandoffs.dismiss(readerKey, request.token)
                    adjacentVolumeDialog = null
                }
                dialog.show()
            } finally {
                showAdjacentVolumeLoading(false)
            }
        }
    }

    private fun showAdjacentVolumeLoading(visible: Boolean) {
        adjacentVolumeLoadingView?.let { view ->
            view.visibility = if (visible) View.VISIBLE else View.GONE
            if (visible) view.bringToFront()
        }
    }

    private fun updatePaginatedPage(position: Int, openedPublication: Publication) {
        val pageIndex = paginatedComicPagePosition(position, openedPublication.readingOrder.size)
            ?: return
        currentPage = pageIndex
        val locator = openedPublication.locatorFromLink(openedPublication.readingOrder[pageIndex])
            ?: return
        persistLocation(locator)
    }


    private fun persistLocation(locator: Locator) {
        if (!isPreview) locatorStore.save(readerKey, locator)
        readingSessionReporter.activity(currentProgressPercent())
        updateResult()
    }

    private fun currentProgressPercent(): Float = if (currentPageCount <= 1) {
        100f
    } else {
        currentPage.toFloat() / (currentPageCount - 1).toFloat() * 100f
    }

    private fun activeReadingSessionReporter(): ReadingSessionReporter =
        continuousActiveSourceKey?.let(continuousSessionReporters::get)
            ?: readingSessionReporter

    private fun activeSessionProgress(): Float = continuousActiveSourceKey
        ?.let(continuousSessionProgress::get)
        ?: currentProgressPercent()

    private fun goToPage(index: Int) {
        spreadNavigator?.let { navigator ->
            navigator.goToPage(index.coerceIn(0, currentPageCount - 1))
            return
        }
        continuousListState?.let {
            val targetStreamPage = index.coerceIn(0, continuousStreamPages.lastIndex.coerceAtLeast(0))
            val targetRow = continuousComicReaderRowIndexForStreamPage(
                continuousComicReaderItems(continuousStreamPages, emptyMap()),
                targetStreamPage
            ) ?: return
            val animate = !AppPreferencesStore(this).read().reduceMotion
            continuousComicRowScroller?.invoke(targetRow, animate)
            return
        }
        val link = publication?.readingOrder?.getOrNull(
            index.coerceIn(0, currentPageCount - 1)
        ) ?: return
        navigator?.go(link)
    }

    private fun goToReaderPosition(localPage: Int) {
        val activeKey = continuousActiveSourceKey
        if (activeKey == null || continuousStreamPages.isEmpty()) {
            goToPage(localPage)
            return
        }
        val activePage = continuousComicPageAt(continuousStreamPages, currentStreamPageIndex)
            ?: return
        val target = continuousStreamPages.indexOfFirst { page ->
            page.bookId == activePage.bookId && page.fileId == activePage.fileId &&
                page.pageIndex == localPage
        }
        if (target >= 0) goToPage(target)
    }

    private fun applyCurrentPreferencesToAllLibraries() {
        val store = AppPreferencesStore(this)
        readerPreferenceOwner?.let { owner ->
            store.save(
                store.read().withReaderPreferencesForAllLibraries(owner, libraryId, readerPreferences)
            )
        }
        Toast.makeText(
            this,
            R.string.sheet_apply_to_all_libraries_applied,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun applyReaderPreferences(next: LibraryReaderPreferences) {
        val normalized = next.normalized()
        val layoutChanged = normalized.comicLayoutMode != readerPreferences.comicLayoutMode ||
            normalized.twoPageSpread != readerPreferences.twoPageSpread ||
            (spreadActive && (
                normalized.comicSpreadCoverAlone != readerPreferences.comicSpreadCoverAlone ||
                    normalized.comicSpreadShift != readerPreferences.comicSpreadShift
                ))
        val tapZoneChanged = readerTapZonePreferencesChanged(readerPreferences, normalized)
        val continuousNavigationChanged =
            normalized.continuousAutoNavigation != readerPreferences.continuousAutoNavigation
        readerPreferences = normalized
        readingDirection = normalized.readingDirection
        syncProgressFooter()
        val store = AppPreferencesStore(this)
        readerPreferenceOwner?.let { owner ->
            store.save(store.read().withReaderPreferences(owner, libraryId, normalized))
        }
        configureSystemBars()
        if (layoutChanged) {
            rebuildPublication()
        } else {
            navigator?.publicationView?.layoutDirection = if (
                normalized.readingDirection == LibraryReadingDirection.RIGHT_TO_LEFT
            ) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            if (
                continuousNavigationChanged &&
                normalized.comicLayoutMode == ReaderLayoutMode.CONTINUOUS &&
                continuousStreamPages.isNotEmpty()
            ) {
                rebuildContinuousStreamPages()
                showContinuousStream(currentStreamPageIndex)
                updateContinuousStreamPage(currentStreamPageIndex, requestAdjacent = false)
            }
        }
        if (tapZoneChanged && showTapZoneTutorialAfterChanges) {
            showTapZoneTutorial(continuous = normalized.comicLayoutMode == ReaderLayoutMode.CONTINUOUS)
        }
    }

    private fun updateShowTapZoneTutorialAfterChanges(enabled: Boolean) {
        showTapZoneTutorialAfterChanges = enabled
        AppPreferencesStore(this).save(
            AppPreferencesStore(this).read().copy(showComicTapZoneTutorialAfterChanges = enabled)
        )
    }

    /** The spread-change handler's rebuild, for instrumented tests of its lifecycle guard. */
    internal fun rebuildPublicationForTest() = rebuildPublication()

    private fun rebuildPublication() {
        // Fragment transactions are illegal once state is saved; the next start re-checks the spread.
        if (supportFragmentManager.isStateSaved) return
        val openedPublication = publication ?: return
        val locator = openedPublication.readingOrder.getOrNull(resumePageIndex())
            ?.let(openedPublication::locatorFromLink)
            ?: return
        comicSpreadView?.let(readerContainer::removeView)
        comicSpreadView = null
        spreadNavigator = null
        spreadFirstPage = null
        supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG)?.let { fragment ->
            supportFragmentManager.beginTransaction().remove(fragment).commitNow()
        }
        navigatorLocationJob?.cancel()
        navigatorLocationJob = null
        navigator = null
        continuousComicView?.let(readerContainer::removeView)
        continuousComicView = null
        continuousListState = null
        showPublication(openedPublication, requestedLocator = locator, showTutorial = false)
    }

    private fun toggleChrome() {
        if (chromeView.visibility == View.VISIBLE) hideChrome() else showChrome()
    }

    private fun showChrome() {
        hideOptions()
        chromeView.visibility = View.VISIBLE
        syncProgressFooter()
    }

    private fun hideChrome() {
        chromeView.visibility = View.GONE
        syncProgressFooter()
    }

    private fun showOptions() {
        optionsView.visibility = View.VISIBLE
        optionsView.bringToFront()
    }

    private fun hideOptions() {
        optionsView.visibility = View.GONE
    }

    private fun continueReading() {
        hideOptions()
        hideChrome()
    }

    private fun enableReadMode() {
        if (!isPreview) return
        isPreview = false
        readingSessionReporter.enable(currentProgressPercent())
        viewOnlyBannerView.visibility = View.GONE
        readerContainer.setPadding(
            readerContainer.paddingLeft,
            0,
            readerContainer.paddingRight,
            readerContainer.paddingBottom
        )
    }

    private fun showTapZoneTutorial(continuous: Boolean = false) {
        tapZoneTutorialHasShown = true
        tapZoneTutorialView.visibility = View.VISIBLE
        tapZoneTutorialView.setContent {
            BookOrbitTheme(themeMode = appThemeMode) {
                ReaderTapZoneTutorial(
                    onDismiss = ::hideTapZoneTutorial,
                    readingDirection = readingDirection,
                    continuous = continuous,
                    tapZoneLayout = readerPreferences.tapZoneLayout,
                    tapZoneInvertMode = readerPreferences.tapZoneInvertMode,
                    highContrast = isColorEinkTheme(appThemeMode),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        tapZoneTutorialHideJob?.cancel()
        tapZoneTutorialHideJob = lifecycleScope.launch {
            delay(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS)
            hideTapZoneTutorial()
        }
    }

    private fun hideTapZoneTutorial() {
        tapZoneTutorialHideJob?.cancel()
        tapZoneTutorialHideJob = null
        tapZoneTutorialView.visibility = View.GONE
    }

    internal fun areReaderControlsVisible(): Boolean =
        areLightweightControlsVisible() || areReaderOptionsVisible()

    internal fun areLightweightControlsVisible(): Boolean =
        ::chromeView.isInitialized && chromeView.visibility == View.VISIBLE

    internal fun areReaderOptionsVisible(): Boolean =
        ::optionsView.isInitialized && optionsView.visibility == View.VISIBLE

    internal fun isTapZoneTutorialVisible(): Boolean =
        ::tapZoneTutorialView.isInitialized && tapZoneTutorialView.visibility == View.VISIBLE

    internal fun hasShownTapZoneTutorial(): Boolean = tapZoneTutorialHasShown

    internal fun currentPageIndexForTest(): Int = currentPage

    internal fun isProgressFooterVisible(): Boolean =
        ::footerView.isInitialized && footerView.visibility == View.VISIBLE

    internal fun setShowPageProgressForTest(enabled: Boolean) {
        applyReaderPreferences(readerPreferences.copy(showPageProgress = enabled))
    }

    internal fun showReaderOptionsForTest() = showOptions()

    internal fun hideReaderOptionsForTest() = hideOptions()

    internal fun readerContentBottomPaddingForTest(): Int = readerContainer.paddingBottom

    internal fun isContinuousComicReaderVisible(): Boolean =
        continuousComicView?.isAttachedToWindow == true

    internal fun isComicSpreadReaderVisible(): Boolean =
        comicSpreadView?.isAttachedToWindow == true

    private fun updateResult(
        reason: ReaderCompletionReason? = null,
        handoffToken: String? = null
    ) {
        if (continuousStreamPages.isNotEmpty()) {
            continuousComicPageAt(continuousStreamPages, currentStreamPageIndex)?.let { page ->
                setContinuousResult(page, reason, handoffToken)
                return
            }
        }
        val percent = if (currentPageCount <= 1) {
            100f
        } else {
            currentPage.toFloat() / (currentPageCount - 1).toFloat() * 100f
        }
        val data = Intent().apply {
            reason?.let { putExtra(EXTRA_READER_COMPLETION_REASON, it.name) }
            handoffToken?.let { putExtra(EXTRA_PAGINATED_VOLUME_HANDOFF_TOKEN, it) }
            if (reportsReaderPage(publicationLoaded, isPreview)) {
                putExtra(EXTRA_RESULT_PAGE, currentPage)
                putExtra(EXTRA_RESULT_PAGE_COUNT, currentPageCount)
                putExtra(EXTRA_RESULT_PERCENT, percent)
            }
        }
        setResult(Activity.RESULT_OK, data)
    }

    private fun finishReader() {
        endReadingSession()
        updateResult(ReaderCompletionReason.USER_CLOSED)
        finish()
    }

    private fun endReadingSession() {
        if (!readingSessionEnded && ::readingSessionReporter.isInitialized) {
            readingSessionEnded = true
            if (continuousSessionReporters.isEmpty()) {
                readingSessionReporter.end(currentProgressPercent())
            } else {
                continuousSessionReporters.forEach { (key, reporter) ->
                    reporter.end(continuousSessionProgress[key] ?: currentProgressPercent())
                }
            }
        }
    }

    private fun showError(message: String) {
        progressView?.visibility = View.GONE
        val root = findViewById<FrameLayout>(android.R.id.content)
        root.addView(
            TextView(this).apply {
                text = getString(R.string.reader_error_with_back, message)
                setTextColor(Color.WHITE)
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(48, 48, 48, 48)
                setBackgroundColor(Color.BLACK)
            },
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    @Suppress("DEPRECATION")
    private fun configureSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, true)
        val preferences = AppPreferencesStore(this).read()
        val policy = readerSystemBarsPolicy(
            hideNavigationBar = preferences.hideNavigationBarWhileReading,
            hideStatusBar = preferences.hideStatusBarWhileReading
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            if (policy.showStatusBar) show(WindowInsetsCompat.Type.statusBars())
            else hide(WindowInsetsCompat.Type.statusBars())
            if (policy.showNavigationBar) show(WindowInsetsCompat.Type.navigationBars())
            else hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
        }
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onStop() {
        if (
            shouldPauseReadingSession(isChangingConfigurations) &&
            ::readingSessionReporter.isInitialized
        ) {
            activeReadingSessionReporter().pause(activeSessionProgress())
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (::readingSessionReporter.isInitialized && publication != null && !isFinishing) {
            activeReadingSessionReporter().resume(activeSessionProgress())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val currentLocator = navigator?.currentLocator?.value
            ?: publication?.readingOrder?.getOrNull(resumePageIndex())?.let { link ->
                publication?.locatorFromLink(link)
            }
            ?: restoredLocator
        outState.putReaderLocator(currentLocator)
        continuousComicPageAt(continuousStreamPages, currentStreamPageIndex)?.let { page ->
            outState.putString(STATE_CONTINUOUS_BOOK_ID, page.bookId)
            outState.putString(STATE_CONTINUOUS_FILE_ID, page.fileId)
            outState.putInt(STATE_CONTINUOUS_LOCAL_PAGE, page.pageIndex)
        }
        if (continuousSourceDescriptors.isNotEmpty()) {
            outState.putString(
                STATE_CONTINUOUS_SOURCE_DESCRIPTORS,
                encodeContinuousComicSourceDescriptors(continuousSourceDescriptors)
            )
        }
        val progressResults = continuousProgressTracker?.progressPages()
            ?.let(::continuousComicProgressResultPayload)
            ?: ArrayList(restoredContinuousProgressResults)
        if (progressResults.isNotEmpty()) {
            outState.putSerializable(STATE_CONTINUOUS_PROGRESS_RESULTS, progressResults)
        }
        outState.putBoolean(STATE_READER_CHROME_VISIBLE, areLightweightControlsVisible())
        outState.putBoolean(STATE_READER_OPTIONS_VISIBLE, areReaderOptionsVisible())
        outState.putBoolean(STATE_READER_TUTORIAL_SHOWN, tapZoneTutorialHasShown)
        outState.putBoolean(STATE_READER_FOLLOW_INITIAL_PAGE, followInitialPage)
        super.onSaveInstanceState(outState)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) return
        val targetBytes = when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> 0
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ->
                continuousComicPageCache.maxSize() / 4
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ->
                continuousComicPageCache.maxSize() / 4
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ->
                continuousComicPageCache.maxSize() / 2
            else -> return
        }
        trimContinuousComicPageCache(targetBytes)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        trimContinuousComicPageCache(0)
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) endReadingSession()
        super.onDestroy()
        if (continuousPublications.isEmpty()) {
            publication?.close()
        } else {
            continuousPublications.values.distinct().forEach(Publication::close)
            continuousPublications.clear()
        }
        publication = null
        synchronized(continuousComicPageCache) {
            continuousComicPageCache.evictAll()
            continuousComicPageAspectRatios.clear()
        }
        continuousComicPageLoadLocks.clear()
        navigatorLocationJob?.cancel()
        navigatorLocationJob = null
        navigator = null
        continuousListState = null
        continuousComicView = null
    }

    companion object {
        private const val EXTRA_FILE_PATH = "readium_comic_file_path"
        private const val EXTRA_PAGES_URL = "readium_comic_pages_url"
        private const val EXTRA_PAGE_COUNT = "readium_comic_page_count"
        private const val EXTRA_PAGE_MEDIA_TYPE = "readium_comic_page_media_type"
        private const val EXTRA_TITLE = "readium_comic_title"
        private const val EXTRA_AUTHOR = "readium_comic_author"
        private const val EXTRA_READER_KEY = "readium_comic_reader_key"
        private const val EXTRA_LIBRARY_ID = "readium_comic_library_id"
        private const val EXTRA_FILE_ID = "readium_comic_file_id"
        private const val EXTRA_IS_PREVIEW = "readium_comic_is_preview"
        private const val EXTRA_INITIAL_PAGE = "readium_comic_initial_page"
        private const val EXTRA_FOLLOW_INITIAL_PAGE = "readium_comic_follow_initial_page"
        private const val EXTRA_INITIAL_PERCENT = "readium_comic_initial_percent"
        private const val EXTRA_CONTINUOUS_SOURCES = "readium_comic_continuous_sources"
        private const val EXTRA_CONTINUOUS_SOURCE_LOADER_TOKEN = "readium_comic_continuous_source_loader_token"
        private const val EXTRA_RESULT_PAGE = "readium_comic_result_page"
        private const val EXTRA_RESULT_PAGE_COUNT = "readium_comic_result_page_count"
        private const val EXTRA_RESULT_PERCENT = "readium_comic_result_percent"
        private const val EXTRA_RESULT_BOOK_ID = "readium_comic_result_book_id"
        private const val EXTRA_RESULT_FILE_ID = "readium_comic_result_file_id"
        private const val EXTRA_RESULT_PROGRESS_RESULTS = "readium_comic_result_progress_results"
        private const val NAVIGATOR_TAG = "readium_comic_navigator"

        fun createIntent(
            context: Context,
            file: File,
            fileId: String? = null,
            title: String,
            author: String? = null,
            readerKey: String,
            libraryId: String = "",
            launchMode: ReaderLaunchMode,
            initialPage: Int,
            followInitialPage: Boolean = false,
            continuousSourcePayload: String? = null,
            continuousSourceLoaderToken: String? = null
        ): Intent = Intent(context, ReadiumComicReaderActivity::class.java)
            .putExtra(EXTRA_FILE_PATH, file.absolutePath)
            .putExtra(EXTRA_FILE_ID, fileId)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_AUTHOR, author)
            .putExtra(EXTRA_READER_KEY, readerKey)
            .putExtra(EXTRA_LIBRARY_ID, libraryId)
            .putExtra(EXTRA_IS_PREVIEW, launchMode == ReaderLaunchMode.PREVIEW)
            .putExtra(EXTRA_INITIAL_PAGE, initialPage)
            .putExtra(EXTRA_FOLLOW_INITIAL_PAGE, followInitialPage)
            .putExtra(EXTRA_CONTINUOUS_SOURCES, continuousSourcePayload)
            .putExtra(EXTRA_CONTINUOUS_SOURCE_LOADER_TOKEN, continuousSourceLoaderToken)

        fun createRemoteIntent(
            context: Context,
            pagesUrl: String,
            fileId: String? = null,
            pageCount: Int,
            pageMediaType: MediaType,
            title: String,
            author: String? = null,
            readerKey: String,
            libraryId: String = "",
            launchMode: ReaderLaunchMode,
            initialPage: Int,
            followInitialPage: Boolean = false,
            continuousSourcePayload: String? = null,
            continuousSourceLoaderToken: String? = null
        ): Intent = Intent(context, ReadiumComicReaderActivity::class.java)
            .putExtra(EXTRA_PAGES_URL, pagesUrl)
            .putExtra(EXTRA_FILE_ID, fileId)
            .putExtra(EXTRA_PAGE_COUNT, pageCount)
            .putExtra(EXTRA_PAGE_MEDIA_TYPE, pageMediaType.toString())
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_AUTHOR, author)
            .putExtra(EXTRA_READER_KEY, readerKey)
            .putExtra(EXTRA_LIBRARY_ID, libraryId)
            .putExtra(EXTRA_IS_PREVIEW, launchMode == ReaderLaunchMode.PREVIEW)
            .putExtra(EXTRA_INITIAL_PAGE, initialPage)
            .putExtra(EXTRA_FOLLOW_INITIAL_PAGE, followInitialPage)
            .putExtra(EXTRA_CONTINUOUS_SOURCES, continuousSourcePayload)
            .putExtra(EXTRA_CONTINUOUS_SOURCE_LOADER_TOKEN, continuousSourceLoaderToken)

        @Suppress("DEPRECATION")
        internal fun readProgressResults(data: Intent?): List<ReadiumComicProgressResult> {
            if (data == null) return emptyList()
            return continuousComicProgressResultsFromPayload(
                payload = data.getSerializableExtra(EXTRA_RESULT_PROGRESS_RESULTS),
                fallback = readProgressResult(data)
            )
        }

        internal fun readProgressResult(data: Intent?): ReadiumComicProgressResult? {
            if (data == null || !data.hasExtra(EXTRA_RESULT_PAGE)) return null
            return ReadiumComicProgressResult(
                pageIndex = data.getIntExtra(EXTRA_RESULT_PAGE, 0).coerceAtLeast(0),
                pageCount = data.getIntExtra(EXTRA_RESULT_PAGE_COUNT, 1).coerceAtLeast(1),
                percent = data.getFloatExtra(EXTRA_RESULT_PERCENT, Float.NaN).takeUnless(Float::isNaN),
                bookId = data.getStringExtra(EXTRA_RESULT_BOOK_ID),
                fileId = data.getStringExtra(EXTRA_RESULT_FILE_ID)
            )
        }
    }
}

/**
 * Pages detected as double-page (wide) artwork, per book, so spread pairing survives reopening.
 * Kept separately for each saved server profile (which also fixes the provider), because the same
 * book ID can exist on another server or account with different pages.
 */
internal class ComicWidePageStore(context: Context, private val profileId: String?) {
    /** Scoped to the active profile, read once: a reader keeps the profile it was opened with. */
    constructor(context: Context) : this(context, ServerProfileStore(context).activeId())

    private val preferences = context.getSharedPreferences("readium_comic_wide_pages", Context.MODE_PRIVATE)

    fun read(readerKey: String): Set<Int> {
        if (readerKey.isBlank()) return emptySet()
        return preferences.getString(comicWidePageKey(profileId, readerKey), null).orEmpty()
            .split(',')
            .mapNotNull { it.trim().toIntOrNull()?.takeIf { page -> page >= 0 } }
            .toSet()
    }

    fun save(readerKey: String, pages: Set<Int>) {
        if (readerKey.isBlank()) return
        val key = comicWidePageKey(profileId, readerKey)
        preferences.edit().apply {
            if (pages.isEmpty()) remove(key) else putString(key, pages.sorted().joinToString(","))
        }.apply()
    }
}

/** URL-safe Base64 never contains '/', so a profile ID cannot spill into the reader key. */
internal fun comicWidePageKey(profileId: String?, readerKey: String): String =
    java.util.Base64.getUrlEncoder().withoutPadding()
        .encodeToString(profileId.orEmpty().toByteArray(Charsets.UTF_8)) + "/" + readerKey

internal class ReadiumComicLocatorStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "readium_comic_locations",
        Context.MODE_PRIVATE
    )

    fun read(readerKey: String): Locator? {
        if (readerKey.isBlank()) return null
        val json = preferences.getString(readerKey, null) ?: return null
        return runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()
    }

    fun save(readerKey: String, locator: Locator) {
        if (readerKey.isBlank()) return
        preferences.edit().putString(readerKey, locator.toJSON().toString()).apply()
    }

    fun remove(readerKey: String) {
        if (readerKey.isBlank()) return
        preferences.edit { remove(readerKey) }
    }
}
