package com.vangeaux.lagrange

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import java.io.File
import java.util.Locale

enum class MediaKind {
    AUDIO,
    PDF,
    EPUB,
    COMIC,
    UNKNOWN
}

private val AUDIO_FORMATS = setOf(
    "aac", "aif", "aiff", "flac", "m4a", "m4b", "mp3", "mp4", "mpeg", "oga", "ogg", "opus", "wav", "webm", "x-m4b"
)

internal fun normalizedAvailableFormats(formats: Iterable<Pair<String?, MediaKind>>): List<String> {
    val labels = formats.mapNotNull { (format, mediaKind) ->
        val normalized = format
            ?.trim()
            ?.lowercase(Locale.US)
            ?.substringAfterLast('/')
            ?.substringBefore(';')
            ?.trimStart('.')
            ?.takeIf { it.isNotBlank() }
        when {
            normalized == "epub" || mediaKind == MediaKind.EPUB && normalized == "epub+zip" -> "EPUB"
            normalized == "kepub" -> "KEPUB"
            normalized == "pdf" -> "PDF"
            normalized == "cbz" -> "CBZ"
            normalized == "cbr" -> "CBR"
            normalized == "cb7" -> "CB7"
            normalized == "audio" || normalized in AUDIO_FORMATS || mediaKind == MediaKind.AUDIO -> "AUDIO"
            else -> when (mediaKind) {
                MediaKind.EPUB -> "EPUB"
                MediaKind.PDF -> "PDF"
                MediaKind.COMIC -> null
                MediaKind.AUDIO -> "AUDIO"
                MediaKind.UNKNOWN -> null
            }
        }
    }.distinct()
    val order = listOf("EPUB", "KEPUB", "PDF", "CBZ", "CBR", "CB7", "AUDIO")
    return labels.sortedBy { order.indexOf(it).takeIf { index -> index >= 0 } ?: order.size }
}

internal fun normalizedDownloadedFormat(
    format: String?,
    mediaKind: MediaKind,
    localPath: String?
): String? = normalizedAvailableFormats(
    listOf(localPath?.substringAfterLast('/')?.substringAfterLast('.') to MediaKind.UNKNOWN) +
        listOf(format to mediaKind)
).firstOrNull()

internal fun downloadedFormatLabels(book: BookSummary): List<String> =
    book.downloadedFormats.ifEmpty {
        if (book.localPath.isNullOrBlank()) {
            emptyList()
        } else {
            listOfNotNull(normalizedDownloadedFormat(book.format, book.mediaKind, book.localPath))
        }
    }

enum class BookReadStatus(val wireValue: String) {
    UNREAD("unread"),
    WANT_TO_READ("want_to_read"),
    READING("reading"),
    ON_HOLD("on_hold"),
    REREADING("rereading"),
    READ("read"),
    SKIMMED("skimmed"),
    ABANDONED("abandoned");

    companion object {
        fun fromWireValue(value: String?): BookReadStatus? {
            val normalized = value?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it.wireValue == normalized }
        }
    }
}

internal val BOOK_READ_STATUS_OPTIONS: List<BookReadStatus> = listOf(
    BookReadStatus.UNREAD,
    BookReadStatus.WANT_TO_READ,
    BookReadStatus.READING,
    BookReadStatus.REREADING,
    BookReadStatus.ON_HOLD,
    BookReadStatus.ABANDONED,
    BookReadStatus.READ,
    BookReadStatus.SKIMMED
)

internal val KOMGA_READ_STATUS_OPTIONS: List<BookReadStatus> = listOf(
    BookReadStatus.UNREAD,
    BookReadStatus.READ
)

@StringRes
internal fun BookReadStatus.displayLabelRes(): Int = when (this) {
    BookReadStatus.UNREAD -> R.string.browse_status_unread
    BookReadStatus.WANT_TO_READ -> R.string.browse_want_to_read
    BookReadStatus.READING -> R.string.browse_reading
    BookReadStatus.REREADING -> R.string.browse_status_rereading
    BookReadStatus.ON_HOLD -> R.string.browse_status_on_hold
    BookReadStatus.ABANDONED -> R.string.browse_abandoned
    BookReadStatus.READ -> R.string.browse_read
    BookReadStatus.SKIMMED -> R.string.browse_skimmed
}

internal fun BookReadStatus.displayLabel(): String = when (this) {
    BookReadStatus.UNREAD -> "Unread"
    BookReadStatus.WANT_TO_READ -> "Want to read"
    BookReadStatus.READING -> "Reading"
    BookReadStatus.REREADING -> "Rereading"
    BookReadStatus.ON_HOLD -> "On hold"
    BookReadStatus.ABANDONED -> "Abandoned"
    BookReadStatus.READ -> "Read"
    BookReadStatus.SKIMMED -> "Skimmed"
}

internal fun BookReadStatus.isCompletedStatus(): Boolean = this == BookReadStatus.READ ||
    this == BookReadStatus.SKIMMED

enum class CoverAspectRatio(val wireValue: String, val widthToHeight: Float) {
    PORTRAIT("2/3", 2f / 3f),
    SQUARE("1/1", 1f);

    companion object {
        fun fromWireValue(value: String?): CoverAspectRatio =
            if (value?.trim() == SQUARE.wireValue) SQUARE else PORTRAIT
    }
}

data class AudiobookChapter(
    val title: String,
    val startMs: Long
)

internal data class AudiobookManifestAsset(
    val assetId: String,
    val sequence: Int,
    val format: String,
    val durationMs: Long?,
    val sizeBytes: Long?,
    val etag: String?
)

internal data class AudiobookManifest(
    val revision: String,
    val assets: List<AudiobookManifestAsset>,
    val chapters: List<AudiobookChapter> = emptyList(),
    val totalDurationMs: Long = 0L
)

internal data class AudiobookPlaybackState(
    val assetId: String,
    val positionMs: Long,
    val percentage: Float?,
    val capturedAtMillis: Long? = null,
    val revision: Int,
    val manifestRevision: String
)

data class LibrarySummary(
    val id: String,
    val name: String,
    val description: String? = null,
    val coverAspectRatio: CoverAspectRatio = CoverAspectRatio.PORTRAIT
)

/** Provider-neutral audiobook coordinates: logical absolute time plus active track position. */
data class AudioProgressPosition(
    val absolutePositionMs: Long,
    val trackIndex: Int,
    val trackPositionMs: Long
)

@Immutable
data class BookSummary(
    val libraryId: String,
    val id: String,
    val fileId: String?,
    val title: String,
    val filename: String? = null,
    val author: String? = null,
    val format: String? = null,
    val mediaKind: MediaKind = MediaKind.UNKNOWN,
    val streamUrl: String? = null,
    val audioAssetId: String? = null,
    val audioManifestRevision: String? = null,
    val downloadUrl: String? = null,
    val coverUrl: String? = null,
    val audiobookCoverUrl: String? = null,
    val localPath: String? = null,
    val downloadedSourceUpdatedAtMillis: Long? = null,
    val progressLabel: String? = null,
    val progressPercent: Float? = null,
    val progressPositionMs: Long? = null,
    val audioProgressPosition: AudioProgressPosition? = null,
    val progressPageIndex: Int? = null,
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seriesIndex: Double? = null,
    val readStatus: BookReadStatus? = null,
    val isRead: Boolean = false,
    val addedAtMillis: Long? = null,
    val updatedAtMillis: Long? = null,
    val lastReadAtMillis: Long? = null,
    /** Set only by a progress fetch that matched this file; cleared before each fetch so it is never stale. */
    val serverProgressPercent: Float? = null,
    /** The page in that same fetched progress, or null when the server's entry had none. */
    val serverProgressPageIndex: Int? = null,
    val readerPageIndex: Int? = null,
    val readerPageCount: Int? = null,
    val readerLocatorJson: String? = null,
    val audioChapters: List<AudiobookChapter> = emptyList(),
    val coverAspectRatio: CoverAspectRatio = CoverAspectRatio.PORTRAIT,
    val isServerMissing: Boolean = false,
    val isLocalOnlyOverride: Boolean? = null,
    val availableFormats: List<String> = emptyList(),
    val downloadedFormats: List<String> = emptyList(),
    val offlineSizeBytes: Long? = null,
    val genres: List<String> = emptyList(),
    val currentlyReadingTieOrder: Int? = null,
    val serverLastReadAtMillis: Long? = null,
    /** File whose server activity most recently established this book-level progress owner. */
    val progressSourceFileId: String? = null,
    /** Canonical format label for the progress owner, when the provider can resolve it. */
    val progressSourceFormat: String? = null,
    /** Progress percentage from the identified physical file, when supplied by the provider. */
    val progressSourcePercent: Float? = null,
    /** Transient file-to-format index from a provider payload, used while resolving activity. */
    val availableFileFormatsById: Map<String, String> = emptyMap(),
    /** BCP-47 or provider language code used for language-aware catalog sorting. */
    val language: String? = null
) {
    val isDownloaded: Boolean get() = !localPath.isNullOrBlank()
    val isLocalOnly: Boolean get() = isLocalOnlyOverride ?: libraryId.isBlank()
    val hasDownloadUpdate: Boolean
        get() = isDownloaded && downloadedSourceUpdatedAtMillis != null && updatedAtMillis != null &&
            updatedAtMillis > downloadedSourceUpdatedAtMillis
}

/**
 * Completed multipart audiobook files remain separate download records, but Local books exposes
 * the BookOrbit book as one logical entry. Preserve input order so the repository can choose the
 * authoritative/most useful representative before applying this projection.
 */
internal fun logicalLocalBooks(books: List<BookSummary>): List<BookSummary> {
    val audioSizes = books.filter { it.mediaKind == MediaKind.AUDIO }
        .groupBy { it.id }
        .mapValues { (_, values) -> values.mapNotNull { it.offlineSizeBytes }.sum().takeIf { it > 0L } }
    val seenAudioBookIds = mutableSetOf<String>()
    return books.mapNotNull { book ->
        if (book.mediaKind != MediaKind.AUDIO || seenAudioBookIds.add(book.id)) {
            book.copy(offlineSizeBytes = audioSizes[book.id] ?: book.offlineSizeBytes)
        } else null
    }
}

internal fun localBookItemKey(book: BookSummary, seriesKey: String?): String =
    "library-book-${book.id}-${book.fileId ?: "no-file"}-${seriesKey ?: "single"}"

internal fun BookSummary.withReadingStateReset(): BookSummary = copy(
    progressLabel = null,
    progressPercent = null,
    progressPositionMs = null,
    progressPageIndex = null,
    readStatus = BookReadStatus.UNREAD,
    isRead = false,
    lastReadAtMillis = null,
    readerPageIndex = null,
    readerPageCount = null
)

data class BookProviderId(
    val provider: String,
    val id: String
)

data class BookFileOption(
    val book: BookSummary,
    val filename: String? = null,
    val sizeBytes: Long? = null,
    val role: String? = null,
    val updatedAtMillis: Long? = null,
    val durationMs: Long? = null,
    val groupingPath: String? = null,
    val audioAssetId: String? = null,
    val audioManifestRevision: String? = null,
    /** Stable playback identity when one provider file expands to several ordered tracks. */
    val playbackItemId: String? = null,
    /** Provider-native zero-based track index, when the provider exposes one. */
    val audioTrackIndex: Int? = null,
    /** Provider-reported absolute start of this track in the logical audiobook. */
    val audioCumulativeStartMs: Long? = null
) {
    val fileId: String? get() = book.fileId
    val format: String? get() = book.format
    val mediaKind: MediaKind get() = book.mediaKind
    val localPath: String? get() = book.localPath
}

data class AvailableFileGroup(
    val key: String,
    val options: List<BookFileOption>
) {
    val fileId: String? get() = options.firstOrNull()?.fileId
    val groupingPath: String? get() = options.firstOrNull()?.groupingPath
    val groupName: String
        get() = when (options.firstOrNull()?.mediaKind) {
            MediaKind.AUDIO -> groupingPath
                ?.trimEnd('/')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
            else -> options.firstOrNull()?.filename
                ?.substringAfterLast('/')
                ?.substringBeforeLast('.', missingDelimiterValue = "")
                ?.takeIf { it.isNotBlank() }
                ?: groupingPath
                    ?.trimEnd('/')
                    ?.substringAfterLast('/')
                    ?.takeIf { it.isNotBlank() }
        } ?: "Available files"
    val totalSizeBytes: Long?
        get() = options.takeIf { files -> files.all { it.sizeBytes != null } }
            ?.sumOf { it.sizeBytes ?: 0L }
}

internal enum class AvailableFileGroupDownloadState {
    NOT_DOWNLOADED,
    PARTIAL,
    COMPLETE
}

internal data class AvailableFileGroupDownloadProgress(
    val totalFileCount: Int,
    val downloadedFileCount: Int,
    val totalKnownBytes: Long?,
    val downloadedKnownBytes: Long?,
    val state: AvailableFileGroupDownloadState
)

internal fun availableFileGroupDownloadProgress(
    group: AvailableFileGroup
): AvailableFileGroupDownloadProgress {
    val totalFileCount = group.options.size
    val downloadedFiles = group.options.filter { !it.localPath.isNullOrBlank() }
    val totalKnownBytes = group.options.takeIf { options -> options.all { it.sizeBytes != null } }
        ?.sumOf { it.sizeBytes ?: 0L }
    val downloadedKnownBytes = totalKnownBytes?.let {
        downloadedFiles.sumOf { it.sizeBytes ?: 0L }
    }
    val state = when {
        downloadedFiles.isEmpty() -> AvailableFileGroupDownloadState.NOT_DOWNLOADED
        downloadedFiles.size == totalFileCount -> AvailableFileGroupDownloadState.COMPLETE
        else -> AvailableFileGroupDownloadState.PARTIAL
    }
    return AvailableFileGroupDownloadProgress(
        totalFileCount = totalFileCount,
        downloadedFileCount = downloadedFiles.size,
        totalKnownBytes = totalKnownBytes,
        downloadedKnownBytes = downloadedKnownBytes,
        state = state
    )
}

internal fun availableFileGroupIsMultipart(group: AvailableFileGroup): Boolean =
    group.options.size > 1

internal fun availableFileGroupFileIdsToCancel(
    group: AvailableFileGroup,
    downloadingFileIds: Set<String>,
    queuedFileIds: Set<String>
): List<String> = group.options.mapNotNull { option ->
    option.fileId?.takeIf { it in downloadingFileIds || it in queuedFileIds }
}

internal fun availableFileGroups(options: List<BookFileOption>): List<AvailableFileGroup> =
    options.fold(mutableListOf<AvailableFileGroup>()) { groups, option ->
        val groupingPath = option.groupingPath?.takeIf { it.isNotBlank() }
        val format = availableFileGroupFormat(option)
        val discriminator = when (option.mediaKind) {
            MediaKind.AUDIO -> "format:$format"
            MediaKind.EPUB,
            MediaKind.PDF -> "stem:${availableFileGroupStem(option)}"
            MediaKind.COMIC,
            MediaKind.UNKNOWN -> "file:${option.fileId}"
        }
        val key = if (groupingPath == null) {
            "${option.book.id}:${option.mediaKind}:$discriminator"
        } else {
            "book:${option.book.id}:path:$groupingPath:${option.mediaKind}:$discriminator"
        }
        val existing = groups.indexOfFirst { it.key == key }
        if (existing >= 0) {
            groups[existing] = groups[existing].copy(options = groups[existing].options + option)
        } else {
            groups += AvailableFileGroup(key = key, options = listOf(option))
        }
        groups
    }

internal fun availableFileGroupFormat(option: BookFileOption): String =
    option.format
            ?.substringAfterLast('/')
            ?.substringBefore(';')
            ?.trimStart('.')
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }
            ?.let { serverFormat ->
                if (serverFormat == "mp4") {
                    option.filename
                        ?.substringAfterLast('.', missingDelimiterValue = "")
                        ?.lowercase(Locale.US)
                        ?.takeIf { it == "m4a" || it == "m4b" }
                        ?: serverFormat
                } else {
                    serverFormat
                }
            }
        ?: option.filename
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotBlank() }
        ?: option.mediaKind.name.lowercase(Locale.US)

private fun availableFileGroupStem(option: BookFileOption): String =
    option.filename
        ?.substringAfterLast('/')
        ?.substringBeforeLast('.', missingDelimiterValue = "")
        ?.let(::normalizeAvailableFileGroupStem)
        ?.takeIf { it.isNotBlank() }
        ?: option.fileId.orEmpty()

private fun normalizeAvailableFileGroupStem(stem: String): String {
    val withoutDelimitedSegments = removeDelimitedSegments(stem)
    val tokens = withoutDelimitedSegments
        .replace('.', ' ')
        .replace('_', ' ')
        .replace('-', ' ')
        .split(' ')
        .filter { it.isNotBlank() }
    val suffixes = setOf("retail", "fixed", "repack", "proper", "unabridged", "abridged")
    val withoutReleaseSuffix = tokens.dropLastWhile { token ->
        val normalized = token.lowercase(Locale.US)
        normalized in suffixes ||
            (normalized.length > 1 && normalized[0] == 'v' && normalized.drop(1).all(Char::isDigit))
    }
    return withoutReleaseSuffix.joinToString(" ").lowercase(Locale.US)
}

private fun removeDelimitedSegments(value: String): String {
    val openingToClosing = mapOf('(' to ')', '[' to ']', '{' to '}')
    val result = StringBuilder(value.length)
    var index = 0
    while (index < value.length) {
        val closing = openingToClosing[value[index]]
        if (closing == null) {
            result.append(value[index])
            index += 1
            continue
        }
        var depth = 1
        var end = index + 1
        while (end < value.length && depth > 0) {
            when (value[end]) {
                value[index] -> depth += 1
                closing -> depth -= 1
            }
            end += 1
        }
        if (depth > 0) {
            result.append(value[index])
            index += 1
        } else {
            index = end
        }
    }
    return result.toString()
}

data class AvailableFileLabel(
    val title: String,
    val metadata: String
)

@StringRes
internal fun availableFileUnknownFormatRes(): Int = R.string.browse_file_unknown_format

@StringRes
internal fun availableFileUnnamedRes(): Int = R.string.browse_file_unnamed

@StringRes
internal fun availableFileUnknownNameRes(): Int = R.string.browse_unknown_file

@StringRes
internal fun availableFileRoleLabelRes(role: String?): Int =
    if (role.equals("primary", ignoreCase = true)) {
        R.string.browse_file_role_primary
    } else {
        R.string.browse_file_role_alternate
    }

@StringRes
internal fun availableFileSizeUnavailableRes(): Int = R.string.browse_file_size_unavailable

@StringRes
internal fun availableFileDuplicateSuffixRes(): Int = R.string.browse_file_duplicate_suffix

@StringRes
internal fun availableFileCountOneRes(): Int = R.string.browse_file_count_one

@StringRes
internal fun availableFileCountManyRes(): Int = R.string.browse_file_count_many

internal fun availableFileDisplayLabels(options: List<BookFileOption>): Map<String, AvailableFileLabel> {
    val baseLabels = options.associateWith { option ->
        val format = option.format
            ?.substringAfterLast('/')
            ?.uppercase(Locale.US)
            ?: "Unknown"
        val filename = option.filename?.takeIf { it.isNotBlank() } ?: "Unnamed file"
        val title = "$format · $filename"
        val role = if (option.role.equals("primary", ignoreCase = true)) "Primary" else "Alternate"
        val size = option.sizeBytes?.let(::formatByteSize) ?: "Size unavailable"
        AvailableFileLabel(title = title, metadata = "$role · $size")
    }
    val duplicateKeys = baseLabels.values.groupingBy { it }.eachCount()
    return options.mapNotNull { option ->
        val fileId = option.fileId ?: return@mapNotNull null
        val label = baseLabels.getValue(option)
        val title = if (duplicateKeys[label] == 1) {
            label.title
        } else {
            "${label.title} · file ${fileId.takeLast(6)}"
        }
        fileId to label.copy(title = title)
    }.toMap()
}

internal fun availableFileGroupDisplayLabel(group: AvailableFileGroup): AvailableFileLabel {
    val option = group.options.firstOrNull()
    val format = option?.format
        ?.substringAfterLast('/')
        ?.uppercase(Locale.US)
        ?: option?.filename
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
            ?.uppercase(Locale.US)
        ?: "Unknown"
    val count = group.options.size
    val countLabel = if (count == 1) "1 file" else "$count files"
    val sizeLabel = group.totalSizeBytes?.let(::formatByteSize) ?: "Size unavailable"
    return AvailableFileLabel(
        title = "$format · ${group.groupName}",
        metadata = "$countLabel · $sizeLabel"
    )
}

data class BookDetailInfo(
    val book: BookSummary,
    val libraryName: String? = null,
    val subtitle: String? = null,
    val synopsis: String? = null,
    val publisher: String? = null,
    val publishedDate: String? = null,
    val language: String? = null,
    val pageCount: Int? = null,
    val isbn10: String? = null,
    val isbn13: String? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val userRating: Double? = null,
    val userRatingSupportsHalfStars: Boolean = false,
    val cawpile: CawpileRating? = null,
    val cawpileRatingAvailable: Boolean = false,
    val cawpileSupportsHalfStarConversion: Boolean = false,
    val narrators: List<String> = emptyList(),
    val fileCount: Int = 0,
    val availableFiles: List<BookFileOption> = emptyList(),
    val totalSizeBytes: Long? = null,
    val durationSeconds: Long? = null,
    val audioChapters: List<AudiobookChapter> = emptyList(),
    val providerIds: List<BookProviderId> = emptyList()
)

data class SeriesDetailInfo(
    val id: String,
    val name: String,
    val bookCount: Int,
    val readCount: Int,
    val authors: List<String> = emptyList(),
    val possibleGaps: List<Double> = emptyList(),
    val books: List<BookSummary> = emptyList(),
    val firstBook: BookDetailInfo? = null,
    val responseTotal: Int? = null,
    val metadataBookCount: Int? = null
)

data class SeriesBooksPage(
    val books: List<BookSummary>,
    val total: Int? = null,
    val page: Int? = null,
    val size: Int? = null,
    val seriesInfo: SeriesDetailInfo
)

data class SeriesSummary(
    val id: String,
    val name: String,
    val authors: List<String> = emptyList(),
    val bookCount: Int = 0,
    val readCount: Int = 0,
    val coverUrl: String? = null,
    val lastAddedAtMillis: Long? = null,
    val availableFormats: List<String> = emptyList(),
    val downloadedFormats: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val coverBookId: String? = null,
    val coverAspectRatio: CoverAspectRatio = CoverAspectRatio.PORTRAIT,
    val libraryId: String? = null
)

data class AuthorSummary(
    val id: String,
    val name: String,
    val bookCount: Int = 0,
    val photoUrl: String? = null
)

data class SeriesCatalogPage(
    val items: List<SeriesSummary> = emptyList(),
    val total: Int? = null,
    val page: Int? = null,
    val size: Int? = null,
    val jumpIndex: List<SeriesSummary>? = null
)

data class SmartScope(
    val id: Long,
    val name: String,
    val bookCount: Int? = null,
    val description: String? = null
)

enum class BookCollectionKind {
    COLLECTION,
    SMART_SCOPE
}

data class BookCollection(
    val id: String,
    val name: String,
    val bookCount: Int? = null,
    val description: String? = null,
    val kind: BookCollectionKind = BookCollectionKind.COLLECTION
) {
    val key: String get() = "${kind.name}:$id"
}

data class AuthorCatalogPage(
    val items: List<AuthorSummary> = emptyList(),
    val total: Int? = null,
    val page: Int? = null,
    val size: Int? = null
)

data class AuthorBooksPage(
    val author: AuthorSummary,
    val items: List<BookSummary> = emptyList(),
    val total: Int? = null,
    val page: Int? = null,
    val size: Int? = null
)

data class BookAnnotation(
    val id: String,
    val bookId: String,
    val cfi: String? = null,
    val jumpFileId: String? = null,
    val pageno: Int? = null,
    val text: String? = null,
    val color: String? = null,
    val style: String? = null,
    val note: String? = null,
    val chapterTitle: String? = null,
    val origin: String? = null,
    val positionStatus: String? = null,
    val chapterIndex: Int? = null,
    val createdAt: String? = null,
    val bookTitle: String? = null,
    val author: String? = null,
    val deletedAt: String? = null,
    val jumpFileFormat: String? = null
)

data class EpubBookmark(
    val id: String,
    val bookId: String,
    val cfi: String?,
    val title: String,
    val note: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val location: EpubBookmarkLocation? = null
)

data class EpubBookmarkLocation(
    val readingOrderIndex: Int,
    val cssSelector: String?
)

data class EpubBookmarkResource(
    val href: String,
    val mediaType: String?
)

data class EpubBookmarkPosition(
    val cfi: String,
    val href: String,
    val cssSelector: String?,
    val readingOrder: List<EpubBookmarkResource>
)

data class AnnotationsFilter(
    val search: String? = null,
    val bookId: String? = null,
    val chapter: String? = null,
    val colors: List<String> = emptyList(),
    val styles: List<String> = emptyList(),
    val origins: List<String> = emptyList(),
    val dateFrom: String? = null,
    val dateTo: String? = null,
    val hasNote: Boolean? = null,
    val status: String = "active",
    val sortBy: String = "createdAt",
    val sortDir: String = "desc"
)

data class BookAnnotationsPage(
    val items: List<BookAnnotation> = emptyList(),
    val total: Int? = null,
    val page: Int? = null,
    val pageSize: Int? = null
)

internal fun BookAnnotation.toBookSummary(context: Context? = null): BookSummary {
    val format = jumpFileFormat?.takeIf { it.isNotBlank() }
    return BookSummary(
        libraryId = "",
        id = bookId,
        fileId = jumpFileId,
        title = bookTitle
            ?: context?.getString(R.string.polish_unknown_book)
            ?: "Unknown book",
        author = author,
        format = format,
        mediaKind = BookOrbitPayloadParser.inferMediaKind(format, bookTitle),
        progressPageIndex = pageno?.coerceAtLeast(0)
    )
}

enum class AchievementCatalogueStatus {
    AVAILABLE,
    UNSUPPORTED,
    ERROR
}

data class AchievementItem(
    val key: String,
    val category: String,
    val categoryLabel: String,
    val name: String,
    val description: String,
    val iconName: String,
    val rarity: String,
    val threshold: Int? = null,
    val hidden: Boolean = false,
    val earned: Boolean = false,
    val awardedAt: String? = null,
    val currentProgress: Int? = null,
    val sortOrder: Int = 0
)

data class AchievementCatalogue(
    val items: List<AchievementItem> = emptyList(),
    val totalEarned: Int = 0,
    val totalAvailable: Int = 0,
    val status: AchievementCatalogueStatus = AchievementCatalogueStatus.AVAILABLE
)

enum class UserStatisticsStatus {
    AVAILABLE,
    UNSUPPORTED,
    ERROR
}

data class UserStatisticsSummary(
    val trackedBooks: Int = 0,
    val startedBooks: Int = 0,
    val inProgressBooks: Int = 0,
    val completedBooks: Int = 0,
    val meanProgressPercent: Double = 0.0
)

data class UserDailyReadingStat(
    val day: String,
    val readingSeconds: Long = 0L,
    val progressDelta: Double? = null,
    val eventsCount: Int = 0,
    val listeningSeconds: Long? = null,
    val sessionsCount: Int? = null
)

data class UserReadingYearStats(
    val totalSeconds: Long = 0L,
    val previousTotalSeconds: Long = 0L,
    val finishedCount: Int = 0,
    val goalBooks: Int? = null,
    val goalReachedOn: String? = null,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val daysRead: Int = 0
)

data class UserStatistics(
    val summary: UserStatisticsSummary? = null,
    val dailyReading: List<UserDailyReadingStat> = emptyList(),
    val readingYear: UserReadingYearStats? = null,
    val status: UserStatisticsStatus = UserStatisticsStatus.AVAILABLE
)

enum class ReadingDayDetailStatus { AVAILABLE, UNSUPPORTED, ERROR }

data class UserReadingSessionDetail(
    val id: Long,
    val bookId: Long,
    val bookTitle: String?,
    val hasCover: Boolean,
    val coverVersion: Int?,
    val format: String?,
    val medium: String,
    val device: String,
    val startedAt: String,
    val endedAt: String,
    val secondsOnDay: Long,
    val progressDelta: Double?
)

data class UserReadingDayDetail(
    val day: String,
    val timezone: String?,
    val readingSeconds: Long,
    val listeningSeconds: Long,
    val sessions: List<UserReadingSessionDetail>,
    val status: ReadingDayDetailStatus = ReadingDayDetailStatus.AVAILABLE
)

data class LibraryJumpBucket(
    val key: String,
    val label: String,
    val index: Int
)

data class CatalogNavigationEntry(
    val id: String,
    val title: String,
    /** Opaque, server-provided feed target. The provider module validates and resolves it. */
    val targetId: String
)

data class CatalogNavigationTarget(val targetId: String, val title: String)

data class LibraryBooksPage(
    val items: List<BookSummary> = emptyList(),
    val total: Int? = null,
    val seriesTotal: Int? = null,
    val page: Int? = null,
    val size: Int? = null,
    val isComplete: Boolean = false,
    val refreshedAtMillis: Long? = null,
    val jumpBuckets: List<LibraryJumpBucket> = emptyList(),
    val title: String? = null,
    val navigationEntries: List<CatalogNavigationEntry> = emptyList()
)

data class BrowserState(
    val serverUrl: String,
    val profileId: String? = null,
    val libraries: List<LibrarySummary>,
    val selectedLibraryId: String?,
    val books: List<BookSummary>,
    val homeBooks: List<BookSummary> = books,
    val homeShelves: HomeShelfData = HomeShelfData(),
    val homeShelfPreferences: HomeShelfPreferences = HomeShelfPreferences(),
    val booksTotal: Int? = null,
    val booksSeriesTotal: Int? = null,
    val booksPage: Int = 0,
    val booksPageSize: Int? = null,
    val isCatalogComplete: Boolean = false,
    val hasLoadedCatalogPage: Boolean = true,
    val isCatalogSyncing: Boolean = false,
    val catalogRefreshedAtMillis: Long? = null,
    val libraryJumpBuckets: List<LibraryJumpBucket> = emptyList(),
    val activeCatalogTargetId: String? = null,
    val catalogRootTargetId: String? = null,
    val catalogNavigationStack: List<CatalogNavigationTarget> = emptyList(),
    val catalogNavigationEntries: List<CatalogNavigationEntry> = emptyList(),
    val catalogNavigationEntriesByTargetId: Map<String, List<CatalogNavigationEntry>> = emptyMap(),
    val catalogFeedTitle: String? = null,
    val isRefreshing: Boolean = false,
    val isLoadingLibraries: Boolean = false,
    val isLoadingBooks: Boolean = false,
    val downloadingFileIds: Set<String> = emptySet(),
    val queuedDownloadFileIds: Set<String> = emptySet(),
    val downloadProgressByFileId: Map<String, Float> = emptyMap(),
    val failedDownloadFileIds: Set<String> = emptySet(),
    val permissionDeniedDownloadFileIds: Set<String> = emptySet(),
    val downloadBooksByFileId: Map<String, BookSummary> = emptyMap(),
    val downloadMetadataByFileId: Map<String, DownloadRecord> = emptyMap(),
    val localFilePathOverrides: Map<String, String?> = emptyMap(),
    val localBooksRevision: Int = 0,
    /**
     * The [localBooksRevision] at which the app last removed each file's local copy. A file
     * downloaded again in the app drops out. A local-books list loaded at an older revision can
     * leave out the books removed since, and the revision only goes up, so a removal from
     * before a list was loaded, or by an earlier account, never hides a book on it.
     */
    val localCopyRemovedAtRevision: Map<String, Int> = emptyMap(),
    /**
     * Changes whenever the signed-in account or the active profile may have changed (sign-out,
     * profile or server switch). Screens key per-account caches on it, because a profile can be
     * signed in to a different account with the same server URL and profile ID.
     */
    val sessionGeneration: Int = 0,
    val debugPendingProgressCount: Int = 0,
    val isOfflineSnapshot: Boolean = false,
    /** Persistent top banner shown by server loss-friendly mode; null outside that mode. */
    val offlineSessionNotice: OfflineSessionNotice? = null,
    val message: String? = null
)

/** Why a synced account is being shown from its offline library in server loss-friendly mode. */
enum class OfflineSessionNotice {
    /** The server rejected or lost the session; the user must sign in again to sync. */
    SIGNED_OUT,

    /** The server could not be reached; the saved session may still be valid. */
    SERVER_UNREACHABLE
}

/** Provider-owned Home shelf choices that can be safely reflected by the native client. */
enum class HomeShelfPreferenceSource {
    SERVER_SYNCHRONIZED,
    LOCAL_FALLBACK,
    UNAVAILABLE
}

data class HomeShelfPreferences(
    val onDeckEnabled: Boolean = false,
    val source: HomeShelfPreferenceSource = HomeShelfPreferenceSource.UNAVAILABLE
) {
    fun effectiveOnDeckEnabled(
        localFallbackEnabled: Boolean,
        hasProviderOwnedShelves: Boolean = false
    ): Boolean = when (source) {
        HomeShelfPreferenceSource.SERVER_SYNCHRONIZED -> onDeckEnabled
        HomeShelfPreferenceSource.LOCAL_FALLBACK -> localFallbackEnabled
        HomeShelfPreferenceSource.UNAVAILABLE -> hasProviderOwnedShelves || onDeckEnabled
    }
}

data class HomeShelfData(
    val booksBySection: Map<HomeSection, List<BookSummary>> = emptyMap(),
    val seriesBySection: Map<HomeSection, List<BookSummary>> = emptyMap(),
    val hiddenSections: Set<HomeSection> = emptySet(),
    val isServerProvided: Boolean = false,
    val isAggregatedAcrossLibraries: Boolean = false,
    val deferInitialCatalogLoad: Boolean = false
) {
    fun providesBooks(section: HomeSection): Boolean =
        isServerProvided || booksBySection.containsKey(section)
}

enum class ReaderLaunchMode {
    NORMAL,
    PREVIEW
}

data class ContinuousComicReaderSource(
    val book: BookSummary,
    val localFile: File?,
    val pagesUrl: String?,
    val pageCount: Int?,
    val initialPage: Int
)

data class ReaderState(
    val book: BookSummary,
    val localFile: File? = null,
    val remotePublicationUrl: String? = null,
    val streamUrl: String? = null,
    val comicPagesUrl: String? = null,
    val comicPageCount: Int? = null,
    val lastKnownPosition: Long = 0L,
    val pageIndex: Int = 0,
    /**
     * Whether the PDF or comic reader opens at [pageIndex] instead of the locator it saved on this
     * device: set only on an open that read the server's page, when that page isn't this device's
     * own latest one or this device has no progress of its own for the book.
     */
    val followInitialPage: Boolean = false,
    val readerPageIndex: Int = 0,
    val progressPercent: Float? = null,
    /** What this device itself last reported to the server (queued or synced), to recognize its own writes. */
    val lastReportedProgressPercent: Float? = null,
    val serverProgressAuthoritative: Boolean = false,
    val initialLocatorJson: String? = null,
    val launchMode: ReaderLaunchMode = ReaderLaunchMode.NORMAL,
    val audioFiles: List<BookFileOption> = emptyList(),
    val audioTotalDurationMs: Long? = null,
    val initialCfi: String? = null,
    val annotationText: String? = null,
    val annotationChapterIndex: Int? = null,
    val annotationId: String? = null,
    val annotationColor: String? = null,
    val annotationStyle: String? = null,
    val continuousComicSources: List<ContinuousComicReaderSource> = emptyList(),
    val epubSeriesBooks: List<BookSummary> = emptyList(),
    val openAtPublicationEnd: Boolean = false
)

data class ReaderOpenPosition(
    val cfi: String? = null,
    val pageIndex: Int? = null,
    val text: String? = null,
    val chapterIndex: Int? = null,
    val annotationId: String? = null,
    val color: String? = null,
    val style: String? = null
)

data class ProgressUpdate(
    val id: String,
    val serverUrl: String,
    val bookId: String,
    val fileId: String?,
    val mediaKind: MediaKind,
    val positionMs: Long,
    val pageIndex: Int,
    val progressPercent: Float?,
    val updatedAtMillis: Long,
    val audioAssetId: String? = null,
    val audioManifestRevision: String? = null
)

enum class ServerReadingHistoryStatus {
    AVAILABLE,
    UNSUPPORTED,
    ERROR
}

data class BookReadingSession(
    val id: String,
    val startedAt: String? = null,
    val endedAt: String? = null,
    val durationSeconds: Long? = null,
    val progressDelta: Double? = null,
    val endProgress: Double? = null,
    val format: String? = null,
    val source: String? = null
)

data class BookReadingSessionStats(
    val totalSessions: Int? = null,
    val totalDurationSeconds: Long? = null,
    val totalProgressDelta: Double? = null
)

data class BookReadingSessionsResult(
    val items: List<BookReadingSession> = emptyList(),
    val total: Int? = null,
    val page: Int? = null,
    val pageSize: Int? = null,
    val stats: BookReadingSessionStats? = null,
    val status: ServerReadingHistoryStatus = ServerReadingHistoryStatus.AVAILABLE
)

enum class ReadingAttemptOutcome {
    COMPLETED,
    SKIMMED,
    ABANDONED
}

data class ReadingAttempt(
    val id: String,
    val bookId: String? = null,
    val startedOn: String? = null,
    val endedOn: String? = null,
    val outcome: ReadingAttemptOutcome? = null,
    val origin: String? = null,
    val externalProvider: String? = null,
    val externalId: String? = null,
    val totalSessions: Int? = null,
    val totalSeconds: Long? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class ReadingAttemptsResult(
    val items: List<ReadingAttempt> = emptyList(),
    val total: Int? = null,
    val page: Int? = null,
    val pageSize: Int? = null,
    val status: ServerReadingHistoryStatus = ServerReadingHistoryStatus.AVAILABLE
)

enum class DownloadOrigin {
    MANUAL,
    AUTOMATIC
}

data class DownloadedBookFile(
    val locator: String,
    val directlyReadableFile: File? = null
)

data class DownloadRecord(
    val serverUrl: String,
    val profileId: String = "",
    val storageScopeId: String = "",
    val fileId: String,
    val bookId: String,
    val libraryId: String = "",
    val title: String,
    val filename: String? = null,
    val localPath: String,
    val storageTreeUri: String? = null,
    val storageRootUri: String? = null,
    val mediaKind: MediaKind,
    val mimeType: String? = null,
    val sourceUpdatedAtMillis: Long? = null,
    val downloadedAtMillis: Long = System.currentTimeMillis(),
    val lastAccessedAtMillis: Long? = null,
    val lastKnownCompleted: Boolean? = null,
    val sizeBytes: Long? = null,
    val origin: DownloadOrigin = DownloadOrigin.MANUAL,
    val status: DownloadRecordStatus = DownloadRecordStatus.COMPLETE,
    val hasExistingLocalCopy: Boolean = false
)

enum class DownloadRecordStatus {
    COMPLETE,
    INTERRUPTED
}

enum class DownloadAttemptState {
    QUEUED,
    STAGING,
    VERIFIED,
    COMMITTING
}

data class DownloadAttempt(
    val serverUrl: String,
    val requestId: String = "",
    val profileId: String = "",
    val storageScopeId: String = "",
    val fileId: String,
    val bookId: String,
    val libraryId: String = "",
    val title: String,
    val filename: String? = null,
    val targetPath: String,
    val storageTreeUri: String? = null,
    val storageRootUri: String? = null,
    val existingLocalPath: String? = null,
    val mediaKind: MediaKind,
    val mimeType: String? = null,
    val sourceUpdatedAtMillis: Long? = null,
    val expectedSizeBytes: Long? = null,
    val origin: DownloadOrigin = DownloadOrigin.MANUAL,
    val policyGeneration: Long? = null,
    val requiresQueueOwnership: Boolean = true,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val state: DownloadAttemptState = DownloadAttemptState.QUEUED,
    val stagedPath: String? = null,
    val verifiedSizeBytes: Long? = null,
    val verifiedSha256: String? = null
)

data class DownloadQueueEntry(
    val serverUrl: String,
    val requestId: String = "",
    val profileId: String = "",
    val storageScopeId: String = "",
    val fileId: String,
    val bookId: String,
    val libraryId: String,
    val title: String,
    val filename: String? = null,
    val mediaKind: MediaKind,
    val mimeType: String? = null,
    val sourceUpdatedAtMillis: Long? = null,
    val expectedSizeBytes: Long? = null,
    val origin: DownloadOrigin = DownloadOrigin.MANUAL,
    val requiresUnmeteredNetwork: Boolean = false,
    val requiresCharging: Boolean = false,
    val policyGeneration: Long? = null,
    val cellularConsentGranted: Boolean,
    val sequence: Long
)
