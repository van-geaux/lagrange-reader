package com.vangeaux.lagrange

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.work.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesStoreTest {
    @Test
    fun `server loss-friendly mode defaults to enabled`() {
        assertEquals(true, AppPreferences().serverLossFriendlyMode)
    }

    @Test
    fun `download notification permission notice is enabled by default`() {
        assertEquals(true, AppPreferences().showDownloadNotificationPermissionNotice)
    }

    @Test
    fun `download notification permission notice only applies to Android 13 when permission is missing`() {
        assertEquals(true, shouldShowDownloadNotificationPermissionNotice(33, false, true))
        assertEquals(false, shouldShowDownloadNotificationPermissionNotice(32, false, true))
        assertEquals(false, shouldShowDownloadNotificationPermissionNotice(33, true, true))
        assertEquals(false, shouldShowDownloadNotificationPermissionNotice(33, false, false))
    }

    @Test
    fun `full audiobook player opens by default`() {
        assertEquals(true, AppPreferences().openFullAudioPlayerOnStart)
    }

    @Test
    fun `tablet layout mode defaults to automatic`() {
        assertEquals(TabletLayoutMode.AUTO, AppPreferences().tabletLayoutMode)
    }

    @Test
    fun `paginated home feeds are disabled by default`() {
        assertEquals(false, AppPreferences().paginatedHomeFeeds)
    }

    @Test
    fun `publisher scripts are blocked and the first notice is shown by default`() {
        val preferences = AppPreferences()

        assertEquals(false, preferences.allowPublisherScripts)
        assertEquals(true, preferences.showPublisherScriptBlockedNotice)
    }

    @Test
    fun `local On deck fallback defaults to visible`() {
        assertEquals(true, AppPreferences().showOnDeckWhenShelfSyncDisabled)
    }

    @Test
    fun `navigation bar hiding defaults to enabled`() {
        assertEquals(true, AppPreferences().hideNavigationBarWhileReading)
    }

    @Test
    fun `status bar hiding defaults to disabled`() {
        assertEquals(false, AppPreferences().hideStatusBarWhileReading)
    }

    @Test
    fun `format-specific tap-zone tutorials default to enabled`() {
        val preferences = AppPreferences()
        assertEquals(true, preferences.showEpubTapZoneTutorialAfterChanges)
        assertEquals(true, preferences.showPdfTapZoneTutorialAfterChanges)
        assertEquals(true, preferences.showComicTapZoneTutorialAfterChanges)
    }

    @Test
    fun `EPUB image minimum dimension defaults to 250 and normalizes to 25 pixel steps`() {
        assertEquals(250, AppPreferences().epubImageMinimumDimensionPx)
        assertEquals(0, normalizeEpubImageMinimumDimensionPx(-1))
        assertEquals(250, normalizeEpubImageMinimumDimensionPx(250))
        assertEquals(250, normalizeEpubImageMinimumDimensionPx(238))
        assertEquals(275, normalizeEpubImageMinimumDimensionPx(263))
        assertEquals(1000, normalizeEpubImageMinimumDimensionPx(1001))
    }

    @Test
    fun audioPlaybackSpeedClampsAndAdjustsInHundredths() {
        assertEquals(0.25f, normalizeAudioPlaybackSpeed(0.1f))
        assertEquals(3f, normalizeAudioPlaybackSpeed(3.5f))
        assertEquals(1.05f, normalizeAudioPlaybackSpeed(1.0499999f))
        assertEquals(2.5f, normalizeAudioPlaybackSpeed(2.5f))
        assertEquals(0.95f, adjustAudioPlaybackSpeed(1f, -AUDIO_PLAYBACK_SPEED_FINE_STEP_HUNDREDTHS))
        assertEquals(0.9f, adjustAudioPlaybackSpeed(1f, -AUDIO_PLAYBACK_SPEED_COARSE_STEP_HUNDREDTHS))
        assertEquals(1.05f, adjustAudioPlaybackSpeed(1f, AUDIO_PLAYBACK_SPEED_FINE_STEP_HUNDREDTHS))
        assertEquals(1.1f, adjustAudioPlaybackSpeed(1f, AUDIO_PLAYBACK_SPEED_COARSE_STEP_HUNDREDTHS))
        assertEquals(0.25f, adjustAudioPlaybackSpeed(0.25f, -10))
        assertEquals(3f, adjustAudioPlaybackSpeed(3f, 10))
        assertEquals(
            1.05f,
            adjustPlaybackRate(
                value = 1f,
                deltaHundredths = PLAYBACK_RATE_FINE_STEP_HUNDREDTHS,
                minHundredths = 50,
                maxHundredths = 200
            )
        )
        assertEquals(0.5f, parsePlaybackRate("0,50", 50, 200))
        assertEquals(null, parsePlaybackRate("0.499", 50, 200))
        assertEquals(null, parsePlaybackRate("2.001", 50, 200))
    }

    @Test
    fun playbackSpeedLabelsAvoidFloatPrecisionNoise() {
        assertEquals("1.00", formatPlaybackSpeed(1.0))
        assertEquals("1.05", formatPlaybackSpeed(1.0499999523162842))
        assertEquals("1.10", formatPlaybackSpeed(1.100000023841858))
        assertEquals("1.15", formatPlaybackSpeed(1.149999976158142))
        assertEquals("1.20", formatPlaybackSpeed(1.2000000476837158))
        assertEquals("2.00", formatPlaybackSpeed(2.0))
        assertEquals("3.00", formatPlaybackSpeed(3.0))
    }

    @Test
    fun epubTtsRatesSupportHundredthsAndSafeBounds() {
        assertEquals(0.5f, normalizeEpubTtsPlaybackSpeed(0.1f))
        assertEquals(2f, normalizeEpubTtsPlaybackSpeed(3f))
        assertEquals(0.97f, normalizeEpubTtsPlaybackSpeed(0.97f))
        assertEquals(1f, normalizeEpubTtsPlaybackSpeed(Float.NaN))
        assertEquals(1.13f, normalizeEpubTtsPitch(1.126f))
        assertEquals(0.97f, parseEpubTtsRate(" 0.97 "))
        assertEquals(1.05f, parseEpubTtsRate("1,05"))
        assertEquals(null, parseEpubTtsRate("0.49"))
        assertEquals(null, parseEpubTtsRate("fast"))
        assertEquals(0, parseEpubTtsPauseMillis("0"))
        assertEquals(2000, parseEpubTtsPauseMillis("2000"))
        assertEquals(null, parseEpubTtsPauseMillis("2001"))
        assertEquals(
            EpubTtsPauseSettings(
                commaMillis = 0,
                semicolonMillis = 2000,
                colonMillis = 175,
                emDashMillis = 200,
                ellipsisMillis = 250,
                parenthesesMillis = 100
            ),
            EpubTtsPauseSettings(commaMillis = -1, semicolonMillis = 3000).normalized()
        )
        assertEquals("0.5", formatEpubTtsPlaybackSpeed(0.5f))
        assertEquals("1.05", formatEpubTtsPlaybackSpeed(1.05f))
        assertEquals("2", formatEpubTtsPlaybackSpeed(2f))
    }

    @Test
    fun `EPUB TTS punctuation defaults to disabled`() {
        assertEquals(false, EpubTtsSettings().pauses.enabled)
        assertEquals(true, EpubTtsPauseSettings().enabled)
        assertEquals(false, EpubTtsSettings().images.readDescriptions)
        assertEquals(false, EpubTtsSettings().images.readResourceNames)
    }

    @Test
    fun `EPUB TTS voice selections normalize language keys and drop blank values`() {
        assertEquals(
            mapOf("en-us" to "voice-1", "en" to "voice-2"),
            EpubTtsSettings(
                voiceIds = mapOf(
                    " EN-US " to " voice-1 ",
                    "language(en)" to "voice-2",
                    " " to "ignored",
                    "fr" to " "
                )
            ).normalized().voiceIds
        )
    }

    @Test
    fun epubListenChoicesOfferIndependentStartAndResumeActions() {
        assertEquals(
            listOf(EpubListenChoice.TTS_FROM_HERE),
            epubListenChoices(
                hasPublisherNarration = false,
                hasTextToSpeech = true,
                canKeepListening = false
            )
        )
        assertEquals(
            listOf(EpubListenChoice.TTS_FROM_HERE, EpubListenChoice.TTS_KEEP_LISTENING),
            epubListenChoices(
                hasPublisherNarration = false,
                hasTextToSpeech = true,
                canKeepListening = true
            )
        )
        assertEquals(
            listOf(
                EpubListenChoice.PUBLISHER_NARRATION,
                EpubListenChoice.TTS_FROM_HERE,
                EpubListenChoice.TTS_KEEP_LISTENING
            ),
            epubListenChoices(
                hasPublisherNarration = true,
                hasTextToSpeech = true,
                canKeepListening = true
            )
        )
    }

    @Test
    fun audioSkipIntervalsNormalizeToSupportedValues() {
        assertEquals(5, normalizeAudioSkipSeconds(1))
        assertEquals(10, normalizeAudioSkipSeconds(12))
        assertEquals(60, normalizeAudioSkipSeconds(90))
    }

    @Test
    fun audiobookSeekConfirmationDefaultsToEnabledAndRoundTrips() {
        assertEquals(true, AppPreferences().confirmAudiobookSeek)
        assertEquals(false, audiobookSeekConfirmationFromStorage(false))
        assertEquals(true, audiobookSeekConfirmationFromStorage(true))
        assertEquals(true, audiobookSeekConfirmationFromStorage(null))
    }

    @Test
    fun audioInterruptionPauseDefaultsToEnabledAndRoundTrips() {
        assertEquals(true, AppPreferences().pauseAudiobookForAudioInterruptions)
        assertEquals(false, audiobookAudioInterruptionPauseFromStorage(false))
        assertEquals(true, audiobookAudioInterruptionPauseFromStorage(true))
        assertEquals(true, audiobookAudioInterruptionPauseFromStorage(null))
    }

    @Test
    fun vehicleSkipButtonsJumpChaptersDefaultsToDisabledAndRoundTrips() {
        assertEquals(false, AppPreferences().vehicleSkipButtonsJumpChapters)
        assertEquals(false, vehicleSkipButtonsJumpChaptersFromStorage(false))
        assertEquals(true, vehicleSkipButtonsJumpChaptersFromStorage(true))
        assertEquals(false, vehicleSkipButtonsJumpChaptersFromStorage(null))
    }

    @Test
    fun `stored app theme values round trip and invalid values follow system`() {
        AppThemeMode.values().forEach { value ->
            assertEquals(value, appThemeModeFromStorage(appThemeModeStorageValue(value)))
        }
        assertEquals(AppThemeMode.CHARCOAL, appThemeModeFromStorage(" DARK "))
        assertEquals(AppThemeMode.FOLLOW_SYSTEM, appThemeModeFromStorage("unknown"))
        assertEquals(AppThemeMode.FOLLOW_SYSTEM, appThemeModeFromStorage(null))
    }

    @Test
    fun `stored opening screens round trip and invalid values open home`() {
        DefaultOpeningScreen.values().forEach { value ->
            assertEquals(
                value,
                defaultOpeningScreenFromStorage(defaultOpeningScreenStorageValue(value))
            )
        }
        assertEquals(
            DefaultOpeningScreen.LOCAL_BOOKS,
            defaultOpeningScreenFromStorage(" LOCAL_BOOKS ")
        )
        assertEquals(DefaultOpeningScreen.HOME, defaultOpeningScreenFromStorage("unknown"))
        assertEquals(DefaultOpeningScreen.HOME, defaultOpeningScreenFromStorage(null))
    }

    @Test
    fun `orientation preference restores the orientation captured when enabled`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            requestedOrientationForLock(true, LockedOrientation.PORTRAIT)
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            requestedOrientationForLock(true, LockedOrientation.LANDSCAPE)
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, requestedOrientationForLock(false))
    }

    @Test
    fun `enabling orientation lock captures the current app orientation`() {
        val previous = AppPreferences(lockOrientation = false)

        assertEquals(
            LockedOrientation.LANDSCAPE,
            preferencesForOrientationLockChange(
                previous = previous,
                updated = previous.copy(lockOrientation = true),
                currentConfigurationOrientation = Configuration.ORIENTATION_LANDSCAPE
            ).lockedOrientation
        )
        assertEquals(
            LockedOrientation.PORTRAIT,
            preferencesForOrientationLockChange(
                previous = previous,
                updated = previous.copy(lockOrientation = true),
                currentConfigurationOrientation = Configuration.ORIENTATION_PORTRAIT
            ).lockedOrientation
        )
    }

    @Test
    fun `stored orientation values round trip and legacy values default to portrait`() {
        LockedOrientation.values().forEach { value ->
            assertEquals(
                value,
                lockedOrientationFromStorage(lockedOrientationStorageValue(value))
            )
        }
        assertEquals(LockedOrientation.PORTRAIT, lockedOrientationFromStorage(null))
        assertEquals(LockedOrientation.PORTRAIT, lockedOrientationFromStorage("unknown"))
    }

    @Test
    fun `stored cellular policies round trip and default to confirmation`() {
        CellularDownloadPolicy.values().forEach { value ->
            assertEquals(
                value,
                cellularDownloadPolicyFromStorage(cellularDownloadPolicyStorageValue(value))
            )
        }
        assertEquals(
            CellularDownloadPolicy.ASK_FOR_CONFIRMATION,
            cellularDownloadPolicyFromStorage("unknown")
        )
    }

    @Test
    fun `stored background policies round trip and default to wifi only`() {
        BackgroundRefreshNetworkPolicy.values().forEach { value ->
            assertEquals(
                value,
                backgroundRefreshNetworkPolicyFromStorage(
                    backgroundRefreshNetworkPolicyStorageValue(value)
                )
            )
        }
        assertEquals(
            BackgroundRefreshNetworkPolicy.WIFI_ONLY,
            backgroundRefreshNetworkPolicyFromStorage("unknown")
        )
    }

    @Test
    fun `offline cache library ids round trip in stable order and discard blanks`() {
        val stored = offlineCacheLibraryIdsStorageValue(setOf(" lib-secondary ", "", "lib-primary"))

        assertEquals("lib-primary\nlib-secondary", stored)
        assertEquals(
            setOf("lib-primary", "lib-secondary"),
            offlineCacheLibraryIdsFromStorage(stored)
        )
        assertEquals(emptySet<String>(), offlineCacheLibraryIdsFromStorage(null))
    }

    @Test
    fun `stored series grouping modes round trip and default to library`() {
        SeriesGroupingMode.values().forEach { value ->
            assertEquals(
                value,
                seriesGroupingModeFromStorage(seriesGroupingModeStorageValue(value))
            )
        }
        assertEquals(SeriesGroupingMode.LIBRARY, seriesGroupingModeFromStorage("unknown"))
        assertEquals(SeriesGroupingMode.LIBRARY, seriesGroupingModeFromStorage(null))
    }

    @Test
    fun `stored library card sizes round trip and default to auto`() {
        LibraryCardSize.values().forEach { value ->
            assertEquals(value, libraryCardSizeFromStorage(libraryCardSizeStorageValue(value)))
        }
        assertEquals(LibraryCardSize.MEDIUM, libraryCardSizeFromStorage(" MEDIUM "))
        assertEquals(LibraryCardSize.AUTO, libraryCardSizeFromStorage("unknown"))
        assertEquals(LibraryCardSize.AUTO, libraryCardSizeFromStorage(null))
    }

    @Test
    fun `cellular policy decides whether to start ask or block`() {
        assertEquals(
            CellularDownloadDecision.START,
            cellularDownloadDecision(CellularDownloadPolicy.NEVER, isCellularOrMetered = false)
        )
        assertEquals(
            CellularDownloadDecision.START,
            cellularDownloadDecision(CellularDownloadPolicy.ALWAYS, isCellularOrMetered = true)
        )
        assertEquals(
            CellularDownloadDecision.ASK,
            cellularDownloadDecision(
                CellularDownloadPolicy.ASK_FOR_CONFIRMATION,
                isCellularOrMetered = true
            )
        )
        assertEquals(
            CellularDownloadDecision.BLOCK,
            cellularDownloadDecision(CellularDownloadPolicy.NEVER, isCellularOrMetered = true)
        )
    }

    @Test
    fun `locked filter storage maps preserve screen keys and invalid values are ignored`() {
        val stored = stringMapStorageValue(
            mapOf(
                "library:one" to BookBrowseFilter(sort = BookSortOption.LAST_READ).toStorageValue(),
                "series:all" to SeriesCatalogFilter(sort = SeriesSortOption.READ_PROGRESS).toStorageValue()
            )
        )
        assertEquals(
            mapOf(
                "library:one" to BookBrowseFilter(sort = BookSortOption.LAST_READ).toStorageValue(),
                "series:all" to SeriesCatalogFilter(sort = SeriesSortOption.READ_PROGRESS).toStorageValue()
            ),
            stringMapFromStorage(stored)
        )
        assertEquals(emptyMap<String, String>(), stringMapFromStorage("not-json"))
    }

    @Test
    fun `background policy maps to work manager constraints`() {
        assertEquals(
            NetworkType.CONNECTED,
            backgroundRefreshNetworkType(BackgroundRefreshNetworkPolicy.ANY_NETWORK)
        )
        assertEquals(
            NetworkType.UNMETERED,
            backgroundRefreshNetworkType(BackgroundRefreshNetworkPolicy.WIFI_ONLY)
        )
        assertEquals(null, backgroundRefreshNetworkType(BackgroundRefreshNetworkPolicy.DISABLED))
    }
    @Test
    fun androidAutoTimelineByChapterDefaultsToDisabledAndRoundTrips() {
        assertEquals(false, AppPreferences().androidAutoTimelineByChapter)
        assertEquals(false, androidAutoTimelineByChapterFromStorage(false))
        assertEquals(true, androidAutoTimelineByChapterFromStorage(true))
        assertEquals(false, androidAutoTimelineByChapterFromStorage(null))
    }
}