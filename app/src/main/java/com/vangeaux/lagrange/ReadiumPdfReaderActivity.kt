package com.vangeaux.lagrange

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.net.Uri
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.adapter.pdfium.navigator.PdfiumDocumentFragment
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.adapter.pdfium.navigator.PdfiumNavigatorFragment
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.navigator.preferences.Axis
import org.readium.r2.navigator.preferences.ReadingProgression as ReadiumReadingProgression
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

internal sealed interface ReadiumPdfOpenResult {
    data class Opened(val publication: Publication) : ReadiumPdfOpenResult
    data class Error(val message: String) : ReadiumPdfOpenResult
}

@OptIn(ExperimentalReadiumApi::class)
internal suspend fun openReadiumPdf(
    context: Context,
    file: File
): ReadiumPdfOpenResult = withContext(Dispatchers.IO) {
    if (!file.isFile || file.length() <= 0L) {
        return@withContext ReadiumPdfOpenResult.Error(context.getString(R.string.pdf_error_file_unavailable))
    }
    if (!ReaderFileValidator.isReadable(MediaKind.PDF, file)) {
        return@withContext ReadiumPdfOpenResult.Error(context.getString(R.string.pdf_error_not_readable))
    }

    val appContext = context.applicationContext
    val httpClient = DefaultHttpClient()
    val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)
    val asset = assetRetriever.retrieve(file, MediaType.PDF).getOrNull()
        ?: return@withContext ReadiumPdfOpenResult.Error(context.getString(R.string.pdf_could_not_read))
    val publicationParser = DefaultPublicationParser(
        context = appContext,
        httpClient = httpClient,
        assetRetriever = assetRetriever,
        pdfFactory = PdfiumDocumentFactory(appContext)
    )
    val publication = PublicationOpener(publicationParser).open(
        asset = asset,
        allowUserInteraction = false
    ).getOrNull()
        ?: return@withContext ReadiumPdfOpenResult.Error(context.getString(R.string.pdf_could_not_open))
    if (!publication.conformsTo(Publication.Profile.PDF)) {
        publication.close()
        return@withContext ReadiumPdfOpenResult.Error(context.getString(R.string.pdf_not_pdf))
    }
    ReadiumPdfOpenResult.Opened(publication)
}

internal data class ReadiumPdfProgressResult(
    val pageIndex: Int,
    val pageCount: Int,
    val percent: Float?
)

/**
 * Readium 3.0.x's PDFium adapter reports its visible zero-based page index one too high.
 * Keep this correction isolated until the adapter can be upgraded to the fixed release.
 */
internal fun pdfiumVisiblePageIndex(reportedPageIndex: Int, pageCount: Int): Int =
    (reportedPageIndex - 1).coerceIn(0, pageCount - 1)

internal fun readiumReadingProgression(
    readingDirection: LibraryReadingDirection
): ReadiumReadingProgression = if (
    readingDirection == LibraryReadingDirection.RIGHT_TO_LEFT
) {
    ReadiumReadingProgression.RTL
} else {
    ReadiumReadingProgression.LTR
}

internal fun pdfiumPreferencesFor(
    preferences: LibraryReaderPreferences
): PdfiumPreferences = PdfiumPreferences(
    pageSpacing = if (
        preferences.pdfLayoutMode == ReaderLayoutMode.PAGINATED &&
        preferences.joinPdfFacingPages
    ) 0.0 else preferences.pdfPageGapDp.toDouble(),
    readingProgression = readiumReadingProgression(preferences.readingDirection),
    scrollAxis = when (preferences.pdfLayoutMode) {
        ReaderLayoutMode.PAGINATED -> Axis.HORIZONTAL
        ReaderLayoutMode.CONTINUOUS -> Axis.VERTICAL
    }
)

internal fun pdfColorMatrix(inverted: Boolean): FloatArray = if (inverted) {
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f
    )
} else {
    floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
}

@OptIn(ExperimentalReadiumApi::class)
class ReadiumPdfReaderActivity : FragmentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    private var publication: Publication? = null
    private var navigator: PdfiumNavigatorFragment? = null
    private var progressView: ProgressBar? = null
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
    private lateinit var displayTitle: String
    private lateinit var displayAuthor: String
    private lateinit var readingSessionReporter: ReadingSessionReporter
    private var isPreview: Boolean = false
    private var readingDirection by mutableStateOf(LibraryReadingDirection.LEFT_TO_RIGHT)
    private var readerPreferences by mutableStateOf(LibraryReaderPreferences())
    private var showTapZoneTutorialAfterChanges by mutableStateOf(true)
    private var appThemeMode = AppThemeMode.FOLLOW_SYSTEM
    private var currentPage by mutableStateOf(0)
    private var currentPageCount by mutableStateOf(1)
    private var pageLocators: List<Locator> = emptyList()
    private var pdfiumPageIndexObserved = false
    private var publicationLoaded = false
    private var tapZoneTutorialHasShown = false
    private var tapZoneTutorialHideJob: Job? = null
    private var restoredLocator: Locator? = null
    private var followInitialPage = false
    private var readingSessionEnded = false

    private val locatorStore by lazy { ReadiumPdfLocatorStore(this) }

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
        when (action) {
            VolumeButtonNavigationAction.PREVIOUS -> navigator?.goBackward(true)
            VolumeButtonNavigationAction.NEXT -> navigator?.goForward(true)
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

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        if (savedInstanceState != null) {
            supportFragmentManager.fragmentFactory = PdfNavigatorFragment.createDummyFactory(
                pdfEngineProvider = PdfiumEngineProvider()
            )
        }
        super.onCreate(savedInstanceState)
        restoredLocator = savedInstanceState?.readReaderLocator()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        AppPreferencesStore(this).read().let { preferences ->
            requestedOrientation = requestedOrientationForLock(
                enabled = preferences.lockOrientation,
                lockedOrientation = preferences.lockedOrientation
            )
        }

        displayTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        displayAuthor = intent.getStringExtra(EXTRA_AUTHOR).orEmpty()
        readerKey = intent.getStringExtra(EXTRA_READER_KEY).orEmpty()
        libraryId = intent.getStringExtra(EXTRA_LIBRARY_ID).orEmpty()
        val appPreferences = AppPreferencesStore(this).read()
        showTapZoneTutorialAfterChanges = appPreferences.showPdfTapZoneTutorialAfterChanges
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
            fileId = intent.getStringExtra(EXTRA_FILE_ID),
            enabled = !isPreview
        )
        configureSystemBars()
        createReaderViews()
        restoreReaderUi(savedInstanceState)
        discardRestoredNavigatorIfNeeded(savedInstanceState)
        installBackHandler()

        val file = intent.getStringExtra(EXTRA_FILE_PATH)?.let(::File)
        if (file == null) {
            showError(getString(R.string.pdf_reader_file_unavailable))
            return
        }
        lifecycleScope.launch {
            when (val result = openReadiumPdf(this@ReadiumPdfReaderActivity, file)) {
                is ReadiumPdfOpenResult.Error -> showError(result.message)
                is ReadiumPdfOpenResult.Opened -> showPublication(result.publication, restoredLocator)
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
            setPadding(0, 0, 0, dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP))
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
                        progressPercent = currentProgressPercent(),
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
                    statusBarHeight = readerStatusBarHeight(this@ReadiumPdfReaderActivity),
                    visibleDisplayFrameTop = visibleFrame.top,
                    statusBarVisible = !AppPreferencesStore(this@ReadiumPdfReaderActivity).read().hideStatusBarWhileReading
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
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    ComicReaderProgressFooter(
                        currentPage = currentPage,
                        pageCount = currentPageCount,
                        modifier = Modifier.fillMaxSize(),
                        showBorder = readerPreferences.showHeaderFooterBorders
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
                        onPositionSelected = ::goToPage,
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
                            onContinueReading = ::hideOptions,
                            onCloseBook = ::finishReader,
                            onPreferencesChange = ::applyReaderPreferences,
                            showTapZoneTutorialAfterChanges = showTapZoneTutorialAfterChanges,
                            onShowTapZoneTutorialAfterChangesChange = ::updateShowTapZoneTutorialAfterChanges,
                            onApplyToAllLibraries = ::applyCurrentPreferencesToAllLibraries,
                            format = ReaderConfigurationFormat.PDF,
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
        optionsView.bringToFront()
        addReadiumAudioPlayerOverlay(rootView, readerViewport)
        setContentView(rootView)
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

    private fun restoreReaderUi(savedInstanceState: Bundle?) {
        savedInstanceState ?: return
        tapZoneTutorialHasShown = savedInstanceState.getBoolean(STATE_READER_TUTORIAL_SHOWN)
        chromeView.visibility = if (
            savedInstanceState.getBoolean(STATE_READER_CHROME_VISIBLE)
        ) View.VISIBLE else View.GONE
        optionsView.visibility = if (
            savedInstanceState.getBoolean(STATE_READER_OPTIONS_VISIBLE)
        ) View.VISIBLE else View.GONE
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

    private suspend fun showPublication(openedPublication: Publication, requestedLocator: Locator? = null) {
        if (isFinishing || isDestroyed) {
            openedPublication.close()
            return
        }
        if (openedPublication.readingOrder.isEmpty()) {
            openedPublication.close()
            showError(getString(R.string.pdf_no_readable_pages))
            return
        }
        prepareAndAttachPublicationWhenResumed(
            publication = openedPublication,
            prepare = { withContext(Dispatchers.IO) { openedPublication.positions() } }
        ) { loadedPageLocators ->
            publication = openedPublication
            readingSessionReporter.start(
                intent.getFloatExtra(EXTRA_INITIAL_PERCENT, Float.NaN).takeUnless(Float::isNaN)
            )
            pageLocators = loadedPageLocators
            currentPageCount = pageLocators.size.coerceAtLeast(1)
            publicationLoaded = true
            val initialLocator = requestedLocator
                ?.takeIf { saved ->
                    openedPublication.readingOrder.any { link ->
                        link.url().isEquivalent(saved.href.removeFragment())
                    }
                }
                ?: initialLocator(openedPublication)
            val fragmentFactory = PdfNavigatorFragment.createFactory(
                publication = openedPublication,
                initialLocator = initialLocator,
                preferences = pdfiumPreferencesFor(readerPreferences),
                pdfEngineProvider = PdfiumEngineProvider()
            )
            supportFragmentManager.fragmentFactory = fragmentFactory
            @Suppress("UNCHECKED_CAST")
            val fragment = fragmentFactory.instantiate(
                classLoader,
                "org.readium.r2.navigator.pdf.PdfNavigatorFragment"
            ) as PdfiumNavigatorFragment
            supportFragmentManager.beginTransaction()
                .replace(readerContainerId, fragment, NAVIGATOR_TAG)
                .commitNow()
            fragment.publicationView.layoutDirection = if (
                readingDirection == LibraryReadingDirection.RIGHT_TO_LEFT
            ) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            val directionalNavigation = LibraryDirectionalNavigationAdapter(
                navigator = fragment,
                readingDirection = { readingDirection },
                tapZoneLayout = { readerPreferences.tapZoneLayout },
                tapZoneInvertMode = { readerPreferences.tapZoneInvertMode },
                onMenu = ::toggleChrome
            )
            fragment.addInputListener(
                PdfHyperlinkTapHandler(
                    navigator = fragment,
                    onExternalLink = ::openPdfExternalLink,
                    onInternalLink = ::openPdfInternalLink,
                    fallback = directionalNavigation
                )
            )
            navigator = fragment
            applyPdfColorInversion()
            observePdfiumPageIndex(fragment)
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    fragment.currentLocator.collect(::updateLocation)
                }
            }
            progressView?.visibility = View.GONE
            if (showTapZoneTutorialAfterChanges && !tapZoneTutorialHasShown) showTapZoneTutorial()
        }
    }


    private fun openPdfExternalLink(uri: String): Boolean {
        val opened = runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
            true
        }.getOrDefault(false)
        if (!opened) {
            Toast.makeText(this, getString(R.string.pdf_no_app_for_link), Toast.LENGTH_SHORT).show()
        }
        return opened
    }

    private fun openPdfInternalLink(pageIndex: Int): Boolean {
        val locator = pageLocators.getOrNull(pageIndex) ?: return false
        return navigator?.go(locator) == true
    }

    private fun initialLocator(openedPublication: Publication): Locator? {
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
        }.coerceIn(0, currentPageCount - 1)
        return pageLocators.getOrNull(requestedPage)
            ?: openedPublication.locatorFromLink(openedPublication.readingOrder.first())
    }

    private fun updateLocation(locator: Locator) {
        if (!pdfiumPageIndexObserved) {
            currentPage = pdfiumVisiblePageIndex(
                reportedPageIndex = locator.locations.position ?: 1,
                pageCount = currentPageCount
            )
        }
        if (!isPreview) locatorStore.save(readerKey, locator)
        readingSessionReporter.activity(currentProgressPercent())
        updateResult()
    }

    private fun observePdfiumPageIndex(fragment: PdfiumNavigatorFragment) {
        val documentFragment = fragment.childFragmentManager.fragments
            .filterIsInstance<PdfiumDocumentFragment>()
            .firstOrNull()
            ?: return
        val pdfView = documentFragment.view ?: return
        pdfiumPageIndexObserved = true
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    val visiblePage = (pdfView as? android.view.ViewGroup)
                        ?.let { view ->
                            runCatching {
                                view.javaClass.getMethod("getCurrentPage").invoke(view) as Int
                            }.getOrNull()
                        }
                    if (visiblePage != null) {
                        val nextPage = visiblePage.coerceIn(0, currentPageCount - 1)
                        if (nextPage != currentPage) {
                            currentPage = nextPage
                            readingSessionReporter.activity(currentProgressPercent())
                            updateResult()
                        }
                    }
                    delay(100)
                }
            }
        }
    }

    private fun currentProgressPercent(): Float = if (currentPageCount <= 1) {
        100f
    } else {
        currentPage.toFloat() / (currentPageCount - 1).toFloat() * 100f
    }

    private fun goToPage(index: Int) {
        val targetPage = index.coerceIn(0, currentPageCount - 1)
        val locator = pageLocators.getOrNull(targetPage) ?: return
        navigator?.go(locator)
    }

    private fun applyReaderPreferences(next: LibraryReaderPreferences) {
        val normalized = next.normalized()
        val tapZoneChanged = readerTapZonePreferencesChanged(readerPreferences, normalized)
        readerPreferences = normalized
        syncReaderHeader()
        readingDirection = normalized.readingDirection
        navigator?.publicationView?.layoutDirection = if (
            normalized.readingDirection == LibraryReadingDirection.RIGHT_TO_LEFT
        ) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        navigator?.submitPreferences(pdfiumPreferencesFor(normalized))
        applyPdfColorInversion()
        val store = AppPreferencesStore(this)
        readerPreferenceOwner?.let { owner ->
            store.save(store.read().withReaderPreferences(owner, libraryId, normalized))
        }
        configureSystemBars()
        if (tapZoneChanged && showTapZoneTutorialAfterChanges) showTapZoneTutorial()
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

    private fun applyPdfColorInversion() {
        val pdfView = navigator?.let(::pdfDocumentView) ?: return
        if (readerPreferences.invertPdfColors) {
            pdfView.setLayerType(
                View.LAYER_TYPE_HARDWARE,
                Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(pdfColorMatrix(inverted = true)))
                }
            )
        } else {
            pdfView.setLayerType(View.LAYER_TYPE_NONE, null)
        }
    }

    private fun updateShowTapZoneTutorialAfterChanges(enabled: Boolean) {
        showTapZoneTutorialAfterChanges = enabled
        AppPreferencesStore(this).save(
            AppPreferencesStore(this).read().copy(showPdfTapZoneTutorialAfterChanges = enabled)
        )
    }

    private fun toggleChrome() {
        if (chromeView.visibility == View.VISIBLE) hideChrome() else showChrome()
    }

    private fun showChrome() {
        hideOptions()
        chromeView.visibility = View.VISIBLE
    }

    private fun hideChrome() {
        chromeView.visibility = View.GONE
    }

    private fun showOptions() {
        hideChrome()
        optionsView.visibility = View.VISIBLE
    }

    private fun hideOptions() {
        optionsView.visibility = View.GONE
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

    private fun showTapZoneTutorial() {
        tapZoneTutorialHasShown = true
        tapZoneTutorialView.visibility = View.VISIBLE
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

    private fun updateResult(reason: ReaderCompletionReason? = null) {
        val percent = if (currentPageCount <= 1) {
            100f
        } else {
            currentPage.toFloat() / (currentPageCount - 1).toFloat() * 100f
        }
        val data = Intent().apply {
            reason?.let { putExtra(EXTRA_READER_COMPLETION_REASON, it.name) }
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
            readingSessionReporter.end(currentProgressPercent())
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
            readingSessionReporter.pause(currentProgressPercent())
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (::readingSessionReporter.isInitialized && publication != null && !isFinishing) {
            readingSessionReporter.resume(currentProgressPercent())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putReaderLocator(navigator?.currentLocator?.value ?: pageLocators.getOrNull(currentPage) ?: restoredLocator)
        outState.putBoolean(STATE_READER_CHROME_VISIBLE, areLightweightControlsVisible())
        outState.putBoolean(STATE_READER_OPTIONS_VISIBLE, areReaderOptionsVisible())
        outState.putBoolean(STATE_READER_TUTORIAL_SHOWN, tapZoneTutorialHasShown)
        outState.putBoolean(STATE_READER_FOLLOW_INITIAL_PAGE, followInitialPage)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) endReadingSession()
        super.onDestroy()
        publication?.close()
        publication = null
        navigator = null
    }

    companion object {
        private const val EXTRA_FILE_PATH = "readium_pdf_file_path"
        private const val EXTRA_TITLE = "readium_pdf_title"
        private const val EXTRA_AUTHOR = "readium_pdf_author"
        private const val EXTRA_READER_KEY = "readium_pdf_reader_key"
        private const val EXTRA_LIBRARY_ID = "readium_pdf_library_id"
        private const val EXTRA_FILE_ID = "readium_pdf_file_id"
        private const val EXTRA_IS_PREVIEW = "readium_pdf_is_preview"
        private const val EXTRA_INITIAL_PAGE = "readium_pdf_initial_page"
        private const val EXTRA_FOLLOW_INITIAL_PAGE = "readium_pdf_follow_initial_page"
        private const val EXTRA_INITIAL_PERCENT = "readium_pdf_initial_percent"
        private const val EXTRA_RESULT_PAGE = "readium_pdf_result_page"
        private const val EXTRA_RESULT_PAGE_COUNT = "readium_pdf_result_page_count"
        private const val EXTRA_RESULT_PERCENT = "readium_pdf_result_percent"
        private const val NAVIGATOR_TAG = "readium_pdf_navigator"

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
            followInitialPage: Boolean = false
        ): Intent = Intent(context, ReadiumPdfReaderActivity::class.java)
            .putExtra(EXTRA_FILE_PATH, file.absolutePath)
            .putExtra(EXTRA_FILE_ID, fileId)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_AUTHOR, author)
            .putExtra(EXTRA_READER_KEY, readerKey)
            .putExtra(EXTRA_LIBRARY_ID, libraryId)
            .putExtra(EXTRA_IS_PREVIEW, launchMode == ReaderLaunchMode.PREVIEW)
            .putExtra(EXTRA_INITIAL_PAGE, initialPage)
            .putExtra(EXTRA_FOLLOW_INITIAL_PAGE, followInitialPage)

        internal fun readProgressResult(data: Intent?): ReadiumPdfProgressResult? {
            if (data == null || !data.hasExtra(EXTRA_RESULT_PAGE)) return null
            return ReadiumPdfProgressResult(
                pageIndex = data.getIntExtra(EXTRA_RESULT_PAGE, 0).coerceAtLeast(0),
                pageCount = data.getIntExtra(EXTRA_RESULT_PAGE_COUNT, 1).coerceAtLeast(1),
                percent = data.getFloatExtra(EXTRA_RESULT_PERCENT, Float.NaN).takeUnless(Float::isNaN)
            )
        }
    }
}

internal class ReadiumPdfLocatorStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        "readium_pdf_locations",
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
