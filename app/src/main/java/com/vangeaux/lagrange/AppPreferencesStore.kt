package com.vangeaux.lagrange

import android.content.Context
import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

enum class AppThemeMode(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    FOLLOW_SYSTEM("Follow system", R.string.settings_theme_system),
    LIGHT("Light", R.string.settings_theme_light),
    COLOR_EINK("Colour e-ink", R.string.settings_theme_color_eink),
    CHARCOAL("Charcoal", R.string.settings_theme_charcoal),
    WARM_BLACK("Warm black", R.string.settings_theme_warm_black),
    OLED_BLACK("OLED black", R.string.settings_theme_oled_black)
}

enum class DefaultOpeningScreen(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    HOME("Home", R.string.settings_opening_home),
    LIBRARY("Library", R.string.settings_opening_library),
    LOCAL_BOOKS("Local books", R.string.settings_opening_local_books)
}

enum class TabletLayoutMode(@StringRes val displayNameRes: Int) {
    AUTO(R.string.settings_tablet_mode_auto),
    ALWAYS(R.string.settings_tablet_mode_always),
    LANDSCAPE_ONLY(R.string.settings_tablet_mode_landscape_only),
    NEVER(R.string.settings_tablet_mode_never)
}

enum class CellularDownloadPolicy(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    ALWAYS("Always", R.string.settings_cellular_always),
    NEVER("Never", R.string.settings_cellular_never),
    ASK_FOR_CONFIRMATION("Ask for confirmation", R.string.settings_cellular_ask)
}

enum class BackgroundRefreshNetworkPolicy(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    ANY_NETWORK("Any network", R.string.settings_background_any),
    WIFI_ONLY("Wi-Fi only", R.string.settings_background_wifi),
    DISABLED("Disabled", R.string.settings_background_disabled)
}

enum class SeriesGroupingMode {
    NONE,
    LIBRARY,
    FORMAT
}

enum class LibraryCardSize(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    AUTO("Auto", R.string.settings_card_auto),
    SMALL("Small", R.string.settings_card_small),
    MEDIUM("Medium", R.string.settings_card_medium),
    LARGE("Large", R.string.settings_card_large)
}

internal const val DEFAULT_EPUB_IMAGE_MINIMUM_DIMENSION_PX = 250

enum class LockedOrientation {
    PORTRAIT,
    LANDSCAPE
}

data class AppPreferences(
    val lockOrientation: Boolean = false,
    val lockedOrientation: LockedOrientation = LockedOrientation.PORTRAIT,
    val themeMode: AppThemeMode = AppThemeMode.FOLLOW_SYSTEM,
    val defaultOpeningScreen: DefaultOpeningScreen = DefaultOpeningScreen.HOME,
    val tabletLayoutMode: TabletLayoutMode = TabletLayoutMode.AUTO,
    val paginatedHomeFeeds: Boolean = false,
    val reduceMotion: Boolean = false,
    val hideNavigationBarWhileReading: Boolean = true,
    val hideStatusBarWhileReading: Boolean = false,
    val showEpubTapZoneTutorialAfterChanges: Boolean = true,
    val showPdfTapZoneTutorialAfterChanges: Boolean = true,
    val showComicTapZoneTutorialAfterChanges: Boolean = true,
    val cellularDownloadPolicy: CellularDownloadPolicy = CellularDownloadPolicy.ASK_FOR_CONFIRMATION,
    val backgroundRefreshNetworkPolicy: BackgroundRefreshNetworkPolicy =
        BackgroundRefreshNetworkPolicy.WIFI_ONLY,
    val offlineCacheLibraryIds: Set<String> = emptySet(),
    val offlineCacheDetailsEnabled: Boolean = true,
    val offlineCacheCoversEnabled: Boolean = false,
    val offlineCacheAutoRefreshEnabled: Boolean = false,
    val allowPublisherScripts: Boolean = false,
    val showPublisherScriptBlockedNotice: Boolean = true,
    val showOnDeckWhenShelfSyncDisabled: Boolean = true,
    val confirmDeleteLocalCopy: Boolean = true,
    /**
     * Keep a synced account's offline library on Home when the server or its session is lost.
     * On by default, including for installs that never saved the setting.
     */
    val serverLossFriendlyMode: Boolean = true,
    val confirmAudiobookSeek: Boolean = true,
    val pauseAudiobookForAudioInterruptions: Boolean = true,
    val openFullAudioPlayerOnStart: Boolean = true,
    val scaleProgressByPlaybackSpeed: Boolean = false,
    val androidAutoTimelineByChapter: Boolean = false, // Added preference field
    val vehicleSkipButtonsJumpChapters: Boolean = false, // Added preference field
    val epubImageMinimumDimensionPx: Int = DEFAULT_EPUB_IMAGE_MINIMUM_DIMENSION_PX,
    val seriesGroupingMode: SeriesGroupingMode = SeriesGroupingMode.LIBRARY,
    val libraryCardSize: LibraryCardSize = LibraryCardSize.AUTO,
    val showDetailedBookCards: Boolean = true,
    val libraryReaderPreferences: Map<String, LibraryReaderPreferences> = emptyMap(),
    val lockedBookFilters: Map<String, String> = emptyMap(),
    val lockedSeriesFilters: Map<String, String> = emptyMap(),
    val recentSearches: List<String> = emptyList(),
    val showDownloadNotificationPermissionNotice: Boolean = true
)

internal class AppPreferencesStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        APP_PREFERENCES_FILE,
        Context.MODE_PRIVATE
    )

    fun read(): AppPreferences {
        val tabletLayoutMode = tabletLayoutModeFromStorage(
            preferences.getString(TABLET_LAYOUT_MODE_KEY, null)
        )
        val configuration = appContext.resources.configuration
        val tabletLayoutEnabled = resolveTabletLayoutEnabled(
            preference = tabletLayoutMode,
            widthDp = configuration.screenWidthDp,
            heightDp = configuration.screenHeightDp
        )
        return AppPreferences(
        lockOrientation = preferences.getBoolean(LOCK_ORIENTATION_KEY, false),
        lockedOrientation = lockedOrientationFromStorage(
            preferences.getString(LOCKED_ORIENTATION_KEY, null)
        ),
        themeMode = appThemeModeFromStorage(preferences.getString(THEME_MODE_KEY, null)),
        defaultOpeningScreen = defaultOpeningScreenFromStorage(
            preferences.getString(DEFAULT_OPENING_SCREEN_KEY, null)
        ),
        tabletLayoutMode = tabletLayoutMode,
        paginatedHomeFeeds = preferences.getBoolean(PAGINATED_HOME_FEEDS_KEY, false),
        reduceMotion = preferences.getBoolean(REDUCE_MOTION_KEY, false),
        hideNavigationBarWhileReading = preferences.getBoolean(HIDE_NAVIGATION_BAR_WHILE_READING_KEY, true),
        hideStatusBarWhileReading = preferences.getBoolean(HIDE_STATUS_BAR_WHILE_READING_KEY, false),
        showEpubTapZoneTutorialAfterChanges = preferences.getBoolean(
            SHOW_EPUB_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY,
            true
        ),
        showPdfTapZoneTutorialAfterChanges = preferences.getBoolean(
            SHOW_PDF_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY,
            true
        ),
        showComicTapZoneTutorialAfterChanges = preferences.getBoolean(
            SHOW_COMIC_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY,
            true
        ),
        cellularDownloadPolicy = cellularDownloadPolicyFromStorage(
            preferences.getString(CELLULAR_DOWNLOAD_POLICY_KEY, null)
        ),
        backgroundRefreshNetworkPolicy = backgroundRefreshNetworkPolicyFromStorage(
            preferences.getString(BACKGROUND_REFRESH_NETWORK_POLICY_KEY, null)
        ),
        offlineCacheLibraryIds = offlineCacheLibraryIdsFromStorage(
            preferences.getString(OFFLINE_CACHE_LIBRARY_IDS_KEY, null)
        ),
        offlineCacheDetailsEnabled = preferences.getBoolean(OFFLINE_CACHE_DETAILS_KEY, true),
        offlineCacheCoversEnabled = preferences.getBoolean(OFFLINE_CACHE_COVERS_KEY, false),
        offlineCacheAutoRefreshEnabled = preferences.getBoolean(OFFLINE_CACHE_AUTO_REFRESH_KEY, false),
        allowPublisherScripts = preferences.getBoolean(ALLOW_PUBLISHER_SCRIPTS_KEY, false),
        showPublisherScriptBlockedNotice = preferences.getBoolean(
            SHOW_PUBLISHER_SCRIPT_BLOCKED_NOTICE_KEY,
            true
        ),
        showOnDeckWhenShelfSyncDisabled = preferences.getBoolean(
            SHOW_ON_DECK_WHEN_SHELF_SYNC_DISABLED_KEY,
            true
        ),
        confirmDeleteLocalCopy = preferences.getBoolean(CONFIRM_DELETE_LOCAL_COPY_KEY, true),
        serverLossFriendlyMode = readServerLossFriendlyMode(),
        confirmAudiobookSeek = preferences.getBoolean(CONFIRM_AUDIOBOOK_SEEK_KEY, true),
        pauseAudiobookForAudioInterruptions = audiobookAudioInterruptionPauseFromStorage(
            preferences.getBoolean(PAUSE_AUDIOBOOK_FOR_AUDIO_INTERRUPTION_KEY, true)
        ),
        openFullAudioPlayerOnStart = preferences.getBoolean(OPEN_FULL_AUDIO_PLAYER_ON_START_KEY, true),
        scaleProgressByPlaybackSpeed = preferences.getBoolean(SCALE_PROGRESS_BY_PLAYBACK_SPEED_KEY, false),
        androidAutoTimelineByChapter = androidAutoTimelineByChapterFromStorage(
            preferences.getBoolean(ANDROID_AUTO_TIMELINE_BY_CHAPTER_KEY, false)
        ),
        vehicleSkipButtonsJumpChapters = vehicleSkipButtonsJumpChaptersFromStorage(
            preferences.getBoolean(VEHICLE_SKIP_BUTTONS_JUMP_CHAPTERS_KEY, false)
        ),
        epubImageMinimumDimensionPx = normalizeEpubImageMinimumDimensionPx(
            preferences.getInt(
                EPUB_IMAGE_MINIMUM_DIMENSION_PX_KEY,
                DEFAULT_EPUB_IMAGE_MINIMUM_DIMENSION_PX
            )
        ),
        seriesGroupingMode = seriesGroupingModeFromStorage(
            preferences.getString(SERIES_GROUPING_MODE_KEY, null)
        ),
        libraryCardSize = libraryCardSizeFromStorage(
            preferences.getString(LIBRARY_CARD_SIZE_KEY, null)
        ),
        showDetailedBookCards = preferences.getBoolean(SHOW_DETAILED_BOOK_CARDS_KEY, true),
        libraryReaderPreferences = libraryReaderPreferencesFromStorage(
            preferences.getString(LIBRARY_READER_PREFERENCES_KEY, null),
            tabletLayoutEnabled = tabletLayoutEnabled
        ),
        lockedBookFilters = stringMapFromStorage(preferences.getString(LOCKED_BOOK_FILTERS_KEY, null)),
        lockedSeriesFilters = stringMapFromStorage(preferences.getString(LOCKED_SERIES_FILTERS_KEY, null)),
        recentSearches = recentSearchesFromStorage(preferences.getString(RECENT_SEARCHES_KEY, null)),
        showDownloadNotificationPermissionNotice = preferences.getBoolean(
            SHOW_DOWNLOAD_NOTIFICATION_PERMISSION_NOTICE_KEY,
            true
        )
        ).let(::migrateConfiguredReaderPreferences)
    }

    private fun migrateConfiguredReaderPreferences(value: AppPreferences): AppPreferences {
        val raw = preferences.getString(LIBRARY_READER_PREFERENCES_KEY, null)
        if (raw.isNullOrBlank()) return value
        val configuration = appContext.resources.configuration
        val tabletLayoutEnabled = resolveTabletLayoutEnabled(
            preference = value.tabletLayoutMode,
            widthDp = configuration.screenWidthDp,
            heightDp = configuration.screenHeightDp
        )
        val storage = readerPreferencesStorageFromStorage(raw, tabletLayoutEnabled)
        if (storage.version >= 5) return value
        val profiles = ServerProfileStore(appContext).readAll()
        if (profiles.isEmpty()) return value
        val scopeStore = AuthenticatedAccountScopeStore(appContext)
        val migrated = migrateConfiguredReaderPreferences(
            values = storage.preferences,
            profiles = profiles,
            accountScopeOf = scopeStore::read
        )
        if (migrated == storage.preferences) return value
        if (migrated.isEmpty() && storage.preferences.isNotEmpty()) return value
        runCatching {
            File(appContext.filesDir, READER_PREFERENCES_BACKUP_FILE)
                .writeText(raw, Charsets.UTF_8)
        }
        val committed = preferences.edit()
            .putString(
                LIBRARY_READER_PREFERENCES_KEY,
                libraryReaderPreferencesStorageValue(migrated)
            )
            .commit()
        return if (committed) value.copy(libraryReaderPreferences = migrated) else value
    }

    fun save(value: AppPreferences) {
        preferences.edit()
            .putBoolean(LOCK_ORIENTATION_KEY, value.lockOrientation)
            .putString(
                LOCKED_ORIENTATION_KEY,
                lockedOrientationStorageValue(value.lockedOrientation)
            )
            .putString(THEME_MODE_KEY, appThemeModeStorageValue(value.themeMode))
            .putString(
                DEFAULT_OPENING_SCREEN_KEY,
                defaultOpeningScreenStorageValue(value.defaultOpeningScreen)
            )
            .putString(
                TABLET_LAYOUT_MODE_KEY,
                tabletLayoutModeStorageValue(value.tabletLayoutMode)
            )
            .putBoolean(PAGINATED_HOME_FEEDS_KEY, value.paginatedHomeFeeds)
            .putBoolean(REDUCE_MOTION_KEY, value.reduceMotion)
            .putBoolean(HIDE_NAVIGATION_BAR_WHILE_READING_KEY, value.hideNavigationBarWhileReading)
            .putBoolean(HIDE_STATUS_BAR_WHILE_READING_KEY, value.hideStatusBarWhileReading)
            .putBoolean(
                SHOW_EPUB_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY,
                value.showEpubTapZoneTutorialAfterChanges
            )
            .putBoolean(
                SHOW_PDF_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY,
                value.showPdfTapZoneTutorialAfterChanges
            )
            .putBoolean(
                SHOW_COMIC_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY,
                value.showComicTapZoneTutorialAfterChanges
            )
            .putString(
                CELLULAR_DOWNLOAD_POLICY_KEY,
                cellularDownloadPolicyStorageValue(value.cellularDownloadPolicy)
            )
            .putString(
                BACKGROUND_REFRESH_NETWORK_POLICY_KEY,
                backgroundRefreshNetworkPolicyStorageValue(value.backgroundRefreshNetworkPolicy)
            )
            .putString(
                OFFLINE_CACHE_LIBRARY_IDS_KEY,
                offlineCacheLibraryIdsStorageValue(value.offlineCacheLibraryIds)
            )
            .putBoolean(OFFLINE_CACHE_DETAILS_KEY, value.offlineCacheDetailsEnabled)
            .putBoolean(OFFLINE_CACHE_COVERS_KEY, value.offlineCacheCoversEnabled)
            .putBoolean(OFFLINE_CACHE_AUTO_REFRESH_KEY, value.offlineCacheAutoRefreshEnabled)
            .putBoolean(ALLOW_PUBLISHER_SCRIPTS_KEY, value.allowPublisherScripts)
            .putBoolean(
                SHOW_PUBLISHER_SCRIPT_BLOCKED_NOTICE_KEY,
                value.showPublisherScriptBlockedNotice
            )
            .putBoolean(
                SHOW_ON_DECK_WHEN_SHELF_SYNC_DISABLED_KEY,
                value.showOnDeckWhenShelfSyncDisabled
            )
            .putBoolean(CONFIRM_DELETE_LOCAL_COPY_KEY, value.confirmDeleteLocalCopy)
            .putBoolean(SERVER_LOSS_FRIENDLY_MODE_KEY, value.serverLossFriendlyMode)
            .putBoolean(CONFIRM_AUDIOBOOK_SEEK_KEY, value.confirmAudiobookSeek)
            .putBoolean(
                PAUSE_AUDIOBOOK_FOR_AUDIO_INTERRUPTION_KEY,
                value.pauseAudiobookForAudioInterruptions
            )
            .putBoolean(OPEN_FULL_AUDIO_PLAYER_ON_START_KEY, value.openFullAudioPlayerOnStart)
            .putBoolean(SCALE_PROGRESS_BY_PLAYBACK_SPEED_KEY, value.scaleProgressByPlaybackSpeed)
            .putBoolean(
                ANDROID_AUTO_TIMELINE_BY_CHAPTER_KEY,
                value.androidAutoTimelineByChapter
            )
            .putBoolean(
                VEHICLE_SKIP_BUTTONS_JUMP_CHAPTERS_KEY,
                value.vehicleSkipButtonsJumpChapters
            )
            .putInt(
                EPUB_IMAGE_MINIMUM_DIMENSION_PX_KEY,
                normalizeEpubImageMinimumDimensionPx(value.epubImageMinimumDimensionPx)
            )
            .putString(
                SERIES_GROUPING_MODE_KEY,
                seriesGroupingModeStorageValue(value.seriesGroupingMode)
            )
            .putString(
                LIBRARY_CARD_SIZE_KEY,
                libraryCardSizeStorageValue(value.libraryCardSize)
            )
            .putBoolean(SHOW_DETAILED_BOOK_CARDS_KEY, value.showDetailedBookCards)
            .putString(
                LIBRARY_READER_PREFERENCES_KEY,
                libraryReaderPreferencesStorageValue(value.libraryReaderPreferences)
            )
            .putString(LOCKED_BOOK_FILTERS_KEY, stringMapStorageValue(value.lockedBookFilters))
            .putString(LOCKED_SERIES_FILTERS_KEY, stringMapStorageValue(value.lockedSeriesFilters))
            .putString(RECENT_SEARCHES_KEY, recentSearchesStorageValue(value.recentSearches))
            .putBoolean(
                SHOW_DOWNLOAD_NOTIFICATION_PERMISSION_NOTICE_KEY,
                value.showDownloadNotificationPermissionNotice
            )
            .apply()
    }

    fun readScaleProgressByPlaybackSpeed(): Boolean =
        preferences.getBoolean(SCALE_PROGRESS_BY_PLAYBACK_SPEED_KEY, true)

    fun saveScaleProgressByPlaybackSpeed(value: Boolean) {
        preferences.edit()
            .putBoolean(SCALE_PROGRESS_BY_PLAYBACK_SPEED_KEY, value)
            .apply()
    }

    fun readAudioPlaybackSpeed(): Float =
        normalizeAudioPlaybackSpeed(preferences.getFloat(AUDIO_PLAYBACK_SPEED_KEY, 1f))

    fun saveAudioPlaybackSpeed(value: Float) {
        preferences.edit()
            .putFloat(AUDIO_PLAYBACK_SPEED_KEY, normalizeAudioPlaybackSpeed(value))
            .apply()
    }

    fun readEpubTtsPlaybackSpeed(): Float {
        val stored = if (preferences.contains(EPUB_TTS_PLAYBACK_SPEED_KEY)) {
            preferences.getFloat(EPUB_TTS_PLAYBACK_SPEED_KEY, 1f)
        } else {
            // Preserve the speed selected before EPUB TTS received its own preference.
            preferences.getFloat(AUDIO_PLAYBACK_SPEED_KEY, 1f)
        }
        return normalizeEpubTtsPlaybackSpeed(stored)
    }

    fun saveEpubTtsPlaybackSpeed(value: Float) {
        preferences.edit()
            .putFloat(EPUB_TTS_PLAYBACK_SPEED_KEY, normalizeEpubTtsPlaybackSpeed(value))
            .apply()
    }

    fun readEpubTtsSettings(): EpubTtsSettings = EpubTtsSettings(
        speed = readEpubTtsPlaybackSpeed(),
        pitch = preferences.getFloat(EPUB_TTS_PITCH_KEY, 1f),
        pauses = EpubTtsPauseSettings(
            enabled = preferences.getBoolean(EPUB_TTS_CUSTOM_PAUSES_ENABLED_KEY, false),
            commaMillis = preferences.getInt(
                EPUB_TTS_COMMA_PAUSE_MILLIS_KEY,
                EpubTtsPauseSettings().commaMillis
            ),
            semicolonMillis = preferences.getInt(
                EPUB_TTS_SEMICOLON_PAUSE_MILLIS_KEY,
                EpubTtsPauseSettings().semicolonMillis
            ),
            colonMillis = preferences.getInt(
                EPUB_TTS_COLON_PAUSE_MILLIS_KEY,
                EpubTtsPauseSettings().colonMillis
            ),
            emDashMillis = preferences.getInt(
                EPUB_TTS_EM_DASH_PAUSE_MILLIS_KEY,
                EpubTtsPauseSettings().emDashMillis
            ),
            ellipsisMillis = preferences.getInt(
                EPUB_TTS_ELLIPSIS_PAUSE_MILLIS_KEY,
                EpubTtsPauseSettings().ellipsisMillis
            ),
            parenthesesMillis = preferences.getInt(
                EPUB_TTS_PARENTHESES_PAUSE_MILLIS_KEY,
                EpubTtsPauseSettings().parenthesesMillis
            )
        ),
        images = EpubTtsImageSettings(
            readDescriptions = preferences.getBoolean(
                EPUB_TTS_READ_IMAGE_DESCRIPTIONS_KEY,
                false
            ),
            readResourceNames = preferences.getBoolean(
                EPUB_TTS_READ_IMAGE_RESOURCE_NAMES_KEY,
                false
            )
        ),
        showBookTitleOnLockScreen = preferences.getBoolean(
            EPUB_TTS_SHOW_BOOK_TITLE_ON_LOCK_SCREEN_KEY,
            true
        ),
        voiceIds = stringMapFromStorage(preferences.getString(EPUB_TTS_VOICE_IDS_KEY, null))
    ).normalized()

    fun saveEpubTtsSettings(value: EpubTtsSettings) {
        val normalized = value.normalized()
        preferences.edit()
            .putFloat(EPUB_TTS_PLAYBACK_SPEED_KEY, normalized.speed)
            .putFloat(EPUB_TTS_PITCH_KEY, normalized.pitch)
            .putBoolean(EPUB_TTS_CUSTOM_PAUSES_ENABLED_KEY, normalized.pauses.enabled)
            .putInt(EPUB_TTS_COMMA_PAUSE_MILLIS_KEY, normalized.pauses.commaMillis)
            .putInt(EPUB_TTS_SEMICOLON_PAUSE_MILLIS_KEY, normalized.pauses.semicolonMillis)
            .putInt(EPUB_TTS_COLON_PAUSE_MILLIS_KEY, normalized.pauses.colonMillis)
            .putInt(EPUB_TTS_EM_DASH_PAUSE_MILLIS_KEY, normalized.pauses.emDashMillis)
            .putInt(EPUB_TTS_ELLIPSIS_PAUSE_MILLIS_KEY, normalized.pauses.ellipsisMillis)
            .putInt(
                EPUB_TTS_PARENTHESES_PAUSE_MILLIS_KEY,
                normalized.pauses.parenthesesMillis
            )
            .putBoolean(
                EPUB_TTS_READ_IMAGE_DESCRIPTIONS_KEY,
                normalized.images.readDescriptions
            )
            .putBoolean(
                EPUB_TTS_READ_IMAGE_RESOURCE_NAMES_KEY,
                normalized.images.readResourceNames
            )
            .putBoolean(
                EPUB_TTS_SHOW_BOOK_TITLE_ON_LOCK_SCREEN_KEY,
                normalized.showBookTitleOnLockScreen
            )
            .putString(EPUB_TTS_VOICE_IDS_KEY, stringMapStorageValue(normalized.voiceIds))
            .apply()
    }

    fun readAudioSkipBackSeconds(): Int = normalizeAudioSkipSeconds(
        preferences.getInt(AUDIO_SKIP_BACK_SECONDS_KEY, DEFAULT_AUDIO_SKIP_SECONDS)
    )

    fun saveAudioSkipBackSeconds(value: Int) {
        preferences.edit()
            .putInt(AUDIO_SKIP_BACK_SECONDS_KEY, normalizeAudioSkipSeconds(value))
            .apply()
    }

    fun readAudioSkipForwardSeconds(): Int = normalizeAudioSkipSeconds(
        preferences.getInt(AUDIO_SKIP_FORWARD_SECONDS_KEY, DEFAULT_AUDIO_SKIP_SECONDS)
    )

    fun saveAudioSkipForwardSeconds(value: Int) {
        preferences.edit()
            .putInt(AUDIO_SKIP_FORWARD_SECONDS_KEY, normalizeAudioSkipSeconds(value))
            .apply()
    }

    /**
     * Cheap direct read for session routing. [read] also migrates reader preferences, which is
     * unnecessary work on every session-loss decision.
     */
    fun readServerLossFriendlyMode(): Boolean =
        preferences.getBoolean(SERVER_LOSS_FRIENDLY_MODE_KEY, true)

    fun readIgnoredReleaseTag(): String? = preferences.getString(IGNORED_RELEASE_TAG_KEY, null)

    fun saveIgnoredReleaseTag(value: String) {
        preferences.edit()
            .putString(IGNORED_RELEASE_TAG_KEY, value)
            .apply()
    }

    private companion object {
        const val APP_PREFERENCES_FILE = "app_preferences"
        const val LOCK_ORIENTATION_KEY = "lock_orientation"
        const val LOCKED_ORIENTATION_KEY = "locked_orientation"
        const val THEME_MODE_KEY = "theme_mode"
        const val DEFAULT_OPENING_SCREEN_KEY = "default_opening_screen"
        const val TABLET_LAYOUT_MODE_KEY = "tablet_layout_mode"
        const val PAGINATED_HOME_FEEDS_KEY = "paginated_home_feeds"
        const val REDUCE_MOTION_KEY = "reduce_motion"
        const val HIDE_NAVIGATION_BAR_WHILE_READING_KEY = "hide_navigation_bar_while_reading"
        const val HIDE_STATUS_BAR_WHILE_READING_KEY = "hide_status_bar_while_reading"
        const val SHOW_EPUB_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY =
            "show_epub_tap_zone_tutorial_after_changes"
        const val SHOW_PDF_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY =
            "show_pdf_tap_zone_tutorial_after_changes"
        const val SHOW_COMIC_TAP_ZONE_TUTORIAL_AFTER_CHANGES_KEY =
            "show_comic_tap_zone_tutorial_after_changes"
        const val CELLULAR_DOWNLOAD_POLICY_KEY = "cellular_download_policy"
        const val BACKGROUND_REFRESH_NETWORK_POLICY_KEY = "background_refresh_network_policy"
        const val OFFLINE_CACHE_LIBRARY_IDS_KEY = "offline_cache_library_ids"
        const val OFFLINE_CACHE_DETAILS_KEY = "offline_cache_details"
        const val OFFLINE_CACHE_COVERS_KEY = "offline_cache_covers"
        const val OFFLINE_CACHE_AUTO_REFRESH_KEY = "offline_cache_auto_refresh"
        const val ALLOW_PUBLISHER_SCRIPTS_KEY = "allow_publisher_scripts"
        const val SHOW_PUBLISHER_SCRIPT_BLOCKED_NOTICE_KEY =
            "show_publisher_script_blocked_notice"
        const val SHOW_ON_DECK_WHEN_SHELF_SYNC_DISABLED_KEY =
            "show_on_deck_when_shelf_sync_disabled"
        const val CONFIRM_DELETE_LOCAL_COPY_KEY = "confirm_delete_local_copy"
        const val SERVER_LOSS_FRIENDLY_MODE_KEY = "server_loss_friendly_mode"
        const val CONFIRM_AUDIOBOOK_SEEK_KEY = "confirm_audiobook_seek"
        const val PAUSE_AUDIOBOOK_FOR_AUDIO_INTERRUPTION_KEY =
            "pause_audiobook_for_audio_interruptions"
        const val OPEN_FULL_AUDIO_PLAYER_ON_START_KEY = "open_full_audio_player_on_start"
        const val SCALE_PROGRESS_BY_PLAYBACK_SPEED_KEY = "scale_progress_by_playback_speed"
        const val ANDROID_AUTO_TIMELINE_BY_CHAPTER_KEY = "android_auto_timeline_by_chapter" // Added key constant
        const val VEHICLE_SKIP_BUTTONS_JUMP_CHAPTERS_KEY = "vehicle_skip_buttons_jump_chapters" // Added key constant
        const val EPUB_IMAGE_MINIMUM_DIMENSION_PX_KEY = "epub_image_minimum_dimension_px"
        const val SERIES_GROUPING_MODE_KEY = "series_grouping_mode"
        const val LIBRARY_CARD_SIZE_KEY = "library_card_size"
        const val SHOW_DETAILED_BOOK_CARDS_KEY = "show_detailed_book_cards"
        const val LIBRARY_READER_PREFERENCES_KEY = "library_reader_preferences"
        const val READER_PREFERENCES_BACKUP_FILE = "reader-preferences-v4-backup.json"
        const val LEGACY_READER_MIGRATION_BLOCKED_KEY = "legacy_reader_migration_blocked"
        const val LOCKED_BOOK_FILTERS_KEY = "locked_book_filters"
        const val LOCKED_SERIES_FILTERS_KEY = "locked_series_filters"
        const val RECENT_SEARCHES_KEY = "recent_searches"
        const val SHOW_DOWNLOAD_NOTIFICATION_PERMISSION_NOTICE_KEY =
            "show_download_notification_permission_notice"
        const val AUDIO_PLAYBACK_SPEED_KEY = "audio_playback_speed"
        const val EPUB_TTS_PLAYBACK_SPEED_KEY = "epub_tts_playback_speed"
        const val EPUB_TTS_PITCH_KEY = "epub_tts_pitch"
        const val EPUB_TTS_CUSTOM_PAUSES_ENABLED_KEY = "epub_tts_custom_pauses_enabled"
        const val EPUB_TTS_COMMA_PAUSE_MILLIS_KEY = "epub_tts_comma_pause_millis"
        const val EPUB_TTS_SEMICOLON_PAUSE_MILLIS_KEY = "epub_tts_semicolon_pause_millis"
        const val EPUB_TTS_COLON_PAUSE_MILLIS_KEY = "epub_tts_colon_pause_millis"
        const val EPUB_TTS_EM_DASH_PAUSE_MILLIS_KEY = "epub_tts_em_dash_pause_millis"
        const val EPUB_TTS_ELLIPSIS_PAUSE_MILLIS_KEY = "epub_tts_ellipsis_pause_millis"
        const val EPUB_TTS_PARENTHESES_PAUSE_MILLIS_KEY =
            "epub_tts_parentheses_pause_millis"
        const val EPUB_TTS_READ_IMAGE_DESCRIPTIONS_KEY =
            "epub_tts_read_image_descriptions"
        const val EPUB_TTS_READ_IMAGE_RESOURCE_NAMES_KEY =
            "epub_tts_read_image_resource_names"
        const val EPUB_TTS_SHOW_BOOK_TITLE_ON_LOCK_SCREEN_KEY =
            "epub_tts_show_book_title_on_lock_screen"
        const val EPUB_TTS_VOICE_IDS_KEY = "epub_tts_voice_ids"
        const val AUDIO_SKIP_BACK_SECONDS_KEY = "audio_skip_back_seconds"
        const val AUDIO_SKIP_FORWARD_SECONDS_KEY = "audio_skip_forward_seconds"
        const val DEFAULT_AUDIO_SKIP_SECONDS = 10
        const val IGNORED_RELEASE_TAG_KEY = "ignored_release_tag"
    }
}

internal fun androidAutoTimelineByChapterFromStorage(value: Boolean?): Boolean = value ?: false
internal fun vehicleSkipButtonsJumpChaptersFromStorage(value: Boolean?): Boolean = value ?: false

internal fun offlineCacheLibraryIdsStorageValue(values: Set<String>): String = values
    .map(String::trim)
    .filter(String::isNotBlank)
    .distinct()
    .sorted()
    .joinToString("\n")

internal fun offlineCacheLibraryIdsFromStorage(value: String?): Set<String> = value
    .orEmpty()
    .lineSequence()
    .map(String::trim)
    .filter(String::isNotBlank)
    .toSet()

internal fun stringMapStorageValue(values: Map<String, String>): String = JSONObject().apply {
    values.toSortedMap().forEach { (key, storedValue) ->
        if (key.isNotBlank()) put(key, storedValue)
    }
}.toString()

internal fun stringMapFromStorage(value: String?): Map<String, String> {
    if (value.isNullOrBlank()) return emptyMap()
    return runCatching {
        val storage = JSONObject(value)
        buildMap {
            storage.keys().forEach { key ->
                if (key.isNotBlank() && storage.has(key) && !storage.isNull(key)) {
                    put(key, storage.getString(key))
                }
            }
        }
    }.getOrDefault(emptyMap())
}

internal const val AUDIO_PLAYBACK_SPEED_MIN_HUNDREDTHS = 25
internal const val AUDIO_PLAYBACK_SPEED_MAX_HUNDREDTHS = 300
internal const val AUDIO_PLAYBACK_SPEED_FINE_STEP_HUNDREDTHS = 5
internal const val AUDIO_PLAYBACK_SPEED_COARSE_STEP_HUNDREDTHS = 10

internal fun audioPlaybackSpeedHundredths(value: Float): Int {
    val safeValue = value.takeIf(Float::isFinite) ?: 1f
    return (safeValue * 100f).roundToInt().coerceIn(
        AUDIO_PLAYBACK_SPEED_MIN_HUNDREDTHS,
        AUDIO_PLAYBACK_SPEED_MAX_HUNDREDTHS
    )
}

internal fun normalizeAudioPlaybackSpeed(value: Float): Float =
    audioPlaybackSpeedHundredths(value) / 100f

internal fun adjustAudioPlaybackSpeed(value: Float, deltaHundredths: Int): Float =
    (audioPlaybackSpeedHundredths(value) + deltaHundredths)
        .coerceIn(AUDIO_PLAYBACK_SPEED_MIN_HUNDREDTHS, AUDIO_PLAYBACK_SPEED_MAX_HUNDREDTHS)
        .toFloat() / 100f

internal fun audiobookAudioInterruptionPauseFromStorage(value: Boolean?): Boolean = value ?: true

internal val AUDIO_SKIP_SECONDS_OPTIONS = listOf(5, 10, 15, 30, 60)

internal const val EPUB_IMAGE_MINIMUM_DIMENSION_MIN_PX = 0
internal const val EPUB_IMAGE_MINIMUM_DIMENSION_MAX_PX = 1000
internal const val EPUB_IMAGE_MINIMUM_DIMENSION_STEP_PX = 25

internal fun normalizeEpubImageMinimumDimensionPx(value: Int): Int {
    val clamped = value.coerceIn(
        EPUB_IMAGE_MINIMUM_DIMENSION_MIN_PX,
        EPUB_IMAGE_MINIMUM_DIMENSION_MAX_PX
    )
    return ((clamped + EPUB_IMAGE_MINIMUM_DIMENSION_STEP_PX / 2) /
        EPUB_IMAGE_MINIMUM_DIMENSION_STEP_PX) * EPUB_IMAGE_MINIMUM_DIMENSION_STEP_PX
}

internal fun recentSearchesStorageValue(searches: List<String>): String =
    JSONArray(normalizeRecentSearches(searches)).toString()

internal fun recentSearchesFromStorage(value: String?): List<String> {
    if (value.isNullOrBlank()) return emptyList()
    return runCatching {
        val storage = JSONArray(value)
        buildList {
            for (index in 0 until storage.length()) add(storage.optString(index))
        }.let(::normalizeRecentSearches)
    }.getOrDefault(emptyList())
}

internal fun normalizeAudioSkipSeconds(value: Int): Int =
    AUDIO_SKIP_SECONDS_OPTIONS.minByOrNull { option -> kotlin.math.abs(option - value) } ?: 10

internal fun lockedOrientationStorageValue(value: LockedOrientation): String =
    value.name.lowercase()

internal fun lockedOrientationFromStorage(value: String?): LockedOrientation = when (
    value?.trim()?.lowercase()
) {
    "landscape" -> LockedOrientation.LANDSCAPE
    else -> LockedOrientation.PORTRAIT
}

internal fun appThemeModeStorageValue(value: AppThemeMode): String = value.name.lowercase()

internal fun appThemeModeFromStorage(value: String?): AppThemeMode = when (value?.trim()?.lowercase()) {
    "light" -> AppThemeMode.LIGHT
    "color_eink", "colour_eink", "eink_color", "eink_colour" -> AppThemeMode.COLOR_EINK
    "dark", "charcoal" -> AppThemeMode.CHARCOAL
    "warm_black" -> AppThemeMode.WARM_BLACK
    "oled_black" -> AppThemeMode.OLED_BLACK
    else -> AppThemeMode.FOLLOW_SYSTEM
}

internal fun tabletLayoutModeStorageValue(value: TabletLayoutMode): String = value.name.lowercase()

internal fun tabletLayoutModeFromStorage(value: String?): TabletLayoutMode =
    when (value?.trim()?.lowercase()) {
        "always" -> TabletLayoutMode.ALWAYS
        "landscape_only" -> TabletLayoutMode.LANDSCAPE_ONLY
        "never" -> TabletLayoutMode.NEVER
        else -> TabletLayoutMode.AUTO
    }

internal fun defaultOpeningScreenStorageValue(value: DefaultOpeningScreen): String = value.name.lowercase()

internal fun defaultOpeningScreenFromStorage(value: String?): DefaultOpeningScreen = when (
    value?.trim()?.lowercase()
) {
    "library" -> DefaultOpeningScreen.LIBRARY
    "local_books" -> DefaultOpeningScreen.LOCAL_BOOKS
    else -> DefaultOpeningScreen.HOME
}

internal fun cellularDownloadPolicyStorageValue(value: CellularDownloadPolicy): String =
    value.name.lowercase()

internal fun cellularDownloadPolicyFromStorage(value: String?): CellularDownloadPolicy = when (
    value?.trim()?.lowercase()
) {
    "always" -> CellularDownloadPolicy.ALWAYS
    "never" -> CellularDownloadPolicy.NEVER
    else -> CellularDownloadPolicy.ASK_FOR_CONFIRMATION
}

internal fun backgroundRefreshNetworkPolicyStorageValue(
    value: BackgroundRefreshNetworkPolicy
): String = value.name.lowercase()

internal fun backgroundRefreshNetworkPolicyFromStorage(
    value: String?
): BackgroundRefreshNetworkPolicy = when (value?.trim()?.lowercase()) {
    "any_network" -> BackgroundRefreshNetworkPolicy.ANY_NETWORK
    "disabled" -> BackgroundRefreshNetworkPolicy.DISABLED
    else -> BackgroundRefreshNetworkPolicy.WIFI_ONLY
}

internal fun seriesGroupingModeStorageValue(value: SeriesGroupingMode): String =
    value.name.lowercase()

internal fun seriesGroupingModeFromStorage(value: String?): SeriesGroupingMode = when (
    value?.trim()?.lowercase()
) {
    "none" -> SeriesGroupingMode.NONE
    "format" -> SeriesGroupingMode.FORMAT
    else -> SeriesGroupingMode.LIBRARY
}

internal fun libraryCardSizeStorageValue(value: LibraryCardSize): String = value.name.lowercase()

internal fun libraryCardSizeFromStorage(value: String?): LibraryCardSize = when (
    value?.trim()?.lowercase()
) {
    "small" -> LibraryCardSize.SMALL
    "medium" -> LibraryCardSize.MEDIUM
    "large" -> LibraryCardSize.LARGE
    "auto" -> LibraryCardSize.AUTO
    else -> LibraryCardSize.AUTO
}
