package com.vangeaux.lagrange

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.navigator.image.ImageNavigatorFragment
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.mediatype.MediaType

@RunWith(AndroidJUnit4::class)
class ReadiumComicOpenInstrumentedTest {
    @Test
    fun opensCbzAndPersistsExactLocator() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cbz = File(context.cacheDir, "readium-comic-open.cbz")
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.BLUE))

        val result = openReadiumComic(context, cbz)
        assertTrue(result is ReadiumComicOpenResult.Opened)
        val publication = (result as ReadiumComicOpenResult.Opened).publication
        try {
            assertTrue(publication.conformsTo(Publication.Profile.DIVINA))
            assertEquals(2, publication.readingOrder.size)
            val locator = requireNotNull(publication.locatorFromLink(publication.readingOrder[1]))
            val key = "instrumented-comic-" + System.nanoTime()
            ReadiumComicLocatorStore(context).save(key, locator)
            assertEquals(locator, ReadiumComicLocatorStore(context).read(key))
        } finally {
            publication.close()
            cbz.delete()
        }
        Unit
    }

    @Test
    fun paginatedBoundarySwipesShowConfirmationAtEitherEnd() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        withSinglePageComicProfile(context) { libraryId ->
            verifyBoundarySwipe(
                context = context,
                libraryId = libraryId,
                initialPage = 2,
                horizontalOffset = -500f,
                expectedDirection = ComicVolumeNavigationDirection.NEXT,
                targetTitle = "Volume 3"
            )
            verifyBoundarySwipe(
                context = context,
                libraryId = libraryId,
                initialPage = 0,
                horizontalOffset = 500f,
                expectedDirection = ComicVolumeNavigationDirection.PREVIOUS,
                targetTitle = "Volume 0"
            )
        }
    }

    @Test
    fun paginatedVolumeButtonsShowConfirmationAtEitherBoundary() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        withSinglePageComicProfile(context, volumeButtonPageNavigation = true) { libraryId ->
            verifyBoundaryVolumeButton(
                context = context,
                libraryId = libraryId,
                initialPage = 2,
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                expectedDirection = ComicVolumeNavigationDirection.NEXT,
                targetTitle = "Volume 3"
            )
        }
        withSinglePageComicProfile(
            context,
            volumeButtonPageNavigation = true,
            reverseVolumeButtonNavigation = true
        ) { libraryId ->
            verifyBoundaryVolumeButton(
                context = context,
                libraryId = libraryId,
                initialPage = 0,
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                expectedDirection = ComicVolumeNavigationDirection.PREVIOUS,
                targetTitle = "Volume 0"
            )
        }
    }

    @Test
    fun paginatedVolumeButtonsKeepInteriorTurnsAndRespectDisabledOrMissingNeighbors() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        withSinglePageComicProfile(context, volumeButtonPageNavigation = true) { libraryId ->
            verifyVolumeButtonBehavior(
                context = context,
                libraryId = libraryId,
                initialPage = 1,
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                expectedPage = 2,
                expectedHandoffs = 0
            )
        }
        withSinglePageComicProfile(context) { libraryId ->
            verifyVolumeButtonBehavior(
                context = context,
                libraryId = libraryId,
                initialPage = 2,
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                expectedPage = 2,
                expectedHandoffs = 0
            )
        }
        withSinglePageComicProfile(context, volumeButtonPageNavigation = true) { libraryId ->
            verifyVolumeButtonBehavior(
                context = context,
                libraryId = libraryId,
                initialPage = 2,
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                expectedPage = 2,
                expectedHandoffs = 1
            )
        }
        withSinglePageComicProfile(context, volumeButtonPageNavigation = true) { libraryId ->
            verifyVolumeButtonBehavior(
                context = context,
                libraryId = libraryId,
                initialPage = 0,
                keyCode = KeyEvent.KEYCODE_VOLUME_UP,
                expectedPage = 0,
                expectedHandoffs = 0,
                launchMode = ReaderLaunchMode.PREVIEW
            )
        }
    }

    @Test
    fun paginatedBoundarySwipeShowsLoadingUntilAdjacentVolumeIsPrepared() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cbz = File(context.cacheDir, "readium-comic-boundary-loading-${System.nanoTime()}.cbz")
        val readerKey = "instrumented-comic-boundary-loading-${System.nanoTime()}"
        val target = ReaderState(
            book = BookSummary(
                libraryId = "instrumented",
                id = "loading-target",
                fileId = "loading-target-file",
                title = "Loading target volume",
                format = "cbz",
                mediaKind = MediaKind.COMIC
            )
        )
        val preparationStarted = CompletableDeferred<Unit>()
        val releasePreparation = CompletableDeferred<Unit>()
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        paginatedComicVolumeHandoffs.register(readerKey) { direction ->
            assertEquals(ComicVolumeNavigationDirection.NEXT, direction)
            preparationStarted.complete(Unit)
            releasePreparation.await()
            target
        }
        try {
            withSinglePageComicProfile(context) { libraryId ->
                ActivityScenario.launch<ReadiumComicReaderActivity>(
                    ReadiumComicReaderActivity.createIntent(
                        context = context,
                        file = cbz,
                        title = "Volume 1",
                        readerKey = readerKey,
                        libraryId = libraryId,
                        launchMode = ReaderLaunchMode.NORMAL,
                        initialPage = 2
                    )
                ).use { scenario ->
                    awaitComicLocator(scenario, context, readerKey)
                    SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
                    injectHorizontalSwipe(scenario, -500f)
                    runBlocking { withTimeout(5_000L) { preparationStarted.await() } }
                    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                    assertTrue(
                        "Loading feedback should remain visible while adjacent-volume preparation is suspended",
                        automation.rootInActiveWindow
                            ?.findAccessibilityNodeInfosByText(context.getString(R.string.comic_volume_loading))
                            ?.isNotEmpty() == true
                    )
                    releasePreparation.complete(Unit)
                    var confirmationVisible = false
                    repeat(50) {
                        confirmationVisible = automation.rootInActiveWindow
                            ?.findAccessibilityNodeInfosByText("Loading target volume")
                            ?.isNotEmpty() == true
                        if (!confirmationVisible) SystemClock.sleep(100)
                    }
                    assertTrue("Adjacent-volume confirmation did not appear", confirmationVisible)
                    assertTrue(
                        "Loading feedback should be removed when confirmation is shown",
                        automation.rootInActiveWindow
                            ?.findAccessibilityNodeInfosByText(context.getString(R.string.comic_volume_loading))
                            ?.isEmpty() == true
                    )
                }
            }
        } finally {
            releasePreparation.complete(Unit)
            paginatedComicVolumeHandoffs.unregister(readerKey)
            cbz.delete()
        }
    }

    @Test
    fun paginatedBoundaryTapShowsLoadingUntilAdjacentVolumeIsPrepared() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cbz = File(context.cacheDir, "readium-comic-boundary-tap-loading-${System.nanoTime()}.cbz")
        val readerKey = "instrumented-comic-boundary-tap-loading-${System.nanoTime()}"
        val target = ReaderState(
            book = BookSummary(
                libraryId = "instrumented",
                id = "tap-loading-target",
                fileId = "tap-loading-target-file",
                title = "Tap loading target volume",
                format = "cbz",
                mediaKind = MediaKind.COMIC
            )
        )
        val preparationStarted = CompletableDeferred<Unit>()
        val releasePreparation = CompletableDeferred<Unit>()
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        paginatedComicVolumeHandoffs.register(readerKey) { direction ->
            assertEquals(ComicVolumeNavigationDirection.NEXT, direction)
            preparationStarted.complete(Unit)
            releasePreparation.await()
            target
        }
        try {
            withSinglePageComicProfile(context) { libraryId ->
                ActivityScenario.launch<ReadiumComicReaderActivity>(
                    ReadiumComicReaderActivity.createIntent(
                        context = context,
                        file = cbz,
                        title = "Volume 1",
                        readerKey = readerKey,
                        libraryId = libraryId,
                        launchMode = ReaderLaunchMode.NORMAL,
                        initialPage = 2
                    )
                ).use { scenario ->
                    awaitComicLocator(scenario, context, readerKey)
                    SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
                    injectNextBoundaryTap(scenario)
                    runBlocking { withTimeout(5_000L) { preparationStarted.await() } }
                    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                    assertTrue(
                        "Boundary tap should show loading feedback while adjacent-volume preparation is suspended",
                        automation.rootInActiveWindow
                            ?.findAccessibilityNodeInfosByText(context.getString(R.string.comic_volume_loading))
                            ?.isNotEmpty() == true
                    )
                    releasePreparation.complete(Unit)
                    var confirmationVisible = false
                    repeat(50) {
                        confirmationVisible = automation.rootInActiveWindow
                            ?.findAccessibilityNodeInfosByText("Tap loading target volume")
                            ?.isNotEmpty() == true
                        if (!confirmationVisible) SystemClock.sleep(100)
                    }
                    assertTrue("Adjacent-volume confirmation did not appear after boundary tap", confirmationVisible)
                }
            }
        } finally {
            releasePreparation.complete(Unit)
            paginatedComicVolumeHandoffs.unregister(readerKey)
            cbz.delete()
        }
    }

    @Test
    fun paginatedInteriorSwipeStillTurnsPageWithoutAdjacentVolumeConfirmation() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cbz = File(context.cacheDir, "readium-comic-interior-swipe.cbz")
        val readerKey = "instrumented-comic-interior-swipe-${System.nanoTime()}"
        val unexpectedTarget = ReaderState(
            book = BookSummary(
                libraryId = "instrumented",
                id = "unexpected-volume",
                fileId = "unexpected-volume-file",
                title = "Unexpected adjacent volume",
                format = "cbz",
                mediaKind = MediaKind.COMIC
            )
        )
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        paginatedComicVolumeHandoffs.register(readerKey) { direction ->
            assertEquals(ComicVolumeNavigationDirection.NEXT, direction)
            unexpectedTarget
        }
        try {
            withSinglePageComicProfile(context) { libraryId ->
                ActivityScenario.launch<ReadiumComicReaderActivity>(
                    ReadiumComicReaderActivity.createIntent(
                        context = context,
                        file = cbz,
                        title = "Volume 1",
                        readerKey = readerKey,
                        libraryId = libraryId,
                        launchMode = ReaderLaunchMode.NORMAL,
                        initialPage = 1
                    )
                ).use { scenario ->
                    awaitComicLocator(scenario, context, readerKey)
                    SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
                    scenario.onActivity { activity ->
                        assertEquals(1, activity.currentPageIndexForTest())
                    }
                    injectHorizontalSwipe(scenario, -500f)
                    var movedToNextPage = false
                    var observedPageIndex = -1
                    repeat(20) {
                        scenario.onActivity { activity ->
                            observedPageIndex = activity.currentPageIndexForTest()
                            movedToNextPage = observedPageIndex == 2
                        }
                        if (!movedToNextPage) SystemClock.sleep(100)
                    }
                    assertTrue(
                        "Native paginated swipe did not advance to the next page; current page=$observedPageIndex",
                        movedToNextPage
                    )
                    assertTrue(
                        "An interior-page swipe must not show adjacent-volume confirmation",
                        InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow
                            ?.findAccessibilityNodeInfosByText("Unexpected adjacent volume")
                            ?.isEmpty() == true
                    )
                }
            }
        } finally {
            paginatedComicVolumeHandoffs.unregister(readerKey)
            cbz.delete()
        }
    }

    private fun verifyBoundarySwipe(
        context: android.content.Context,
        libraryId: String,
        initialPage: Int,
        horizontalOffset: Float,
        expectedDirection: ComicVolumeNavigationDirection,
        targetTitle: String
    ) {
        val cbz = File(context.cacheDir, "readium-comic-boundary-swipe-${System.nanoTime()}.cbz")
        val readerKey = "instrumented-comic-boundary-swipe-${System.nanoTime()}"
        val target = ReaderState(
            book = BookSummary(
                libraryId = "instrumented",
                id = "target-${expectedDirection.name.lowercase()}",
                fileId = "target-file-${expectedDirection.name.lowercase()}",
                title = targetTitle,
                format = "cbz",
                mediaKind = MediaKind.COMIC
            )
        )
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        paginatedComicVolumeHandoffs.register(readerKey) { direction ->
            assertEquals(expectedDirection, direction)
            target
        }
        try {
            ActivityScenario.launch<ReadiumComicReaderActivity>(
                ReadiumComicReaderActivity.createIntent(
                    context = context,
                    file = cbz,
                    title = "Volume 1",
                    readerKey = readerKey,
                    libraryId = libraryId,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialPage = initialPage
                )
            ).use { scenario ->
                awaitComicLocator(scenario, context, readerKey)
                SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
                scenario.onActivity { activity ->
                    assertEquals(initialPage, activity.currentPageIndexForTest())
                }
                injectHorizontalSwipe(scenario, horizontalOffset)
                val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                var destinationVisible = false
                repeat(20) {
                    destinationVisible = automation.rootInActiveWindow
                        ?.findAccessibilityNodeInfosByText(targetTitle)
                        ?.isNotEmpty() == true
                    if (!destinationVisible) SystemClock.sleep(100)
                }
                assertTrue("Boundary swipe did not show adjacent-volume confirmation for $targetTitle", destinationVisible)
            }
        } finally {
            paginatedComicVolumeHandoffs.unregister(readerKey)
            cbz.delete()
        }
    }

    private fun verifyBoundaryVolumeButton(
        context: android.content.Context,
        libraryId: String,
        initialPage: Int,
        keyCode: Int,
        expectedDirection: ComicVolumeNavigationDirection,
        targetTitle: String
    ) {
        val cbz = File(context.cacheDir, "readium-comic-volume-key-${System.nanoTime()}.cbz")
        val readerKey = "instrumented-comic-volume-key-${System.nanoTime()}"
        val target = ReaderState(
            book = BookSummary(
                libraryId = "instrumented",
                id = "volume-key-${expectedDirection.name.lowercase()}",
                fileId = "volume-key-file-${expectedDirection.name.lowercase()}",
                title = targetTitle,
                format = "cbz",
                mediaKind = MediaKind.COMIC
            )
        )
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        paginatedComicVolumeHandoffs.register(readerKey) { direction ->
            assertEquals(expectedDirection, direction)
            target
        }
        try {
            ActivityScenario.launch<ReadiumComicReaderActivity>(
                ReadiumComicReaderActivity.createIntent(
                    context = context,
                    file = cbz,
                    title = "Current volume",
                    readerKey = readerKey,
                    libraryId = libraryId,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialPage = initialPage
                )
            ).use { scenario ->
                awaitComicLocator(scenario, context, readerKey)
                SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
                scenario.onActivity { activity ->
                    assertEquals(initialPage, activity.currentPageIndexForTest())
                }
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
                val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                var destinationVisible = false
                repeat(30) {
                    destinationVisible = automation.rootInActiveWindow
                        ?.findAccessibilityNodeInfosByText(targetTitle)
                        ?.isNotEmpty() == true
                    if (!destinationVisible) SystemClock.sleep(100)
                }
                assertTrue("Volume key did not show confirmation for $targetTitle", destinationVisible)
            }
        } finally {
            paginatedComicVolumeHandoffs.unregister(readerKey)
            cbz.delete()
        }
    }

    private fun verifyVolumeButtonBehavior(
        context: android.content.Context,
        libraryId: String,
        initialPage: Int,
        keyCode: Int,
        expectedPage: Int,
        expectedHandoffs: Int,
        launchMode: ReaderLaunchMode = ReaderLaunchMode.NORMAL
    ) {
        val cbz = File(context.cacheDir, "readium-comic-volume-behavior-${System.nanoTime()}.cbz")
        val readerKey = "instrumented-comic-volume-behavior-${System.nanoTime()}"
        val handoffs = AtomicInteger()
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        paginatedComicVolumeHandoffs.register(readerKey) {
            handoffs.incrementAndGet()
            null
        }
        try {
            ActivityScenario.launch<ReadiumComicReaderActivity>(
                ReadiumComicReaderActivity.createIntent(
                    context = context,
                    file = cbz,
                    title = "Current volume",
                    readerKey = readerKey,
                    libraryId = libraryId,
                    launchMode = launchMode,
                    initialPage = initialPage
                )
            ).use { scenario ->
                if (launchMode == ReaderLaunchMode.PREVIEW) {
                    awaitComicNavigator(scenario)
                } else {
                    awaitComicLocator(scenario, context, readerKey)
                }
                SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
                scenario.onActivity { activity ->
                    assertEquals(initialPage, activity.currentPageIndexForTest())
                }
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(keyCode)
                var observedPage = initialPage
                for (attempt in 0 until 50) {
                    scenario.onActivity { activity ->
                        observedPage = activity.currentPageIndexForTest()
                    }
                    if (observedPage == expectedPage && handoffs.get() == expectedHandoffs) break
                    SystemClock.sleep(100)
                }
                SystemClock.sleep(500L)
                scenario.onActivity { activity ->
                    observedPage = activity.currentPageIndexForTest()
                }
                assertEquals(expectedPage, observedPage)
                assertEquals(expectedHandoffs, handoffs.get())
            }
        } finally {
            paginatedComicVolumeHandoffs.unregister(readerKey)
            cbz.delete()
        }
    }

    private fun injectNextBoundaryTap(scenario: ActivityScenario<ReadiumComicReaderActivity>) {
        var tapX = 0f
        var tapY = 0f
        scenario.onActivity { activity ->
            val decor = activity.window.decorView
            val location = IntArray(2)
            decor.getLocationOnScreen(location)
            tapX = location[0] + decor.width * 0.85f
            tapY = location[1] + decor.height * 0.5f
        }
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input tap ${tapX.toInt()} ${tapY.toInt()}")
            .use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { stream ->
                    stream.copyTo(ByteArrayOutputStream())
                }
            }
    }

    private fun injectHorizontalSwipe(
        scenario: ActivityScenario<ReadiumComicReaderActivity>,
        horizontalOffset: Float
    ) {
        var startX = 0f
        var startY = 0f
        var distance = 0f
        scenario.onActivity { activity ->
            val decor = activity.window.decorView
            val location = IntArray(2)
            decor.getLocationOnScreen(location)
            distance = minOf(500f, decor.width * 0.45f)
            startX = location[0] + decor.width * 0.5f
            startY = location[1] + decor.height * 0.5f
        }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val endX = startX + if (horizontalOffset < 0f) -distance else distance
        val command = "input swipe ${startX.toInt()} ${startY.toInt()} ${endX.toInt()} ${startY.toInt()} 250"
        automation.executeShellCommand(command).use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { stream ->
                stream.copyTo(ByteArrayOutputStream())
            }
        }
    }

    @Test
    fun connectedComicPreparationLoadsOnlyMetadataAndFirstPage() = runBlocking {
        val pagesUrl = "https://bookorbit.test/api/v1/cbz/files/file/pages"
        val firstPage = pageBytes(Color.MAGENTA)
        val requested = mutableListOf<String>()

        val result = prepareReadiumComic(
            book = BookSummary(
                libraryId = "library",
                id = "remote-comic",
                fileId = "file",
                title = "Remote comic",
                format = "cbr",
                mediaKind = MediaKind.COMIC
            ),
            localFile = null,
            pagesUrl = pagesUrl,
            pageLoader = { url ->
                requested += url
                when (url) {
                    pagesUrl -> org.json.JSONObject()
                        .put("pageCount", 40)
                        .toString()
                        .toByteArray()
                    pagesUrl + "/0" -> firstPage
                    else -> error("Preparation fetched a page eagerly: " + url)
                }
            }
        )

        assertTrue(result is ReadiumComicPreparationResult.Remote)
        result as ReadiumComicPreparationResult.Remote
        assertEquals(40, result.pageCount)
        assertEquals(MediaType.JPEG, result.pageMediaType)
        assertEquals(listOf(pagesUrl, pagesUrl + "/0"), requested)
    }

    @Test
    fun remotePublicationOpensWithoutFetchingAllPagesAndReadsSelectedPageOnly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pages = listOf(pageBytes(Color.RED), pageBytes(Color.GREEN))
        val server = MockWebServer()
        server.dispatcher = imagePageDispatcher(pages)
        server.start()
        try {
            val result = openReadiumRemoteComic(
                context = context,
                title = "Remote comic",
                pagesUrl = server.url("/pages").toString().trimEnd('/'),
                pageCount = pages.size,
                pageMediaType = MediaType.JPEG,
                httpClient = DefaultHttpClient()
            )
            assertTrue(result is ReadiumComicOpenResult.Opened)
            val publication = (result as ReadiumComicOpenResult.Opened).publication
            try {
                assertEquals(0, server.requestCount)
                val secondPage = requireNotNull(publication.get(publication.readingOrder[1]))
                val bytes = secondPage.read(0L..15L).getOrNull()
                assertArrayEquals(pages[1].copyOfRange(0, 16), bytes)
                assertEquals(1, server.requestCount)
                assertEquals("/pages/1", server.takeRequest().path)
            } finally {
                publication.close()
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun remotePublicationOpensGrimmoryOneBasedPageTemplateAndReadsSelectedPage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pages = listOf(pageBytes(Color.RED), pageBytes(Color.GREEN))
        val server = MockWebServer()
        server.dispatcher = imagePageDispatcher(pages, pageNumberBase = 1)
        server.start()
        try {
            val pageTemplate = server.url("/api/v1/media/book/42/cbx/pages/")
                .toString().trimEnd('/') + "/{page1}"
            val result = openReadiumRemoteComic(
                context = context,
                title = "Grimmory comic",
                pagesUrl = pageTemplate,
                pageCount = pages.size,
                pageMediaType = MediaType.JPEG,
                httpClient = DefaultHttpClient()
            )
            assertTrue(result is ReadiumComicOpenResult.Opened)
            val publication = (result as ReadiumComicOpenResult.Opened).publication
            try {
                assertEquals(0, server.requestCount)
                assertEquals(2, publication.readingOrder.size)
                val secondPage = requireNotNull(publication.get(publication.readingOrder[1]))
                val bytes = secondPage.read(0L..15L).getOrNull()
                assertArrayEquals(pages[1].copyOfRange(0, 16), bytes)
                assertEquals("/api/v1/media/book/42/cbx/pages/2", server.takeRequest().path)
            } finally {
                publication.close()
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun continuousRemotePageAllowsChunkedResponsesWithoutContentLength() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val page = pageBytes(Color.CYAN)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse()
                .setHeader("Content-Type", "image/jpeg")
                .setChunkedBody(Buffer().write(page), 32)
        }
        server.start()
        try {
            val result = openReadiumRemoteComic(
                context = context,
                title = "Chunked preview",
                pagesUrl = server.url("/pages").toString().trimEnd('/'),
                pageCount = 1,
                pageMediaType = MediaType.JPEG,
                httpClient = DefaultHttpClient()
            ) as ReadiumComicOpenResult.Opened
            try {
                val resource = requireNotNull(result.publication.get(result.publication.readingOrder.first()))
                assertArrayEquals(page, readContinuousComicPageBytes(resource))
            } finally {
                result.publication.close()
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun recreatesComicReaderTwiceAtTheSameLocator() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cbz = File(context.cacheDir, "readium-comic-recreate.cbz")
        val readerKey = "instrumented-comic-recreate-${System.nanoTime()}"
        writeCbz(cbz, pageBytes(Color.RED), pageBytes(Color.BLUE))

        withSinglePageComicProfile(context) { libraryId ->
        ActivityScenario.launch<ReadiumComicReaderActivity>(
            ReadiumComicReaderActivity.createIntent(
                context = context,
                file = cbz,
                title = "Comic recreation",
                readerKey = readerKey,
                libraryId = libraryId,
                launchMode = ReaderLaunchMode.NORMAL,
                initialPage = 0
            )
        ).use { scenario ->
            val expected = awaitComicLocator(scenario, context, readerKey)
            repeat(2) {
                scenario.recreate()
                val restored = awaitComicLocator(scenario, context, readerKey)
                assertEquals(expected.href, restored.href)
                assertEquals(expected.locations.position, restored.locations.position)
                scenario.onActivity { activity ->
                    assertEquals(
                        1,
                        activity.supportFragmentManager.fragments.count { fragment ->
                            fragment.tag == "readium_comic_navigator"
                        }
                    )
                    assertEquals(false, activity.isFinishing)
                }
            }
        }
        }
        cbz.delete()
    }

    @Test
    fun centerTapOpensComicChrome() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        withSinglePageComicProfile(context) { libraryId ->
            assertCenterTapOpensChrome(context, libraryId, "single") { activity ->
                activity.supportFragmentManager
                    .findFragmentByTag("readium_comic_navigator") is ImageNavigatorFragment
            }
        }
    }

    @Test
    fun centerTapOpensComicChromeInTwoPageSpread() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = AppPreferencesStore(context)
        val original = store.read()
        val libraryId = "instrumented-comic-spread-${System.nanoTime()}"
        store.save(
            original.copy(lockOrientation = true, lockedOrientation = LockedOrientation.LANDSCAPE)
                .withReaderPreferences(libraryId, LibraryReaderPreferences(twoPageSpread = ReaderSpreadMode.AUTO))
        )
        try {
            assertCenterTapOpensChrome(context, libraryId, "spread") { activity ->
                org.junit.Assume.assumeTrue(
                    "Requires a large horizontal window (unfolded foldable or tablet)",
                    shouldUseTwoPageSpread(
                        ReaderSpreadMode.AUTO,
                        ReaderWindowState.fromConfiguration(activity.resources.configuration),
                        ReaderLayoutMode.PAGINATED
                    )
                )
                activity.isComicSpreadReaderVisible()
            }
        } finally {
            store.save(original)
        }
    }

    private fun assertCenterTapOpensChrome(
        context: android.content.Context,
        libraryId: String,
        label: String,
        isReady: (ReadiumComicReaderActivity) -> Boolean
    ) {
        val cbz = File(context.cacheDir, "readium-comic-center-tap-$label.cbz")
        writeCbz(cbz, pageBytes(Color.MAGENTA), pageBytes(Color.GREEN), pageBytes(Color.BLUE))
        ActivityScenario.launch<ReadiumComicReaderActivity>(
            ReadiumComicReaderActivity.createIntent(
                context = context,
                file = cbz,
                title = "Comic test",
                readerKey = "instrumented-comic-center-tap-$label",
                libraryId = libraryId,
                launchMode = ReaderLaunchMode.NORMAL,
                initialPage = 0
            )
        ).use { scenario ->
            var navigatorReady = false
            var attempts = 0
            while (!navigatorReady && attempts < 40) {
                scenario.onActivity { activity ->
                    navigatorReady = isReady(activity)
                }
                if (!navigatorReady) SystemClock.sleep(250)
                attempts += 1
            }
            assertTrue("Comic reader ($label) did not become ready", navigatorReady)
            var tutorialWasShown = false
            var tutorialVisible = false
            var normalReadingPadding = 0
            scenario.onActivity { activity ->
                tutorialWasShown = activity.hasShownTapZoneTutorial()
                tutorialVisible = activity.isTapZoneTutorialVisible()
            }
            assertTrue("Comic tap-zone tutorial was not shown on reader entry", tutorialWasShown)
            SystemClock.sleep(READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS + 250L)
            scenario.onActivity { activity ->
                tutorialVisible = activity.isTapZoneTutorialVisible()
                activity.setShowPageProgressForTest(false)
                assertEquals(false, activity.isProgressFooterVisible())
                activity.setShowPageProgressForTest(true)
                normalReadingPadding = activity.readerContentBottomPaddingForTest()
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
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, tapX, tapY, 0).also {
                it.source = InputDevice.SOURCE_TOUCHSCREEN
                automation.injectInputEvent(it, true)
                it.recycle()
            }
            MotionEvent.obtain(downTime, downTime + 50, MotionEvent.ACTION_UP, tapX, tapY, 0).also {
                it.source = InputDevice.SOURCE_TOUCHSCREEN
                automation.injectInputEvent(it, true)
                it.recycle()
            }
            SystemClock.sleep(500)
            var controlsVisible = false
            var optionsVisible = true
            scenario.onActivity { activity ->
                controlsVisible = activity.areLightweightControlsVisible()
                optionsVisible = activity.areReaderOptionsVisible()
                assertTrue("Comic progress footer did not overlay reader controls", activity.isProgressFooterVisible())
                assertEquals(normalReadingPadding, activity.readerContentBottomPaddingForTest())
                val paddingBeforeOptions = activity.readerContentBottomPaddingForTest()
                activity.showReaderOptionsForTest()
                assertEquals(true, activity.areReaderOptionsVisible())
                assertEquals(paddingBeforeOptions, activity.readerContentBottomPaddingForTest())
                activity.hideReaderOptionsForTest()
                assertEquals(false, activity.areReaderOptionsVisible())
                assertEquals(true, activity.areLightweightControlsVisible())
                assertEquals(paddingBeforeOptions, activity.readerContentBottomPaddingForTest())
            }
            assertTrue("Center tap did not open comic reader chrome", controlsVisible)
            assertEquals(false, optionsVisible)
        }
        cbz.delete()
    }

    /** Pins the Readium single-page image navigator regardless of device window size. */
    private fun withSinglePageComicProfile(
        context: android.content.Context,
        volumeButtonPageNavigation: Boolean = false,
        reverseVolumeButtonNavigation: Boolean = false,
        block: (libraryId: String) -> Unit
    ) {
        val store = AppPreferencesStore(context)
        val original = store.read()
        val owner = requireNotNull(resolveReaderPreferenceOwner(context))
        val libraryId = "instrumented-comic-single-${System.nanoTime()}"
        store.save(
            original.withReaderPreferences(
                owner,
                libraryId,
                LibraryReaderPreferences(
                    twoPageSpread = ReaderSpreadMode.OFF,
                    volumeButtonPageNavigation = volumeButtonPageNavigation,
                    reverseVolumeButtonNavigation = reverseVolumeButtonNavigation
                )
            )
        )
        assertEquals(
            volumeButtonPageNavigation,
            store.read().readerPreferencesFor(owner, libraryId).volumeButtonPageNavigation
        )
        try {
            block(libraryId)
        } finally {
            store.save(original)
        }
    }

    private fun awaitComicNavigator(
        scenario: ActivityScenario<ReadiumComicReaderActivity>
    ) {
        repeat(40) {
            var ready = false
            scenario.onActivity { activity ->
                ready = activity.supportFragmentManager
                    .findFragmentByTag("readium_comic_navigator") is ImageNavigatorFragment
            }
            if (ready) return
            SystemClock.sleep(250)
        }
        error("Comic navigator did not become ready")
    }

    private fun awaitComicLocator(
        scenario: ActivityScenario<ReadiumComicReaderActivity>,
        context: android.content.Context,
        readerKey: String
    ): org.readium.r2.shared.publication.Locator {
        repeat(40) {
            var ready = false
            scenario.onActivity { activity ->
                ready = activity.supportFragmentManager
                    .findFragmentByTag("readium_comic_navigator") is ImageNavigatorFragment
            }
            val locator = ReadiumComicLocatorStore(context).read(readerKey)
            if (ready && locator != null) return locator
            SystemClock.sleep(250)
        }
        error("Comic navigator and locator did not become ready")
    }

    @Test
    fun continuousComicProfileOpensTheLazyReaderSurface() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cbz = File(context.cacheDir, "readium-comic-continuous.cbz")
        val libraryId = "instrumented-continuous-comics"
        val store = AppPreferencesStore(context)
        val original = store.read()
        writeCbz(cbz, pageBytes(Color.YELLOW), pageBytes(Color.CYAN))
        store.save(
            original.withReaderPreferences(
                libraryId,
                LibraryReaderPreferences(
                    comicLayoutMode = ReaderLayoutMode.CONTINUOUS,
                    comicPageGapDp = 24f
                )
            )
        )
        try {
            ActivityScenario.launch<ReadiumComicReaderActivity>(
                ReadiumComicReaderActivity.createIntent(
                    context = context,
                    file = cbz,
                    title = "Continuous comic test",
                    readerKey = "instrumented-comic-continuous",
                    libraryId = libraryId,
                    launchMode = ReaderLaunchMode.NORMAL,
                    initialPage = 0
                )
            ).use { scenario ->
                var continuousReaderReady = false
                var attempts = 0
                while (!continuousReaderReady && attempts < 40) {
                    scenario.onActivity { activity ->
                        continuousReaderReady = activity.isContinuousComicReaderVisible()
                    }
                    if (!continuousReaderReady) SystemClock.sleep(250)
                    attempts += 1
                }
                assertTrue("Continuous comic reader did not become ready", continuousReaderReady)
            }
        } finally {
            store.save(original)
            cbz.delete()
        }
    }

    private fun imagePageDispatcher(
        pages: List<ByteArray>,
        pageNumberBase: Int = 0
    ): Dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val pageIndex = request.path.orEmpty().substringAfterLast('/').toInt() - pageNumberBase
            val page = pages[pageIndex]
            val range = request.getHeader("Range")
            if (range == null) {
                return MockResponse()
                    .setHeader("Content-Type", "image/jpeg")
                    .setHeader("Content-Length", page.size)
                    .setBody(Buffer().write(page))
            }
            val bounds = range.removePrefix("bytes=").split("-")
            val start = bounds[0].toInt()
            val end = bounds.getOrNull(1)?.toIntOrNull() ?: page.lastIndex
            val slice = page.copyOfRange(start, end + 1)
            return MockResponse()
                .setResponseCode(206)
                .setHeader("Accept-Ranges", "bytes")
                .setHeader("Content-Range", "bytes " + start + "-" + end + "/" + page.size)
                .setHeader("Content-Type", "image/jpeg")
                .setHeader("Content-Length", slice.size)
                .setBody(Buffer().write(slice))
        }
    }

    private fun pageBytes(color: Int): ByteArray = ByteArrayOutputStream().use { output ->
        Bitmap.createBitmap(80, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
            compress(Bitmap.CompressFormat.JPEG, 90, output)
            recycle()
        }
        output.toByteArray()
    }

    private fun writeCbz(target: File, vararg pages: ByteArray) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            pages.forEachIndexed { index, bytes ->
                zip.putNextEntry(ZipEntry(index.toString().padStart(4, '0') + ".jpg"))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }
}
