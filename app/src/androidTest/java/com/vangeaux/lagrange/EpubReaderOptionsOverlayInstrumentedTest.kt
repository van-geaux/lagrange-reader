package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EpubReaderOptionsOverlayInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun expandReaderSettingsSection(section: String) {
        composeRule.onNodeWithTag("reader-options-reading-section-$section")
            .performScrollTo()
            .performClick()
    }

    @Test
    fun readiumPreferencesEnableUserCssOverridesForLineSpacing() {
        val preferences = readiumPreferences(
            theme = EpubReaderTheme.Light,
            fontScale = 1.0f,
            lineSpacing = 1.4f,
            wordSpacing = 0.4f
        )

        assertEquals(1.4, requireNotNull(preferences.lineHeight), 0.0001)
        assertEquals(0.4, requireNotNull(preferences.wordSpacing), 0.0001)
        assertFalse(preferences.publisherStyles == true)
    }

    @Test
    fun readerOptionsSheetDefaultsToTwoThirdsAndCanExpand() {
        composeRule.setContent {
            Box(modifier = Modifier.size(width = 360.dp, height = 600.dp)) {
                EpubReaderOptionsBottomSheet(
                    title = "Resize test",
                    status = "Chapter 1/1 · Page 1/1",
                    preferences = LibraryReaderPreferences(),
                    onPreferencesChange = {},
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        composeRule.onNodeWithTag("reader-options-sheet").assertIsDisplayed()

        composeRule.onNodeWithText("Reading configuration")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-resize-handle")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(READER_OPTIONS_RESIZE_HANDLE_MIN_HEIGHT_DP.dp)

        composeRule
            .onNodeWithTag("reader-options-resize-handle")
            .performTouchInput { swipeUp() }

        composeRule.onNodeWithTag("reader-options-sheet").assertIsDisplayed()
    }

    @Test
    fun continuousNavigationSettingAppearsOnlyForContinuousEpubAndComic() {
        val preferences = mutableStateOf(
            LibraryReaderPreferences(epubLayoutMode = ReaderLayoutMode.CONTINUOUS)
        )
        val format = mutableStateOf(ReaderConfigurationFormat.EPUB)
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ReaderConfigurationControls(
                    value = preferences.value,
                    onPreferencesChange = { preferences.value = it },
                    format = format.value
                )
            }
        }

        expandReaderSettingsSection("navigation")
        val settingTag = "reader-options-reading-continuous-auto-navigation"
        composeRule.onNodeWithTag(settingTag).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(settingTag).performClick()
        composeRule.runOnIdle {
            assertFalse(preferences.value.continuousAutoNavigation)
            preferences.value = preferences.value.copy(epubLayoutMode = ReaderLayoutMode.PAGINATED)
        }
        composeRule.onAllNodesWithTag(settingTag).assertCountEquals(0)

        composeRule.runOnIdle {
            format.value = ReaderConfigurationFormat.COMIC
            preferences.value = preferences.value.copy(comicLayoutMode = ReaderLayoutMode.CONTINUOUS)
        }
        composeRule.onNodeWithTag(settingTag).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(settingTag).performClick()
        composeRule.runOnIdle {
            assertTrue(preferences.value.continuousAutoNavigation)
            format.value = ReaderConfigurationFormat.PDF
        }
        composeRule.onAllNodesWithTag(settingTag).assertCountEquals(0)
    }

    @Test
    fun directReaderCategoryShowsOnlyItsControls() {
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ReaderConfigurationControls(
                    value = LibraryReaderPreferences(),
                    onPreferencesChange = {},
                    format = ReaderConfigurationFormat.EPUB,
                    initialSection = "appearance"
                )
            }
        }

        composeRule.onNodeWithTag("reader-options-reading-section-appearance").assertDoesNotExist()
        composeRule.onNodeWithTag("reader-options-reading-theme-dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-theme-quick-light").assertDoesNotExist()
        composeRule.onNodeWithTag("reader-options-reading-section-typography").assertDoesNotExist()
        composeRule.onNodeWithTag("reader-options-reading-margin-top").assertDoesNotExist()
        composeRule.onNodeWithTag("reader-options-reading-section-navigation").assertDoesNotExist()
    }

    @Test
    fun categorySheetsUseTheirOwnHeadings() {
        val section = mutableStateOf("typography")
        composeRule.setContent {
            EpubReaderOptionsBottomSheet(
                title = "Heading test",
                status = "Chapter 1/1 · Page 1/1",
                preferences = LibraryReaderPreferences(),
                onPreferencesChange = {},
                initialSection = section.value
            )
        }

        composeRule.onNodeWithText("Typography").assertIsDisplayed()
        composeRule.onAllNodesWithText("Reader options").assertCountEquals(0)
        composeRule.onAllNodesWithText("Continue reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("Close book").assertCountEquals(0)
        composeRule.runOnIdle { section.value = "appearance" }
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onAllNodesWithText("Reader options").assertCountEquals(0)
        composeRule.onAllNodesWithText("Continue reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("Close book").assertCountEquals(0)
    }

    @Test
    fun readerThemeDropdownsFitWhenAvailableWidthIsNarrow() {
        composeRule.setContent {
            Box(modifier = Modifier.size(width = 180.dp, height = 1200.dp)) {
                ReaderConfigurationControls(
                    value = LibraryReaderPreferences(),
                    onPreferencesChange = {},
                    format = ReaderConfigurationFormat.EPUB
                )
            }
        }

        expandReaderSettingsSection("appearance")
        composeRule.onNodeWithTag("reader-options-reading-theme-dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-background-theme-dropdown")
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("PDF layout").assertCountEquals(0)
        composeRule.onAllNodesWithText("CBR/CBZ layout").assertCountEquals(0)
    }

    @Test
    fun readerSettingsGroupsStartCollapsedAndRevealDropdownChoices() {
        val profile = mutableStateOf(LibraryReaderPreferences())
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ReaderConfigurationControls(
                    value = profile.value,
                    onPreferencesChange = { profile.value = it },
                    format = ReaderConfigurationFormat.EPUB
                )
            }
        }

        listOf(
            "navigation" to listOf(
                "reader-options-reading-direction-dropdown",
                "reader-options-reading-tap-zone-layout-dropdown",
                "reader-options-reading-tap-zone-invert-dropdown",
                "reader-options-reading-tap-zone-tutorial-after-changes",
                "reader-options-reading-epub-layout-paginated"
            ),
            "display" to listOf("reader-options-reading-show-header"),
            "appearance" to listOf("reader-options-reading-theme-dropdown"),
            "typography" to listOf(
                "reader-options-reading-font-family-dropdown",
                "reader-options-reading-margin-top"
            ),
            "epub" to listOf("reader-options-reading-epub-two-page-spread")
        ).forEach { (section, hiddenControls) ->
            composeRule.onNodeWithTag("reader-options-reading-section-$section")
                .assertIsDisplayed()
            hiddenControls.forEach { hiddenControl ->
                composeRule.onAllNodesWithTag(hiddenControl).assertCountEquals(0)
            }
        }
        composeRule.onAllNodesWithTag("reader-options-reading-section-tap-zones")
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("Tap-zone layout").assertCountEquals(0)

        expandReaderSettingsSection("navigation")
        composeRule.onNodeWithText("Tap-zone layout").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-direction-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-direction-right_to_left")
            .performClick()

        composeRule.runOnIdle {
            assertEquals(LibraryReadingDirection.RIGHT_TO_LEFT, profile.value.readingDirection)
        }
        composeRule.onNodeWithTag("reader-options-reading-epub-layout-continuous")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(ReaderLayoutMode.CONTINUOUS, profile.value.epubLayoutMode)
        }
        composeRule.onNodeWithTag("reader-options-reading-tap-zone-layout-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-tap-zone-layout-kindle")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(ReaderTapZoneLayout.KINDLE, profile.value.tapZoneLayout)
        }
        composeRule.onNodeWithTag("reader-options-reading-section-navigation")
            .performClick()
        composeRule.onAllNodesWithTag("reader-options-reading-direction-dropdown")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-epub-layout-continuous")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-tap-zone-layout-dropdown")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-tap-zone-invert-dropdown")
            .assertCountEquals(0)

        expandReaderSettingsSection("appearance")
        composeRule.onNodeWithTag("reader-options-reading-theme-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-theme-dark")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-background-theme-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-background-theme-sepia")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-background-theme-custom")
            .assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(EpubReaderTheme.Dark, profile.value.theme)
            assertEquals(EpubReaderTheme.Sepia, profile.value.backgroundTheme)
            assertFalse(profile.value.useCustomBackground)
        }
    }

    @Test
    fun readerOptionsSheetOmitsReaderExitButtonsAndDedicatedCategories() {
        val dismissCount = mutableIntStateOf(0)

        composeRule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                EpubReaderDismissScrim(onDismiss = { dismissCount.intValue++ })
                EpubReaderOptionsBottomSheet(
                    title = "Test Book",
                    status = "Chapter 1/2 · Page 3/4",
                    preferences = LibraryReaderPreferences(),
                    onPreferencesChange = {}
                )
            }
        }

        composeRule.onAllNodesWithText("Back").assertCountEquals(0)
        composeRule.onAllNodesWithText("Continue reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("Close book").assertCountEquals(0)
        composeRule.onNodeWithText("Reader options").assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-section-appearance").assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-section-typography").assertCountEquals(0)
        composeRule.onAllNodesWithText("Reading position").assertCountEquals(0)
        composeRule.onAllNodesWithText("Choose chapter").assertCountEquals(0)
        composeRule.onAllNodesWithText("Page 3 of 4").assertCountEquals(0)
        val dismissScrim = composeRule
            .onNodeWithContentDescription("Dismiss reader options and continue reading")
        val scrimBounds = dismissScrim.fetchSemanticsNode().boundsInRoot
        val sheetBounds = composeRule
            .onNodeWithTag("reader-options-sheet")
            .fetchSemanticsNode()
            .boundsInRoot
        dismissScrim
            .performTouchInput {
                click(Offset(10f, sheetBounds.bottom - scrimBounds.top + 10f))
            }

        composeRule.runOnIdle {
            assertEquals(1, dismissCount.intValue)
        }
    }

    @Test
    fun comicOptionsDoNotDuplicateDedicatedCategoriesOrTheOuterPageSlider() {
        val profile = mutableStateOf(LibraryReaderPreferences())
        composeRule.setContent {
            ComicReaderOptionsBottomSheet(
                title = "Test Comic",
                currentPage = 2,
                pageCount = 5,
                preferences = profile.value,
                onPreferencesChange = { profile.value = it }
            )
        }

        composeRule.onNodeWithText("Reader options").assertIsDisplayed()
        composeRule.onNodeWithText("Page 3 of 5").assertIsDisplayed()
        composeRule.onAllNodesWithText("Reading position").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Comic reading position").assertCountEquals(0)
        composeRule.onNodeWithText("Reading configuration").assertIsDisplayed()
        composeRule.onAllNodesWithText("Library reader profile").assertCountEquals(0)
        composeRule.onNodeWithTag("reader-options-reading-section-navigation").assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-comic-layout-paginated")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-section-appearance")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-section-typography")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-comic-page-gap")
            .assertCountEquals(0)
        composeRule.onNodeWithTag("reader-options-reading-section-comic")
            .assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-comic-spread-cover-alone")
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("Continue reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("Close book").assertCountEquals(0)

        expandReaderSettingsSection("navigation")
        composeRule.onNodeWithText("CBR/CBZ layout").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-comic-layout-continuous")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(ReaderLayoutMode.CONTINUOUS, profile.value.comicLayoutMode)
        }
        expandReaderSettingsSection("comic")
        composeRule.onNodeWithTag("reader-options-reading-comic-spread-cover-alone")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("Fonts").assertCountEquals(0)
        composeRule.onAllNodesWithText("Accessibility fonts").assertCountEquals(0)
        composeRule.onAllNodesWithText("Text alignment").assertCountEquals(0)
        composeRule.onAllNodesWithText("Hyphenation").assertCountEquals(0)
    }

    @Test
    fun comicTypographyCategoryShowsPageGapWithoutReaderExitButtons() {
        composeRule.setContent {
            ComicReaderOptionsBottomSheet(
                title = "Test Comic",
                currentPage = 2,
                pageCount = 5,
                preferences = LibraryReaderPreferences(),
                onPreferencesChange = {},
                initialSection = "typography"
            )
        }

        composeRule.onNodeWithText("Typography").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-comic-page-gap")
            .assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-section-appearance")
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("Continue reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("Close book").assertCountEquals(0)
    }

    @Test
    fun pdfTypographyCategoryShowsPageGapWithoutReaderExitButtons() {
        composeRule.setContent {
            ComicReaderOptionsBottomSheet(
                title = "Test PDF",
                currentPage = 2,
                pageCount = 5,
                preferences = LibraryReaderPreferences(),
                onPreferencesChange = {},
                format = ReaderConfigurationFormat.PDF,
                initialSection = "typography"
            )
        }

        composeRule.onNodeWithText("Typography").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-pdf-page-gap")
            .assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-section-appearance")
            .assertCountEquals(0)
        composeRule.onAllNodesWithText("Continue reading").assertCountEquals(0)
        composeRule.onAllNodesWithText("Close book").assertCountEquals(0)
    }

    @Test
    fun epubFontChoicesAreSeparatedAndPreserveOtherReaderSettings() {
        val profile = mutableStateOf(
            LibraryReaderPreferences(
                theme = EpubReaderTheme.Dark,
                fontScale = 1.3f,
                lineSpacing = 1.2f,
                wordSpacing = 0.2f,
                readingDirection = LibraryReadingDirection.RIGHT_TO_LEFT,
                epubLayoutMode = ReaderLayoutMode.CONTINUOUS,
                padding = EpubPaddingPercentages(11f, 22f, 33f, 44f)
            )
        )
        composeRule.setContent {
            EpubReaderOptionsBottomSheet(
                title = "Reader",
                status = "Chapter 1/1 · Page 1/1",
                preferences = profile.value,
                initialSection = "typography",
                onPreferencesChange = { profile.value = it }
            )
        }

        composeRule.onNodeWithText("Fonts")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-font-family-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Normal fonts").assertIsDisplayed()
        composeRule.onNodeWithText("Accessibility fonts").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-font-family-system_sans_serif")
            .performScrollTo()
            .performClick()
        composeRule
            .onNodeWithTag("reader-options-reading-line-spacing")
            .performScrollTo()
            .performTouchInput { swipeRight() }
        composeRule
            .onNodeWithTag("reader-options-reading-word-spacing")
            .performScrollTo()
            .performTouchInput { swipeRight() }
        composeRule
            .onNodeWithTag("reader-options-reading-paragraph-spacing")
            .performScrollTo()
            .performTouchInput { swipeRight() }

        composeRule.runOnIdle {
            assertEquals(EpubReaderFontFamily.SYSTEM_SANS_SERIF, profile.value.fontFamily)
            assertEquals(EpubReaderTheme.Dark, profile.value.theme)
            assertEquals(1.3f, profile.value.fontScale)
            assertTrue(profile.value.lineSpacing > 1.2f)
            assertTrue(profile.value.wordSpacing > 0.2f)
            assertTrue(profile.value.paragraphSpacing > DEFAULT_EPUB_PARAGRAPH_SPACING)
            assertEquals(LibraryReadingDirection.RIGHT_TO_LEFT, profile.value.readingDirection)
            assertEquals(ReaderLayoutMode.CONTINUOUS, profile.value.epubLayoutMode)
            assertEquals(EpubPaddingPercentages(11f, 22f, 33f, 44f), profile.value.padding)
        }
    }

    @Test
    fun epubAlignmentAndHyphenationChoicesUpdateOnlyTheirSettings() {
        val profile = mutableStateOf(
            LibraryReaderPreferences(
                theme = EpubReaderTheme.OledBlack,
                fontScale = 1.3f,
                lineSpacing = 1.4f,
                padding = EpubPaddingPercentages(11f, 22f, 33f, 44f)
            )
        )
        composeRule.setContent {
            EpubReaderOptionsBottomSheet(
                title = "Reader",
                status = "Chapter 1/1 · Page 1/1",
                preferences = profile.value,
                initialSection = "typography",
                onPreferencesChange = { profile.value = it }
            )
        }

        composeRule.onNodeWithText("Text alignment").performScrollTo().assertIsDisplayed()
        composeRule.runOnIdle {
            assertFalse(profile.value.preferServerProgressOnReopen)
        }
        composeRule.onNodeWithTag("reader-options-reading-prefer-server-progress-on-reopen")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertTrue(profile.value.preferServerProgressOnReopen)
        }
        composeRule.onNodeWithText("Auto hyphenates justified text only", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-reading-text-align-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-text-align-justify")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(EpubTextAlignment.JUSTIFY, profile.value.textAlignment)
            assertEquals(EpubHyphenation.AUTO, profile.value.hyphenation)
        }
        composeRule.onNodeWithTag("reader-options-reading-hyphenation-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-hyphenation-off")
            .performScrollTo()
            .performClick()

        composeRule.runOnIdle {
            assertEquals(EpubTextAlignment.JUSTIFY, profile.value.textAlignment)
            assertEquals(EpubHyphenation.OFF, profile.value.hyphenation)
            assertEquals(EpubReaderTheme.OledBlack, profile.value.theme)
            assertEquals(1.3f, profile.value.fontScale)
            assertEquals(1.4f, profile.value.lineSpacing)
            assertEquals(EpubPaddingPercentages(11f, 22f, 33f, 44f), profile.value.padding)
        }
    }

    @Test
    fun bookLanguagePickerShowsTheResolvedLanguageAndReportsChoices() {
        val override = mutableStateOf<String?>(null)
        val changes = mutableListOf<String?>()
        composeRule.setContent {
            EpubReaderOptionsBottomSheet(
                title = "Language test",
                status = "Chapter 1/1 · Page 1/1",
                preferences = LibraryReaderPreferences(),
                onPreferencesChange = {},
                bookLanguage = epubBookLanguageChoice(
                    override = override.value,
                    publicationLanguages = listOf("nl"),
                    deviceLocale = java.util.Locale.US,
                    availableLanguages = listOf("nl", "en", "de", "fr")
                ),
                onBookLanguageChange = {
                    changes += it
                    override.value = it
                }
            )
        }

        composeRule.onNodeWithText("Book language: Auto · Dutch (from book)").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-book-language-dropdown").performClick()
        composeRule.onNodeWithTag("reader-options-book-language-en").performClick()
        composeRule.onNodeWithText("Book language: English").assertIsDisplayed()
        composeRule.onNodeWithTag("reader-options-book-language-dropdown").performClick()
        composeRule.onNodeWithTag("reader-options-book-language-auto").performClick()

        composeRule.runOnIdle { assertEquals(listOf("en", null), changes) }
        composeRule.onNodeWithText("Book language: Auto · Dutch (from book)").assertIsDisplayed()
    }

    @Test
    fun readerConfigurationEditsPreserveAllFormatLayoutsAndGaps() {
        val profile = mutableStateOf(
            LibraryReaderPreferences(
                theme = EpubReaderTheme.Dark,
                epubLayoutMode = ReaderLayoutMode.CONTINUOUS,
                pdfLayoutMode = ReaderLayoutMode.PAGINATED,
                pdfPageGapDp = 8f,
                comicLayoutMode = ReaderLayoutMode.CONTINUOUS,
                comicPageGapDp = 24f
            )
        )
        val showTutorialAfterChanges = mutableStateOf(true)
        composeRule.setContent {
            ComicReaderOptionsBottomSheet(
                title = "Profile test",
                currentPage = 0,
                pageCount = 1,
                preferences = profile.value,
                onPreferencesChange = { profile.value = it },
                showTapZoneTutorialAfterChanges = showTutorialAfterChanges.value,
                onShowTapZoneTutorialAfterChangesChange = { showTutorialAfterChanges.value = it }
            )
        }

        composeRule.onAllNodesWithTag("reader-options-reading-theme-dropdown")
            .assertCountEquals(0)
        composeRule.onAllNodesWithTag("reader-options-reading-font-decrease")
            .assertCountEquals(0)

        expandReaderSettingsSection("navigation")
        composeRule.onAllNodesWithText("Navigation & tap zones").assertCountEquals(1)
        composeRule.onNodeWithTag("reader-options-reading-tap-zone-tutorial-after-changes")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("reader-options-reading-tap-zone-layout-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-tap-zone-layout-kindle")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-tap-zone-invert-dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("reader-options-reading-tap-zone-invert-both")
            .performScrollTo()
            .performClick()

        composeRule.runOnIdle {
            assertEquals(EpubReaderTheme.Dark, profile.value.theme)
            assertEquals(ReaderLayoutMode.CONTINUOUS, profile.value.epubLayoutMode)
            assertEquals(ReaderLayoutMode.PAGINATED, profile.value.pdfLayoutMode)
            assertEquals(8f, profile.value.pdfPageGapDp)
            assertEquals(ReaderLayoutMode.CONTINUOUS, profile.value.comicLayoutMode)
            assertEquals(24f, profile.value.comicPageGapDp)
            assertEquals(ReaderTapZoneLayout.KINDLE, profile.value.tapZoneLayout)
            assertEquals(ReaderTapZoneInvertMode.BOTH, profile.value.tapZoneInvertMode)
            assertEquals(false, showTutorialAfterChanges.value)
        }
    }

    @Test
    fun pdfFacingPageToggleIsOffByDefaultAndDisabledForContinuousLayout() {
        val profile = mutableStateOf(LibraryReaderPreferences())
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ReaderConfigurationControls(
                    value = profile.value,
                    onPreferencesChange = { profile.value = it },
                    format = ReaderConfigurationFormat.PDF
                )
            }
        }

        composeRule.onNodeWithTag("reader-options-reading-section-navigation").assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-pdf-layout-paginated")
            .assertCountEquals(0)
        composeRule.onNodeWithTag("reader-options-reading-section-typography").assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-pdf-page-gap")
            .assertCountEquals(0)
        composeRule.onNodeWithTag("reader-options-reading-section-pdf").assertIsDisplayed()
        composeRule.onAllNodesWithTag("reader-options-reading-pdf-join-facing-pages")
            .assertCountEquals(0)
        expandReaderSettingsSection("pdf")
        composeRule.onNodeWithTag("reader-options-reading-pdf-join-facing-pages")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()

        expandReaderSettingsSection("navigation")
        composeRule.onNodeWithTag("reader-options-reading-pdf-layout-paginated")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(ReaderLayoutMode.PAGINATED, profile.value.pdfLayoutMode)
        }
        composeRule.onNodeWithTag("reader-options-reading-pdf-join-facing-pages")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        expandReaderSettingsSection("typography")
        composeRule.onNodeWithTag("reader-options-reading-pdf-page-gap")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.runOnIdle {
            assertEquals(ReaderLayoutMode.PAGINATED, profile.value.pdfLayoutMode)
            assertTrue(profile.value.joinPdfFacingPages)
        }
    }
}
