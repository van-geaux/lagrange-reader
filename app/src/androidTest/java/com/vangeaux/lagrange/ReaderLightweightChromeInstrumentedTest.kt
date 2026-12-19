package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderLightweightChromeInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun epubChromeSeparatesNavigationListsAndSettings() {
        val backCount = mutableIntStateOf(0)
        val closeCount = mutableIntStateOf(0)
        val settingsCount = mutableIntStateOf(0)
        val typographyCount = mutableIntStateOf(0)
        val appearanceCount = mutableIntStateOf(0)
        val selectedPage = mutableIntStateOf(-1)
        val selectedChapter = mutableIntStateOf(-1)

        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize().testTag("reader-root")) {
                ReaderLightweightChrome(
                    title = "Test Book",
                    theme = EpubReaderTheme.Sepia,
                    positionKind = "Page",
                    positionTitles = listOf("Page 1", "Page 2", "Page 3", "Page 4"),
                    currentPosition = 1,
                    onBackToReading = { backCount.intValue++ },
                    onCloseBook = { closeCount.intValue++ },
                    onOpenSettings = { settingsCount.intValue++ },
                    onOpenTypography = { typographyCount.intValue++ },
                    onOpenAppearance = { appearanceCount.intValue++ },
                    onPositionSelected = { selectedPage.intValue = it },
                    listPositionKind = "Chapter",
                    listPositionTitles = listOf("Opening", "Second Chapter", "Finale"),
                    currentListPosition = 0,
                    onListPositionSelected = { selectedChapter.intValue = it },
                    secondaryPositionKind = "Chapter",
                    secondaryCurrentPosition = 0,
                    secondaryPositionCount = 3,
                    onSecondaryPositionSelected = { selectedChapter.intValue = it }
                )
            }
        }

        composeRule.onNodeWithTag("reader-lightweight-top-bar").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-lightweight-position-control").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-lightweight-bottom-bar").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-lightweight-position-list").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-lightweight-settings").assertIsDisplayed()
        composeRule.onNodeWithText("Test Book").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Bookmarks").assertCountEquals(0)
        composeRule.onAllNodesWithText("Back").assertCountEquals(0)
        composeRule.onNodeWithText("Exit").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous chapter").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Next chapter").assertIsEnabled().performClick()
        composeRule.onNodeWithContentDescription("Previous page").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Next page").assertIsEnabled().performClick()
        composeRule.onNodeWithContentDescription("Page jump bar").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Dismiss reader controls and continue reading").performClick()
        composeRule.onNodeWithContentDescription("Close book").performClick()
        composeRule.onNodeWithContentDescription("Typography").performClick()
        composeRule.onNodeWithContentDescription("Appearance").performClick()
        composeRule.onNodeWithContentDescription("Reader settings").performClick()
        composeRule.onNodeWithContentDescription("Chapters").performClick()
        composeRule.onNodeWithContentDescription("Select chapter 2: Second Chapter").performClick()

        composeRule.runOnIdle {
            assertEquals(1, backCount.intValue)
            assertEquals(1, closeCount.intValue)
            assertEquals(1, settingsCount.intValue)
            assertEquals(1, typographyCount.intValue)
            assertEquals(1, appearanceCount.intValue)
            assertEquals(2, selectedPage.intValue)
            assertEquals(1, selectedChapter.intValue)
        }

        val rootBounds = composeRule.onNodeWithTag("reader-root").fetchSemanticsNode().boundsInRoot
        val exitBounds = composeRule.onNodeWithText("Exit").fetchSemanticsNode().boundsInRoot
        val titleBounds = composeRule.onNodeWithText("Test Book").fetchSemanticsNode().boundsInRoot
        assertTrue(exitBounds.left < titleBounds.left)
        val controlBounds = composeRule
            .onNodeWithTag("reader-lightweight-position-control")
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals(rootBounds.right, controlBounds.right, 1f)
        assertEquals(
            rootBounds.height * READER_POSITION_CONTROL_HEIGHT_FRACTION,
            controlBounds.height,
            2f
        )
    }

    @Test
    fun chapterLabelAndProgressUseSeparateRowsForLargeChapterCounts() {
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "Many chapters",
                theme = EpubReaderTheme.Light,
                positionKind = "Page",
                positionTitles = listOf("Page 1", "Page 2"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {},
                secondaryPositionKind = "Chapter",
                secondaryCurrentPosition = 127,
                secondaryPositionCount = 512,
                onSecondaryPositionSelected = {}
            )
        }

        val chapterLabel = composeRule.onNodeWithTag(
            "reader-lightweight-secondary-position-label",
            useUnmergedTree = true
        )
        val chapterProgress = composeRule.onNodeWithTag(
            "reader-lightweight-secondary-position-progress",
            useUnmergedTree = true
        )
        chapterLabel.assertIsDisplayed()
        chapterProgress.assertIsDisplayed()
        val labelBounds = chapterLabel.fetchSemanticsNode().boundsInRoot
        val progressBounds = chapterProgress.fetchSemanticsNode().boundsInRoot
        assertTrue("Chapter label and count should occupy separate lines", labelBounds.top < progressBounds.top)
        assertTrue(
            "Large chapter count should fit the 64dp control interior",
            progressBounds.width <= with(composeRule.density) { 64.dp.toPx() } + 1f
        )
        composeRule.onNodeWithContentDescription("Chapter 128/512").assertIsDisplayed()
    }

    @Test
    fun chapterListActionStaysVisibleButDisabledWhenNotSelectable() {
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "Single chapter book",
                theme = EpubReaderTheme.Sepia,
                positionKind = "Page",
                positionTitles = listOf("Page 1"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {},
                listPositionKind = "Chapter",
                listPositionTitles = listOf("Only chapter"),
                listPositionEnabled = false
            )
        }

        composeRule.onNodeWithTag("reader-lightweight-position-list")
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun comicPageListActionStaysVisibleButDisabledInOverflow() {
        composeRule.setContent {
            Box(modifier = Modifier.width(100.dp).height(560.dp)) {
                ReaderLightweightChrome(
                    title = "Comic",
                    theme = EpubReaderTheme.Light,
                    positionKind = "Page",
                    positionTitles = listOf("Page 1", "Page 2"),
                    currentPosition = 0,
                    onBackToReading = {},
                    onCloseBook = {},
                    onOpenSettings = {},
                    onPositionSelected = {},
                    listPositionEnabled = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.onNodeWithTag("reader-lightweight-overflow").performClick()
        composeRule.onNodeWithTag("reader-lightweight-overflow-position-list")
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun pageListActionRemainsEnabledByDefault() {
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "PDF",
                theme = EpubReaderTheme.Light,
                positionKind = "Page",
                positionTitles = listOf("Page 1", "Page 2"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {}
            )
        }

        composeRule.onNodeWithTag("reader-lightweight-position-list")
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    @Test
    fun epubChromeShowsBookmarkActionOnlyWhenProvided() {
        val openedCount = mutableIntStateOf(0)
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "Test Book",
                theme = EpubReaderTheme.Sepia,
                positionKind = "Page",
                positionTitles = listOf("Page 1"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {},
                onOpenBookmarks = { openedCount.intValue++ }
            )
        }

        composeRule.onNodeWithContentDescription("Bookmarks").assertIsDisplayed().performClick()
        val bookmarkBounds = composeRule.onNodeWithContentDescription("Bookmarks").fetchSemanticsNode().boundsInRoot
        val settingsBounds = composeRule.onNodeWithTag("reader-lightweight-settings").fetchSemanticsNode().boundsInRoot
        assertTrue(settingsBounds.left > bookmarkBounds.right)
        composeRule.runOnIdle { assertEquals(1, openedCount.intValue) }
    }

    @Test
    fun readerModeCanBeChangedFromDedicatedToggleButton() {
        val activeTheme = mutableStateOf(EpubReaderTheme.Sepia)
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "Mode test",
                theme = activeTheme.value,
                positionKind = "Page",
                positionTitles = listOf("Page 1"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {},
                onToggleDarkLight = {
                    activeTheme.value = if (activeTheme.value.usesDarkReaderChrome()) {
                        EpubReaderTheme.Light
                    } else {
                        EpubReaderTheme.Dark
                    }
                }
            )
        }

        val modeToggle = composeRule.onNodeWithTag("reader-lightweight-mode-toggle")
            .assertIsDisplayed()
            .assertHasClickAction()
        var modeSemantics = modeToggle.fetchSemanticsNode().config
        assertEquals(
            listOf("Switch to dark mode"),
            modeSemantics[SemanticsProperties.ContentDescription]
        )
        assertEquals("Light mode", modeSemantics[SemanticsProperties.StateDescription])

        modeToggle.performClick()
        modeSemantics = composeRule.onNodeWithTag("reader-lightweight-mode-toggle")
            .fetchSemanticsNode().config
        assertEquals(
            listOf("Switch to light mode"),
            modeSemantics[SemanticsProperties.ContentDescription]
        )
        assertEquals("Dark mode", modeSemantics[SemanticsProperties.StateDescription])
    }

    @Test
    fun readerBottomActionsStayInOneRowWhenAllActionsFit() {
        composeRule.setContent {
            Box(modifier = Modifier.width(320.dp).height(560.dp).testTag("reader-narrow-root")) {
                ReaderLightweightChrome(
                    title = "Narrow mode test",
                    theme = EpubReaderTheme.Light,
                    positionKind = "Page",
                    positionTitles = listOf("Page 1"),
                    currentPosition = 0,
                    onBackToReading = {},
                    onCloseBook = {},
                    onOpenSettings = {},
                    onPositionSelected = {},
                    onListenToNarration = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val rootBounds = composeRule.onNodeWithTag("reader-narrow-root")
            .fetchSemanticsNode().boundsInRoot
        val actionTags = listOf(
            "reader-lightweight-position-list",
            "reader-lightweight-listen",
            "reader-lightweight-typography",
            "reader-lightweight-appearance",
            "reader-lightweight-mode-toggle"
        )
        val bounds = actionTags.associateWith { tag ->
            val node = composeRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
            node.boundsInRoot
        }
        listOf("Listen", "Typography", "Appearance", "Light mode", "Dark mode").forEach { label ->
            composeRule.onAllNodesWithText(label).assertCountEquals(0)
        }
        composeRule.onNodeWithTag("reader-lightweight-overflow").assertDoesNotExist()
        bounds.values.forEach { actionBounds ->
            assertTrue(actionBounds.left >= rootBounds.left)
            assertTrue(actionBounds.right <= rootBounds.right)
        }
        assertEquals(1, bounds.values.map { it.top }.distinct().size)
    }

    @Test
    fun narrowReaderActionsKeepModeToggleInlineAndOverflowTypographyAndAppearance() {
        composeRule.setContent {
            Box(modifier = Modifier.width(240.dp).height(560.dp).testTag("reader-extra-narrow-root")) {
                ReaderLightweightChrome(
                    title = "Extra narrow mode test",
                    theme = EpubReaderTheme.Light,
                    positionKind = "Page",
                    positionTitles = listOf("Page 1"),
                    currentPosition = 0,
                    onBackToReading = {},
                    onCloseBook = {},
                    onOpenSettings = {},
                    onPositionSelected = {},
                    onListenToNarration = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val inlineTags = listOf(
            "reader-lightweight-position-list",
            "reader-lightweight-listen",
            "reader-lightweight-mode-toggle",
            "reader-lightweight-overflow"
        )
        val inlineBounds = inlineTags.associateWith { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertEquals(1, inlineBounds.values.map { it.top }.distinct().size)
        assertTrue(
            inlineBounds.getValue("reader-lightweight-mode-toggle").right <
                inlineBounds.getValue("reader-lightweight-overflow").left
        )
        composeRule.onAllNodesWithTag("reader-lightweight-typography").assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-lightweight-appearance").assertCountEquals(0)

        composeRule.onNodeWithTag("reader-lightweight-overflow").performClick()
        composeRule.onNodeWithText("Typography").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onAllNodesWithText("Light mode").assertCountEquals(0)
        composeRule.onAllNodesWithText("Dark mode").assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-lightweight-overflow-light-mode").assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-lightweight-overflow-dark-mode").assertCountEquals(0)
    }

    @Test
    fun comicChromeUsesPageVocabulary() {
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "Test Comic",
                theme = EpubReaderTheme.Dark,
                positionKind = "Page",
                positionTitles = listOf("Page 1", "Page 2"),
                currentPosition = 1,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {}
            )
        }

        composeRule.onNodeWithContentDescription("Pages").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous page").assertIsEnabled()
        composeRule.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Page jump bar").assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-lightweight-listen").assertCountEquals(0)
    }

    @Test
    fun comicChromeTitleTracksActiveVolumeChanges() {
        val activeTitle = mutableStateOf("Volume 2")
        composeRule.setContent {
            ReaderLightweightChrome(
                title = activeTitle.value,
                theme = EpubReaderTheme.Dark,
                positionKind = "Page",
                positionTitles = listOf("Page 1", "Page 2"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {}
            )
        }

        composeRule.onNodeWithText("Volume 2").assertIsDisplayed()
        composeRule.runOnIdle { activeTitle.value = "Volume 3" }
        composeRule.onNodeWithText("Volume 3").assertIsDisplayed()
        composeRule.onAllNodesWithText("Volume 2").assertCountEquals(0)
    }

    @Test
    fun epubChromeShowsNarrationActionWhenAvailable() {
        val listenCount = mutableIntStateOf(0)
        composeRule.setContent {
            ReaderLightweightChrome(
                title = "Narrated EPUB",
                theme = EpubReaderTheme.Sepia,
                positionKind = "Page",
                positionTitles = listOf("Page 1"),
                currentPosition = 0,
                onBackToReading = {},
                onCloseBook = {},
                onOpenSettings = {},
                onPositionSelected = {},
                onListenToNarration = { listenCount.intValue++ }
            )
        }

        composeRule.onNodeWithTag("reader-lightweight-listen").assertIsDisplayed()
        composeRule.onAllNodesWithText("Listen").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Listen to narration")
            .assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertEquals(1, listenCount.intValue) }
    }

    @Test
    fun viewOnlyBannerConfirmsReadModeWithoutLeavingItsReservedSpace() {
        val confirmCount = mutableIntStateOf(0)
        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize().testTag("view-only-root")) {
                ViewOnlyModeBanner(
                    onConfirmReadMode = { confirmCount.intValue++ },
                    progressPercent = 42f,
                    pageIndex = 2,
                    pageCount = 10
                )
            }
        }

        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.onNodeWithText(targetContext.getString(R.string.preview_banner_label))
            .assertIsDisplayed()
        composeRule.onNodeWithText("42%").assertIsDisplayed()
        composeRule.onNodeWithText(targetContext.getString(R.string.preview_banner_page_progress, 3, 10))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("view-only-mode-banner").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("view-only-confirmation-dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Leave preview mode?").assertIsDisplayed()
        composeRule.onNodeWithText("You’ll switch to reading mode, remain on this page, and start saving reading progress.").assertIsDisplayed()
        composeRule.onNodeWithTag("view-only-cancel-read-mode").performClick()
        composeRule.onNodeWithTag("view-only-confirmation-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("view-only-mode-banner").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Switch to reading mode").performClick()

        composeRule.runOnIdle { assertEquals(1, confirmCount.intValue) }
        val rootBounds = composeRule.onNodeWithTag("view-only-root").fetchSemanticsNode().boundsInRoot
        val bannerBounds = composeRule.onNodeWithTag("view-only-mode-banner").fetchSemanticsNode().boundsInRoot
        assertEquals(rootBounds.left, bannerBounds.left, 1f)
        assertEquals(rootBounds.right, bannerBounds.right, 1f)
        assertTrue(bannerBounds.height > 0f)
    }

    @Test
    fun previewBannerFitsTheReservedBottomFooterSlot() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize().testTag("preview-footer-root")) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(30.dp)
                        .testTag("preview-footer-slot")
                ) {
                    ViewOnlyModeBanner(
                        onConfirmReadMode = {},
                        progressPercent = 16f,
                        pageIndex = 2,
                        pageCount = 4,
                        compactFooter = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        composeRule.onNodeWithTag("view-only-mode-banner").assertIsDisplayed()
        val root = composeRule.onNodeWithTag("preview-footer-root").fetchSemanticsNode().boundsInRoot
        val slot = composeRule.onNodeWithTag("preview-footer-slot").fetchSemanticsNode().boundsInRoot
        val banner = composeRule.onNodeWithTag("view-only-mode-banner").fetchSemanticsNode().boundsInRoot
        val expectedFooterHeight = with(composeRule.density) { 30.dp.toPx() }
        assertEquals(root.bottom, slot.bottom, 1f)
        assertEquals(slot.bottom, banner.bottom, 1f)
        assertEquals(expectedFooterHeight, banner.height, 1f)
    }

    @Test
    fun compactPreviewBannerGroupsLabelPercentAndPageTogether() {
        composeRule.setContent {
            Box(Modifier.width(360.dp).height(30.dp).testTag("preview-footer-group-root")) {
                ViewOnlyModeBanner(
                    onConfirmReadMode = {},
                    progressPercent = 16f,
                    pageIndex = 2,
                    pageCount = 4,
                    compactFooter = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val labelBounds = composeRule
            .onNodeWithText(targetContext.getString(R.string.preview_banner_label))
            .fetchSemanticsNode().boundsInRoot
        val percentBounds = composeRule.onNodeWithText("16%").fetchSemanticsNode().boundsInRoot
        val pageBounds = composeRule.onNodeWithTag("view-only-page-progress").fetchSemanticsNode().boundsInRoot
        val rootBounds = composeRule.onNodeWithTag("preview-footer-group-root").fetchSemanticsNode().boundsInRoot
        val maxLabelWidth = with(composeRule.density) { 180.dp.toPx() }
        val maxGap = with(composeRule.density) { 12.dp.toPx() }
        val centerTolerance = with(composeRule.density) { 1.dp.toPx() }

        assertTrue("Preview label should remain intrinsic-width, not span the footer", labelBounds.width < maxLabelWidth)
        assertTrue("Percentage should sit close to the label", percentBounds.left - labelBounds.right in 0f..maxGap)
        assertTrue("Page progress should sit close to the percentage", pageBounds.left - percentBounds.right in 0f..maxGap)
        assertEquals(rootBounds.center.x, (labelBounds.left + pageBounds.right) / 2f, centerTolerance)
    }

    @Test
    fun compactPreviewBannerUsesThemeContainerColorInsteadOfReaderSurfaceColor() {
        val expectedColor = mutableStateOf(Color.Unspecified)
        composeRule.setContent {
            MaterialTheme {
                expectedColor.value = MaterialTheme.colorScheme.primaryContainer
                Box(Modifier.width(360.dp).height(30.dp)) {
                    ViewOnlyModeBanner(
                        onConfirmReadMode = {},
                        compactFooter = true,
                        bannerColor = Color.Black,
                        bannerContentColor = Color.White,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val pixels = composeRule.onNodeWithTag("view-only-mode-banner").captureToImage().toPixelMap()
        assertEquals(expectedColor.value.toArgb(), pixels[1, 1].toArgb())
    }

    @Test
    fun viewOnlyBannerOmitsPageProgressWhenItDoesNotFit() {
        composeRule.setContent {
            Column {
                Box(Modifier.width(360.dp)) {
                    ViewOnlyModeBanner(
                        onConfirmReadMode = {},
                        progressPercent = 16f,
                        pageIndex = 2,
                        pageCount = 4
                    )
                }
                Box(Modifier.width(150.dp)) {
                    ViewOnlyModeBanner(
                        onConfirmReadMode = {},
                        progressPercent = 16f,
                        pageIndex = 2,
                        pageCount = 4
                    )
                }
            }
        }

        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.onAllNodesWithTag("view-only-page-progress", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("16%").assertCountEquals(2)
        composeRule.onAllNodesWithText(targetContext.getString(R.string.preview_banner_label)).assertCountEquals(2)
    }

    @Test
    fun audiobookViewOnlyBannerPausesAndUsesListeningWording() {
        val pauseCount = mutableIntStateOf(0)
        val confirmCount = mutableIntStateOf(0)
        composeRule.setContent {
            ViewOnlyModeBanner(
                onConfirmReadMode = { confirmCount.intValue++ },
                onPrepareConfirmation = { pauseCount.intValue++ },
                bannerText = AUDIOBOOK_PREVIEW_MODE_LABEL,
                contentDescription = "Preview mode. Tap to enable listening progress.",
                dialogText = "You’ll switch to listening mode and start saving your listening progress from this position.",
                confirmText = "Switch to listening mode"
            )
        }

        composeRule.onNodeWithText(AUDIOBOOK_PREVIEW_MODE_LABEL)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("You’ll switch to listening mode and start saving your listening progress from this position.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Switch to listening mode").performClick()

        composeRule.runOnIdle {
            assertEquals(1, pauseCount.intValue)
            assertEquals(1, confirmCount.intValue)
        }
    }

    @Test
    fun audiobookViewOnlyBannerUsesPlayerCardWidthWithoutChangingHeight() {
        composeRule.setContent {
            Column(modifier = Modifier.width(360.dp)) {
                ViewOnlyModeBanner(onConfirmReadMode = {})
                ViewOnlyModeBanner(
                    onConfirmReadMode = {},
                    modifier = Modifier.padding(horizontal = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    bannerText = AUDIOBOOK_PREVIEW_MODE_LABEL,
                    contentDescription = "Preview mode. Tap to enable listening progress."
                )
            }
        }

        val banners = composeRule.onAllNodesWithTag("view-only-mode-banner").fetchSemanticsNodes()
        assertEquals(2, banners.size)
        assertEquals(banners[0].boundsInRoot.height, banners[1].boundsInRoot.height, 1f)
        assertTrue(banners[1].boundsInRoot.left > banners[0].boundsInRoot.left)
        assertTrue(banners[1].boundsInRoot.right < banners[0].boundsInRoot.right)
    }

    @Test
    fun tapZoneTutorialShowsEqualThirdLabeledRegions() {
        val dismissCount = mutableIntStateOf(0)
        composeRule.setContent {
            ReaderTapZoneTutorial(onDismiss = { dismissCount.intValue++ })
        }

        composeRule.onNodeWithTag("reader-tap-zone-tutorial").assertIsDisplayed()
        val regionTags = listOf(
            "reader-tap-zone-previous",
            "reader-tap-zone-menu",
            "reader-tap-zone-next"
        )
        regionTags.forEach { tag -> composeRule.onNodeWithTag(tag).assertIsDisplayed() }
        composeRule.onNodeWithText("Previous").assertIsDisplayed()
        composeRule.onNodeWithText("Menu").assertIsDisplayed()
        composeRule.onNodeWithText("Next").assertIsDisplayed()

        val bounds = regionTags.map { tag ->
            composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        }
        assertEquals(bounds[0].width, bounds[1].width, 1f)
        assertEquals(bounds[1].width, bounds[2].width, 1f)
        assertTrue(bounds[0].left < bounds[1].left)
        assertTrue(bounds[1].left < bounds[2].left)
        regionTags.forEach { tag -> composeRule.onNodeWithTag(tag).performClick() }
        composeRule.runOnIdle {
            assertEquals(3, dismissCount.intValue)
        }
    }
}
