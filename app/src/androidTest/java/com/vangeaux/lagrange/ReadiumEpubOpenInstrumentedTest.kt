@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package com.vangeaux.lagrange

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.math.roundToInt
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.navigator.media.tts.AndroidTtsNavigatorFactory
import org.readium.navigator.media.tts.TtsNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.Spread
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Href
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.publication.services.coverFitting
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.content
import org.readium.r2.shared.publication.services.positions

@RunWith(AndroidJUnit4::class)
class ReadiumEpubOpenInstrumentedTest {
    @Test
    fun NewerTtsStartRejectsAnOlderResolvedRequestAndClaimsService() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-stacked-tts.epub")
        writeMultiResourceEpub(epub)
        val connected = CompletableDeferred<EpubTtsPlaybackService.PlaybackBinder>()
        val connection = EpubTtsServiceConnection(
            context = context,
            onConnected = { connected.complete(it) },
            onDisconnected = {}
        )
        connection.bind()
        var service: EpubTtsPlaybackService.PlaybackBinder? = null
        try {
            val activeService = withTimeout(5_000L) { connected.await() }
            service = activeService
            val firstRequest = EpubTtsRequestSession.begin()
            val secondRequest = EpubTtsRequestSession.begin()
            val epoch = EpubTtsAccountSession.currentEpoch()
            val first = EpubTtsSessionSpec(
                ownerToken = "older-reader",
                requestId = firstRequest,
                accountEpoch = epoch,
                readerKey = "older-book",
                libraryId = "",
                bookId = null,
                fileId = null,
                filePath = epub.absolutePath,
                title = "Older request",
                initialLocator = null,
                settings = EpubTtsSettings(),
                playWhenReady = false
            )
            val second = first.copy(
                ownerToken = "newer-reader",
                requestId = secondRequest,
                readerKey = "newer-book",
                title = "Newer request"
            )

            withContext(Dispatchers.Main.immediate) {
                assertTrue(!activeService.open(first))
                EpubTtsPlaybackService.start(
                    context = context,
                    ownerToken = second.ownerToken,
                    requestId = second.requestId,
                    accountEpoch = second.accountEpoch,
                    readerKey = second.readerKey,
                    title = second.title
                )
                assertTrue(activeService.open(second))
            }
            delay(250L)
            EpubTtsPlaybackService.start(
                context = context,
                ownerToken = first.ownerToken,
                requestId = first.requestId,
                accountEpoch = first.accountEpoch,
                readerKey = first.readerKey,
                title = first.title
            )
            delay(250L)
            withContext(Dispatchers.Main.immediate) {
                assertEquals("newer-reader", activeService.state.value.ownerToken)
                assertEquals("newer-book", activeService.state.value.readerKey)
            }
        } finally {
            withContext(Dispatchers.Main.immediate) { service?.stop("newer-reader") }
            connection.unbind()
            epub.delete()
        }
    }

    @Test
    fun EpubOpeningWhileStoppedAttachesAfterResumeWithoutStateLoss() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-stopped-open.epub")
        val readerKey = "instrumented-stopped-open-${System.nanoTime()}"
        writeMultiResourceEpub(epub)
        try {
            ActivityScenario.launch<ReadiumEpubReaderActivity>(
                ReadiumEpubReaderActivity.createIntent(
                    context = context,
                    file = epub,
                    title = "Stopped open regression",
                    readerKey = readerKey,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialChapter = 0,
                    initialPage = 0,
                    initialPageCount = 1,
                    initialPercent = null
                )
            ).use { scenario ->
                scenario.moveToState(Lifecycle.State.CREATED)
                delay(750L)
                scenario.moveToState(Lifecycle.State.RESUMED)
                awaitEpubLocator(scenario, context, readerKey)
            }
        } finally {
            epub.delete()
        }
    }

    @Test
    fun selectionActionModeCallbackShowsAndDismissesTheAnchoredWindow() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-selection-context-${System.nanoTime()}.epub")
        val readerKey = "instrumented-selection-context-${System.nanoTime()}"
        writeMultiResourceEpub(epub)
        try {
            ActivityScenario.launch<ReadiumEpubReaderActivity>(
                ReadiumEpubReaderActivity.createIntent(
                    context = context,
                    file = epub,
                    title = "Selection context regression",
                    readerKey = readerKey,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialChapter = 0,
                    initialPage = 0,
                    initialPageCount = 1,
                    initialPercent = null
                )
            ).use { scenario ->
                awaitEpubLocator(scenario, context, readerKey)
                val mode = TestSelectionActionMode()
                var callback: android.view.ActionMode.Callback? = null
                scenario.onActivity { activity ->
                    callback = activity.javaClass
                        .getDeclaredMethod("highlightActionModeCallback")
                        .apply { isAccessible = true }
                        .invoke(activity) as android.view.ActionMode.Callback
                    assertTrue(requireNotNull(callback).onCreateActionMode(mode, null))
                }
                var popupVisible = false
                for (attempt in 0 until 40) {
                    scenario.onActivity { activity ->
                        val field = activity.javaClass
                            .getDeclaredField("selectionContextPopupView")
                            .apply { isAccessible = true }
                        popupVisible = (field.get(activity) as? android.view.View)?.visibility ==
                            android.view.View.VISIBLE
                    }
                    if (popupVisible) break
                    delay(100L)
                }
                assertTrue("the selection callback should show its anchored popup", popupVisible)
                scenario.onActivity { activity ->
                    requireNotNull(callback).onDestroyActionMode(mode)
                    val field = activity.javaClass
                        .getDeclaredField("selectionContextPopupView")
                        .apply { isAccessible = true }
                    assertEquals(null, field.get(activity))
                }
            }
        } finally {
            epub.delete()
        }
    }

    @Test
    fun quoteCoverDecoderKeepsNativeSizeAndReturnsMutableBitmap() {
        val source = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
        val encoded = ByteArrayOutputStream().use { output ->
            assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, output))
            output.toByteArray()
        }
        source.recycle()

        val decoded = requireNotNull(decodeMutableEpubQuoteCover(encoded))
        try {
            assertTrue("decoded cover must be mutable for the in-place blur", decoded.isMutable)
            assertEquals(480, decoded.width)
            assertEquals(640, decoded.height)
            assertSame(decoded, blurredEpubQuoteCover(decoded))
            assertEquals(480, decoded.width)
            assertEquals(640, decoded.height)
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    @Test
    fun platformAlertDialogCanHostActivityOwnedComposePalette() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-dialog-compose-owner-${System.nanoTime()}.epub")
        val readerKey = "instrumented-dialog-compose-owner-${System.nanoTime()}"
        writeMultiResourceEpub(epub)
        try {
            ActivityScenario.launch<ReadiumEpubReaderActivity>(
                ReadiumEpubReaderActivity.createIntent(
                    context = context,
                    file = epub,
                    title = "Dialog Compose owner regression",
                    readerKey = readerKey,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialChapter = 0,
                    initialPage = 0,
                    initialPageCount = 1,
                    initialPercent = null
                )
            ).use { scenario ->
                awaitEpubLocator(scenario, context, readerKey)
                var dialog: android.app.AlertDialog? = null
                try {
                    scenario.onActivity { activity ->
                        val palette = androidx.compose.ui.platform.ComposeView(activity)
                        dialog = android.app.AlertDialog.Builder(activity)
                            .setView(palette)
                            .create()
                        val decor = requireNotNull(dialog?.window?.decorView)
                        installEpubDialogViewTreeOwners(decor, activity)
                        assertSame(activity, decor.findViewTreeLifecycleOwner())
                        palette.setContent {
                            androidx.compose.material3.Text("Dialog palette owner regression")
                        }
                        requireNotNull(dialog).show()
                        assertTrue(requireNotNull(dialog).isShowing)
                    }
                } finally {
                    scenario.onActivity { dialog?.dismiss() }
                }
            }
        } finally {
            epub.delete()
        }
    }

    private class TestSelectionActionMode : android.view.ActionMode() {
        private var title: CharSequence? = null
        private var subtitle: CharSequence? = null
        private var customView: android.view.View? = null

        override fun setTitle(title: CharSequence?) { this.title = title }
        override fun setTitle(resId: Int) = Unit
        override fun getTitle(): CharSequence? = title
        override fun setSubtitle(subtitle: CharSequence?) { this.subtitle = subtitle }
        override fun setSubtitle(resId: Int) = Unit
        override fun getSubtitle(): CharSequence? = subtitle
        override fun setCustomView(view: android.view.View?) { customView = view }
        override fun getCustomView(): android.view.View? = customView
        override fun invalidate() = Unit
        override fun finish() = Unit
        override fun getMenu(): android.view.Menu? = null
        override fun getMenuInflater(): android.view.MenuInflater? = null
    }

    @Test
    fun bookmarkCfiOpensAtItsSavedMidChapterPage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-bookmark-position.epub")
        val readerKey = "instrumented-bookmark-position-${System.nanoTime()}"
        writeMultiResourceEpub(epub)
        val pointScript = context.assets.open("foliate-bookmark-point-cfi.js")
            .bufferedReader()
            .use { it.readText() }
        try {
            ActivityScenario.launch<ReadiumEpubReaderActivity>(
                ReadiumEpubReaderActivity.createIntent(
                    context = context,
                    file = epub,
                    title = "Bookmark position regression",
                    readerKey = readerKey,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialChapter = 0,
                    initialPage = 0,
                    initialPageCount = 1,
                    initialPercent = null
                )
            ).use { scenario ->
                val initial = awaitEpubLocator(scenario, context, readerKey)
                scenario.onActivity { activity ->
                    val navigator = activity.supportFragmentManager
                        .findFragmentByTag("readium_epub_navigator") as? EpubNavigatorFragment
                    assertNotNull(navigator)
                    val target = requireNotNull(navigator).currentLocator.value
                        .copyWithLocations(progression = 0.72)
                    assertTrue("Could not move to the bookmark fixture's middle page", navigator.go(target))
                }
                awaitEpubLocatorProgression(scenario, minimumProgression = 0.4)

                val cfiResult = CompletableDeferred<String?>()
                scenario.onActivity { activity ->
                    activity.lifecycleScope.launch {
                        cfiResult.complete(activity.evaluateReaderJavascript(pointScript))
                    }
                }
                val innerCfi = decodeJavascriptString(withTimeout(10_000L) { cfiResult.await() })
                val cfi = requireNotNull(combineEpubPointCfi(spineIndex = 0, innerPointCfi = innerCfi))

                scenario.onActivity { activity ->
                    val navigator = activity.supportFragmentManager
                        .findFragmentByTag("readium_epub_navigator") as? EpubNavigatorFragment
                    val activeNavigator = requireNotNull(navigator)
                    assertTrue(
                        "Could not move away from the saved bookmark page",
                        activeNavigator.go(activeNavigator.currentLocator.value.copyWithLocations(progression = 0.0))
                    )
                }
                awaitEpubLocatorProgression(scenario, maximumProgression = 0.1)

                scenario.onActivity { activity ->
                    val navigator = activity.supportFragmentManager
                        .findFragmentByTag("readium_epub_navigator") as? EpubNavigatorFragment
                    Log.i(
                        "EpubBookmarkGeometry",
                        "before-open progression=${navigator?.currentLocator?.value?.locations?.progression} " +
                            readerGeometrySnapshot(activity)
                    )
                }
                scenario.onActivity { activity -> activity.openEpubBookmarkForTest(cfi) }
                val reopened = awaitEpubLocatorProgression(scenario, minimumProgression = 0.2)
                scenario.onActivity { activity ->
                    Log.i(
                        "EpubBookmarkGeometry",
                        "after-open progression=${reopened.locations.progression} ${readerGeometrySnapshot(activity)}"
                    )
                }
                assertEquals(initial.href.toString(), reopened.href.toString())
                assertTrue(
                    "Bookmark navigation returned to chapter start: progression=${reopened.locations.progression}",
                    requireNotNull(reopened.locations.progression) > 0.2
                )
            }
        } finally {
            epub.delete()
        }
    }

    @Test
    fun exitProgressLocatorAddsPointCfiWhenReadiumLocatorHasNone() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-exit-progress-cfi.epub")
        val readerKey = "instrumented-exit-progress-cfi-${System.nanoTime()}"
        writeMultiResourceEpub(epub)
        try {
            ActivityScenario.launch<ReadiumEpubReaderActivity>(
                ReadiumEpubReaderActivity.createIntent(
                    context = context,
                    file = epub,
                    title = "Exit progress CFI regression",
                    readerKey = readerKey,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialChapter = 0,
                    initialPage = 0,
                    initialPageCount = 1,
                    initialPercent = null
                )
            ).use { scenario ->
                val current = awaitEpubLocator(scenario, context, readerKey)
                assertEquals(null, epubBookmarkCfiFromLocatorJson(current.toJSON().toString()))

                val generated = withTimeout(10_000L) {
                    var result: String? = null
                    while (epubBookmarkCfiFromLocatorJson(result.orEmpty()) == null) {
                        val next = CompletableDeferred<String?>()
                        scenario.onActivity { activity ->
                            activity.lifecycleScope.launch {
                                next.complete(activity.currentEpubProgressLocatorJsonForExit())
                            }
                        }
                        result = next.await()
                        if (epubBookmarkCfiFromLocatorJson(result.orEmpty()) == null) delay(250L)
                    }
                    requireNotNull(result)
                }

                assertEquals(current.href.toString(), JSONObject(generated).optString("href"))
                assertNotNull(epubBookmarkCfiFromLocatorJson(generated))

                scenario.onActivity { activity ->
                    ReadiumEpubReaderActivity::class.java
                        .getDeclaredMethod("finishReader")
                        .apply { isAccessible = true }
                        .invoke(activity)
                }
                withTimeout(10_000L) {
                    while (scenario.state != Lifecycle.State.DESTROYED) delay(100L)
                }
            }
        } finally {
            epub.delete()
        }
    }

    @Test
    fun AndroidBackStopsAnActiveTtsServiceSession() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-close-tts.epub")
        val readerKey = "instrumented-close-tts-${System.nanoTime()}"
        writeMultiResourceEpub(epub)
        val connected = CompletableDeferred<EpubTtsPlaybackService.PlaybackBinder>()
        val connection = EpubTtsServiceConnection(
            context = context,
            onConnected = { connected.complete(it) },
            onDisconnected = {}
        )
        var binder: EpubTtsPlaybackService.PlaybackBinder? = null
        connection.bind()
        try {
            val service = withTimeout(5_000L) { connected.await() }
            binder = service
            val readerIntent = ReadiumEpubReaderActivity.createIntent(
                context = context,
                file = epub,
                title = "TTS close regression",
                readerKey = readerKey,
                launchMode = ReaderLaunchMode.NORMAL,
                initialChapter = 0,
                initialPage = 0,
                initialPageCount = 1,
                initialPercent = null
            )
            val ownerToken = readerIntent.getStringExtra(
                ReadiumEpubReaderActivity.EXTRA_TTS_OWNER_TOKEN
            )!!
            ActivityScenario.launch<ReadiumEpubReaderActivity>(readerIntent).use { scenario ->
                val locator = awaitEpubLocator(scenario, context, readerKey)
                withContext(Dispatchers.Main.immediate) {
                    val requestId = EpubTtsRequestSession.begin()
                    service.open(
                        EpubTtsSessionSpec(
                            ownerToken = ownerToken,
                            requestId = requestId,
                            accountEpoch = EpubTtsAccountSession.currentEpoch(),
                            readerKey = readerKey,
                            libraryId = "",
                            bookId = null,
                            fileId = null,
                            filePath = epub.absolutePath,
                            title = "TTS close regression",
                            initialLocator = locator,
                            settings = EpubTtsSettings(),
                            playWhenReady = false
                        )
                    )
                    assertTrue(service.state.value.hasSession)
                }

                scenario.onActivity { activity ->
                    activity.onBackPressedDispatcher.onBackPressed()
                    if (!activity.isFinishing) {
                        activity.onBackPressedDispatcher.onBackPressed()
                    }
                    assertTrue("Android Back did not finish the EPUB reader", activity.isFinishing)
                }
                assertEquals(EpubTtsServiceState(), service.state.value)
            }
        } finally {
            withContext(Dispatchers.Main.immediate) { binder?.stop() }
            connection.unbind()
            epub.delete()
        }
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun readiumTtsInitializesForTextualEpubWhenDeviceHasSpeechEngine() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<android.app.Application>()
        val epub = File(application.cacheDir, "readium-tts-probe.epub")
        writeMultiResourceEpub(epub)
        val opened = openReadiumEpub(application, epub) as ReadiumEpubOpenResult.Opened
        try {
            val factory = AndroidTtsNavigatorFactory(application, opened.publication)
            assertNotNull(factory)
            val speech = withTimeout(15_000L) {
                withContext(Dispatchers.Main.immediate) {
                    factory?.createNavigator(
                        listener = object : TtsNavigator.Listener {
                            override fun onStopRequested() = Unit
                        }
                    )?.getOrNull()
                }
            }
            // Android images are allowed to omit a TTS engine; a real device with one must
            // initialize the navigator and expose a text locator without speaking aloud.
            assumeNotNull(speech)
            requireNotNull(speech).useForTest {
                assertTrue(currentLocator.value.text.highlight.orEmpty().isNotBlank())
            }
            delay(500L)
        } finally {
            opened.publication.close()
            epub.delete()
        }
    }

    @Test
    fun epubTtsImageSettingsFilterDecorativeAltPathsInAnOpenedPublication() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-tts-decorative-image.epub")
        writeDecorativeImageEpub(epub)

        val hidden = openReadiumEpub(
            context,
            epub,
            ttsImageSettings = EpubTtsImageSettings()
        ) as ReadiumEpubOpenResult.Opened
        try {
            val content = requireNotNull(hidden.publication.content())
            val elements = content.elements()
            assertEquals(
                listOf("A sentence before the divider.", "After the divider."),
                elements.filterIsInstance<Content.TextualElement>().mapNotNull { it.text }
            )
            assertTrue(
                "content=${content.javaClass.name}; elements=${elements.map { it.javaClass.name }}",
                elements.none { it is Content.ImageElement }
            )
            assertTrue(elements.none { element ->
                element is Content.TextualElement &&
                    element.text.orEmpty().contains("C:\\Example\\Images")
            })
        } finally {
            hidden.publication.close()
        }

        val described = openReadiumEpub(
            context,
            epub,
            ttsImageSettings = EpubTtsImageSettings(readDescriptions = true)
        ) as ReadiumEpubOpenResult.Opened
        try {
            val captions = requireNotNull(described.publication.content()).elements()
                .filterIsInstance<Content.ImageElement>()
                .mapNotNull(Content.ImageElement::caption)
            assertEquals(emptyList<String>(), captions)
        } finally {
            described.publication.close()
        }

        val resourceOnly = openReadiumEpub(
            context,
            epub,
            ttsImageSettings = EpubTtsImageSettings(readResourceNames = true)
        ) as ReadiumEpubOpenResult.Opened
        try {
            val captions = requireNotNull(resourceOnly.publication.content()).elements()
                .filterIsInstance<Content.ImageElement>()
                .mapNotNull(Content.ImageElement::caption)
            assertEquals(1, captions.size)
            assertTrue(captions.single().startsWith("Resource: "))
            assertTrue(captions.single().endsWith("Images/divider.gif"))
            assertTrue(!captions.single().contains("X:\\Data"))
        } finally {
            resourceOnly.publication.close()
            epub.delete()
        }
    }

    @Test
    fun readerIntentEnablesNormalAnnotationFeaturesForItsBook() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-annotation-identity.epub")
        val intent = ReadiumEpubReaderActivity.createIntent(
            context = context,
            file = epub,
            bookId = "book-42",
            title = "Annotation identity",
            readerKey = "annotation-identity",
            launchMode = ReaderLaunchMode.NORMAL,
            initialChapter = 0,
            initialPage = 0,
            initialPageCount = 1,
            initialPercent = null
        )

        assertEquals("book-42", epubAnnotationBookId(intent))
        assertTrue(epubAnnotationFeaturesEnabled(intent))
    }

    @Test
    fun previewIntentDoesNotEnableAnnotationCreation() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val intent = ReadiumEpubReaderActivity.createIntent(
            context = context,
            file = File(context.cacheDir, "readium-preview-annotation-identity.epub"),
            bookId = "book-42",
            title = "Preview annotation identity",
            readerKey = "preview-annotation-identity",
            launchMode = ReaderLaunchMode.PREVIEW,
            initialChapter = 0,
            initialPage = 0,
            initialPageCount = 1,
            initialPercent = null
        )

        assertTrue(!epubAnnotationFeaturesEnabled(intent))
    }

    @Test
    fun oversizedInitialLocatorIsNotPlacedInReaderIntent() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val oversized = "x".repeat(MAX_SAVED_READER_LOCATOR_BYTES + 1)
        val intent = ReadiumEpubReaderActivity.createIntent(
            context = context,
            file = File(context.cacheDir, "readium-oversized-locator.epub"),
            title = "Oversized locator",
            readerKey = "oversized-locator",
            launchMode = ReaderLaunchMode.NORMAL,
            initialChapter = 0,
            initialPage = 0,
            initialLocatorJson = oversized
        )

        assertTrue(
            intent.extras?.keySet()?.none { key -> intent.extras?.get(key) == oversized } == true
        )
    }

    @Test
    fun opensEpubWithBitmapOnlySvgCover() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-svg-cover.epub")
        writeSvgCoverEpub(epub)

        val result = openReadiumEpub(context, epub)
        assertTrue(result is ReadiumEpubOpenResult.Opened)
        val publication = (result as ReadiumEpubOpenResult.Opened).publication
        try {
            assertTrue(publication.conformsTo(Publication.Profile.EPUB))
            assertEquals("Readium SVG Cover", publication.metadata.title)
            assertEquals(1, publication.readingOrder.size)
            val locator = requireNotNull(publication.locatorFromLink(publication.readingOrder.first()))
                .copyWithLocations(progression = 0.4, totalProgression = 0.4)
            val locatorKey = "instrumented-${System.nanoTime()}"
            context.getSharedPreferences("readium_epub_locations", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString(locatorKey, locator.toJSON().toString())
                .commit()
            assertEquals(locator, ReadiumEpubLocatorStore(context).read(locatorKey))
            val cover = requireNotNull(publication.cover())
            assertTrue(cover.width > 0)
            assertTrue(cover.height > 0)
            val fittedCover = requireNotNull(publication.coverFitting(Size(60, 90)))
            assertTrue(fittedCover.width in 1..60)
            assertTrue(fittedCover.height in 1..90)
            cover.recycle()
            if (fittedCover !== cover) fittedCover.recycle()
        } finally {
            publication.close()
            epub.delete()
        }
    }

    @Test
    fun malformedHtmlAttributesAreRepairedDuringPublicationReadWithoutSourceMutation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-malformed-xhtml.epub")
        writeMalformedXhtmlEpub(epub)

        val opened = openReadiumEpub(context, epub) as ReadiumEpubOpenResult.Opened
        try {
            val link = opened.publication.readingOrder.first()
            val resource = requireNotNull(opened.publication.get(link))
            val bytes = try {
                requireNotNull(readContinuousComicPageBytes(resource))
            } finally {
                resource.close()
            }
            val content = String(bytes, Charsets.UTF_8)
            assertTrue(content.contains("""<img src="../Images/cover.gif" alt="" class="cover" />"""))
            assertTrue(content.contains("""<p class="text">Repaired</p>"""))
        } finally {
            opened.publication.close()
        }

        ZipFile(epub).use { zip ->
            val sourceBytes = zip.getInputStream(zip.getEntry("OEBPS/Text/chapter.xhtml")).use {
                it.readBytes()
            }
            val source = String(sourceBytes, Charsets.UTF_8)
            assertTrue(source.contains("alt class=\"cover\""))
            assertTrue(!source.contains("alt=\"\""))
        }
        epub.delete()
        Unit
    }

    @Test
    fun tocTouchTargetsAreCompactedDuringPublicationReadWithoutSourceMutation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-toc-touch-targets.epub")
        writeTocTouchTargetEpub(epub)

        val opened = openReadiumEpub(context, epub) as ReadiumEpubOpenResult.Opened
        try {
            val link = opened.publication.readingOrder.first()
            val resource = requireNotNull(opened.publication.get(link))
            val bytes = try {
                requireNotNull(readContinuousComicPageBytes(resource))
            } finally {
                resource.close()
            }
            val content = String(bytes, Charsets.UTF_8)
            assertEquals(
                3,
                Regex("""<a\b[^>]*data-lagrange-toc-hit="compact"""").findAll(content).count()
            )
            assertTrue(content.contains("""<style id="lagrange-toc-touch-targets">"""))
        } finally {
            opened.publication.close()
        }

        ZipFile(epub).use { zip ->
            val sourceBytes = zip.getInputStream(zip.getEntry("OEBPS/Text/toc.xhtml")).use {
                it.readBytes()
            }
            val source = String(sourceBytes, Charsets.UTF_8)
            assertTrue(!source.contains("data-lagrange-toc-hit"))
            assertTrue(!source.contains("lagrange-toc-touch-targets"))
        }
        epub.delete()
        Unit
    }

    @Test
    fun resolvedReadiumImageHrefLoadsAndDecodesFromPublication() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-image-resource.epub")
        writeSvgCoverEpub(epub)

        val result = openReadiumEpub(context, epub)
        assertTrue(result is ReadiumEpubOpenResult.Opened)
        val publication = (result as ReadiumEpubOpenResult.Opened).publication
        try {
            val imageHref = requireNotNull(
                resolveEpubImageHref(
                    currentLocatorHref = "OEBPS/Text/titlepage.xhtml",
                    imageHrefs = listOf("https://readium/publication/OEBPS/Images/cover.jpg")
                )
            )
            assertEquals("OEBPS/Images/cover.jpg", imageHref)
            val resource = requireNotNull(publication.get(Link(href = requireNotNull(Href(imageHref)))))
            val bytes = try {
                requireNotNull(readContinuousComicPageBytes(resource))
            } finally {
                resource.close()
            }
            val bitmap = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            assertEquals(120, bitmap.width)
            assertEquals(180, bitmap.height)
            bitmap.recycle()
        } finally {
            publication.close()
            epub.delete()
        }
    }

    @Test
    fun currentDocumentBridgeInstallerIncludesColorPreservationAndImageGestures() {
        val script = epubCurrentDocumentInstallScript("gesture-installer")

        assertTrue(script.contains("bookorbit-readium-epub-image-color-preservation"))
        assertTrue(script.endsWith("gesture-installer"))
    }

    @Test
    fun currentDocumentBridgeRetriesInstallerAfterNullEvaluation() = runBlocking {
        val retried = CompletableDeferred<Unit>()
        var installAttempts = 0
        val bridgeJob = launch {
            runEpubCurrentDocumentBridgeLoop(
                installScript = { "install-current-document" },
                evaluateJavascript = { script ->
                    if (script == "install-current-document") {
                        installAttempts += 1
                        if (installAttempts == 2) retried.complete(Unit)
                        if (installAttempts == 1) null else "\"installed\""
                    } else {
                        null
                    }
                },
                onGesture = {},
                onImageLinkClick = {},
                pollIntervalMillis = 1L
            )
        }

        withTimeout(1_000L) { retried.await() }
        bridgeJob.cancelAndJoin()

        assertEquals(2, installAttempts)
    }

    @Test
    fun generatedEpubImageColorOverrideIsUniversalAndIdempotent() {
        val script = readiumEpubImageColorOverrideScript()

        assertTrue(script.contains("bookorbit-readium-epub-image-color-preservation"))
        assertEquals(1, script.split("createElement('style')").size - 1)
        assertEquals(1, script.split("appendChild(style)").size - 1)
        assertEquals(1, script.split("img, svg {").size - 1)
        assertEquals(1, script.split("\n          filter: none !important;").size - 1)
        assertEquals(1, script.split("\n          -webkit-filter: none !important;").size - 1)
        assertEquals(1, script.split("mix-blend-mode: normal !important;").size - 1)
        assertTrue(script.contains("return 'already-installed'"))
        assertTrue(script.indexOf("getElementById") < script.indexOf("createElement('style')"))
        assertTrue(!script.contains("readium-night-on"))
        assertTrue(!script.contains("readium-sepia-on"))
        assertTrue(!script.contains("titlepage"))
        assertTrue(!script.contains("gaiji"))
        assertTrue(!script.contains("brightness"))
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun mapsExistingAppearanceToReadiumPreferences() {
        val preferences = readiumPreferences(
            EpubReaderTheme.Dark,
            fontScale = 1.2f,
            paragraphSpacing = 0.8f
        )

        assertEquals(Theme.DARK, preferences.theme)
        assertEquals(1.2, requireNotNull(preferences.fontSize), 0.0001)
        assertEquals(0.8, requireNotNull(preferences.paragraphSpacing), 0.0001)
        assertEquals(0.0, requireNotNull(preferences.pageMargins), 0.0001)
        assertEquals(ColumnCount.ONE, preferences.columnCount)
        assertEquals(false, preferences.scroll)
        assertEquals(
            true,
            readiumPreferences(
                EpubReaderTheme.Dark,
                fontScale = 1.2f,
                layoutMode = ReaderLayoutMode.CONTINUOUS
            ).scroll
        )
        assertEquals(EpubReaderTheme.Dark.backgroundColor, preferences.backgroundColor?.int)
        assertEquals(null, preferences.fontFamily)
        assertEquals(
            FontFamily.SANS_SERIF,
            readiumPreferences(
                EpubReaderTheme.Dark,
                fontScale = 1.2f,
                fontFamily = EpubReaderFontFamily.SYSTEM_SANS_SERIF
            ).fontFamily
        )
        assertEquals(
            FontFamily.OPEN_DYSLEXIC,
            readiumPreferences(
                EpubReaderTheme.Dark,
                fontScale = 1.2f,
                fontFamily = EpubReaderFontFamily.OPEN_DYSLEXIC
            ).fontFamily
        )
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun singlePagePreferencesKeepOneColumnWithoutPageMargins() {
        val preferences = readiumPreferences(EpubReaderTheme.Sepia, fontScale = 1f)

        assertEquals(ColumnCount.ONE, preferences.columnCount)
        assertEquals(0.0, requireNotNull(preferences.pageMargins), 0.0)
        assertEquals(Spread.NEVER, preferences.spread)
        assertEquals(false, preferences.scroll)
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun paginatedSpreadRequestsTwoColumnsFixedLayoutSpreadsAndGutters() {
        val preferences = readiumPreferences(
            EpubReaderTheme.OledBlack,
            fontScale = 1.2f,
            layoutMode = ReaderLayoutMode.PAGINATED,
            twoPageSpread = true
        )

        assertEquals(ColumnCount.TWO, preferences.columnCount)
        assertEquals(EPUB_SPREAD_MIN_PAGE_MARGIN_CSS_PX, requireNotNull(preferences.pageMargins), 0.0)
        assertEquals(Spread.ALWAYS, preferences.spread)
        assertEquals(false, preferences.scroll)
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun spreadPreferencesCarryThePageMarginAndSinglePageKeepsNone() {
        val spread = readiumPreferences(
            EpubReaderTheme.Light, fontScale = 1f, twoPageSpread = true, spreadPageMarginCssPx = 40.0
        )
        assertEquals(40.0, requireNotNull(spread.pageMargins), 0.0)
        val tooSmall = readiumPreferences(
            EpubReaderTheme.Light, fontScale = 1f, twoPageSpread = true, spreadPageMarginCssPx = 2.0
        )
        assertEquals(EPUB_SPREAD_MIN_PAGE_MARGIN_CSS_PX, requireNotNull(tooSmall.pageMargins), 0.0)
        val single = readiumPreferences(
            EpubReaderTheme.Light, fontScale = 1f, twoPageSpread = false, spreadPageMarginCssPx = 40.0
        )
        assertEquals(0.0, requireNotNull(single.pageMargins), 0.0)
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun continuousLayoutIgnoresSpreadRequest() {
        val preferences = readiumPreferences(
            EpubReaderTheme.Dark,
            fontScale = 1f,
            layoutMode = ReaderLayoutMode.CONTINUOUS,
            twoPageSpread = true
        )

        assertEquals(ColumnCount.ONE, preferences.columnCount)
        assertEquals(0.0, requireNotNull(preferences.pageMargins), 0.0)
        assertEquals(Spread.NEVER, preferences.spread)
        assertEquals(true, preferences.scroll)
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun spreadLeavesTypographyPreferencesUnchanged() {
        fun preferences(spread: Boolean) = readiumPreferences(
            EpubReaderTheme.Light,
            fontScale = 1.4f,
            lineSpacing = 1.5f,
            fontFamily = EpubReaderFontFamily.SYSTEM_SERIF,
            wordSpacing = 0.3f,
            twoPageSpread = spread
        ).copy(columnCount = null, pageMargins = null, spread = null)

        assertEquals(preferences(false), preferences(true))
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test
    fun typesettingPreferencesMapToReadiumAlignmentHyphensAndLanguage() {
        val defaults = readiumPreferences(EpubReaderTheme.Light, fontScale = 1f)
        assertEquals(org.readium.r2.navigator.preferences.TextAlign.START, defaults.textAlign)
        assertEquals(false, defaults.hyphens)
        assertEquals(null, defaults.language)

        val justified = readiumPreferences(
            EpubReaderTheme.Light,
            fontScale = 1f,
            textAlignment = EpubTextAlignment.JUSTIFY,
            fallbackLanguage = "de-DE"
        )
        assertEquals(org.readium.r2.navigator.preferences.TextAlign.JUSTIFY, justified.textAlign)
        assertEquals(true, justified.hyphens)
        assertEquals("de-DE", justified.language?.code)

        val forcedOff = readiumPreferences(
            EpubReaderTheme.Light,
            fontScale = 1f,
            textAlignment = EpubTextAlignment.JUSTIFY,
            hyphenation = EpubHyphenation.OFF
        )
        assertEquals(false, forcedOff.hyphens)
    }

    @Test
    fun injectsCustomFontIntoAReaderCopyWithoutChangingTheSource() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = File(context.cacheDir, "custom-font-source.epub")
        val font = File(context.cacheDir, "custom-font-source.ttf")
        writeMinimalCustomFontEpub(source)
        font.writeBytes(byteArrayOf(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        val record = CustomFontRecord("custom-font-source.ttf", "Test font", "bookorbit-custom-test")

        try {
            val prepared = prepareEpubWithCustomFont(context, source, record, font)
            assertTrue(prepared.isFile)
            assertTrue(source.readBytes().isNotEmpty())
            ZipFile(prepared).use { zip ->
                assertTrue(zip.getEntry("bookorbit-fonts/${record.fileName}") != null)
                val chapter = zip.getInputStream(zip.getEntry("OEBPS/Text/chapter.xhtml")).bufferedReader().readText()
                assertTrue(chapter.contains("bookorbit-custom-font"))
                assertTrue(chapter.contains("../../bookorbit-fonts/${record.fileName}"))
                val packageXml = zip.getInputStream(zip.getEntry("OEBPS/content.opf")).bufferedReader().readText()
                assertTrue(packageXml.contains("bookorbit-custom-font"))
            }
        } finally {
            source.delete()
            font.delete()
        }
    }

    @Test
    fun selectsARealReadiumPositionForNonzeroServerPercentage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-server-percentage.epub")
        writeMultiResourceEpub(epub)

        val result = openReadiumEpub(context, epub)
        assertTrue(result is ReadiumEpubOpenResult.Opened)
        val publication = (result as ReadiumEpubOpenResult.Opened).publication
        try {
            val positions = publication.positions()
            assertTrue("EPUB did not expose generated positions", positions.size > 1)
            val selectedIndex = requireNotNull(
                selectReadiumPositionIndex(
                    targetProgression = 0.635,
                    totalProgressions = positions.map { it.locations.totalProgression }
                )
            )
            val selected = positions[selectedIndex]
            assertTrue((selected.locations.progression ?: 0.0) > 0.0)
            assertTrue((selected.locations.totalProgression ?: 0.0) <= 0.635)
        } finally {
            publication.close()
            epub.delete()
        }
    }

    @Test
    fun recreatesEpubReaderTwiceAtTheSameLocator() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-recreate.epub")
        val readerKey = "instrumented-recreate-${System.nanoTime()}"
        writeSvgCoverEpub(epub)

        ActivityScenario.launch<ReadiumEpubReaderActivity>(
            ReadiumEpubReaderActivity.createIntent(
                context = context,
                file = epub,
                title = "Readium recreation",
                readerKey = readerKey,
                launchMode = ReaderLaunchMode.NORMAL,
                initialChapter = 0,
                initialPage = 0,
                initialPageCount = 1,
                initialPercent = null
            )
        ).use { scenario ->
            val expected = awaitEpubLocator(scenario, context, readerKey)
            var playbackOwner: EpubMediaOverlayPlaybackViewModel? = null
            scenario.onActivity { activity ->
                playbackOwner = ViewModelProvider(activity)[EpubMediaOverlayPlaybackViewModel::class.java]
            }
            repeat(2) {
                scenario.recreate()
                val restored = awaitEpubLocator(scenario, context, readerKey)
                assertEquals(expected.href, restored.href)
                assertEquals(expected.locations.progression, restored.locations.progression)
                scenario.onActivity { activity ->
                    assertSame(
                        playbackOwner,
                        ViewModelProvider(activity)[EpubMediaOverlayPlaybackViewModel::class.java]
                    )
                    assertEquals(
                        1,
                        activity.supportFragmentManager.fragments.count { fragment ->
                            fragment.tag == "readium_epub_navigator"
                        }
                    )
                    assertEquals(false, activity.isFinishing)
                }
            }
        }
        epub.delete()
    }

    @Test
    fun centerTapOpensLightweightReaderChrome() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val epub = File(context.cacheDir, "readium-center-tap.epub")
        writeSvgCoverEpub(epub)

        ActivityScenario.launch<ReadiumEpubReaderActivity>(
            ReadiumEpubReaderActivity.createIntent(
                context = context,
                file = epub,
                title = "Readium SVG Cover",
                readerKey = "instrumented-center-tap",
                launchMode = ReaderLaunchMode.NORMAL,
                initialChapter = 0,
                initialPage = 0,
                initialPageCount = 1,
                initialPercent = null
            )
        ).use { scenario ->
            var navigatorReady = false
            var attempts = 0
            while (!navigatorReady && attempts < 40) {
                scenario.onActivity { activity ->
                    navigatorReady = activity.supportFragmentManager
                        .findFragmentByTag("readium_epub_navigator") is EpubNavigatorFragment
                }
                if (!navigatorReady) SystemClock.sleep(250)
                attempts += 1
            }
            assertTrue("Readium navigator did not become ready", navigatorReady)
            var tutorialWasShown = false
            var tutorialVisible = false
            var normalReadingPadding = 0
            scenario.onActivity { activity ->
                tutorialWasShown = activity.hasShownTapZoneTutorial()
                tutorialVisible = activity.isTapZoneTutorialVisible()
            }
            assertTrue("EPUB tap-zone tutorial was not shown on reader entry", tutorialWasShown)
            SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
            scenario.onActivity {
                tutorialVisible = it.isTapZoneTutorialVisible()
                it.applyReaderPreferencesForTest { preferences ->
                    preferences.copy(
                        showPageProgress = false,
                        showTimeAndBattery = true,
                        showChapterTitle = false
                    )
                }
                assertEquals(true, it.isProgressFooterVisible())
                assertEquals(false, it.progressFooterRowsForTest().showPageProgress)
                assertEquals(true, it.progressFooterRowsForTest().showTimeAndBattery)
                assertEquals(false, it.progressFooterRowsForTest().showChapterTitle)
                assertEquals(30, it.progressFooterHeightDpForTest())
                normalReadingPadding = it.readerContentBottomPaddingForTest()
            }
            assertEquals(false, tutorialVisible)
            var tapX = 0f
            var tapY = 0f
            scenario.onActivity { activity ->
                val decor = activity.window.decorView
                val location = IntArray(2)
                decor.getLocationOnScreen(location)
                tapX = location[0] + decor.width / 2f
                tapY = location[1] + decor.height / 2f
            }
            val downTime = SystemClock.uptimeMillis()
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, tapX, tapY, 0).also { event ->
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                automation.injectInputEvent(event, true)
                event.recycle()
            }
            MotionEvent.obtain(downTime, downTime + 50, MotionEvent.ACTION_UP, tapX, tapY, 0).also { event ->
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                automation.injectInputEvent(event, true)
                event.recycle()
            }
            SystemClock.sleep(500)
            var controlsVisible = false
            var optionsVisible = true
            scenario.onActivity { activity ->
                controlsVisible = activity.areLightweightControlsVisible()
                optionsVisible = activity.areReaderOptionsVisible()
                assertTrue("EPUB secondary footer row was not visible with reader controls", activity.isProgressFooterVisible())
                assertEquals(false, activity.progressFooterRowsForTest().showPageProgress)
                assertEquals(true, activity.progressFooterRowsForTest().showTimeAndBattery)
                assertEquals(30, activity.progressFooterHeightDpForTest())
                assertTrue(
                    "EPUB reader chrome was drawn behind the progress footer",
                    readerChromeDrawsAboveProgressFooter(activity)
                )
                assertEquals(normalReadingPadding, activity.readerContentBottomPaddingForTest())
                val paddingBeforeOptions = activity.readerContentBottomPaddingForTest()
                activity.showReaderOptionsForTest()
                assertEquals(true, activity.areReaderOptionsVisible())
                assertEquals(paddingBeforeOptions, activity.readerContentBottomPaddingForTest())
                activity.hideReaderOptionsForTest()
                assertEquals(false, activity.areReaderOptionsVisible())
                assertEquals(true, activity.areLightweightControlsVisible())
                assertEquals(paddingBeforeOptions, activity.readerContentBottomPaddingForTest())
                activity.applyReaderPreferencesForTest { preferences ->
                    preferences.copy(showTimeAndBattery = false)
                }
                assertEquals(false, activity.isProgressFooterVisible())
                assertEquals(false, activity.progressFooterRowsForTest().showPageProgress)
                assertEquals(false, activity.progressFooterRowsForTest().showTimeAndBattery)
                assertEquals(0, activity.progressFooterHeightDpForTest())
                val expectedReservedHeightPx = (30 * activity.resources.displayMetrics.density).roundToInt()
                assertEquals(
                    expectedReservedHeightPx,
                    paddingBeforeOptions - activity.readerContentBottomPaddingForTest()
                )
            }
            assertTrue("Center tap did not open the lightweight reader chrome", controlsVisible)
            assertEquals(false, optionsVisible)
        }
        epub.delete()
    }

    private fun awaitEpubLocator(
        scenario: ActivityScenario<ReadiumEpubReaderActivity>,
        @Suppress("UNUSED_PARAMETER") context: android.content.Context,
        @Suppress("UNUSED_PARAMETER") readerKey: String
    ): org.readium.r2.shared.publication.Locator {
        repeat(40) {
            var ready = false
            var current: org.readium.r2.shared.publication.Locator? = null
            scenario.onActivity { activity ->
                val navigator = activity.supportFragmentManager
                    .findFragmentByTag("readium_epub_navigator") as? EpubNavigatorFragment
                ready = navigator != null
                current = navigator?.currentLocator?.value
            }
            if (ready && current != null) return requireNotNull(current)
            SystemClock.sleep(250)
        }
        error("EPUB navigator and locator did not become ready")
    }

    private suspend fun awaitEpubLocatorProgression(
        scenario: ActivityScenario<ReadiumEpubReaderActivity>,
        minimumProgression: Double? = null,
        maximumProgression: Double? = null
    ): org.readium.r2.shared.publication.Locator = withTimeout(10_000L) {
        var reached: org.readium.r2.shared.publication.Locator? = null
        while (reached == null) {
            var current: org.readium.r2.shared.publication.Locator? = null
            scenario.onActivity { activity ->
                val navigator = activity.supportFragmentManager
                    .findFragmentByTag("readium_epub_navigator") as? EpubNavigatorFragment
                current = navigator?.currentLocator?.value
            }
            reached = current?.takeIf {
                it.locations.progression?.let { progression ->
                    (minimumProgression == null || progression >= minimumProgression) &&
                        (maximumProgression == null || progression <= maximumProgression)
                } == true
            }
            if (reached == null) delay(100L)
        }
        requireNotNull(reached)
    }

    private fun readerGeometrySnapshot(activity: ReadiumEpubReaderActivity): String {
        val activityClass = activity.javaClass
        val viewport = activityClass.getDeclaredField("readerViewport").apply { isAccessible = true }
            .get(activity) as android.view.View
        val container = activityClass.getDeclaredField("readerContainer").apply { isAccessible = true }
            .get(activity) as android.view.View
        return "viewport=${viewport.width}x${viewport.height} " +
            "container=${container.width}x${container.height} " +
            "padding=[${container.paddingLeft},${container.paddingTop},${container.paddingRight},${container.paddingBottom}] " +
            "translationY=${container.translationY}"
    }

    private fun readerChromeDrawsAboveProgressFooter(activity: ReadiumEpubReaderActivity): Boolean {
        val activityClass = activity.javaClass
        val viewport = activityClass.getDeclaredField("readerViewport").apply { isAccessible = true }
            .get(activity) as android.view.ViewGroup
        val footer = activityClass.getDeclaredField("footerView").apply { isAccessible = true }
            .get(activity) as android.view.View
        val chrome = activityClass.getDeclaredField("chromeView").apply { isAccessible = true }
            .get(activity) as android.view.View
        return viewport.indexOfChild(chrome) > viewport.indexOfChild(footer)
    }

    private fun writeMultiResourceEpub(target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.writeStored("mimetype", "application/epub+zip".toByteArray())
            zip.writeDeflated(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="book-id">readium-server-percentage</dc:identifier>
                    <dc:title>Readium Server Percentage</dc:title>
                    <dc:language>en</dc:language>
                    <meta property="dcterms:modified">2026-07-24T00:00:00Z</meta>
                  </metadata>
                  <manifest>
                    <item id="chapter-1" href="Text/chapter-1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="chapter-2" href="Text/chapter-2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="chapter-3" href="Text/chapter-3.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine>
                    <itemref idref="chapter-1"/>
                    <itemref idref="chapter-2"/>
                    <itemref idref="chapter-3"/>
                  </spine>
                </package>
                """.trimIndent().toByteArray()
            )
            repeat(3) { index ->
                val repeatedText = "Chapter ${index + 1} reading content. ".repeat((index + 1) * 80)
                zip.writeDeflated(
                    "OEBPS/Text/chapter-${index + 1}.xhtml",
                    """
                    <html xmlns="http://www.w3.org/1999/xhtml">
                      <head><title>Chapter ${index + 1}</title></head>
                      <body><h1>Chapter ${index + 1}</h1><p>$repeatedText</p></body>
                    </html>
                    """.trimIndent().toByteArray()
                )
            }
        }
    }

    private inline fun <T> org.readium.navigator.media.tts.AndroidTtsNavigator.useForTest(
        block: org.readium.navigator.media.tts.AndroidTtsNavigator.() -> T
    ): T = try {
        block()
    } finally {
        close()
    }

    private fun writeSvgCoverEpub(target: File) {
        val coverBytes = ByteArrayOutputStream().use { output ->
            Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.MAGENTA)
                compress(Bitmap.CompressFormat.JPEG, 92, output)
                recycle()
            }
            output.toByteArray()
        }
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.writeStored("mimetype", "application/epub+zip".toByteArray())
            zip.writeDeflated(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="book-id">readium-svg-cover</dc:identifier>
                    <dc:title>Readium SVG Cover</dc:title>
                    <dc:language>en</dc:language>
                    <meta property="dcterms:modified">2026-07-20T00:00:00Z</meta>
                  </metadata>
                  <manifest>
                    <item id="cover-page" href="Text/titlepage.xhtml" media-type="application/xhtml+xml"/>
                    <item id="cover" href="Images/cover.jpg" media-type="image/jpeg" properties="cover-image"/>
                  </manifest>
                  <spine><itemref idref="cover-page"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/Text/titlepage.xhtml",
                """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><title>Cover</title></head>
                  <body>
                    <svg xmlns="http://www.w3.org/2000/svg"
                         xmlns:xlink="http://www.w3.org/1999/xlink"
                         width="100%" height="100%" viewBox="0 0 120 180">
                      <image width="120" height="180" xlink:href="../Images/cover.jpg"/>
                    </svg>
                  </body>
                </html>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated("OEBPS/Images/cover.jpg", coverBytes)
        }
    }

    private fun writeDecorativeImageEpub(target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.writeStored("mimetype", "application/epub+zip".toByteArray())
            zip.writeDeflated(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="book-id">readium-tts-decorative-image</dc:identifier>
                    <dc:title>Decorative image TTS</dc:title>
                    <dc:language>en</dc:language>
                    <meta property="dcterms:modified">2026-10-08T00:00:00Z</meta>
                  </metadata>
                  <manifest>
                    <item id="chapter" href="Text/chapter.xhtml" media-type="application/xhtml+xml"/>
                    <item id="divider" href="Images/divider.gif" media-type="image/gif"/>
                  </manifest>
                  <spine><itemref idref="chapter"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/Text/chapter.xhtml",
                """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><title>Chapter</title></head>
                  <body>
                    <p>A sentence before the divider.</p>
                    <img src="../Images/divider.gif" alt="Description: C:\Example\Images\divider.gif"/>
                    <p>After the divider.</p>
                  </body>
                </html>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/Images/divider.gif",
                byteArrayOf(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)
            )
        }
    }

    private fun writeMalformedXhtmlEpub(target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.writeStored("mimetype", "application/epub+zip".toByteArray())
            zip.writeDeflated(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="book-id">readium-malformed-xhtml</dc:identifier>
                    <dc:title>Malformed XHTML</dc:title>
                    <dc:language>en</dc:language>
                    <meta property="dcterms:modified">2026-12-18T00:00:00Z</meta>
                  </metadata>
                  <manifest>
                    <item id="chapter" href="Text/chapter.xhtml" media-type="application/xhtml+xml"/>
                    <item id="cover" href="Images/cover.gif" media-type="image/gif"/>
                  </manifest>
                  <spine><itemref idref="chapter"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/Text/chapter.xhtml",
                """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><title>Malformed XHTML</title></head>
                  <body>
                    <img src="../Images/cover.gif" alt class="cover" />
                    <p onclick class="text">Repaired</p>
                  </body>
                </html>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/Images/cover.gif",
                byteArrayOf(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)
            )
        }
    }

    private fun writeTocTouchTargetEpub(target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.writeStored("mimetype", "application/epub+zip".toByteArray())
            zip.writeDeflated(
                "META-INF/container.xml",
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="book-id">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:identifier id="book-id">readium-toc-touch-targets</dc:identifier>
                    <dc:title>TOC Touch Targets</dc:title>
                    <dc:language>en</dc:language>
                    <meta property="dcterms:modified">2026-12-18T00:00:00Z</meta>
                  </metadata>
                  <manifest>
                    <item id="toc" href="Text/toc.xhtml" media-type="application/xhtml+xml"/>
                    <item id="chapter-1" href="Text/chapter-1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="chapter-2" href="Text/chapter-2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="chapter-3" href="Text/chapter-3.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine>
                    <itemref idref="toc"/>
                    <itemref idref="chapter-1"/>
                    <itemref idref="chapter-2"/>
                    <itemref idref="chapter-3"/>
                  </spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zip.writeDeflated(
                "OEBPS/Text/toc.xhtml",
                """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><title>Contents</title></head>
                  <body>
                    <h1>Contents</h1>
                    <div class="toc"><a href="chapter-1.xhtml"><p>Chapter One</p></a></div>
                    <div class="toc"><a href="chapter-2.xhtml"><p>Chapter Two</p></a></div>
                    <div class="toc"><a href="chapter-3.xhtml"><p>Chapter Three</p></a></div>
                  </body>
                </html>
                """.trimIndent().toByteArray()
            )
            repeat(3) { index ->
                zip.writeDeflated(
                    "OEBPS/Text/chapter-${index + 1}.xhtml",
                    """
                    <html xmlns="http://www.w3.org/1999/xhtml">
                      <head><title>Chapter ${index + 1}</title></head>
                      <body><p>Chapter ${index + 1} text.</p></body>
                    </html>
                    """.trimIndent().toByteArray()
                )
            }
        }
    }

    private fun ZipOutputStream.writeStored(name: String, bytes: ByteArray) {
        val crc = CRC32().apply { update(bytes) }
        putNextEntry(
            ZipEntry(name).apply {
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                compressedSize = bytes.size.toLong()
                this.crc = crc.value
            }
        )
        write(bytes)
        closeEntry()
    }

    private fun ZipOutputStream.writeDeflated(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    private fun writeMinimalCustomFontEpub(file: File) {
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.writeStored("mimetype", "application/epub+zip".toByteArray())
            zip.writeDeflated("META-INF/container.xml", """
                <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles>
                </container>
            """.trimIndent().toByteArray())
            zip.writeDeflated("OEBPS/content.opf", """
                <package xmlns="http://www.idpf.org/2007/opf"><manifest>
                  <item id="chapter" href="Text/chapter.xhtml" media-type="application/xhtml+xml"/>
                </manifest><spine><itemref idref="chapter"/></spine></package>
            """.trimIndent().toByteArray())
            zip.writeDeflated("OEBPS/Text/chapter.xhtml", """
                <html xmlns="http://www.w3.org/1999/xhtml"><head></head><body>Test</body></html>
            """.trimIndent().toByteArray())
        }
    }
}
