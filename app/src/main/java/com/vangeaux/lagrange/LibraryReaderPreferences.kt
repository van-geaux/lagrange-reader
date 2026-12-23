package com.vangeaux.lagrange

import androidx.annotation.StringRes
import android.content.Context
import org.json.JSONObject
import java.util.Base64

enum class LibraryReadingDirection(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    LEFT_TO_RIGHT("Left to right", R.string.label_reading_direction_ltr),
    RIGHT_TO_LEFT("Right to left", R.string.label_reading_direction_rtl)
}

enum class ReaderLayoutMode(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    PAGINATED("Paginated", R.string.label_layout_paginated),
    CONTINUOUS("Continuous", R.string.label_layout_continuous)
}

enum class EpubReaderFontFamily(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    PUBLISHER_DEFAULT("Publisher default", R.string.label_font_publisher_default),
    SYSTEM_SERIF("System serif", R.string.label_font_system_serif),
    SYSTEM_SANS_SERIF("System sans-serif", R.string.label_font_system_sans_serif),
    SYSTEM_MONOSPACE("System monospace", R.string.label_font_system_monospace),
    ACCESSIBLE_DFA("AccessibleDFA", R.string.label_font_accessible_dfa),
    OPEN_DYSLEXIC("OpenDyslexic", R.string.label_font_open_dyslexic),
    CUSTOM("Custom font", R.string.label_font_custom)
}

enum class EpubTextAlignment(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    START("Left", R.string.label_align_left),
    JUSTIFY("Justified", R.string.label_align_justified)
}

/** AUTO hyphenates justified text only, which is when ragged gaps would otherwise appear. */
enum class EpubHyphenation(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    AUTO("Auto", R.string.label_hyphenation_auto),
    ON("On", R.string.label_hyphenation_on),
    OFF("Off", R.string.label_hyphenation_off)
}

internal fun epubHyphenationActive(alignment: EpubTextAlignment, hyphenation: EpubHyphenation): Boolean =
    when (hyphenation) {
        EpubHyphenation.ON -> true
        EpubHyphenation.OFF -> false
        EpubHyphenation.AUTO -> alignment == EpubTextAlignment.JUSTIFY
    }

internal fun epubTextAlignmentStorageValue(value: EpubTextAlignment): String = value.name.lowercase()

internal fun epubTextAlignmentFromStorage(value: String?): EpubTextAlignment =
    if (value?.trim()?.lowercase() == "justify") EpubTextAlignment.JUSTIFY else EpubTextAlignment.START

internal fun epubHyphenationStorageValue(value: EpubHyphenation): String = value.name.lowercase()

internal fun epubHyphenationFromStorage(value: String?): EpubHyphenation =
    when (value?.trim()?.lowercase()) {
        "on" -> EpubHyphenation.ON
        "off" -> EpubHyphenation.OFF
        else -> EpubHyphenation.AUTO
    }

internal val EPUB_NORMAL_FONT_FAMILY_OPTIONS = listOf(
    EpubReaderFontFamily.PUBLISHER_DEFAULT,
    EpubReaderFontFamily.SYSTEM_SERIF,
    EpubReaderFontFamily.SYSTEM_SANS_SERIF,
    EpubReaderFontFamily.SYSTEM_MONOSPACE
)

internal val EPUB_ACCESSIBILITY_FONT_FAMILY_OPTIONS = listOf(
    EpubReaderFontFamily.ACCESSIBLE_DFA,
    EpubReaderFontFamily.OPEN_DYSLEXIC
)

internal const val DEFAULT_READER_PAGE_GAP_DP = 16f
internal const val MAX_READER_PAGE_GAP_DP = 48f
internal const val MIN_EPUB_FONT_SCALE = 0.9f
internal const val MAX_EPUB_FONT_SCALE = 2f
internal const val DEFAULT_EPUB_LINE_SPACING = 1f
internal const val MAX_EPUB_LINE_SPACING = 2f
internal const val DEFAULT_EPUB_WORD_SPACING = 0f
internal const val MAX_EPUB_WORD_SPACING = 1f
internal const val DEFAULT_EPUB_PARAGRAPH_SPACING = 0f
internal const val MAX_EPUB_PARAGRAPH_SPACING = 2f

private const val READER_PREFERENCES_STORAGE_VERSION = 5
private const val READER_PREFERENCES_PROFILES_KEY = "profiles"

/**
 * Continuous PDFs used to page sideways exactly like paginated ones, and continuous was the
 * default. The layout saved under the old "pdfLayout" name is therefore not a choice anyone saw
 * take effect, so it is not read: the layout is stored under this name, and a profile from before
 * it keeps paging sideways until continuous is chosen.
 */
private const val PDF_LAYOUT_STORAGE_KEY = "pdfPageLayout"

/**
 * True for a profile saved while continuous PDFs still paged sideways with the old layout set to
 * continuous. Its pages kept their gap whatever the facing-page switch said, and still should.
 */
private fun storedBeforeContinuousPdf(item: JSONObject): Boolean =
    !item.has(PDF_LAYOUT_STORAGE_KEY) &&
        readerLayoutModeFromStorage(
            item.optString("pdfLayout"),
            ReaderLayoutMode.CONTINUOUS
        ) == ReaderLayoutMode.CONTINUOUS

/** Fallback profile used for libraries that have no explicit profile yet (and for local books). */
internal const val DEFAULT_READER_PROFILE_KEY = "__default__"

data class LibraryReaderPreferences(
    val readingDirection: LibraryReadingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
    val volumeButtonPageNavigation: Boolean = false,
    val reverseVolumeButtonNavigation: Boolean = false,
    val tapZoneLayout: ReaderTapZoneLayout = ReaderTapZoneLayout.CURRENT_EDGES,
    val tapZoneInvertMode: ReaderTapZoneInvertMode = ReaderTapZoneInvertMode.NONE,
    val marginTapZoneExclusionPercent: Int =
        DEFAULT_READER_MARGIN_TAP_ZONE_EXCLUSION_PERCENT,
    val theme: EpubReaderTheme = EpubReaderTheme.Sepia,
    val backgroundTheme: EpubReaderTheme = EpubReaderTheme.Sepia,
    val customBackgroundColor: Int? = null,
    val useCustomBackground: Boolean = false,
    val customTextColor: Int? = null,
    val useCustomTextColor: Boolean = false,
    val fontFamily: EpubReaderFontFamily = EpubReaderFontFamily.PUBLISHER_DEFAULT,
    val customFont: CustomFontRecord? = null,
    val fontScale: Float = 1f,
    val lineSpacing: Float = DEFAULT_EPUB_LINE_SPACING,
    val wordSpacing: Float = DEFAULT_EPUB_WORD_SPACING,
    val paragraphSpacing: Float = DEFAULT_EPUB_PARAGRAPH_SPACING,
    val textAlignment: EpubTextAlignment = EpubTextAlignment.START,
    val hyphenation: EpubHyphenation = EpubHyphenation.AUTO,
    val preferServerProgressOnReopen: Boolean = false,
    val padding: EpubPaddingPercentages = EpubPaddingPercentages(),
    val epubLayoutMode: ReaderLayoutMode = ReaderLayoutMode.PAGINATED,
    val showHeader: Boolean = false,
    val showPageProgress: Boolean = true,
    val showTimeAndBattery: Boolean = false,
    val showChapterTitle: Boolean = false,
    val pageTurnAnimationEnabled: Boolean = true,
    val showHeaderFooterBorders: Boolean = false,
    val pdfLayoutMode: ReaderLayoutMode = ReaderLayoutMode.PAGINATED,
    val pdfPageGapDp: Float = DEFAULT_READER_PAGE_GAP_DP,
    val joinPdfFacingPages: Boolean = false,
    val invertPdfColors: Boolean = false,
    val pdfPageFit: PdfPageFit = PdfPageFit.WIDTH,
    val comicLayoutMode: ReaderLayoutMode = ReaderLayoutMode.PAGINATED,
    /** Controls automatic transitions in continuous EPUB and comic readers. */
    val continuousAutoNavigation: Boolean = true,
    val comicPageGapDp: Float = DEFAULT_READER_PAGE_GAP_DP,
    val twoPageSpread: ReaderSpreadMode = ReaderSpreadMode.AUTO,
    val comicSpreadCoverAlone: Boolean = true,
    val comicSpreadShift: Boolean = false
) {
    fun normalized(): LibraryReaderPreferences = copy(
        customBackgroundColor = normalizedCustomReaderBackground(customBackgroundColor),
        useCustomBackground = useCustomBackground && customBackgroundColor != null,
        customTextColor = normalizedReaderTextColor(customTextColor),
        useCustomTextColor = useCustomTextColor && customTextColor != null,
        marginTapZoneExclusionPercent =
            normalizedReaderMarginTapZoneExclusionPercent(marginTapZoneExclusionPercent),
        fontScale = fontScale.coerceIn(MIN_EPUB_FONT_SCALE, MAX_EPUB_FONT_SCALE),
        lineSpacing = lineSpacing.coerceIn(DEFAULT_EPUB_LINE_SPACING, MAX_EPUB_LINE_SPACING),
        wordSpacing = wordSpacing.coerceIn(DEFAULT_EPUB_WORD_SPACING, MAX_EPUB_WORD_SPACING),
        paragraphSpacing = paragraphSpacing.coerceIn(
            DEFAULT_EPUB_PARAGRAPH_SPACING,
            MAX_EPUB_PARAGRAPH_SPACING
        ),
        padding = padding.normalizedReaderPadding(),
        pdfPageGapDp = pdfPageGapDp.coerceIn(0f, MAX_READER_PAGE_GAP_DP),
        comicPageGapDp = comicPageGapDp.coerceIn(0f, MAX_READER_PAGE_GAP_DP)
    )
}

internal fun defaultReaderStatusPreferences(tabletLayoutEnabled: Boolean): LibraryReaderPreferences =
    LibraryReaderPreferences(
        showTimeAndBattery = tabletLayoutEnabled,
        showChapterTitle = tabletLayoutEnabled
    )

/** Layout-affecting EPUB settings that need a fresh Readium pagination pass. */
internal fun epubLayoutChangeRequiresRelayout(
    previous: LibraryReaderPreferences,
    next: LibraryReaderPreferences
): Boolean =
    previous.fontFamily != next.fontFamily ||
        previous.customFont != next.customFont ||
        previous.fontScale != next.fontScale ||
        previous.lineSpacing != next.lineSpacing ||
        previous.wordSpacing != next.wordSpacing ||
        previous.paragraphSpacing != next.paragraphSpacing ||
        previous.textAlignment != next.textAlignment ||
        previous.hyphenation != next.hyphenation ||
        previous.showHeader != next.showHeader ||
        previous.showPageProgress != next.showPageProgress ||
        (previous.epubLayoutMode == ReaderLayoutMode.PAGINATED &&
            next.epubLayoutMode == ReaderLayoutMode.PAGINATED &&
            previous.padding != next.padding) ||
        (previous.epubLayoutMode == ReaderLayoutMode.CONTINUOUS &&
            previous.continuousAutoNavigation != next.continuousAutoNavigation) ||
        previous.epubLayoutMode != next.epubLayoutMode

internal data class ReaderSystemBarsPolicy(
    val showStatusBar: Boolean = true,
    val showNavigationBar: Boolean
)

internal fun readerSystemBarsPolicy(
    hideNavigationBar: Boolean,
    hideStatusBar: Boolean = false
): ReaderSystemBarsPolicy = ReaderSystemBarsPolicy(
    showStatusBar = !hideStatusBar,
    showNavigationBar = !hideNavigationBar
)

internal fun readerViewportBottomInset(
    navigationBarBottomInset: Int,
    hideNavigationBar: Boolean
): Int = if (hideNavigationBar) 0 else navigationBarBottomInset.coerceAtLeast(0)

internal fun readerHeaderTopMargin(
    viewportTopOnScreen: Int,
    decorTopOnScreen: Int,
    statusBarTopInset: Int,
    statusBarHeight: Int,
    visibleDisplayFrameTop: Int,
    statusBarVisible: Boolean
): Int {
    if (!statusBarVisible) return 0
    val statusBarBottom = maxOf(
        decorTopOnScreen + statusBarTopInset.coerceAtLeast(0),
        decorTopOnScreen + statusBarHeight.coerceAtLeast(0),
        visibleDisplayFrameTop
    )
    return (statusBarBottom - viewportTopOnScreen).coerceAtLeast(0)
}

internal fun readerStatusBarHeight(context: Context): Int =
    context.resources.getIdentifier("status_bar_height", "dimen", "android")
        .takeIf { it != 0 }
        ?.let(context.resources::getDimensionPixelSize)
        ?.coerceAtLeast(0)
        ?: 0

internal fun readerHeaderReservedTopSpace(
    headerTopMargin: Int,
    headerHeight: Int,
    showHeader: Boolean
): Int = if (showHeader) {
    headerTopMargin.coerceAtLeast(0) + headerHeight.coerceAtLeast(0)
} else {
    0
}

private const val READER_PREFERENCES_SCOPE_SEPARATOR = "::"

private const val READER_PREFERENCES_V5_PREFIX = "v5|"

/** Stable owner of reader appearance settings, independent of a local server profile UUID. */
internal data class ReaderPreferenceOwner(
    val providerId: String,
    val serverUrl: String,
    val accountScope: String
)

internal val LocalReaderPreferenceOwner = ReaderPreferenceOwner(
    providerId = "local",
    serverUrl = "",
    accountScope = ""
)

internal fun readerPreferenceOwner(
    profile: ServerProfile,
    accountScope: String
): ReaderPreferenceOwner? {
    val serverUrl = normalizeServerUrl(profile.serverUrl) ?: return null
    if (accountScope.isBlank()) return null
    return ReaderPreferenceOwner(
        providerId = profile.providerId.ifBlank { PROVIDER_BOOKORBIT },
        serverUrl = serverUrl,
        accountScope = accountScope
    )
}

private fun readerPreferenceKeyPart(value: String): String = Base64.getUrlEncoder()
    .withoutPadding()
    .encodeToString(value.toByteArray(Charsets.UTF_8))

private fun decodeReaderPreferenceKeyPart(value: String): String? = runCatching {
    String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
}.getOrNull()

internal fun readerPreferencesStorageKey(
    owner: ReaderPreferenceOwner,
    libraryId: String
): String = buildString {
    append(READER_PREFERENCES_V5_PREFIX)
    append(readerPreferenceKeyPart(owner.providerId))
    append('|')
    append(readerPreferenceKeyPart(owner.serverUrl))
    append('|')
    append(readerPreferenceKeyPart(owner.accountScope))
    append('|')
    append(readerPreferenceKeyPart(libraryId))
}

internal fun defaultReaderPreferencesStorageKey(owner: ReaderPreferenceOwner): String =
    readerPreferencesStorageKey(owner, DEFAULT_READER_PROFILE_KEY)

internal fun readerPreferenceKeyParts(key: String): Pair<ReaderPreferenceOwner, String>? {
    if (!key.startsWith(READER_PREFERENCES_V5_PREFIX)) return null
    val parts = key.removePrefix(READER_PREFERENCES_V5_PREFIX).split('|')
    if (parts.size != 4) return null
    val provider = decodeReaderPreferenceKeyPart(parts[0]) ?: return null
    val serverUrl = decodeReaderPreferenceKeyPart(parts[1]) ?: return null
    val accountScope = decodeReaderPreferenceKeyPart(parts[2]) ?: return null
    val libraryId = decodeReaderPreferenceKeyPart(parts[3]) ?: return null
    if (provider.isBlank() || libraryId.isBlank()) return null
    return ReaderPreferenceOwner(provider, serverUrl, accountScope) to libraryId
}

internal fun AppPreferences.hasReaderPreferences(
    owner: ReaderPreferenceOwner,
    libraryId: String
): Boolean = libraryReaderPreferences.containsKey(readerPreferencesStorageKey(owner, libraryId)) ||
    libraryReaderPreferences.containsKey(defaultReaderPreferencesStorageKey(owner))

internal fun AppPreferences.readerPreferencesFor(
    owner: ReaderPreferenceOwner,
    libraryId: String,
    tabletLayoutEnabled: Boolean = false
): LibraryReaderPreferences = (
    libraryReaderPreferences[readerPreferencesStorageKey(owner, libraryId)]
        ?: libraryReaderPreferences[defaultReaderPreferencesStorageKey(owner)]
    )?.normalized() ?: defaultReaderStatusPreferences(tabletLayoutEnabled)

internal fun AppPreferences.withReaderPreferences(
    owner: ReaderPreferenceOwner,
    libraryId: String,
    value: LibraryReaderPreferences
): AppPreferences {
    if (libraryId.isBlank()) return this
    val key = readerPreferencesStorageKey(owner, libraryId)
    return copy(libraryReaderPreferences = libraryReaderPreferences + (key to value.normalized()))
}

internal fun AppPreferences.withReaderPreferencesForAllLibraries(
    owner: ReaderPreferenceOwner,
    libraryId: String,
    value: LibraryReaderPreferences
): AppPreferences {
    val normalized = value.normalized()
    val targetKeys = buildSet {
        libraryReaderPreferences.keys.mapNotNullTo(this) { key ->
            readerPreferenceKeyParts(key)?.takeIf { it.first == owner }?.let { key }
        }
        add(readerPreferencesStorageKey(owner, libraryId))
        add(defaultReaderPreferencesStorageKey(owner))
    }
    return copy(
        libraryReaderPreferences = libraryReaderPreferences + targetKeys.associateWith { normalized }
    )
}

/** Migrates v4 keys for profiles that still exist, based on the current server and account. */
internal fun migrateConfiguredReaderPreferences(
    values: Map<String, LibraryReaderPreferences>,
    profiles: List<ServerProfile>,
    accountScopeOf: (String) -> String?
): Map<String, LibraryReaderPreferences> {
    val migrated = values.filterKeys { it.startsWith(READER_PREFERENCES_V5_PREFIX) }.toMutableMap()
    profiles.forEach { profile ->
        val owner = accountScopeOf(profile.id)?.let { scope -> readerPreferenceOwner(profile, scope) }
            ?: return@forEach
        val prefix = "${profile.id}::"
        values.forEach { (key, value) ->
            if (!key.startsWith(prefix)) return@forEach
            val libraryId = key.removePrefix(prefix)
            if (libraryId.isBlank()) return@forEach
            migrated.putIfAbsent(
                readerPreferencesStorageKey(owner, libraryId),
                value.normalized()
            )
        }
    }
    if (profiles.size == 1) {
        val profile = profiles.single()
        val owner = accountScopeOf(profile.id)?.let { scope -> readerPreferenceOwner(profile, scope) }
        if (owner != null) {
            values.forEach { (key, value) ->
                if (key.contains("::") || key.startsWith(READER_PREFERENCES_V5_PREFIX)) return@forEach
                if (key.isBlank()) return@forEach
                migrated.putIfAbsent(
                    readerPreferencesStorageKey(owner, key),
                    value.normalized()
                )
            }
        }
    }
    return migrated
}

internal data class ReaderPreferencesStorage(
    val version: Int,
    val preferences: Map<String, LibraryReaderPreferences>
)

/** Profile-aware key for a library reader profile. */
internal fun readerPreferencesStorageKey(profileId: String, libraryId: String): String =
    if (profileId.isBlank()) libraryId else "$profileId$READER_PREFERENCES_SCOPE_SEPARATOR$libraryId"

internal fun defaultReaderPreferencesStorageKey(profileId: String): String =
    readerPreferencesStorageKey(profileId, DEFAULT_READER_PROFILE_KEY)

/** Profile of the currently selected server; blank for local books and unconfigured installs. */
internal fun activeReaderProfileId(context: Context): String =
    ServerProfileStore(context.applicationContext).active()?.id.orEmpty()

internal fun AppPreferences.hasReaderPreferences(profileId: String, libraryId: String): Boolean {
    val scoped = readerPreferencesStorageKey(profileId, libraryId)
    val fallback = defaultReaderPreferencesStorageKey(profileId)
    return libraryReaderPreferences.containsKey(scoped) ||
        libraryReaderPreferences.containsKey(fallback) ||
        (profileId.isBlank() && (
            libraryReaderPreferences.containsKey(libraryId) ||
                libraryReaderPreferences.containsKey(DEFAULT_READER_PROFILE_KEY)
            ))
}

internal fun AppPreferences.readerPreferencesFor(
    profileId: String,
    libraryId: String,
    tabletLayoutEnabled: Boolean = false
): LibraryReaderPreferences {
    val scoped = libraryReaderPreferences[readerPreferencesStorageKey(profileId, libraryId)]
    val scopedFallback = libraryReaderPreferences[defaultReaderPreferencesStorageKey(profileId)]
    // Legacy unscoped settings have no owning profile and must not leak into a profile.
    // They are migrated only when AppPreferencesStore can identify a single owner.
    val legacy = if (profileId.isBlank()) libraryReaderPreferences[libraryId] else null
    val legacyFallback = if (profileId.isBlank()) {
        libraryReaderPreferences[DEFAULT_READER_PROFILE_KEY]
    } else {
        null
    }
    return (scoped ?: scopedFallback ?: legacy ?: legacyFallback)?.normalized()
        ?: defaultReaderStatusPreferences(tabletLayoutEnabled)
}

internal fun AppPreferences.readerPreferencesFor(libraryId: String): LibraryReaderPreferences =
    readerPreferencesFor(profileId = "", libraryId = libraryId)

internal fun AppPreferences.withReaderPreferences(
    profileId: String,
    libraryId: String,
    value: LibraryReaderPreferences
): AppPreferences {
    if (libraryId.isBlank()) return this
    val key = readerPreferencesStorageKey(profileId, libraryId)
    return copy(libraryReaderPreferences = libraryReaderPreferences + (key to value.normalized()))
}

internal fun AppPreferences.withReaderPreferences(
    libraryId: String,
    value: LibraryReaderPreferences
): AppPreferences = withReaderPreferences(profileId = "", libraryId = libraryId, value = value)

/**
 * Copies [value] into every known library profile for [profileId] and into the scoped fallback,
 * so libraries that have never been opened inherit the same settings too. Other server profiles
 * and the legacy unscoped entries are never modified.
 */
internal fun AppPreferences.withReaderPreferencesForAllLibraries(
    profileId: String,
    libraryId: String,
    value: LibraryReaderPreferences
): AppPreferences {
    val normalized = value.normalized()
    val profilePrefix = if (profileId.isBlank()) null else "$profileId$READER_PREFERENCES_SCOPE_SEPARATOR"
    val targetKeys = buildSet {
        if (profilePrefix == null) {
            libraryReaderPreferences.keys
                .filterTo(this) { !it.contains(READER_PREFERENCES_SCOPE_SEPARATOR) }
        } else {
            libraryReaderPreferences.keys.filterTo(this) { it.startsWith(profilePrefix) }
        }
        add(readerPreferencesStorageKey(profileId, libraryId))
        add(defaultReaderPreferencesStorageKey(profileId))
    }
    return copy(
        libraryReaderPreferences = libraryReaderPreferences + targetKeys.associateWith { normalized }
    )
}

/**
 * Migrates legacy unscoped reader profiles to [ownerProfileId] only when the caller knows the
 * owning server profile (for example, a single configured profile on upgrade). The unscoped
 * entries are removed so a different profile can never inherit them later.
 */
internal fun AppPreferences.hasLegacyReaderPreferences(): Boolean =
    libraryReaderPreferences.keys.any { !it.contains(READER_PREFERENCES_SCOPE_SEPARATOR) }

internal enum class LegacyReaderMigrationAction { NONE, MIGRATE, BLOCK }

/**
 * Decides whether legacy unscoped reader profiles can be migrated. Migration is one-shot:
 * when ownership is ambiguous (zero or multiple profiles), the caller persists a blocked marker
 * and must not retry after a profile is later removed.
 */
internal fun legacyReaderMigrationAction(
    hasLegacyPreferences: Boolean,
    profileCount: Int,
    migrationBlocked: Boolean
): LegacyReaderMigrationAction = when {
    !hasLegacyPreferences -> LegacyReaderMigrationAction.NONE
    migrationBlocked -> LegacyReaderMigrationAction.NONE
    profileCount == 1 -> LegacyReaderMigrationAction.MIGRATE
    else -> LegacyReaderMigrationAction.BLOCK
}

internal fun AppPreferences.migrateLegacyReaderPreferences(
    ownerProfileId: String?,
    migrationBlocked: Boolean = false
): AppPreferences {
    if (migrationBlocked || ownerProfileId.isNullOrBlank()) return this
    val unscoped = libraryReaderPreferences.filterKeys {
        !it.contains(READER_PREFERENCES_SCOPE_SEPARATOR)
    }
    if (unscoped.isEmpty()) return this
    val migrated = libraryReaderPreferences
        .filterKeys { it.contains(READER_PREFERENCES_SCOPE_SEPARATOR) }
        .toMutableMap()
    unscoped.forEach { (libraryId, value) ->
        if (libraryId.isBlank()) return@forEach
        val key = readerPreferencesStorageKey(ownerProfileId, libraryId)
        migrated.putIfAbsent(key, value.normalized())
    }
    return copy(libraryReaderPreferences = migrated)
}

internal fun libraryReadingDirectionStorageValue(value: LibraryReadingDirection): String =
    value.name.lowercase()

internal fun libraryReadingDirectionFromStorage(value: String?): LibraryReadingDirection =
    if (value?.trim()?.lowercase() == "right_to_left") {
        LibraryReadingDirection.RIGHT_TO_LEFT
    } else {
        LibraryReadingDirection.LEFT_TO_RIGHT
    }

internal fun readerLayoutModeStorageValue(value: ReaderLayoutMode): String =
    value.name.lowercase()

internal fun readerLayoutModeFromStorage(
    value: String?,
    default: ReaderLayoutMode
): ReaderLayoutMode = when (value?.trim()?.lowercase()) {
    "paginated" -> ReaderLayoutMode.PAGINATED
    "continuous" -> ReaderLayoutMode.CONTINUOUS
    else -> default
}

internal fun epubReaderFontFamilyStorageValue(value: EpubReaderFontFamily): String =
    value.name.lowercase()

internal fun epubReaderFontFamilyFromStorage(value: String?): EpubReaderFontFamily =
    when (value?.trim()?.lowercase()) {
        "system_serif" -> EpubReaderFontFamily.SYSTEM_SERIF
        "system_sans_serif" -> EpubReaderFontFamily.SYSTEM_SANS_SERIF
        "system_monospace" -> EpubReaderFontFamily.SYSTEM_MONOSPACE
        "accessible_dfa" -> EpubReaderFontFamily.ACCESSIBLE_DFA
        "open_dyslexic" -> EpubReaderFontFamily.OPEN_DYSLEXIC
        "custom" -> EpubReaderFontFamily.CUSTOM
        else -> EpubReaderFontFamily.PUBLISHER_DEFAULT
    }

internal fun libraryReaderPreferencesStorageValue(
    values: Map<String, LibraryReaderPreferences>
): String = JSONObject().apply {
    put("version", READER_PREFERENCES_STORAGE_VERSION)
    put(READER_PREFERENCES_PROFILES_KEY, JSONObject().apply {
        values.toSortedMap().forEach { (libraryId, rawValue) ->
            if (libraryId.isBlank()) return@forEach
            val value = rawValue.normalized()
            put(libraryId, libraryReaderPreferenceStorageValue(value))
        }
    })
}.toString()

private fun libraryReaderPreferenceStorageValue(value: LibraryReaderPreferences): JSONObject =
    value.normalized().let { normalized ->
        JSONObject().apply {
            put("readingDirection", libraryReadingDirectionStorageValue(normalized.readingDirection))
            put("volumeButtonPageNavigation", normalized.volumeButtonPageNavigation)
            put("reverseVolumeButtonNavigation", normalized.reverseVolumeButtonNavigation)
            put("tapZoneLayout", readerTapZoneLayoutStorageValue(normalized.tapZoneLayout))
            put("tapZoneInvertMode", readerTapZoneInvertModeStorageValue(normalized.tapZoneInvertMode))
            put(
                "marginTapZoneExclusionPercent",
                normalized.marginTapZoneExclusionPercent
            )
            put("theme", epubReaderThemeStorageValue(normalized.theme))
            put("backgroundTheme", epubReaderThemeStorageValue(normalized.backgroundTheme))
            put("useCustomBackground", normalized.useCustomBackground)
            normalized.customBackgroundColor?.let {
                put("customBackgroundColor", customReaderBackgroundHex(it))
            }
            put("useCustomTextColor", normalized.useCustomTextColor)
            normalized.customTextColor?.let {
                put("customTextColor", customReaderBackgroundHex(it))
            }
            put("fontFamily", epubReaderFontFamilyStorageValue(normalized.fontFamily))
            normalized.customFont?.let { put("customFont", customFontStorageValue(it)) }
            put("fontScale", normalized.fontScale.toDouble())
            put("lineSpacing", normalized.lineSpacing.toDouble())
            put("wordSpacing", normalized.wordSpacing.toDouble())
            put("paragraphSpacing", normalized.paragraphSpacing.toDouble())
            put("textAlignment", epubTextAlignmentStorageValue(normalized.textAlignment))
            put("hyphenation", epubHyphenationStorageValue(normalized.hyphenation))
            put("preferServerProgressOnReopen", normalized.preferServerProgressOnReopen)
            put("top", normalized.padding.top.toDouble())
            put("bottom", normalized.padding.bottom.toDouble())
            put("left", normalized.padding.left.toDouble())
            put("right", normalized.padding.right.toDouble())
            put("epubLayout", readerLayoutModeStorageValue(normalized.epubLayoutMode))
            put("showHeader", normalized.showHeader)
            put("showPageProgress", normalized.showPageProgress)
            put("showTimeAndBattery", normalized.showTimeAndBattery)
            put("showChapterTitle", normalized.showChapterTitle)
            put("pageTurnAnimationEnabled", normalized.pageTurnAnimationEnabled)
            put("showHeaderFooterBorders", normalized.showHeaderFooterBorders)
            // Older builds read only "pdfLayout".
            put("pdfLayout", readerLayoutModeStorageValue(normalized.pdfLayoutMode))
            put(PDF_LAYOUT_STORAGE_KEY, readerLayoutModeStorageValue(normalized.pdfLayoutMode))
            put("pdfPageGapDp", normalized.pdfPageGapDp.toDouble())
            put("joinPdfFacingPages", normalized.joinPdfFacingPages)
            put("invertPdfColors", normalized.invertPdfColors)
            put("pdfPageFit", pdfPageFitStorageValue(normalized.pdfPageFit))
            put("comicLayout", readerLayoutModeStorageValue(normalized.comicLayoutMode))
            put("continuousAutoNavigation", normalized.continuousAutoNavigation)
            put("comicPageGapDp", normalized.comicPageGapDp.toDouble())
            put("twoPageSpread", readerSpreadModeStorageValue(normalized.twoPageSpread))
            put("comicSpreadCoverAlone", normalized.comicSpreadCoverAlone)
            put("comicSpreadShift", normalized.comicSpreadShift)
        }
    }

internal fun libraryReaderPreferencesFromStorage(
    value: String?,
    tabletLayoutEnabled: Boolean = false
): Map<String, LibraryReaderPreferences> =
    readerPreferencesStorageFromStorage(value, tabletLayoutEnabled).preferences

internal fun readerPreferencesStorageFromStorage(
    value: String?,
    tabletLayoutEnabled: Boolean = false
): ReaderPreferencesStorage {
    if (value.isNullOrBlank()) return ReaderPreferencesStorage(version = 1, preferences = emptyMap())
    return runCatching {
        val root = JSONObject(value)
        val version = root.optInt("version", 1)
        val profiles = root.optJSONObject(READER_PREFERENCES_PROFILES_KEY) ?: root
        val preferences = buildMap {
            profiles.keys().forEach { libraryId ->
                if (libraryId.isBlank()) return@forEach
                val item = profiles.optJSONObject(libraryId) ?: return@forEach
                runCatching {
                    val theme = epubReaderThemeFromStorage(item.optString("theme"))
                    val customBackgroundColor = item.optString("customBackgroundColor")
                        .takeIf { it.isNotBlank() }
                        ?.toIntOrNull(16)
                        ?.let(::normalizedCustomReaderBackground)
                    val customTextColor = item.optString("customTextColor")
                        .takeIf { it.isNotBlank() }
                        ?.toIntOrNull(16)
                        ?.let(::normalizedReaderTextColor)
                    LibraryReaderPreferences(
                        readingDirection = libraryReadingDirectionFromStorage(item.optString("readingDirection")),
                        volumeButtonPageNavigation = item.optBoolean("volumeButtonPageNavigation", false),
                        reverseVolumeButtonNavigation = item.optBoolean("reverseVolumeButtonNavigation", false),
                        tapZoneLayout = readerTapZoneLayoutFromStorage(item.optString("tapZoneLayout")),
                        tapZoneInvertMode = readerTapZoneInvertModeFromStorage(item.optString("tapZoneInvertMode")),
                        marginTapZoneExclusionPercent = item.optInt(
                            "marginTapZoneExclusionPercent",
                            DEFAULT_READER_MARGIN_TAP_ZONE_EXCLUSION_PERCENT
                        ),
                        theme = theme,
                        backgroundTheme = if (item.has("backgroundTheme")) {
                            epubReaderThemeFromStorage(item.optString("backgroundTheme"))
                        } else {
                            theme
                        },
                        customBackgroundColor = customBackgroundColor,
                        useCustomBackground = item.optBoolean(
                            "useCustomBackground",
                            customBackgroundColor != null
                        ),
                        customTextColor = customTextColor,
                        useCustomTextColor = item.optBoolean(
                            "useCustomTextColor",
                            customTextColor != null
                        ),
                        fontFamily = epubReaderFontFamilyFromStorage(item.optString("fontFamily")),
                        customFont = customFontFromStorage(item.optString("customFont")),
                        fontScale = item.optDouble("fontScale", 1.0).toFloat(),
                        lineSpacing = item.optDouble(
                            "lineSpacing",
                            DEFAULT_EPUB_LINE_SPACING.toDouble()
                        ).toFloat(),
                        wordSpacing = item.optDouble(
                            "wordSpacing",
                            DEFAULT_EPUB_WORD_SPACING.toDouble()
                        ).toFloat(),
                        paragraphSpacing = item.optDouble(
                            "paragraphSpacing",
                            DEFAULT_EPUB_PARAGRAPH_SPACING.toDouble()
                        ).toFloat(),
                        textAlignment = epubTextAlignmentFromStorage(item.optString("textAlignment")),
                        hyphenation = epubHyphenationFromStorage(item.optString("hyphenation")),
                        preferServerProgressOnReopen = item.optBoolean("preferServerProgressOnReopen", false),
                        padding = EpubPaddingPercentages(
                            top = item.optDouble("top", EPUB_DEFAULT_TOP_PADDING_PERCENT.toDouble()).toFloat(),
                            bottom = item.optDouble("bottom", EPUB_DEFAULT_PADDING_PERCENT.toDouble()).toFloat(),
                            left = item.optDouble("left", EPUB_DEFAULT_PADDING_PERCENT.toDouble()).toFloat(),
                            right = item.optDouble("right", EPUB_DEFAULT_PADDING_PERCENT.toDouble()).toFloat()
                        ),
                        epubLayoutMode = readerLayoutModeFromStorage(
                            item.optString("epubLayout"),
                            ReaderLayoutMode.PAGINATED
                        ),
                        showHeader = item.optBoolean("showHeader", false),
                        showPageProgress = item.optBoolean("showPageProgress", true),
                        showTimeAndBattery = item.optBoolean("showTimeAndBattery", tabletLayoutEnabled),
                        showChapterTitle = item.optBoolean("showChapterTitle", tabletLayoutEnabled),
                        pageTurnAnimationEnabled = item.optBoolean("pageTurnAnimationEnabled", true),
                        showHeaderFooterBorders = item.optBoolean("showHeaderFooterBorders", false),
                        pdfLayoutMode = readerLayoutModeFromStorage(
                            item.optString(PDF_LAYOUT_STORAGE_KEY),
                            ReaderLayoutMode.PAGINATED
                        ),
                        pdfPageGapDp = item.optDouble(
                            "pdfPageGapDp",
                            DEFAULT_READER_PAGE_GAP_DP.toDouble()
                        ).toFloat(),
                        joinPdfFacingPages = item.optBoolean("joinPdfFacingPages", false) &&
                            !storedBeforeContinuousPdf(item),
                        invertPdfColors = item.optBoolean("invertPdfColors", false),
                        pdfPageFit = pdfPageFitFromStorage(item.optString("pdfPageFit")),
                        comicLayoutMode = readerLayoutModeFromStorage(
                            item.optString("comicLayout"),
                            ReaderLayoutMode.PAGINATED
                        ),
                        continuousAutoNavigation = item.optBoolean("continuousAutoNavigation", true),
                        comicPageGapDp = item.optDouble(
                            "comicPageGapDp",
                            DEFAULT_READER_PAGE_GAP_DP.toDouble()
                        ).toFloat(),
                        twoPageSpread = readerSpreadModeFromStorage(item.optString("twoPageSpread")),
                        comicSpreadCoverAlone = item.optBoolean("comicSpreadCoverAlone", true),
                        comicSpreadShift = item.optBoolean("comicSpreadShift", false)
                    ).normalized()
                }.getOrNull()?.let { decoded -> put(libraryId, decoded) }
            }
        }
        ReaderPreferencesStorage(version = version, preferences = preferences)
    }.getOrDefault(ReaderPreferencesStorage(version = 1, preferences = emptyMap()))
}

internal fun EpubPaddingPercentages.normalizedReaderPadding(): EpubPaddingPercentages = copy(
    top = top.coerceIn(0f, 100f),
    bottom = bottom.coerceIn(0f, 100f),
    left = left.coerceIn(0f, 100f),
    right = right.coerceIn(0f, 100f)
)
