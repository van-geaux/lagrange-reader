package com.vangeaux.lagrange

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.os.ParcelFileDescriptor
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
import com.github.barteksc.pdfviewer.PDFView
import com.github.barteksc.pdfviewer.util.FitPolicy
import com.shockwave.pdfium.PdfiumCore
import com.shockwave.pdfium.util.SizeF
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.adapter.pdfium.navigator.PdfiumNavigatorFragment
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.navigator.preferences.Axis
import org.readium.r2.navigator.preferences.Fit
import org.readium.r2.navigator.preferences.ReadingProgression as ReadiumReadingProgression
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.ContentService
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
        allowUserInteraction = false,
        onCreatePublication = {
            // Readium has no text content for a PDF, which read aloud needs. Nothing is read
            // from the file for it until read aloud starts.
            servicesBuilder[ContentService::class] = PdfTextContentServiceFactory(
                PdfiumPageTextSource(appContext, file)
            )
        }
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

/**
 * [viewerFit] is the scaling the viewer hook applies. It is not a Readium setting, so it is carried
 * in the spacing (see [pdfiumPageSpacing]) to make Readium reload the viewer when it changes. This
 * relies on Readium passing the spacing through as given: check it when updating Readium.
 *
 * Continuous layout needs `scroll`: without it Readium pages sideways whatever the axis says.
 *
 * Readium's own fit resolves to contain while the viewer pages sideways and is left alone there.
 * When it scrolls down the pages it resolves to width, and Readium then zooms each load to the
 * page width, so the other scalings ask for contain to keep theirs.
 */
internal fun pdfiumPreferencesFor(
    preferences: LibraryReaderPreferences,
    viewerFit: PdfViewerFit = PdfViewerFit.WIDTH,
    reloadGeneration: Int = 0
): PdfiumPreferences {
    val continuous = preferences.pdfLayoutMode == ReaderLayoutMode.CONTINUOUS
    return PdfiumPreferences(
        fit = if (continuous && viewerFit != PdfViewerFit.WIDTH) Fit.CONTAIN else null,
        pageSpacing = pdfiumPageSpacing(
            gapDp = if (!continuous && preferences.joinPdfFacingPages) {
                0.0
            } else {
                preferences.pdfPageGapDp.toDouble()
            },
            viewerFit = viewerFit,
            reloadGeneration = reloadGeneration
        ),
        readingProgression = readiumReadingProgression(preferences.readingDirection),
        scroll = continuous,
        scrollAxis = if (continuous) Axis.VERTICAL else Axis.HORIZONTAL
    )
}

/** Readium's own rule: the viewer pages sideways unless it is told to scroll down the page. */
internal fun pdfiumLayoutIsPaged(preferences: PdfiumPreferences): Boolean =
    preferences.scroll != true || preferences.scrollAxis == Axis.HORIZONTAL

/**
 * Readium lays the pages out in reverse when it pages sideways right to left, so the viewer then
 * counts its pages from the far end. Check this rule when updating Readium.
 */
internal fun pdfiumPagesAreReversed(preferences: PdfiumPreferences): Boolean =
    pdfiumLayoutIsPaged(preferences) &&
        preferences.readingProgression == ReadiumReadingProgression.RTL

/**
 * Converts between the viewer's page index and the page in reading order; the same sum works both
 * ways. [reversed] must describe the document the viewer holds, see [pdfiumPagesAreReversed].
 */
internal fun pdfiumMirroredPageIndex(pageIndex: Int, pageCount: Int, reversed: Boolean): Int =
    if (reversed) pageCount - 1 - pageIndex else pageIndex

/** The mark over the sentence being read aloud lets the text through: about a third opaque. */
private const val READ_ALOUD_HIGHLIGHT_ALPHA = 0x55

/**
 * The colour to paint the read aloud mark in for it to show as [color]. With `Invert PDF colors`
 * on, the viewer's whole layer is inverted, the mark with it, so it is painted inverted.
 */
internal fun pdfReadAloudHighlightColor(color: Int, inverted: Boolean): Int {
    val rgb = (if (inverted) color.inv() else color) and 0x00FFFFFF
    return (READ_ALOUD_HIGHLIGHT_ALPHA shl 24) or rgb
}

/**
 * The typical page shape, read from a few pages of the file before the viewer has opened it.
 * Returns null when the file cannot be read this way; the loaded viewer is asked instead.
 */
internal fun samplePdfPageAspect(context: Context, file: File): Float? = runCatching {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        val pdfiumCore = PdfiumCore(context)
        val document = pdfiumCore.newDocument(descriptor)
        try {
            typicalPdfPageAspect(
                pdfPageAspectSampleIndices(pdfiumCore.getPageCount(document)).mapNotNull { index ->
                    val size = pdfiumCore.getPageSize(document, index)
                    pdfAspectRatio(size.width.toFloat(), size.height.toFloat())
                }
            )
        } finally {
            pdfiumCore.closeDocument(document)
        }
    }
}.getOrNull()

private class PreparedPdf(
    val pageLocators: List<Locator>,
    val typicalPageAspect: Float?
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
    private lateinit var chromeView: ComposeView
    private lateinit var optionsView: ComposeView
    private lateinit var footerView: ComposeView
    private lateinit var headerView: ComposeView
    private lateinit var tapZoneTutorialView: ComposeView
    private lateinit var readAloudView: ComposeView
    private lateinit var readAloud: PdfReadAloudController
    private var updateReaderViewportOverlaySpace: (() -> Unit)? = null

    private lateinit var readerKey: String
    private lateinit var libraryId: String
    private val readerPreferenceOwner by lazy { resolveReaderPreferenceOwner(this) }
    private lateinit var displayTitle: String
    private lateinit var displayAuthor: String
    private lateinit var readingSessionReporter: ReadingSessionReporter
    private var isPreview by mutableStateOf(false)
    private var readingDirection by mutableStateOf(LibraryReadingDirection.LEFT_TO_RIGHT)
    private var readerPreferences by mutableStateOf(LibraryReaderPreferences())
    private var readerOptionsInitialSection by mutableStateOf<String?>(null)
    private var showTapZoneTutorialAfterChanges by mutableStateOf(true)
    private var appThemeMode = AppThemeMode.FOLLOW_SYSTEM
    private var currentPage by mutableStateOf(0)
    private var currentPageCount by mutableStateOf(1)
    private var pageLocators: List<Locator> = emptyList()
    private var pdfiumPageIndexObserved = false
    private var pdfViewerFit = PdfViewerFit.WIDTH
    private var pdfFillViewerFit: PdfViewerFit? = null
    private var pdfTypicalPageAspect: Float? = null
    private var pdfPageAspectMeasured = false
    private var pdfReloadGeneration = 0
    /** Whether the document the viewer holds was loaded with its pages in reverse order. */
    private var pdfViewerPagesReversed = false
    private var readAloudHighlight: PdfSpokenHighlight? = null
    private var largestPageSize: Pair<Triple<Int, Int, Int>, SizeF>? = null
    private val readAloudHighlightPaint = Paint().apply { style = Paint.Style.FILL }
    private val pdfLoadTracker = PdfViewerLoadTracker()
    private val pdfViewListener = object : PdfiumEngineProvider.Listener {
        override fun onConfigurePdfView(configurator: PDFView.Configurator) {
            configurePdfView(configurator)
        }
    }
    private val pdfViewLayoutListener = View.OnLayoutChangeListener {
            _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        val oldWidth = oldRight - oldLeft
        val oldHeight = oldBottom - oldTop
        if (right - left != oldWidth || bottom - top != oldHeight) {
            pdfLoadTracker.onViewSizeChanged(hadSize = oldWidth > 0 && oldHeight > 0)
            onPdfViewSizeChanged()
        }
    }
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
        // While the book is read aloud the volume buttons are for its volume.
        val readingAloud = ::readAloud.isInitialized && readAloud.hasSession
        if (readingAloud || action == null || !volumeButtonNavigationEnabled(
                readerEnabled = readerPreferences.volumeButtonPageNavigation,
                audiobookSessionActive = audioPlaybackController.hasActiveAudiobookSession()
            )
        ) {
            return super.dispatchKeyEvent(event)
        }
        if (!canNavigateWithVolumeButtons()) return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (event.repeatCount > 0) return true
        val pdfNavigator = navigator ?: return true
        val animated = preparePdfPageTurn()
        val moved = when (action) {
            VolumeButtonNavigationAction.PREVIOUS -> pdfNavigator.goBackward(animated)
            VolumeButtonNavigationAction.NEXT -> pdfNavigator.goForward(animated)
        }
        if (moved) centerPdfPage()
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
        // Same default as the EPUB reader: a library without a saved profile shows the time and
        // battery on tablet-like screens.
        val tabletLayoutEnabled = resolveTabletLayoutEnabled(
            preference = appPreferences.tabletLayoutMode,
            widthDp = resources.configuration.screenWidthDp,
            heightDp = resources.configuration.screenHeightDp
        )
        readerPreferences = readerPreferenceOwner?.let { owner ->
            appPreferences.readerPreferencesFor(
                owner,
                libraryId,
                tabletLayoutEnabled = tabletLayoutEnabled
            )
        } ?: defaultReaderStatusPreferences(tabletLayoutEnabled)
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
            enabled = !isPreview,
            bookId = intent.getStringExtra(EXTRA_BOOK_ID),
            title = displayTitle,
            serverUrl = ServerProfileStore(this).active()?.serverUrl,
            recordLocalHistory = true
        )
        // The token stays with the intent, so a recreated reader finds its read-aloud session.
        val readAloudOwnerToken = intent.getStringExtra(EXTRA_READ_ALOUD_OWNER_TOKEN)
            ?: UUID.randomUUID().toString().also {
                intent.putExtra(EXTRA_READ_ALOUD_OWNER_TOKEN, it)
            }
        readAloud = PdfReadAloudController(
            activity = this,
            ownerToken = readAloudOwnerToken,
            readerKey = readerKey,
            libraryId = libraryId,
            fileId = intent.getStringExtra(EXTRA_FILE_ID),
            filePath = intent.getStringExtra(EXTRA_FILE_PATH).orEmpty(),
            title = { displayTitle },
            currentPageLocator = { pageLocators.getOrNull(currentPage) },
            onPageSpoken = ::followReadAloud,
            onHighlightChanged = ::showReadAloudHighlight,
            onControlsVisibilityChanged = ::syncReadAloudControls,
            onBackgroundPlaybackChanged = ::onReadAloudBackgroundPlayback
        )
        configureSystemBars()
        createReaderViews()
        readAloud.bind()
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
        val readerSurfaceColor = readerPreferences.theme.backgroundColor
        rootView = FrameLayout(this).apply { setBackgroundColor(readerSurfaceColor) }
        readerViewport = FrameLayout(this).apply { setBackgroundColor(readerSurfaceColor) }

        rootView.addView(
            readerViewport,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        readerContainer = FrameLayout(this).apply {
            id = readerContainerId
            setBackgroundColor(readerSurfaceColor)
            setPadding(0, 0, 0, dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP))
        }
        readerViewport.addView(
            readerContainer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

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
                    if (isPreview) {
                        ViewOnlyModeBanner(
                            onConfirmReadMode = ::enableReadMode,
                            progressPercent = currentProgressPercent(),
                            pageIndex = currentPage,
                            pageCount = currentPageCount,
                            compactFooter = true,
                            showBorder = readerPreferences.showHeaderFooterBorders,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        ComicReaderProgressFooter(
                            currentPage = currentPage,
                            pageCount = currentPageCount,
                            modifier = Modifier.fillMaxSize(),
                            showBorder = readerPreferences.showHeaderFooterBorders,
                            showTimeAndBattery = readerPreferences.showTimeAndBattery,
                            announceAsComic = false
                        )
                    }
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
                        theme = readerPreferences.theme,
                        positionKind = getString(R.string.reader_page_kind),
                        positionTitles = List(currentPageCount.coerceAtLeast(1)) { index -> getString(R.string.reader_page_number, index + 1) },
                        currentPosition = currentPage,
                        onBackToReading = ::hideChrome,
                        onCloseBook = ::finishReader,
                        onOpenSettings = ::showOptions,
                        onOpenTypography = { showOptions("typography") },
                        onOpenAppearance = { showOptions("appearance") },
                        onToggleDarkLight = {
                            applyReaderPreferences(readerPreferences.toggledReaderLightDarkMode())
                        },
                        onPositionSelected = ::goToPage,
                        onListenToNarration = if (isPreview) null else {
                            {
                                hideChrome()
                                readAloud.request()
                            }
                        },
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
                            onPreferencesChange = ::applyReaderPreferences,
                            showTapZoneTutorialAfterChanges = showTapZoneTutorialAfterChanges,
                            onShowTapZoneTutorialAfterChangesChange = ::updateShowTapZoneTutorialAfterChanges,
                            initialSection = readerOptionsInitialSection,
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
        val audioPlayerOverlay = addReadiumAudioPlayerOverlay(
            rootView,
            readerViewport,
            bindViewportSpace = false
        )
        readAloudView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                BookOrbitTheme(themeMode = appThemeMode) {
                    EpubTtsControls(
                        settings = readAloud.settings,
                        isPlaying = readAloud.isPlaying,
                        canGoPrevious = readAloud.canGoPrevious,
                        canGoNext = readAloud.canGoNext,
                        voiceLanguageTag = readAloud.voiceLanguageTag,
                        voices = readAloud.voices,
                        onPlayPause = readAloud::togglePlayback,
                        onPrevious = readAloud::previous,
                        onNext = readAloud::next,
                        onSettingsChange = readAloud::applySettings,
                        onClose = readAloud::close,
                        forPdf = true
                    )
                }
            }
        }
        rootView.addView(
            readAloudView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        // The page sits above whichever of the two bars is showing.
        updateReaderViewportOverlaySpace = bindReaderViewportAboveOverlays(
            readerViewport,
            listOf(audioPlayerOverlay, readAloudView)
        )
        setContentView(rootView)
        syncReaderHeader()
    }

    private fun updateReaderHeaderTopMargin(view: View, insets: WindowInsetsCompat) {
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
            val topMargin = topInset
            if (params.topMargin != topMargin) {
                params.topMargin = topMargin
                view.layoutParams = params
            }
            updateReaderContainerTopPadding(topMargin)
        }
    }

    private fun syncReaderHeader() {
        if (!::headerView.isInitialized) return
        headerView.visibility = if (readerPreferences.showHeader) View.VISIBLE else View.GONE
        val headerTopMargin =
            (headerView.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0
        updateReaderContainerTopPadding(headerTopMargin)
        ViewCompat.getRootWindowInsets(window.decorView)?.let { insets ->
            updateReaderHeaderTopMargin(headerView, insets)
        }
    }

    private fun updateReaderContainerTopPadding(headerTopMargin: Int) {
        val topPadding = readerHeaderReservedTopSpace(
            headerTopMargin = headerTopMargin,
            headerHeight = dpToPx(EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP),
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
        // Fill needs the page shape before the viewer is configured, or the first load would have
        // to be thrown away.
        val sampleFile = intent.getStringExtra(EXTRA_FILE_PATH)
            ?.takeIf { readerPreferences.pdfPageFit == PdfPageFit.FILL }
            ?.let(::File)
        prepareAndAttachPublicationWhenResumed(
            publication = openedPublication,
            prepare = {
                withContext(Dispatchers.IO) {
                    PreparedPdf(
                        pageLocators = openedPublication.positions(),
                        typicalPageAspect = sampleFile?.let { file ->
                            samplePdfPageAspect(applicationContext, file)
                        }
                    )
                }
            }
        ) { prepared ->
            publication = openedPublication
            readingSessionReporter.start(
                intent.getFloatExtra(EXTRA_INITIAL_PERCENT, Float.NaN).takeUnless(Float::isNaN)
            )
            pageLocators = prepared.pageLocators
            currentPageCount = pageLocators.size.coerceAtLeast(1)
            val initialLocator = requestedLocator
                ?.takeIf { saved ->
                    openedPublication.readingOrder.any { link ->
                        link.url().isEquivalent(saved.href.removeFragment())
                    }
                }
                ?: initialLocator(openedPublication)
            // The viewer holds page 0 until it has loaded. Start from the page being opened, so
            // closing during the load hands back that page and not the first one.
            currentPage = pdfiumVisiblePageIndex(
                reportedPageIndex = initialLocator?.locations?.position ?: 1,
                pageCount = currentPageCount
            )
            publicationLoaded = true
            pdfTypicalPageAspect = prepared.typicalPageAspect
            resolvePdfViewerFit()
            val fragmentFactory = PdfNavigatorFragment.createFactory(
                publication = openedPublication,
                initialLocator = initialLocator,
                preferences = currentPdfiumPreferences(),
                pdfEngineProvider = PdfiumEngineProvider(listener = pdfViewListener)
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
            fragment.publicationView.setBackgroundColor(readerPreferences.theme.backgroundColor)
            val directionalNavigation = LibraryDirectionalNavigationAdapter(
                navigator = fragment,
                readingDirection = { readingDirection },
                tapZoneLayout = { readerPreferences.tapZoneLayout },
                tapZoneInvertMode = { readerPreferences.tapZoneInvertMode },
                onMenu = ::toggleChrome,
                animatedTransition = ::preparePdfPageTurn,
                onPageTurned = ::centerPdfPage
            )
            fragment.addInputListener(
                PdfHyperlinkTapHandler(
                    navigator = fragment,
                    onExternalLink = ::openPdfExternalLink,
                    onInternalLink = ::openPdfInternalLink,
                    fallback = directionalNavigation,
                    pagesReversed = { pdfViewerPagesReversed }
                )
            )
            navigator = fragment
            pdfDocumentView(fragment)?.addOnLayoutChangeListener(pdfViewLayoutListener)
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
        return goToPdfLocator(locator)
    }

    private fun goToPdfLocator(locator: Locator): Boolean {
        preparePdfPageTurn()
        val moved = navigator?.go(locator) == true
        if (moved) centerPdfPage()
        return moved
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
        val pdfView = pdfDocumentView(fragment) as? PDFView ?: return
        pdfiumPageIndexObserved = true
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    // A viewer with no document, on first load or while it reloads, does not hold
                    // the reader's page.
                    if (pdfView.pageCount > 0) {
                        if (measurePdfPageAspect(pdfView) && resolvePdfViewerFit()) {
                            navigator?.submitPreferences(currentPdfiumPreferences())
                        }
                        // The viewer counts from the far end when its pages are reversed.
                        val nextPage = pdfiumMirroredPageIndex(
                            pageIndex = pdfView.currentPage,
                            pageCount = pdfView.pageCount,
                            reversed = pdfViewerPagesReversed
                        ).coerceIn(0, currentPageCount - 1)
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

    private fun currentPdfiumPreferences(): PdfiumPreferences =
        pdfiumPreferencesFor(readerPreferences, pdfViewerFit, pdfReloadGeneration)

    /**
     * Readium builds a new viewer configuration for every load and leaves the scaling at the
     * viewer's default, fit width. Nothing is set for that default, so it behaves as it always has.
     */
    private fun configurePdfView(configurator: PDFView.Configurator) {
        pdfLoadTracker.onLoadStarted()
        largestPageSize = null
        configurator.onDrawAll(::drawReadAloudHighlight)
        // Readium has just emptied the viewer and decides the page order for this load now.
        val preferences = currentPdfiumPreferences()
        pdfViewerPagesReversed = pdfiumPagesAreReversed(preferences)
        if (isDestroyed) return
        val viewerFit = pdfViewerFit
        if (viewerFit == PdfViewerFit.WIDTH) return
        configurator.pageFitPolicy(
            if (viewerFit == PdfViewerFit.HEIGHT) FitPolicy.HEIGHT else FitPolicy.BOTH
        )
        if (pdfViewerSeparatesPages(
                viewerFit = viewerFit,
                paged = pdfiumLayoutIsPaged(preferences),
                pageCount = currentPageCount
            )
        ) {
            configurator.autoSpacing(true)
        }
        // The viewer jumps to its page right after this callback and leaves it at the left edge.
        configurator.onLoad { rootView.post { centerPdfPage() } }
        configurator.onDraw { _, _, _, _ ->
            if (pdfLoadTracker.onDrawn()) rootView.post { reloadPdfViewer() }
        }
    }

    /** The shape of the area the viewer draws in, from the container until the viewer has a size. */
    private fun pdfViewportAspect(): Float? {
        val pdfView = navigator?.let(::pdfDocumentView)
        if (pdfView != null && pdfView.width > 0 && pdfView.height > 0) {
            return pdfAspectRatio(pdfView.width.toFloat(), pdfView.height.toFloat())
        }
        return pdfAspectRatio(
            (readerContainer.width - readerContainer.paddingLeft - readerContainer.paddingRight)
                .toFloat(),
            (readerContainer.height - readerContainer.paddingTop - readerContainer.paddingBottom)
                .toFloat()
        )
    }

    /** Returns true when the viewer scaling changed, which only a reload can apply. */
    private fun resolvePdfViewerFit(): Boolean {
        val pageFit = readerPreferences.pdfPageFit
        val next = pdfViewerFitFor(
            pageFit = pageFit,
            typicalPageAspect = pdfTypicalPageAspect,
            viewAspect = pdfViewportAspect(),
            previousFill = pdfFillViewerFit
        )
        pdfFillViewerFit = next.takeIf { pageFit == PdfPageFit.FILL }
        val changed = next != pdfViewerFit
        pdfViewerFit = next
        return changed
    }

    /**
     * Fill needs the document's page shape. When it was not read from the file, because Fill was
     * chosen with the book open or the file could not be sampled, the loaded viewer has it.
     * Returns true when the shape was measured by this call.
     */
    private fun measurePdfPageAspect(pdfView: PDFView): Boolean {
        if (pdfPageAspectMeasured || pdfTypicalPageAspect != null) return false
        if (readerPreferences.pdfPageFit != PdfPageFit.FILL) return false
        val pageCount = pdfView.pageCount
        if (pageCount <= 0) return false
        pdfPageAspectMeasured = true
        pdfTypicalPageAspect = typicalPdfPageAspect(
            pdfPageAspectSampleIndices(pageCount).mapNotNull { index ->
                val size = pdfView.getPageSize(index)
                pdfAspectRatio(size.width, size.height)
            }
        )
        return true
    }

    private fun onPdfViewSizeChanged() {
        if (resolvePdfViewerFit()) {
            // Fill scales the other way for the new shape. Reloading waits for the layout pass.
            rootView.post { navigator?.submitPreferences(currentPdfiumPreferences()) }
        } else {
            centerPdfPage()
        }
    }

    /** Reloads the viewer with unchanged settings, for pages sized to an earlier view size. */
    private fun reloadPdfViewer() {
        pdfReloadGeneration++
        navigator?.submitPreferences(currentPdfiumPreferences())
    }

    /**
     * Call right before a page turn or jump; returns whether a turn is animated. The default
     * scaling keeps its animated turns, and so does scrolling down the pages, where nothing needs
     * centring. The other scalings jump when paging sideways, so the page can be centred at once,
     * and a snap still running from a swipe is stopped first, or it would move the view back.
     */
    private fun preparePdfPageTurn(): Boolean {
        if (pdfViewerFit == PdfViewerFit.WIDTH) return true
        if (!pdfiumLayoutIsPaged(currentPdfiumPreferences())) return true
        navigator?.let(::pdfDocumentView)?.let(::stopPdfViewerAnimations)
        return false
    }

    /**
     * Centres the current page when it is narrower than the view. The viewer centres on its own
     * after a swipe, but a programmatic jump leaves the page at the left edge.
     */
    private fun centerPdfPage() {
        if (pdfViewerFit == PdfViewerFit.WIDTH) return
        val pdfView = navigator?.let(::pdfDocumentView) as? PDFView ?: return
        if (pdfView.isRecycled || pdfView.pageCount <= 0 || pdfView.isSwipeVertical) return
        val page = pdfView.currentPage
        val zoom = pdfView.zoom
        val pageOffset = pdfiumPageOffsetForViewer(pdfView, page, zoom) ?: return
        val centeredOffset = pdfCenteredPageXOffset(
            pageOffset = pageOffset,
            pageLength = pdfView.getPageSize(page).width * zoom,
            viewLength = pdfView.width.toFloat()
        ) ?: return
        if (abs(centeredOffset - pdfView.currentXOffset) < 0.5f) return
        pdfView.moveTo(centeredOffset, pdfView.currentYOffset)
        pdfView.loadPages()
    }

    private fun currentProgressPercent(): Float = if (currentPageCount <= 1) {
        100f
    } else {
        currentPage.toFloat() / (currentPageCount - 1).toFloat() * 100f
    }

    private fun goToPage(index: Int) {
        val targetPage = index.coerceIn(0, currentPageCount - 1)
        val locator = pageLocators.getOrNull(targetPage) ?: return
        goToPdfLocator(locator)
    }

    /**
     * Turns to the page being read aloud. With the reader off screen the viewer is not watched
     * for its page, so the page is noted here for the progress the reader hands back.
     */
    private fun followReadAloud(pageIndex: Int) {
        if (pageIndex == currentPage) return
        val locator = pageLocators.getOrNull(pageIndex) ?: return
        if (!goToPdfLocator(locator)) return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            currentPage = pageIndex
            updateResult()
        }
    }

    private fun showReadAloudHighlight(highlight: PdfSpokenHighlight?) {
        readAloudHighlight = highlight
        (navigator?.let(::pdfDocumentView) as? PDFView)?.invalidate()
    }

    /** Marks the sentence being read aloud on its page, as the viewer draws each page. */
    private fun drawReadAloudHighlight(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        viewerPage: Int
    ) {
        val highlight = readAloudHighlight ?: return
        val pdfView = navigator?.let(::pdfDocumentView) as? PDFView ?: return
        val pageIndex = pdfiumMirroredPageIndex(
            pageIndex = viewerPage,
            pageCount = pdfView.pageCount,
            reversed = pdfViewerPagesReversed
        )
        if (pageIndex != highlight.pageIndex) return
        // The viewer centres a page narrower than the widest across the scroll, but hands this
        // canvas over at the page's start along the scroll only.
        var left = 0f
        var top = 0f
        val largest = pdfLargestPageSize(pdfView)
        if (pdfView.isSwipeVertical) {
            left = (pdfView.toCurrentScale(largest.width) - pageWidth) / 2
        } else {
            top = (pdfView.toCurrentScale(largest.height) - pageHeight) / 2
        }
        readAloudHighlightPaint.color = pdfReadAloudHighlightColor(
            highlightTintForColor("yellow"),
            inverted = readerPreferences.invertPdfColors
        )
        highlight.rects.forEach { rect ->
            canvas.drawRect(
                left + rect.left * pageWidth,
                top + rect.top * pageHeight,
                left + rect.right * pageWidth,
                top + rect.bottom * pageHeight,
                readAloudHighlightPaint
            )
        }
    }

    /** The widest and the tallest page as the viewer lays them out, kept for the loaded document. */
    private fun pdfLargestPageSize(pdfView: PDFView): SizeF {
        val key = Triple(pdfView.pageCount, pdfView.width, pdfView.height)
        largestPageSize?.takeIf { it.first == key }?.let { return it.second }
        var width = 0f
        var height = 0f
        for (page in 0 until pdfView.pageCount) {
            val size = pdfView.getPageSize(page)
            width = max(width, size.width)
            height = max(height, size.height)
        }
        return SizeF(width, height).also { largestPageSize = key to it }
    }

    private fun syncReadAloudControls() {
        if (!::readAloudView.isInitialized) return
        readAloudView.visibility = if (readAloud.controlsVisible) View.VISIBLE else View.GONE
        updateReaderViewportOverlaySpace?.invoke()
    }

    /** Listening with the screen off still counts as time spent reading the book. */
    private fun onReadAloudBackgroundPlayback(playing: Boolean) {
        if (!::readingSessionReporter.isInitialized || publication == null) return
        if (playing) {
            readingSessionReporter.resume(currentProgressPercent())
        } else {
            readingSessionReporter.pause(currentProgressPercent())
        }
    }

    private fun applyReaderPreferences(next: LibraryReaderPreferences) {
        val normalized = next.normalized()
        val tapZoneChanged = readerTapZonePreferencesChanged(readerPreferences, normalized)
        readerPreferences = normalized
        rootView.setBackgroundColor(normalized.theme.backgroundColor)
        readerViewport.setBackgroundColor(normalized.theme.backgroundColor)
        readerContainer.setBackgroundColor(normalized.theme.backgroundColor)
        navigator?.publicationView?.setBackgroundColor(normalized.theme.backgroundColor)
        syncReaderHeader()
        readingDirection = normalized.readingDirection
        navigator?.publicationView?.layoutDirection = if (
            normalized.readingDirection == LibraryReadingDirection.RIGHT_TO_LEFT
        ) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        (navigator?.let(::pdfDocumentView) as? PDFView)?.let(::measurePdfPageAspect)
        resolvePdfViewerFit()
        navigator?.submitPreferences(currentPdfiumPreferences())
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

    private fun showOptions(section: String? = null) {
        readerOptionsInitialSection = section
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
        syncReaderHeader()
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

    override fun onPause() {
        // A closing reader stops reading aloud at once, not after its closing transition ends
        // and onDestroy runs, which let another sentence start.
        if (isFinishing && !isChangingConfigurations && ::readAloud.isInitialized && readAloud.hasSession) {
            readAloud.close()
        }
        super.onPause()
    }

    override fun onStop() {
        if (
            shouldPauseEpubReadingSessionOnStop(
                isChangingConfigurations = isChangingConfigurations,
                ttsPlayingInForeground = ::readAloud.isInitialized &&
                    readAloud.hasSession && readAloud.isPlaying
            ) &&
            ::readingSessionReporter.isInitialized
        ) {
            readingSessionReporter.pause(currentProgressPercent())
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (::readAloud.isInitialized) readAloud.onReaderResumed()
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
        val readerIsClosing = isFinishing && !isChangingConfigurations
        // Read aloud ends with the reader, as it does for an EPUB.
        if (::readAloud.isInitialized) readAloud.release(readerIsClosing)
        if (readerIsClosing) endReadingSession()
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
        private const val EXTRA_BOOK_ID = "readium_pdf_book_id"
        private const val EXTRA_IS_PREVIEW = "readium_pdf_is_preview"
        private const val EXTRA_INITIAL_PAGE = "readium_pdf_initial_page"
        private const val EXTRA_FOLLOW_INITIAL_PAGE = "readium_pdf_follow_initial_page"
        private const val EXTRA_INITIAL_PERCENT = "readium_pdf_initial_percent"
        private const val EXTRA_READ_ALOUD_OWNER_TOKEN = "readium_pdf_read_aloud_owner_token"
        private const val EXTRA_RESULT_PAGE = "readium_pdf_result_page"
        private const val EXTRA_RESULT_PAGE_COUNT = "readium_pdf_result_page_count"
        private const val EXTRA_RESULT_PERCENT = "readium_pdf_result_percent"
        private const val NAVIGATOR_TAG = "readium_pdf_navigator"

        fun createIntent(
            context: Context,
            file: File,
            fileId: String? = null,
            bookId: String? = null,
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
            .putExtra(EXTRA_BOOK_ID, bookId)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_AUTHOR, author)
            .putExtra(EXTRA_READER_KEY, readerKey)
            .putExtra(EXTRA_LIBRARY_ID, libraryId)
            .putExtra(EXTRA_IS_PREVIEW, launchMode == ReaderLaunchMode.PREVIEW)
            .putExtra(EXTRA_INITIAL_PAGE, initialPage)
            .putExtra(EXTRA_FOLLOW_INITIAL_PAGE, followInitialPage)
            // In the launch intent, so a reader the system rebuilt still owns its read aloud.
            .putExtra(EXTRA_READ_ALOUD_OWNER_TOKEN, UUID.randomUUID().toString())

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
