package com.vangeaux.lagrange

import com.google.common.util.concurrent.SettableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.Futures
import com.google.common.collect.ImmutableList
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionError
import androidx.media3.session.SessionCommand
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.LibraryResult
import androidx.media3.session.CommandButton
import androidx.media3.common.Player
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Timeline
import androidx.media3.common.C
import android.provider.MediaStore
import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.vangeaux.lagrange.provider.*
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Android Auto surfaces are built by pure node builders and a MediaLibraryService. The service
 * attaches its localized context here; JVM callers keep the English fallbacks.
 */
internal object AndroidAutoStrings {
    @Volatile
    private var context: Context? = null

    fun attach(context: Context) {
        this.context = AppLocale.wrap(context.applicationContext)
    }

    fun get(@StringRes id: Int, fallback: String, vararg args: Any): String =
        context?.getString(id, *args) ?: fallback

    fun quantity(@PluralsRes id: Int, count: Int, fallback: String, vararg args: Any): String =
        context?.resources?.getQuantityString(id, count, *args) ?: fallback
}

internal const val ANDROID_AUTO_ROOT_ID = "auto:root"
internal const val ANDROID_AUTO_TAB_CONTINUE_ID = "auto:tab:continue"
internal const val ANDROID_AUTO_TAB_DOWNLOADED_ID = "auto:tab:downloaded"
internal const val ANDROID_AUTO_TAB_RECENT_ID = "auto:tab:recent"
internal const val ANDROID_AUTO_TAB_LIBRARIES_ID = "auto:tab:libraries"
internal const val ANDROID_AUTO_ACTIVE_CHAPTERS_ID = "auto:active_chapters"
internal const val ANDROID_AUTO_SERIES_ROOT_ID = "auto:series_root"
internal const val ANDROID_AUTO_AUTHORS_ROOT_ID = "auto:authors_root"

internal const val AUDIO_PREVIOUS_CHAPTER_SESSION_ACTION =
    "com.vangeaux.lagrange.AUDIO_PREVIOUS_CHAPTER"
internal const val AUDIO_NEXT_CHAPTER_SESSION_ACTION =
    "com.vangeaux.lagrange.AUDIO_NEXT_CHAPTER"
internal const val CHAPTER_RESTART_THRESHOLD_MS = 3_000L
internal const val ANDROID_AUTO_SEEK_BACK_INCREMENT_MS = 30_000L

internal enum class AndroidAutoCompletionStatus {
    NOT_PLAYED,
    PARTIALLY_PLAYED,
    FULLY_PLAYED
}

internal data class AndroidAutoCompletionState(
    val status: AndroidAutoCompletionStatus,
    val completionFraction: Double = 0.0
)

internal enum class AndroidAutoContentStyle {
    DEFAULT,
    LIST,
    GRID,
    CATEGORY_LIST
}

internal data class AndroidAutoNodeSpec(
    val mediaId: String,
    val title: String,
    val subtitle: String? = null,
    val artist: String? = null,
    val albumTitle: String? = null,
    val groupTitle: String? = null,
    val isBrowsable: Boolean,
    val isPlayable: Boolean,
    val mediaType: Int = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK,
    val completionState: AndroidAutoCompletionState = AndroidAutoCompletionState(
        AndroidAutoCompletionStatus.NOT_PLAYED
    ),
    val isDownloaded: Boolean = false,
    val bookId: String? = null,
    val libraryId: String? = null,
    val durationMs: Long? = null,
    @DrawableRes val iconResId: Int? = null,
    val browsableContentStyle: AndroidAutoContentStyle = AndroidAutoContentStyle.DEFAULT,
    val playableContentStyle: AndroidAutoContentStyle = AndroidAutoContentStyle.DEFAULT
)

internal sealed interface AndroidAutoMediaId {
    fun encode(): String

    data object Root : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_ROOT_ID
    }

    data object TabContinue : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_TAB_CONTINUE_ID
    }

    data object TabDownloaded : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_TAB_DOWNLOADED_ID
    }

    data object TabRecent : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_TAB_RECENT_ID
    }

    data object TabLibraries : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_TAB_LIBRARIES_ID
    }

    data object ActiveChapters : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_ACTIVE_CHAPTERS_ID
    }

    data object SeriesRoot : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_SERIES_ROOT_ID
    }

    data object AuthorsRoot : AndroidAutoMediaId {
        override fun encode(): String = ANDROID_AUTO_AUTHORS_ROOT_ID
    }

    data class Author(val authorName: String) : AndroidAutoMediaId {
        override fun encode(): String = "auto:author:${urlEncode(authorName)}"
    }

    data class Library(val libraryId: String) : AndroidAutoMediaId {
        override fun encode(): String = "auto:library:${urlEncode(libraryId)}"
    }

    data class Series(val seriesId: String) : AndroidAutoMediaId {
        override fun encode(): String = "auto:series:${urlEncode(seriesId)}"
    }

    data class BookChapters(
        val bookId: String,
        val fileId: String? = null
    ) : AndroidAutoMediaId {
        override fun encode(): String =
            "auto:book_chapters:${urlEncode(bookId)}:${urlEncode(fileId.orEmpty())}"
    }

    data class Book(
        val bookId: String,
        val fileId: String? = null
    ) : AndroidAutoMediaId {
        override fun encode(): String =
            "auto:book:${urlEncode(bookId)}:${urlEncode(fileId.orEmpty())}"
    }

    data class Chapter(
        val bookId: String,
        val fileId: String? = null,
        val chapterIndex: Int,
        val startMs: Long
    ) : AndroidAutoMediaId {
        override fun encode(): String =
            "auto:chapter:${urlEncode(bookId)}:${urlEncode(fileId.orEmpty())}:" +
                "${chapterIndex.coerceAtLeast(0)}:${startMs.coerceAtLeast(0L)}"
    }

    companion object {
        fun parse(rawMediaId: String?): AndroidAutoMediaId? {
            val cleaned = rawMediaId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return when (cleaned) {
                ANDROID_AUTO_ROOT_ID -> Root
                ANDROID_AUTO_TAB_CONTINUE_ID -> TabContinue
                ANDROID_AUTO_TAB_DOWNLOADED_ID -> TabDownloaded
                ANDROID_AUTO_TAB_RECENT_ID -> TabRecent
                ANDROID_AUTO_TAB_LIBRARIES_ID -> TabLibraries
                ANDROID_AUTO_ACTIVE_CHAPTERS_ID -> ActiveChapters
                ANDROID_AUTO_SERIES_ROOT_ID -> SeriesRoot
                ANDROID_AUTO_AUTHORS_ROOT_ID -> AuthorsRoot
                else -> {
                    val parts = cleaned.split(':')
                    if (parts.size < 3 || parts[0] != "auto") return null
                    when (parts[1]) {
                        "library" -> {
                            val libraryId = urlDecode(parts.subList(2, parts.size).joinToString(":"))
                                .takeIf { it.isNotBlank() } ?: return null
                            Library(libraryId)
                        }
                        "series" -> {
                            val seriesId = urlDecode(parts.subList(2, parts.size).joinToString(":"))
                                .takeIf { it.isNotBlank() } ?: return null
                            Series(seriesId)
                        }
                        "author" -> {
                            val authorName = urlDecode(parts.subList(2, parts.size).joinToString(":"))
                                .takeIf { it.isNotBlank() } ?: return null
                            Author(authorName)
                        }
                        "book_chapters" -> {
                            val bookId = urlDecode(parts.getOrNull(2).orEmpty())
                                .takeIf { it.isNotBlank() } ?: return null
                            val fileId = parts.getOrNull(3)?.let(::urlDecode)?.takeIf { it.isNotBlank() }
                            BookChapters(bookId = bookId, fileId = fileId)
                        }
                        "book" -> {
                            val bookId = urlDecode(parts.getOrNull(2).orEmpty())
                                .takeIf { it.isNotBlank() } ?: return null
                            val fileId = parts.getOrNull(3)?.let(::urlDecode)?.takeIf { it.isNotBlank() }
                            Book(bookId = bookId, fileId = fileId)
                        }
                        "chapter" -> {
                            if (parts.size < 6) return null
                            val bookId = urlDecode(parts[2]).takeIf { it.isNotBlank() } ?: return null
                            val fileId = urlDecode(parts[3]).takeIf { it.isNotBlank() }
                            val chapterIndex = parts[4].toIntOrNull()?.coerceAtLeast(0) ?: return null
                            val startMs = parts[5].toLongOrNull()?.coerceAtLeast(0L) ?: return null
                            Chapter(
                                bookId = bookId,
                                fileId = fileId,
                                chapterIndex = chapterIndex,
                                startMs = startMs
                            )
                        }
                        else -> null
                    }
                }
            }
        }
    }
}

private fun urlEncode(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.name())

private fun urlDecode(value: String): String =
    runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

internal fun isAudiobookCandidate(book: BookSummary): Boolean {
    if (book.isServerMissing && !book.isDownloaded) return false
    if (book.mediaKind == MediaKind.AUDIO) return true
    if (book.availableFormats.any { it.equals("AUDIO", ignoreCase = true) }) return true
    if (book.downloadedFormats.any { it.equals("AUDIO", ignoreCase = true) }) return true
    return false
}

internal fun resolveAndroidAutoCompletionState(book: BookSummary): AndroidAutoCompletionState {
    if (book.isRead || book.readStatus?.isCompletedStatus() == true) {
        return AndroidAutoCompletionState(
            status = AndroidAutoCompletionStatus.FULLY_PLAYED,
            completionFraction = 1.0
        )
    }
    val percent = book.progressPercent?.takeIf { it.isFinite() && it > 0f }
    if (percent != null && percent >= 99.5f) {
        return AndroidAutoCompletionState(
            status = AndroidAutoCompletionStatus.FULLY_PLAYED,
            completionFraction = 1.0
        )
    }
    val hasPartialProgress = (percent != null && percent > 0f) ||
        (book.progressPositionMs != null && book.progressPositionMs > 0L) ||
        book.readStatus == BookReadStatus.READING ||
        book.readStatus == BookReadStatus.REREADING
    if (hasPartialProgress) {
        val fraction = ((percent ?: 1f).toDouble() / 100.0).coerceIn(0.01, 0.99)
        return AndroidAutoCompletionState(
            status = AndroidAutoCompletionStatus.PARTIALLY_PLAYED,
            completionFraction = fraction
        )
    }
    return AndroidAutoCompletionState(
        status = AndroidAutoCompletionStatus.NOT_PLAYED,
        completionFraction = 0.0
    )
}

internal fun formatAndroidAutoBookSubtitle(book: BookSummary): String {
    val parts = mutableListOf<String>()
    book.author?.takeIf { it.isNotBlank() }?.let(parts::add)
    val seriesLabel = book.seriesName?.takeIf { it.isNotBlank() }?.let { name ->
        val indexText = book.seriesIndex?.let { index ->
            if (index % 1.0 == 0.0) "#${index.toInt()}" else "#$index"
        }
        if (indexText != null) "$name $indexText" else name
    }
    seriesLabel?.let(parts::add)
    val progressPercent = book.progressPercent?.takeIf { it > 0f && !book.isRead }
    if (progressPercent != null) {
        val percent = progressPercent.toInt().coerceIn(1, 99)
        parts += AndroidAutoStrings.get(
            R.string.auto_subtitle_progress_listened,
            "$percent% listened",
            percent
        )
    } else if (book.isDownloaded || "AUDIO" in book.downloadedFormats) {
        parts += AndroidAutoStrings.get(R.string.auto_subtitle_downloaded, "Downloaded")
    }
    return parts.joinToString(" · ").ifBlank {
        AndroidAutoStrings.get(R.string.auto_subtitle_audiobook, "Audiobook")
    }
}

internal fun bookToAndroidAutoNodeSpec(
    book: BookSummary,
    groupTitle: String? = null
): AndroidAutoNodeSpec {
    val isDownloaded = book.isDownloaded ||
        book.downloadedFormats.any { it.equals("AUDIO", ignoreCase = true) }
    return AndroidAutoNodeSpec(
        mediaId = AndroidAutoMediaId.Book(book.id, book.fileId).encode(),
        title = book.title.sanitizeAudiobookTitle(),
        subtitle = formatAndroidAutoBookSubtitle(book),
        artist = book.author,
        albumTitle = book.seriesName ?: book.title,
        groupTitle = groupTitle,
        isBrowsable = false,
        isPlayable = true,
        mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK,
        completionState = resolveAndroidAutoCompletionState(book),
        isDownloaded = isDownloaded,
        bookId = book.id,
        libraryId = book.libraryId
    )
}

internal fun buildAndroidAutoRootNodeSpec(): AndroidAutoNodeSpec = AndroidAutoNodeSpec(
    mediaId = ANDROID_AUTO_ROOT_ID,
    title = "Lagrange Reader",
    isBrowsable = true,
    isPlayable = false,
    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
    browsableContentStyle = AndroidAutoContentStyle.LIST,
    playableContentStyle = AndroidAutoContentStyle.LIST
)

internal fun buildAndroidAutoRootTabSpecs(): List<AndroidAutoNodeSpec> = listOf(
    AndroidAutoNodeSpec(
        mediaId = ANDROID_AUTO_TAB_CONTINUE_ID,
        title = AndroidAutoStrings.get(R.string.auto_tab_home_title, "Home"),
        subtitle = AndroidAutoStrings.get(
            R.string.auto_tab_home_subtitle,
            "Active and in-progress audiobooks"
        ),
        isBrowsable = true,
        isPlayable = false,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
        iconResId = R.drawable.ic_auto_tab_home,
        browsableContentStyle = AndroidAutoContentStyle.LIST,
        playableContentStyle = AndroidAutoContentStyle.LIST
    ),
    AndroidAutoNodeSpec(
        mediaId = ANDROID_AUTO_TAB_DOWNLOADED_ID,
        title = AndroidAutoStrings.get(R.string.auto_tab_downloaded_title, "Downloaded"),
        subtitle = AndroidAutoStrings.get(
            R.string.auto_tab_downloaded_subtitle,
            "Offline audiobooks on this device"
        ),
        isBrowsable = true,
        isPlayable = false,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
        iconResId = R.drawable.ic_auto_tab_downloaded,
        browsableContentStyle = AndroidAutoContentStyle.LIST,
        playableContentStyle = AndroidAutoContentStyle.GRID
    ),
    AndroidAutoNodeSpec(
        mediaId = ANDROID_AUTO_TAB_RECENT_ID,
        title = AndroidAutoStrings.get(R.string.auto_tab_recent_title, "Recent"),
        subtitle = AndroidAutoStrings.get(
            R.string.auto_tab_recent_subtitle,
            "Recently added and updated audiobooks"
        ),
        isBrowsable = true,
        isPlayable = false,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
        iconResId = R.drawable.ic_auto_tab_recent,
        browsableContentStyle = AndroidAutoContentStyle.LIST,
        playableContentStyle = AndroidAutoContentStyle.GRID
    ),
    AndroidAutoNodeSpec(
        mediaId = ANDROID_AUTO_TAB_LIBRARIES_ID,
        title = AndroidAutoStrings.get(R.string.auto_tab_libraries_title, "Libraries"),
        subtitle = AndroidAutoStrings.get(
            R.string.auto_tab_libraries_subtitle,
            "Browse by library and series"
        ),
        isBrowsable = true,
        isPlayable = false,
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        iconResId = R.drawable.ic_auto_tab_libraries,
        browsableContentStyle = AndroidAutoContentStyle.LIST,
        playableContentStyle = AndroidAutoContentStyle.LIST
    )
)

internal fun mergeAndDeduplicateAudiobooks(
    primary: Iterable<BookSummary>,
    secondary: Iterable<BookSummary> = emptyList()
): List<BookSummary> {
    val byId = LinkedHashMap<String, BookSummary>()
    for (book in primary.asSequence() + secondary.asSequence()) {
        if (!isAudiobookCandidate(book) || book.id.isBlank()) continue
        val existing = byId[book.id]
        if (existing == null) {
            byId[book.id] = book
        } else {
            byId[book.id] = mergeAudiobookMetadata(existing, book)
        }
    }
    return byId.values.toList()
}

private fun mergeAudiobookMetadata(existing: BookSummary, candidate: BookSummary): BookSummary =
    existing.copy(
        libraryId = existing.libraryId.ifBlank { candidate.libraryId },
        fileId = if (existing.mediaKind == MediaKind.AUDIO) {
            existing.fileId ?: candidate.fileId
        } else {
            candidate.fileId ?: existing.fileId
        },
        author = existing.author ?: candidate.author,
        format = if (existing.mediaKind == MediaKind.AUDIO) {
            existing.format ?: candidate.format
        } else {
            candidate.format ?: existing.format
        },
        mediaKind = if (existing.mediaKind == MediaKind.AUDIO || candidate.mediaKind == MediaKind.AUDIO) {
            MediaKind.AUDIO
        } else {
            existing.mediaKind
        },
        streamUrl = existing.streamUrl ?: candidate.streamUrl,
        coverUrl = existing.coverUrl ?: candidate.coverUrl,
        audiobookCoverUrl = existing.audiobookCoverUrl ?: candidate.audiobookCoverUrl,
        coverAspectRatio = if (existing.audiobookCoverUrl != null || candidate.audiobookCoverUrl != null) CoverAspectRatio.SQUARE else existing.coverAspectRatio,
        localPath = existing.localPath ?: candidate.localPath,
        progressPercent = existing.progressPercent ?: candidate.progressPercent,
        progressPositionMs = existing.progressPositionMs ?: candidate.progressPositionMs,
        seriesId = existing.seriesId ?: candidate.seriesId,
        seriesName = existing.seriesName ?: candidate.seriesName,
        seriesIndex = existing.seriesIndex ?: candidate.seriesIndex,
        readStatus = existing.readStatus ?: candidate.readStatus,
        isRead = existing.isRead || candidate.isRead,
        addedAtMillis = existing.addedAtMillis ?: candidate.addedAtMillis,
        updatedAtMillis = existing.updatedAtMillis ?: candidate.updatedAtMillis,
        lastReadAtMillis = maxOfNullable(existing.lastReadAtMillis, candidate.lastReadAtMillis),
        audioChapters = existing.audioChapters.ifEmpty { candidate.audioChapters },
        availableFormats = (existing.availableFormats + candidate.availableFormats).distinct(),
        downloadedFormats = (existing.downloadedFormats + candidate.downloadedFormats).distinct()
    )

private fun maxOfNullable(a: Long?, b: Long?): Long? = when {
    a == null -> b
    b == null -> a
    else -> maxOf(a, b)
}

internal fun buildAndroidAutoContinueListeningSpecs(
    activeBook: BookSummary?,
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>,
    onDeckBooks: List<BookSummary> = emptyList(),
    maxItems: Int = 30
): List<AndroidAutoNodeSpec> {
    val allBooks = mergeAndDeduplicateAudiobooks(
        primary = listOfNotNull(activeBook) + localBooks,
        secondary = catalogBooks
    )
    val resolvedActive = activeBook
        ?.takeIf(::isAudiobookCandidate)
        ?.let { active ->
            allBooks.firstOrNull { it.id == active.id }?.let { merged ->
                mergeAudiobookMetadata(active, merged)
            } ?: active
        }

    val nodes = mutableListOf<AndroidAutoNodeSpec>()
    if (resolvedActive != null) {
        nodes += bookToAndroidAutoNodeSpec(
            resolvedActive,
            groupTitle = AndroidAutoStrings.get(R.string.auto_group_now_playing, "Now Playing")
        )
        if (resolvedActive.audioChapters.isNotEmpty()) {
            nodes += AndroidAutoNodeSpec(
                mediaId = AndroidAutoMediaId.ActiveChapters.encode(),
                title = AndroidAutoStrings.get(R.string.auto_chapters_header, "Chapters"),
                subtitle = AndroidAutoStrings.quantity(
                    R.plurals.auto_chapters_count,
                    resolvedActive.audioChapters.size,
                    "${resolvedActive.audioChapters.size} chapters",
                    resolvedActive.audioChapters.size
                ),
                artist = resolvedActive.author,
                albumTitle = resolvedActive.title,
                groupTitle = AndroidAutoStrings.get(R.string.auto_group_now_playing, "Now Playing"),
                isBrowsable = true,
                isPlayable = false,
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
                bookId = resolvedActive.id,
                libraryId = resolvedActive.libraryId,
                playableContentStyle = AndroidAutoContentStyle.LIST
            )
        }
    }

    val inProgress = allBooks
        .filter { book ->
            book.id != resolvedActive?.id &&
                resolveAndroidAutoCompletionState(book).status ==
                AndroidAutoCompletionStatus.PARTIALLY_PLAYED
        }
        .sortedWith(
            compareByDescending<BookSummary> { it.lastReadAtMillis ?: 0L }
                .thenByDescending { it.progressPercent ?: 0f }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        .take(maxItems)

    inProgress.forEach { book ->
        nodes += bookToAndroidAutoNodeSpec(
            book,
            groupTitle = AndroidAutoStrings.get(R.string.auto_group_in_progress, "In Progress")
        )
    }

    val seenBookIds = buildSet {
        resolvedActive?.id?.let(::add)
        inProgress.forEach { add(it.id) }
    }
    val allBooksById = allBooks.associateBy { it.id }
    val onDeck = onDeckBooks
        .asSequence()
        .filter(::isAudiobookCandidate)
        .filter { it.id !in seenBookIds }
        .distinctBy { it.id }
        .map { book -> allBooksById[book.id]?.let { mergeAudiobookMetadata(book, it) } ?: book }
        .take(maxItems)
        .toList()

    onDeck.forEach { book ->
        nodes += bookToAndroidAutoNodeSpec(
            book,
            groupTitle = AndroidAutoStrings.get(R.string.browse_on_deck, "On Deck")
        )
    }

    if (nodes.isEmpty()) {
        val fallback = allBooks
            .sortedWith(
                compareByDescending<BookSummary> { it.isDownloaded }
                    .thenByDescending { it.lastReadAtMillis ?: it.addedAtMillis ?: 0L }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            .take(maxItems)
        fallback.forEach { book ->
            nodes += bookToAndroidAutoNodeSpec(
                book,
                groupTitle = AndroidAutoStrings.get(R.string.auto_group_suggested, "Suggested")
            )
        }
    }

    return nodes
}

internal fun buildAndroidAutoDownloadedSpecs(
    localBooks: List<BookSummary>,
    catalogBooks: List<BookSummary> = emptyList()
): List<AndroidAutoNodeSpec> {
    val downloadedCatalog = catalogBooks.filter { book ->
        book.isDownloaded || book.downloadedFormats.any { it.equals("AUDIO", ignoreCase = true) }
    }
    return mergeAndDeduplicateAudiobooks(
        primary = logicalLocalBooks(localBooks),
        secondary = downloadedCatalog
    )
        .filter { book ->
            book.isDownloaded || book.downloadedFormats.any { it.equals("AUDIO", ignoreCase = true) }
        }
        .sortedWith(
            compareByDescending<BookSummary> { it.lastReadAtMillis ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        .map { bookToAndroidAutoNodeSpec(it) }
}

internal fun buildAndroidAutoRecentSpecs(
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>,
    maxItems: Int = 50
): List<AndroidAutoNodeSpec> =
    mergeAndDeduplicateAudiobooks(primary = catalogBooks, secondary = localBooks)
        .sortedWith(
            compareByDescending<BookSummary> { it.addedAtMillis ?: it.updatedAtMillis ?: 0L }
                .thenByDescending { it.lastReadAtMillis ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        .take(maxItems)
        .map { bookToAndroidAutoNodeSpec(it) }

internal fun buildAndroidAutoLibrariesRootSpecs(
    libraries: List<LibrarySummary>,
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>
): List<AndroidAutoNodeSpec> {
    val allAudiobooks = mergeAndDeduplicateAudiobooks(catalogBooks, localBooks)
    val countByLibrary = allAudiobooks
        .filter { it.libraryId.isNotBlank() }
        .groupingBy { it.libraryId }
        .eachCount()

    val nodes = mutableListOf<AndroidAutoNodeSpec>()
    val seriesCount = allAudiobooks.mapNotNull { it.seriesId?.takeIf(String::isNotBlank) }.distinct().size
    if (seriesCount > 0) {
        nodes += AndroidAutoNodeSpec(
            mediaId = ANDROID_AUTO_SERIES_ROOT_ID,
            title = AndroidAutoStrings.get(R.string.auto_series_title, "Series"),
            subtitle = AndroidAutoStrings.quantity(
                R.plurals.auto_series_count,
                seriesCount,
                "$seriesCount audiobook series",
                seriesCount
            ),
            isBrowsable = true,
            isPlayable = false,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
            browsableContentStyle = AndroidAutoContentStyle.LIST
        )
    }

    val authorCount = allAudiobooks
        .mapNotNull { it.author?.trim()?.takeIf(String::isNotBlank) }
        .distinctBy { it.lowercase() }
        .size
    if (authorCount > 0) {
        nodes += AndroidAutoNodeSpec(
            mediaId = ANDROID_AUTO_AUTHORS_ROOT_ID,
            title = AndroidAutoStrings.get(R.string.auto_authors_title, "Authors"),
            subtitle = AndroidAutoStrings.quantity(
                R.plurals.auto_authors_count,
                authorCount,
                "$authorCount authors",
                authorCount
            ),
            isBrowsable = true,
            isPlayable = false,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
            browsableContentStyle = AndroidAutoContentStyle.LIST
        )
    }

    val librariesWithAudio = libraries.filter { (countByLibrary[it.id] ?: 0) > 0 }
    val displayedLibraries = librariesWithAudio.ifEmpty { libraries }
    displayedLibraries.forEach { library ->
        val count = countByLibrary[library.id]
        val subtitle = when {
            count != null && count > 0 -> AndroidAutoStrings.quantity(
                R.plurals.auto_audiobook_count,
                count,
                "$count audiobooks",
                count
            )
            !library.description.isNullOrBlank() -> library.description
            else -> AndroidAutoStrings.get(R.string.auto_library_fallback, "Library")
        }
        nodes += AndroidAutoNodeSpec(
            mediaId = AndroidAutoMediaId.Library(library.id).encode(),
            title = library.name,
            subtitle = subtitle,
            isBrowsable = true,
            isPlayable = false,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
            libraryId = library.id,
            playableContentStyle = AndroidAutoContentStyle.LIST
        )
    }

    if (nodes.isEmpty() && allAudiobooks.isNotEmpty()) {
        allAudiobooks
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            .forEach { book ->
                nodes += bookToAndroidAutoNodeSpec(book)
            }
    }

    return nodes
}

internal fun buildAndroidAutoLibraryBookSpecs(
    libraryId: String,
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>
): List<AndroidAutoNodeSpec> =
    mergeAndDeduplicateAudiobooks(catalogBooks, localBooks)
        .filter { it.libraryId == libraryId }
        .sortedWith(
            compareBy<BookSummary> { (it.seriesName ?: it.title).lowercase(Locale.US) }
                .thenBy { it.seriesIndex ?: Double.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.US) }
        )
        .map { bookToAndroidAutoNodeSpec(it) }

internal fun buildAndroidAutoSeriesFolderSpecs(
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>
): List<AndroidAutoNodeSpec> {
    val grouped = mergeAndDeduplicateAudiobooks(catalogBooks, localBooks)
        .filter { !it.seriesId.isNullOrBlank() && !it.seriesName.isNullOrBlank() }
        .groupBy { requireNotNull(it.seriesId) }

    return grouped.entries
        .mapNotNull { (seriesId, books) ->
            val representative = books.sortedWith(
                compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            ).firstOrNull() ?: return@mapNotNull null
            val seriesName = representative.seriesName ?: return@mapNotNull null
            val count = books.size
            val countLabel = AndroidAutoStrings.quantity(
                R.plurals.auto_audiobook_count,
                count,
                "$count audiobooks",
                count
            )
            val authorLabel = representative.author?.takeIf { it.isNotBlank() }
            AndroidAutoNodeSpec(
                mediaId = AndroidAutoMediaId.Series(seriesId).encode(),
                title = seriesName,
                subtitle = listOfNotNull(authorLabel, countLabel).joinToString(" · "),
                artist = representative.author,
                isBrowsable = true,
                isPlayable = false,
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
                bookId = representative.id,
                libraryId = representative.libraryId,
                playableContentStyle = AndroidAutoContentStyle.LIST
            )
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
}

internal fun buildAndroidAutoSeriesBookSpecs(
    seriesId: String,
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>
): List<AndroidAutoNodeSpec> =
    mergeAndDeduplicateAudiobooks(catalogBooks, localBooks)
        .filter { it.seriesId == seriesId }
        .sortedWith(
            compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        .map { bookToAndroidAutoNodeSpec(it) }

internal fun buildAndroidAutoAuthorFolderSpecs(
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>
): List<AndroidAutoNodeSpec> {
    val grouped = mergeAndDeduplicateAudiobooks(catalogBooks, localBooks)
        .mapNotNull { book ->
            val author = book.author?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            author to book
        }
        .groupBy({ it.first.lowercase() }, { it })

    return grouped.values
        .mapNotNull { entries ->
            val displayName = entries.firstOrNull()?.first ?: return@mapNotNull null
            val books = entries.map { it.second }
            val representative = books.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            ).firstOrNull() ?: return@mapNotNull null
            val count = books.size
            val countLabel = AndroidAutoStrings.quantity(
                R.plurals.auto_audiobook_count,
                count,
                "$count audiobooks",
                count
            )
            AndroidAutoNodeSpec(
                mediaId = AndroidAutoMediaId.Author(displayName).encode(),
                title = displayName,
                subtitle = countLabel,
                artist = displayName,
                isBrowsable = true,
                isPlayable = false,
                mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                bookId = representative.id,
                libraryId = representative.libraryId,
                playableContentStyle = AndroidAutoContentStyle.LIST
            )
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
}

internal fun buildAndroidAutoAuthorBookSpecs(
    authorName: String,
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>
): List<AndroidAutoNodeSpec> {
    val target = authorName.trim()
    return mergeAndDeduplicateAudiobooks(catalogBooks, localBooks)
        .filter { it.author?.trim().equals(target, ignoreCase = true) }
        .sortedWith(
            compareBy<BookSummary, String?>(nullsLast(String.CASE_INSENSITIVE_ORDER)) {
                it.seriesName?.takeIf(String::isNotBlank)
            }
                .thenBy { it.seriesIndex ?: Double.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        .map { bookToAndroidAutoNodeSpec(it) }
}

internal fun scaleAudioTimeMs(
    rawMs: Long,
    speed: Float,
    scaleBySpeed: Boolean
): Long {
    if (rawMs <= 0L) return 0L
    val validSpeed = speed.takeIf { it.isFinite() && it > 0f } ?: 1.0f
    if (!scaleBySpeed || kotlin.math.abs(validSpeed - 1.0f) < 0.01f) return rawMs
    return (rawMs.toDouble() / validSpeed.toDouble()).toLong().coerceAtLeast(0L)
}

internal fun unscaleAudioTimeMs(
    scaledMs: Long,
    speed: Float,
    scaleBySpeed: Boolean
): Long {
    if (scaledMs <= 0L) return 0L
    val validSpeed = speed.takeIf { it.isFinite() && it > 0f } ?: 1.0f
    if (!scaleBySpeed || kotlin.math.abs(validSpeed - 1.0f) < 0.01f) return scaledMs
    return (scaledMs.toDouble() * validSpeed.toDouble()).toLong().coerceAtLeast(0L)
}

internal fun formatAndroidAutoPlaybackSpeedLabel(speed: Float): String {
    val validSpeed = speed.takeIf { it.isFinite() && it > 0f } ?: 1.0f
    val hundredths = kotlin.math.round(validSpeed * 100f).toInt()
    return if (hundredths % 10 == 0) {
        String.format(Locale.US, "%.1fx", hundredths / 100.0)
    } else {
        String.format(Locale.US, "%.2fx", hundredths / 100.0)
    }
}

internal fun formatAndroidAutoWallClockEta(
    etaEpochMillis: Long,
    context: Context? = null,
    locale: Locale = Locale.getDefault(),
    timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
): String {
    val date = java.util.Date(etaEpochMillis)
    val formatter = if (context != null) {
        android.text.format.DateFormat.getTimeFormat(context)
    } else {
        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, locale)
    }
    formatter.timeZone = timeZone
    return formatter.format(date)
}

internal fun formatAndroidAutoChapterEtaSubtitle(
    author: String?,
    rawRemainingMs: Long,
    speed: Float,
    nowEpochMillis: Long = System.currentTimeMillis(),
    context: Context? = null,
    locale: Locale = Locale.getDefault(),
    timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
): String {
    val cleanAuthor = author?.trim()?.takeIf { it.isNotEmpty() }
    if (rawRemainingMs <= 0L) {
        return cleanAuthor.orEmpty()
    }
    val scaledRemainingMs = scaleAudioTimeMs(
        rawMs = rawRemainingMs,
        speed = speed,
        scaleBySpeed = true
    )
    val etaEpochMillis = nowEpochMillis + scaledRemainingMs
    val timeLabel = formatAndroidAutoWallClockEta(
        etaEpochMillis = etaEpochMillis,
        context = context,
        locale = locale,
        timeZone = timeZone
    )
    val speedLabel = formatAndroidAutoPlaybackSpeedLabel(speed)
    val etaSuffix = "Ends at $timeLabel ($speedLabel)" // i18n-ignore: Android Auto ETA subtext
    return if (cleanAuthor != null) {
        "$cleanAuthor - $etaSuffix"
    } else {
        etaSuffix
    }
}

internal fun buildAndroidAutoChapterSpecs(
    book: BookSummary,
    currentPositionMs: Long = book.progressPositionMs ?: 0L,
    totalDurationMs: Long? = null,
    playbackSpeed: Float = 1.0f,
    scaleBySpeed: Boolean = false
): List<AndroidAutoNodeSpec> {
    val chapters = book.audioChapters
    if (chapters.isEmpty()) {
        return listOf(bookToAndroidAutoNodeSpec(book))
    }
    val activeChapterIndex = chapters.indexOfLast { it.startMs <= currentPositionMs.coerceAtLeast(0L) }
        .coerceAtLeast(0)
    return chapters.mapIndexed { index, chapter ->
        val nextStartMs = chapters.getOrNull(index + 1)?.startMs ?: totalDurationMs
        val rawChapterDurationMs = nextStartMs
            ?.minus(chapter.startMs)
            ?.takeIf { it > 0L }
        val rawStartMs = chapter.startMs.coerceAtLeast(0L)
        val scaledChapterDurationMs = rawChapterDurationMs?.let {
            scaleAudioTimeMs(it, playbackSpeed, scaleBySpeed)
        }
        val completionState = when {
            index < activeChapterIndex -> AndroidAutoCompletionState(
                status = AndroidAutoCompletionStatus.FULLY_PLAYED,
                completionFraction = 1.0
            )
            index == activeChapterIndex && currentPositionMs > chapter.startMs -> {
                val fraction = if (rawChapterDurationMs != null && rawChapterDurationMs > 0L) {
                    ((currentPositionMs - chapter.startMs).toDouble() / rawChapterDurationMs.toDouble())
                        .coerceIn(0.01, 0.99)
                } else {
                    0.5
                }
                AndroidAutoCompletionState(
                    status = AndroidAutoCompletionStatus.PARTIALLY_PLAYED,
                    completionFraction = fraction
                )
            }
            else -> AndroidAutoCompletionState(AndroidAutoCompletionStatus.NOT_PLAYED)
        }
        val chapterTitle = chapter.title.sanitizeAudiobookTitle().ifBlank {
            AndroidAutoStrings.get(R.string.auto_chapter_fallback, "Chapter ${index + 1}", index + 1)
        }
        val timestampLabel = formatAndroidAutoTimestamp(rawStartMs)
        val activeBookSubtitle = listOfNotNull(
            book.title.takeIf { it.isNotBlank() },
            book.author?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        val rowSubtitle = if (index == activeChapterIndex && activeBookSubtitle.isNotBlank()) {
            activeBookSubtitle
        } else {
            timestampLabel
        }
        AndroidAutoNodeSpec(
            mediaId = AndroidAutoMediaId.Chapter(
                bookId = book.id,
                fileId = book.fileId,
                chapterIndex = index,
                startMs = chapter.startMs
            ).encode(),
            title = chapterTitle,
            subtitle = rowSubtitle,
            artist = null,
            albumTitle = null,
            isBrowsable = false,
            isPlayable = true,
            mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER,
            completionState = completionState,
            isDownloaded = book.isDownloaded,
            bookId = book.id,
            libraryId = book.libraryId,
            durationMs = scaledChapterDurationMs
        )
    }
}

internal fun formatAndroidAutoTimestamp(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

internal fun formatAndroidAutoDuration(durationMs: Long): String {
    val totalMinutes = (durationMs.coerceAtLeast(0L) / 60_000L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        totalMinutes > 0L -> "${totalMinutes}m"
        else -> "${(durationMs.coerceAtLeast(1_000L) / 1_000L)}s"
    }
}

internal fun resolveAndroidAutoChapterSkip(
    chapters: List<AudiobookChapter>,
    currentPositionMs: Long,
    totalDurationMs: Long,
    direction: Int,
    restartThresholdMs: Long = CHAPTER_RESTART_THRESHOLD_MS
): Long? {
    if (chapters.isEmpty() || direction == 0) return null
    val ordered = chapters.sortedBy { it.startMs }
    val clampedPosition = currentPositionMs.coerceAtLeast(0L)
    val currentIndex = ordered.indexOfLast { it.startMs <= clampedPosition }.coerceAtLeast(0)
    return if (direction < 0) {
        val currentStart = ordered[currentIndex].startMs
        if (clampedPosition - currentStart > restartThresholdMs || currentIndex == 0) {
            currentStart
        } else {
            ordered[currentIndex - 1].startMs
        }
    } else {
        val nextIndex = currentIndex + 1
        val nextStart = ordered.getOrNull(nextIndex)?.startMs ?: return null
        if (totalDurationMs > 0L && nextStart >= totalDurationMs) null else nextStart
    }
}

internal fun searchAndroidAutoBooks(
    query: String,
    catalogBooks: List<BookSummary>,
    localBooks: List<BookSummary>,
    remoteResults: List<BookSummary> = emptyList(),
    titleExtra: String? = null,
    artistExtra: String? = null,
    albumExtra: String? = null,
    maxResults: Int = 30
): List<BookSummary> {
    val candidates = mergeAndDeduplicateAudiobooks(
        primary = remoteResults + localBooks,
        secondary = catalogBooks
    )
    val normalizedQuery = query.trim().lowercase(Locale.US)
    val normalizedTitle = titleExtra?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
    val normalizedArtist = artistExtra?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
    val normalizedAlbum = albumExtra?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }

    if (
        normalizedQuery.isEmpty() &&
        normalizedTitle == null &&
        normalizedArtist == null &&
        normalizedAlbum == null
    ) {
        return candidates
            .sortedWith(
                compareByDescending<BookSummary> { it.lastReadAtMillis ?: 0L }
                    .thenByDescending { it.isDownloaded }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            .take(maxResults)
    }

    val tokens = normalizedQuery
        .split(Regex("\\s+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    return candidates
        .mapNotNull { book ->
            val score = scoreAndroidAutoSearchCandidate(
                book = book,
                normalizedQuery = normalizedQuery,
                tokens = tokens,
                normalizedTitle = normalizedTitle,
                normalizedArtist = normalizedArtist,
                normalizedAlbum = normalizedAlbum
            )
            if (score > 0) book to score else null
        }
        .sortedWith(
            compareByDescending<Pair<BookSummary, Int>> { it.second }
                .thenByDescending { it.first.isDownloaded }
                .thenByDescending { it.first.lastReadAtMillis ?: 0L }
                .thenBy { it.first.seriesIndex ?: Double.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
        )
        .map { it.first }
        .take(maxResults)
}

private fun scoreAndroidAutoSearchCandidate(
    book: BookSummary,
    normalizedQuery: String,
    tokens: List<String>,
    normalizedTitle: String?,
    normalizedArtist: String?,
    normalizedAlbum: String?
): Int {
    val title = book.title.lowercase(Locale.US)
    val author = book.author?.lowercase(Locale.US).orEmpty()
    val series = book.seriesName?.lowercase(Locale.US).orEmpty()
    val filename = book.filename?.lowercase(Locale.US).orEmpty()
    var score = 0

    if (normalizedQuery.isNotEmpty()) {
        when {
            title == normalizedQuery -> score += 100
            title.startsWith(normalizedQuery) -> score += 80
            title.contains(normalizedQuery) -> score += 60
        }
        when {
            series == normalizedQuery -> score += 70
            series.startsWith(normalizedQuery) -> score += 55
            series.contains(normalizedQuery) -> score += 45
        }
        when {
            author == normalizedQuery -> score += 65
            author.contains(normalizedQuery) -> score += 40
        }
        if (filename.contains(normalizedQuery)) {
            score += 25
        }
        if (tokens.isNotEmpty()) {
            val haystack = "$title $author $series $filename"
            val matchedTokens = tokens.count { token -> haystack.contains(token) }
            if (matchedTokens == tokens.size) {
                score += 35
            } else if (matchedTokens > 0 && score > 0) {
                score += matchedTokens * 5
            }
        }
    }

    if (normalizedTitle != null) {
        if (title == normalizedTitle) score += 90
        else if (title.contains(normalizedTitle)) score += 50
    }
    if (normalizedArtist != null && author.isNotEmpty()) {
        if (author == normalizedArtist) score += 60
        else if (author.contains(normalizedArtist)) score += 35
    }
    if (normalizedAlbum != null) {
        if (series == normalizedAlbum || title == normalizedAlbum) score += 60
        else if (series.contains(normalizedAlbum) || title.contains(normalizedAlbum)) score += 35
    }

    return score
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun AndroidAutoNodeSpec.toMediaItem(packageName: String): MediaItem {
    val extras = Bundle().apply {
        when (completionState.status) {
            AndroidAutoCompletionStatus.NOT_PLAYED -> {
                putInt(
                    MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                    MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                )
            }
            AndroidAutoCompletionStatus.PARTIALLY_PLAYED -> {
                putInt(
                    MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                    MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                )
                putDouble(
                    MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE,
                    completionState.completionFraction.coerceIn(0.0, 1.0)
                )
            }
            AndroidAutoCompletionStatus.FULLY_PLAYED -> {
                putInt(
                    MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                    MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                )
                putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, 1.0)
            }
        }
        putLong(
            MediaConstants.EXTRAS_KEY_DOWNLOAD_STATUS,
            if (isDownloaded) {
                MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED
            } else {
                MediaConstants.EXTRAS_VALUE_STATUS_NOT_DOWNLOADED
            }
        )
        groupTitle?.takeIf { it.isNotBlank() }?.let { group ->
            putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, group)
        }
        browsableContentStyle.toMediaConstantsValue()?.let { style ->
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, style)
        }
        playableContentStyle.toMediaConstantsValue()?.let { style ->
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, style)
        }
    }

    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setArtist(artist)
        .setAlbumTitle(albumTitle)
        .setIsBrowsable(isBrowsable)
        .setIsPlayable(isPlayable)
        .setMediaType(mediaType)
        .setExtras(extras)

    durationMs?.takeIf { it > 0L }?.let(metadataBuilder::setDurationMs)
    iconResId?.let { resId ->
        metadataBuilder.setArtworkUri(
            Uri.Builder()
                .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority(packageName)
                .appendPath(resId.toString())
                .build()
        )
    }
    bookId?.takeIf { it.isNotBlank() }?.let { id ->
        metadataBuilder.setArtworkUri(androidAutoCoverUri(packageName, id, libraryId))
    }

    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun AndroidAutoContentStyle.toMediaConstantsValue(): Int? = when (this) {
    AndroidAutoContentStyle.DEFAULT -> null
    AndroidAutoContentStyle.LIST -> MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
    AndroidAutoContentStyle.GRID -> MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
    AndroidAutoContentStyle.CATEGORY_LIST ->
        MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_CATEGORY_LIST_ITEM
}

internal suspend fun resolveReadingActivityCatalogBooks(
    cachedProfileId: String?,
    activeProfileId: String?,
    cachedServerUrl: String?,
    activeServerUrl: String,
    cachedCatalogBooks: List<BookSummary>?,
    loadCatalogBooks: suspend () -> List<BookSummary>
): List<BookSummary> =
    if (cachedProfileId == activeProfileId &&
        cachedServerUrl == activeServerUrl &&
        cachedCatalogBooks != null
    ) {
        cachedCatalogBooks
    } else {
        loadCatalogBooks()
    }

internal data class AndroidAutoCatalogSnapshot(
    val profileId: String?,
    val serverUrl: String,
    val activeBook: BookSummary?,
    val libraries: List<LibrarySummary>,
    val catalogBooks: List<BookSummary>,
    val localBooks: List<BookSummary>,
    val onDeckBooks: List<BookSummary> = emptyList()
)

internal fun String.sanitizeAudiobookTitle(): String {
    val cleaned = this.trim()
    return if (cleaned.contains(".")) {
        cleaned.replace(Regex("\\.(m4b|m4a|mp3|flac|aac|ogg|wav|wma)$", RegexOption.IGNORE_CASE), "").trim()
    } else {
        cleaned
    }
}
internal class AndroidAutoCatalogBridge private constructor(
    private val application: Application
) {
    private val mutex = Mutex()
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeReaderStore = ActiveReaderStore(application)
    private val browserSnapshotStore = BrowserSnapshotStore(application)
    private val bookDetailCacheStore = BookDetailCacheStore(application)
    private val downloadStore = DownloadStore(application)
    private val coverCacheStore = CoverCacheStore(application)
    private val lastQueuedSnapshots = ConcurrentHashMap<String, ProgressSnapshot>()
    private val knownBooksById = ConcurrentHashMap<String, BookSummary>()
    private val readingActivityCatalogMutex = Mutex()
    @Volatile
    private var cachedSnapshot: AndroidAutoCatalogSnapshot? = null
    @Volatile
    private var cachedSnapshotAtMs: Long = 0L

    private fun indexBooks(books: Iterable<BookSummary>) {
        for (book in books) {
            if (book.id.isBlank()) continue
            val existing = knownBooksById[book.id]
            knownBooksById[book.id] = if (existing != null) {
                mergeAudiobookMetadata(existing, book)
            } else {
                book
            }
        }
    }

    private fun currentRepository(
        activeProfile: ServerProfile? = ServerProfileStore(application).active()
    ): BookOrbitDataSource {
        val serverUrl = activeProfile?.serverUrl
        return if (!serverUrl.isNullOrBlank()) {
            resolveProviderRepository(application, serverUrl)
        } else {
            BookOrbitRepository(application)
        }
    }

    suspend fun loadSnapshot(allowCached: Boolean = false): AndroidAutoCatalogSnapshot =
        withContext(Dispatchers.IO) {
            loadSnapshot(
                activeProfile = ServerProfileStore(application).active(),
                allowCached = allowCached
            )
        }

    private suspend fun loadSnapshot(
        activeProfile: ServerProfile?,
        allowCached: Boolean
    ): AndroidAutoCatalogSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (allowCached) {
            cachedSnapshot?.takeIf {
                it.profileId == activeProfile?.id &&
                    it.serverUrl == activeProfile?.serverUrl &&
                    now - cachedSnapshotAtMs < 5_000L
            }?.let { return@withContext it }
        }
        val repository = currentRepository(activeProfile)
        runCatching {
            resolveProviderSessionModule(repository).restoreCurrentProfileSession()
        }
        val serverUrl = resolveProviderServerSelectionModule(repository).getServerUrl().orEmpty()
        val activeSessionBook = if (serverUrl.isNotBlank()) {
            runCatching { activeReaderStore.read(serverUrl) }.getOrNull()
        } else {
            null
        }
        val localBooks = runCatching {
            resolveProviderLocalBooksModule(repository).loadLocalBooks()
        }.getOrDefault(emptyList())

        val homeShelfModule = resolveProviderHomeShelfModule(repository)
        val cachedHomeBooks = runCatching {
            homeShelfModule.loadCachedHomeBooks()
        }.getOrDefault(emptyList())
        val onDeckBooks = runCatching {
            homeShelfModule.loadHomeShelves().booksBySection[HomeSection.ON_DECK].orEmpty()
        }.getOrDefault(emptyList())

        val snapshot = if (serverUrl.isNotBlank()) {
            runCatching { browserSnapshotStore.read(serverUrl) }.getOrNull()
        } else {
            null
        }
        val libraries = snapshot?.libraries?.ifEmpty { null }
            ?: runCatching { resolveProviderLibraryModule(repository).loadLibraries() }
                .getOrDefault(emptyList())

        val fromSnapshot = snapshot?.booksByLibraryId?.values?.flatten().orEmpty()
        val catalogModule = resolveProviderBookCatalogModule(repository)
        val fromLibraryCaches = libraries.flatMap { library ->
            runCatching {
                catalogModule.loadCachedLibraryCatalog(library.id)?.items.orEmpty()
            }.getOrDefault(emptyList())
        }
        val catalogBooks = mergeAndDeduplicateAudiobooks(
            primary = cachedHomeBooks + fromSnapshot,
            secondary = fromLibraryCaches
        )

        val persistedActivity = if (serverUrl.isNotBlank()) {
            runCatching { repository.loadProviderReadingActivity(application, serverUrl) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val orderedActiveBook = activeSessionBook?.let {
            applyPersistedReadingActivity(listOf(it), persistedActivity).single()
        }
        val orderedCatalogBooks = applyPersistedReadingActivity(catalogBooks, persistedActivity)
        val orderedLocalBooks = applyPersistedReadingActivity(localBooks, persistedActivity)
        val orderedOnDeckBooks = applyPersistedReadingActivity(onDeckBooks, persistedActivity)

        orderedActiveBook?.let { indexBooks(listOf(it)) }
        indexBooks(orderedLocalBooks)
        indexBooks(orderedCatalogBooks)
        indexBooks(orderedOnDeckBooks)

        AndroidAutoCatalogSnapshot(
            profileId = activeProfile?.id,
            serverUrl = serverUrl,
            activeBook = orderedActiveBook,
            libraries = libraries,
            catalogBooks = orderedCatalogBooks,
            localBooks = orderedLocalBooks,
            onDeckBooks = orderedOnDeckBooks
        ).also {
            cachedSnapshot = it
            cachedSnapshotAtMs = System.currentTimeMillis()
        }
    }

    suspend fun resolveChildren(
        parentId: String,
        serviceSession: ReadiumAudioPlaybackService.Session? = null
    ): List<AndroidAutoNodeSpec> =
        withContext(Dispatchers.IO) {
            val parsed = AndroidAutoMediaId.parse(parentId) ?: return@withContext emptyList()
            val snapshot = loadSnapshot()
            val controller = (application as? BookOrbitApplication)?.audioPlaybackController
            val resolvedLiveSession = serviceSession ?: runCatching {
                controller?.session()?.value
            }.getOrNull()
            val liveSessionBook = resolvedLiveSession?.let { session ->
                withContext(Dispatchers.Main.immediate) { session.activeBookSummary() }
            }
            val activeBook = liveSessionBook ?: snapshot.activeBook

            when (parsed) {
                AndroidAutoMediaId.Root -> buildAndroidAutoRootTabSpecs()
                AndroidAutoMediaId.TabContinue -> buildAndroidAutoContinueListeningSpecs(
                    activeBook = activeBook,
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks,
                    onDeckBooks = snapshot.onDeckBooks
                )
                AndroidAutoMediaId.TabDownloaded -> buildAndroidAutoDownloadedSpecs(
                    localBooks = snapshot.localBooks,
                    catalogBooks = snapshot.catalogBooks
                )
                AndroidAutoMediaId.TabRecent -> buildAndroidAutoRecentSpecs(
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                AndroidAutoMediaId.TabLibraries -> buildAndroidAutoLibrariesRootSpecs(
                    libraries = snapshot.libraries,
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                AndroidAutoMediaId.SeriesRoot -> buildAndroidAutoSeriesFolderSpecs(
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                AndroidAutoMediaId.AuthorsRoot -> buildAndroidAutoAuthorFolderSpecs(
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                is AndroidAutoMediaId.Library -> buildAndroidAutoLibraryBookSpecs(
                    libraryId = parsed.libraryId,
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                is AndroidAutoMediaId.Series -> buildAndroidAutoSeriesBookSpecs(
                    seriesId = parsed.seriesId,
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                is AndroidAutoMediaId.Author -> buildAndroidAutoAuthorBookSpecs(
                    authorName = parsed.authorName,
                    catalogBooks = snapshot.catalogBooks,
                    localBooks = snapshot.localBooks
                )
                AndroidAutoMediaId.ActiveChapters -> {
                    val book = activeBook ?: return@withContext emptyList()
                    val hydrated = hydrateBookChapters(book, snapshot.serverUrl)
                    val prefs = AppPreferencesStore(application).read()
                    val playbackState = resolvedLiveSession?.let { session ->
                        withContext(Dispatchers.Main.immediate) {
                            Triple(
                                session.player.playbackParameters.speed.takeIf { it > 0f },
                                session.absolutePositionMs(),
                                session.totalDurationMs()
                            )
                        }
                    }
                    val speed = playbackState?.first
                        ?: AppPreferencesStore(application).readAudioPlaybackSpeed()
                    buildAndroidAutoChapterSpecs(
                        book = hydrated,
                        currentPositionMs = playbackState?.second ?: (hydrated.progressPositionMs ?: 0L),
                        totalDurationMs = playbackState?.third,
                        playbackSpeed = speed,
                        scaleBySpeed = prefs.scaleProgressByPlaybackSpeed
                    )
                }
                is AndroidAutoMediaId.BookChapters -> {
                    val book = activeBook?.takeIf { it.id == parsed.bookId }
                        ?: findBook(parsed.bookId, parsed.fileId, snapshot)
                        ?: return@withContext emptyList()
                    val hydrated = hydrateBookChapters(book, snapshot.serverUrl)
                    val prefs = AppPreferencesStore(application).read()
                    val matchingSession = resolvedLiveSession?.takeIf { it.book.id == hydrated.id }
                    val playbackState = matchingSession?.let { session ->
                        withContext(Dispatchers.Main.immediate) {
                            Triple(
                                session.player.playbackParameters.speed.takeIf { it > 0f },
                                session.absolutePositionMs(),
                                session.totalDurationMs()
                            )
                        }
                    }
                    val speed = playbackState?.first
                        ?: AppPreferencesStore(application).readAudioPlaybackSpeed()
                    buildAndroidAutoChapterSpecs(
                        book = hydrated,
                        currentPositionMs = playbackState?.second ?: (hydrated.progressPositionMs ?: 0L),
                        totalDurationMs = playbackState?.third,
                        playbackSpeed = speed,
                        scaleBySpeed = prefs.scaleProgressByPlaybackSpeed
                    )
                }
                is AndroidAutoMediaId.Book -> {
                    val book = findBook(parsed.bookId, parsed.fileId, snapshot)
                        ?: return@withContext emptyList()
                    val hydrated = hydrateBookChapters(book, snapshot.serverUrl)
                    val prefs = AppPreferencesStore(application).read()
                    val liveSession = runCatching { controller?.session()?.value }.getOrNull()
                        ?.takeIf { it.book.id == hydrated.id }
                    val speed = liveSession?.player?.playbackParameters?.speed?.takeIf { it > 0f }
                        ?: AppPreferencesStore(application).readAudioPlaybackSpeed()
                    buildAndroidAutoChapterSpecs(
                        book = hydrated,
                        currentPositionMs = liveSession?.absolutePositionMs() ?: (hydrated.progressPositionMs ?: 0L),
                        totalDurationMs = liveSession?.totalDurationMs(),
                        playbackSpeed = speed,
                        scaleBySpeed = prefs.scaleProgressByPlaybackSpeed
                    )
                }
                is AndroidAutoMediaId.Chapter -> emptyList()
            }
        }

    suspend fun resolveItem(mediaId: String): AndroidAutoNodeSpec? = withContext(Dispatchers.IO) {
        val parsed = AndroidAutoMediaId.parse(mediaId) ?: return@withContext null
        val snapshot = loadSnapshot()
        when (parsed) {
            AndroidAutoMediaId.Root -> buildAndroidAutoRootNodeSpec()
            AndroidAutoMediaId.TabContinue,
            AndroidAutoMediaId.TabDownloaded,
            AndroidAutoMediaId.TabRecent,
            AndroidAutoMediaId.TabLibraries ->
                buildAndroidAutoRootTabSpecs().firstOrNull { it.mediaId == mediaId }
            AndroidAutoMediaId.SeriesRoot ->
                buildAndroidAutoLibrariesRootSpecs(
                    snapshot.libraries,
                    snapshot.catalogBooks,
                    snapshot.localBooks
                ).firstOrNull { it.mediaId == ANDROID_AUTO_SERIES_ROOT_ID }
            AndroidAutoMediaId.AuthorsRoot ->
                buildAndroidAutoLibrariesRootSpecs(
                    snapshot.libraries,
                    snapshot.catalogBooks,
                    snapshot.localBooks
                ).firstOrNull { it.mediaId == ANDROID_AUTO_AUTHORS_ROOT_ID }
            is AndroidAutoMediaId.Library ->
                buildAndroidAutoLibrariesRootSpecs(
                    snapshot.libraries,
                    snapshot.catalogBooks,
                    snapshot.localBooks
                ).firstOrNull { it.mediaId == mediaId }
            is AndroidAutoMediaId.Series ->
                buildAndroidAutoSeriesFolderSpecs(
                    snapshot.catalogBooks,
                    snapshot.localBooks
                ).firstOrNull { it.mediaId == mediaId }
            is AndroidAutoMediaId.Author ->
                buildAndroidAutoAuthorFolderSpecs(
                    snapshot.catalogBooks,
                    snapshot.localBooks
                ).firstOrNull { it.mediaId == mediaId }
            AndroidAutoMediaId.ActiveChapters -> {
                val active = snapshot.activeBook ?: return@withContext null
                AndroidAutoNodeSpec(
                    mediaId = ANDROID_AUTO_ACTIVE_CHAPTERS_ID,
                    title = AndroidAutoStrings.get(R.string.auto_chapters_header, "Chapters"),
                    subtitle = AndroidAutoStrings.quantity(
                        R.plurals.auto_chapters_count,
                        active.audioChapters.size,
                        "${active.audioChapters.size} chapters",
                        active.audioChapters.size
                    ),
                    artist = active.author,
                    isBrowsable = true,
                    isPlayable = false,
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
                    bookId = active.id,
                    libraryId = active.libraryId
                )
            }
            is AndroidAutoMediaId.BookChapters -> {
                val book = findBook(parsed.bookId, parsed.fileId, snapshot) ?: return@withContext null
                val hydrated = hydrateBookChapters(book, snapshot.serverUrl)
                AndroidAutoNodeSpec(
                    mediaId = mediaId,
                    title = AndroidAutoStrings.get(
                        R.string.auto_chapters_title,
                        "Chapters · ${hydrated.title}",
                        hydrated.title
                    ),
                    subtitle = AndroidAutoStrings.quantity(
                        R.plurals.auto_chapters_count,
                        hydrated.audioChapters.size,
                        "${hydrated.audioChapters.size} chapters",
                        hydrated.audioChapters.size
                    ),
                    artist = hydrated.author,
                    isBrowsable = true,
                    isPlayable = false,
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS,
                    bookId = hydrated.id,
                    libraryId = hydrated.libraryId
                )
            }
            is AndroidAutoMediaId.Book -> {
                val book = findBook(parsed.bookId, parsed.fileId, snapshot) ?: return@withContext null
                bookToAndroidAutoNodeSpec(book)
            }
            is AndroidAutoMediaId.Chapter -> {
                val book = findBook(parsed.bookId, parsed.fileId, snapshot) ?: return@withContext null
                val hydrated = hydrateBookChapters(book, snapshot.serverUrl)
                val prefs = AppPreferencesStore(application).read()
                buildAndroidAutoChapterSpecs(
                    book = hydrated,
                    playbackSpeed = AppPreferencesStore(application).readAudioPlaybackSpeed(),
                    scaleBySpeed = prefs.scaleProgressByPlaybackSpeed
                ).getOrNull(parsed.chapterIndex)
            }
        }
    }

    suspend fun search(
        query: String,
        titleExtra: String? = null,
        artistExtra: String? = null,
        albumExtra: String? = null
    ): List<BookSummary> = withContext(Dispatchers.IO) {
        val snapshot = loadSnapshot()
        val repository = currentRepository()
        val remoteResults = if (query.isNotBlank() && snapshot.serverUrl.isNotBlank()) {
            runCatching {
                resolveProviderBookCatalogModule(repository).searchBooks(query)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        searchAndroidAutoBooks(
            query = query,
            catalogBooks = snapshot.catalogBooks,
            localBooks = snapshot.localBooks,
            remoteResults = remoteResults,
            titleExtra = titleExtra,
            artistExtra = artistExtra,
            albumExtra = albumExtra
        )
    }

    suspend fun findResumableBook(): BookSummary? = withContext(Dispatchers.IO) {
        val snapshot = loadSnapshot()
        snapshot.activeBook?.takeIf(::isAudiobookCandidate)?.let { return@withContext it }
        val candidates = mergeAndDeduplicateAudiobooks(
            primary = snapshot.localBooks,
            secondary = snapshot.catalogBooks
        )
        candidates
            .filter {
                resolveAndroidAutoCompletionState(it).status ==
                    AndroidAutoCompletionStatus.PARTIALLY_PLAYED
            }
            .maxByOrNull { it.lastReadAtMillis ?: 0L }
            ?: candidates.firstOrNull { it.isDownloaded }
            ?: candidates.firstOrNull()
    }

    suspend fun openBookForPlayback(
        bookId: String,
        preferredFileId: String? = null,
        overridePositionMs: Long? = null,
        playWhenReady: Boolean = true
    ): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val controller = (application as? BookOrbitApplication)?.audioPlaybackController
                ?: return@withContext false
            val snapshot = loadSnapshot()
            val baseBook = findBook(bookId, preferredFileId, snapshot) ?: return@withContext false
            val repository = currentRepository()
            val detailModule = resolveProviderBookDetailModule(repository)
            val readerModule = resolveProviderReaderModule(repository)
            val progressModule = resolveProviderReadingProgressModule(repository)

            runCatching { progressModule.syncPendingProgress() }

            val detail = runCatching { detailModule.loadBookDetail(baseBook) }.getOrNull()
                ?: runCatching { detailModule.loadCachedBookDetail(baseBook) }.getOrNull()

            val targetBook = resolveAudioTargetBook(
                baseBook = baseBook,
                preferredFileId = preferredFileId,
                detail = detail,
                serverUrl = snapshot.serverUrl
            )
            val onlineAudioFiles = detail?.availableFiles?.let { options ->
                AudiobookTimeline.selectedPlaybackAudioFiles(options, targetBook.fileId)
            }.orEmpty()
            val localAudioFiles = detail?.availableFiles?.let { options ->
                AudiobookTimeline.selectedLocalPlaybackAudioFiles(options, targetBook.fileId)
            }.orEmpty()

            val totalDurationMs = detail
                ?.durationSeconds
                ?.takeIf { it > 0L }
                ?.let { seconds -> seconds.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L }

            val onlineAttempt = runCatching {
                val hydratedBook = if (onlineAudioFiles.isNotEmpty()) {
                    runCatching {
                        readerModule.loadReaderProgress(targetBook, onlineAudioFiles)
                    }.getOrDefault(targetBook)
                } else {
                    targetBook
                }
                val state = readerModule.buildReaderState(hydratedBook, localOnly = false)
                val initialPositionMs = overridePositionMs ?: state.lastKnownPosition
                activeReaderStore.save(snapshot.serverUrl, state.book, ReaderLaunchMode.NORMAL)
                controller.open(
                    book = state.book,
                    file = state.localFile?.takeIf { it.isFile },
                    streamUrl = state.streamUrl,
                    initialPositionMs = initialPositionMs,
                    launchMode = ReaderLaunchMode.NORMAL,
                    playWhenReady = playWhenReady,
                    audioFiles = onlineAudioFiles,
                    aggregateDurationMs = totalDurationMs
                )
            }.getOrNull()

            if (onlineAttempt is ReadiumAudioOpenResult.Opened) {
                return@withContext true
            }

            val offlineAttempt = runCatching {
                val state = readerModule.buildReaderState(targetBook, localOnly = true)
                val initialPositionMs = overridePositionMs ?: state.lastKnownPosition
                activeReaderStore.save(snapshot.serverUrl, state.book, ReaderLaunchMode.NORMAL)
                controller.open(
                    book = state.book,
                    file = state.localFile?.takeIf { it.isFile },
                    streamUrl = null,
                    initialPositionMs = initialPositionMs,
                    launchMode = ReaderLaunchMode.NORMAL,
                    playWhenReady = playWhenReady,
                    audioFiles = localAudioFiles,
                    aggregateDurationMs = totalDurationMs
                )
            }.getOrNull()

            offlineAttempt is ReadiumAudioOpenResult.Opened
        }
    }

    suspend fun loadCoverBytes(bookId: String, libraryId: String? = null): ByteArray? =
        withContext(Dispatchers.IO) {
            val repository = currentRepository()
            val serverUrl = cachedSnapshot?.serverUrl?.takeIf { it.isNotBlank() }
                ?: ServerProfileStore(application).active()?.serverUrl.orEmpty()
            val cachedDetail = if (serverUrl.isNotBlank()) {
                runCatching { bookDetailCacheStore.readLatest(serverUrl, bookId, null) }.getOrNull()
            } else {
                null
            }
            val fastBook = knownBooksById[bookId]
                ?: cachedSnapshot?.let { findBook(bookId, preferredFileId = null, snapshot = it) }
                ?: findBook(bookId, preferredFileId = null, snapshot = loadSnapshot(allowCached = true))

            val baseBook = when {
                fastBook != null && cachedDetail?.book != null ->
                    mergeAudiobookMetadata(fastBook, cachedDetail.book)
                fastBook != null -> fastBook
                cachedDetail?.book != null -> cachedDetail.book
                else -> BookSummary(
                    libraryId = libraryId.orEmpty(),
                    id = bookId,
                    fileId = null,
                    title = ""
                )
            }
            val preferredBaseCover = baseBook.audiobookCoverUrl?.takeIf { it.isNotBlank() } ?: baseBook.coverUrl
            if (serverUrl.isNotBlank() && !preferredBaseCover.isNullOrBlank()) {
                coverCacheStore.read(serverUrl, baseBook.id, preferredBaseCover)?.let {
                    return@withContext padAndroidAutoCoverToSquare(it)
                }
            }
            val coverModule = resolveProviderBookCoverModule(repository)
            // Try loading directly if coverUrl or audiobookCoverUrl is already present
            if (!preferredBaseCover.isNullOrBlank()) {
                runCatching { coverModule.loadBookCover(baseBook) }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { return@withContext padAndroidAutoCoverToSquare(it) }
            }
            // Otherwise hydrate via BookDetailModule so missing/expired coverUrl is populated
            val detailModule = resolveProviderBookDetailModule(repository)
            val loadedDetail = runCatching { detailModule.loadCachedBookDetail(baseBook) }.getOrNull()
                ?: runCatching { detailModule.loadBookDetail(baseBook) }.getOrNull()
            val hydratedBook = if (loadedDetail?.book != null) {
                mergeAudiobookMetadata(baseBook, loadedDetail.book).also { indexBooks(listOf(it)) }
            } else {
                baseBook
            }
            val preferredHydratedCover = hydratedBook.audiobookCoverUrl?.takeIf { it.isNotBlank() } ?: hydratedBook.coverUrl
            if (serverUrl.isNotBlank() && !preferredHydratedCover.isNullOrBlank()) {
                coverCacheStore.read(serverUrl, hydratedBook.id, preferredHydratedCover)?.let {
                    return@withContext padAndroidAutoCoverToSquare(it)
                }
            }
            runCatching {
                coverModule.loadBookCover(hydratedBook)
            }.getOrNull()?.takeIf { it.isNotEmpty() }?.let(::padAndroidAutoCoverToSquare)
        }

    fun recordHeadlessProgress(
        book: BookSummary,
        positionMs: Long,
        progressPercent: Float?,
        launchMode: ReaderLaunchMode
    ) {
        if (launchMode == ReaderLaunchMode.PREVIEW) return
        val activeProfile = ServerProfileStore(application).active()
        val repository = currentRepository(activeProfile)
        val now = System.currentTimeMillis()
        val key = "${book.id}:${book.fileId.orEmpty()}"
        val currentSnapshot = ProgressSnapshot(
            mediaKind = MediaKind.AUDIO,
            positionMs = positionMs,
            pageIndex = 0,
            progressPercent = progressPercent,
            observedAtMillis = now
        )
        val previousSnapshot = lastQueuedSnapshots[key]
        if (!ProgressQueuePolicy.shouldQueue(currentSnapshot, previousSnapshot)) {
            return
        }
        lastQueuedSnapshots[key] = currentSnapshot
        bridgeScope.launch {
            val serverUrl = resolveProviderServerSelectionModule(repository).getServerUrl().orEmpty()
            if (serverUrl.isNotBlank()) {
                runCatching {
                    activeReaderStore.save(
                        serverUrl = serverUrl,
                        book = book.copy(
                            progressPositionMs = positionMs.takeIf { it > 0L } ?: book.progressPositionMs,
                            progressPercent = progressPercent ?: book.progressPercent
                        ),
                        launchMode = launchMode
                    )
                }
                try {
                    val activityBooks = readingActivityCatalogMutex.withLock {
                        val snapshot = cachedSnapshot
                        resolveReadingActivityCatalogBooks(
                            cachedProfileId = snapshot?.profileId,
                            activeProfileId = activeProfile?.id,
                            cachedServerUrl = snapshot?.serverUrl,
                            activeServerUrl = serverUrl,
                            cachedCatalogBooks = snapshot?.catalogBooks
                        ) {
                            loadSnapshot(activeProfile = activeProfile, allowCached = false).catalogBooks
                        }
                    }
                    repository.recordProviderReadingActivity(
                        application,
                        serverUrl,
                        ReadingActivityKey(book.libraryId, book.id),
                        now,
                        activityBooks
                    )
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    android.util.Log.w("ReadingActivity", "Unable to save Android Auto reading activity", error)
                }
            }
            runCatching {
                resolveProviderReadingProgressModule(repository).queueProgress(
                    book = book,
                    position = positionMs,
                    pageIndex = 0,
                    progressPercent = progressPercent
                )
            }
        }
    }

    private suspend fun hydrateBookChapters(
        book: BookSummary,
        serverUrl: String
    ): BookSummary {
        if (book.audioChapters.isNotEmpty()) return book
        val cachedDetail = if (serverUrl.isNotBlank()) {
            bookDetailCacheStore.readLatest(serverUrl, book.id, book.fileId)
        } else {
            null
        }
        val detail = cachedDetail ?: runCatching {
            resolveProviderBookDetailModule(currentRepository()).loadBookDetail(book)
        }.getOrNull()
        val chapters = detail?.audioChapters?.ifEmpty { detail.book.audioChapters }.orEmpty()
        return if (chapters.isNotEmpty()) book.copy(audioChapters = chapters) else book
    }

    private suspend fun resolveAudioTargetBook(
        baseBook: BookSummary,
        preferredFileId: String?,
        detail: BookDetailInfo?,
        serverUrl: String
    ): BookSummary {
        val chapters = baseBook.audioChapters.ifEmpty {
            detail?.audioChapters?.ifEmpty { detail.book.audioChapters }.orEmpty()
        }
        val audioOptions = detail?.availableFiles
            ?.let(AudiobookTimeline::playbackAudioFiles)
            .orEmpty()
        val matchedOption = audioOptions.firstOrNull {
            preferredFileId != null && it.fileId == preferredFileId
        } ?: audioOptions.firstOrNull {
            baseBook.fileId != null && it.fileId == baseBook.fileId
        } ?: audioOptions.firstOrNull()

        if (matchedOption != null) {
            return matchedOption.book.copy(
                libraryId = matchedOption.book.libraryId.ifBlank { baseBook.libraryId },
                coverUrl = matchedOption.book.coverUrl ?: baseBook.coverUrl,
                audiobookCoverUrl = matchedOption.book.audiobookCoverUrl ?: baseBook.audiobookCoverUrl,
                coverAspectRatio = if (matchedOption.book.audiobookCoverUrl != null || baseBook.audiobookCoverUrl != null) CoverAspectRatio.SQUARE else matchedOption.book.coverAspectRatio,
                audioChapters = chapters
            )
        }

        if (baseBook.mediaKind != MediaKind.AUDIO && serverUrl.isNotBlank()) {
            val downloadedAudio = downloadStore.readAll(serverUrl)
                .firstOrNull {
                    it.bookId == baseBook.id &&
                        it.mediaKind == MediaKind.AUDIO &&
                        it.status == DownloadRecordStatus.COMPLETE &&
                        File(it.localPath).isFile
                }
            if (downloadedAudio != null) {
                return baseBook.copy(
                    fileId = downloadedAudio.fileId,
                    format = downloadedAudio.mimeType,
                    mediaKind = MediaKind.AUDIO,
                    localPath = downloadedAudio.localPath,
                    audioChapters = chapters
                )
            }
        }

        return baseBook.copy(
            mediaKind = MediaKind.AUDIO,
            audioChapters = chapters
        )
    }

    private fun findBook(
        bookId: String,
        preferredFileId: String?,
        snapshot: AndroidAutoCatalogSnapshot
    ): BookSummary? {
        if (snapshot.activeBook?.id == bookId) return snapshot.activeBook
        val allCandidates = buildList {
            snapshot.activeBook?.let(::add)
            addAll(snapshot.localBooks)
            addAll(snapshot.catalogBooks)
        }.filter { it.id == bookId && isAudiobookCandidate(it) }

        if (allCandidates.isEmpty()) return null
        val exactFile = preferredFileId?.let { fileId ->
            allCandidates.firstOrNull { it.fileId == fileId }
        }
        val primary = exactFile
            ?: allCandidates.firstOrNull { it.mediaKind == MediaKind.AUDIO && it.isDownloaded }
            ?: allCandidates.firstOrNull { it.mediaKind == MediaKind.AUDIO }
            ?: allCandidates.first()

        return allCandidates.fold(primary, ::mergeAudiobookMetadata)
    }

    companion object {
        @Volatile
        private var instance: AndroidAutoCatalogBridge? = null

        fun getInstance(context: Context): AndroidAutoCatalogBridge {
            AndroidAutoStrings.attach(context)
            return instance ?: synchronized(this) {
                instance ?: AndroidAutoCatalogBridge(
                    context.applicationContext as Application
                ).also { instance = it }
            }
        }
    }
}

internal object AndroidAutoSpeedController {
    const val ACTION_CYCLE_SPEED = "com.vangeaux.lagrange.action.CYCLE_SPEED"

    data class SpeedPreset(
        val speed: Float,
        val label: String,
        val iconResId: Int
    )

    val PRESETS = listOf(
        SpeedPreset(0.8f, "0.8x", R.drawable.ic_speed_0_8x),
        SpeedPreset(1.0f, "1.0x", R.drawable.ic_speed_1_0x),
        SpeedPreset(1.2f, "1.2x", R.drawable.ic_speed_1_2x),
        SpeedPreset(1.5f, "1.5x", R.drawable.ic_speed_1_5x),
        SpeedPreset(1.8f, "1.8x", R.drawable.ic_speed_1_8x),
        SpeedPreset(2.0f, "2.0x", R.drawable.ic_speed_2_0x)
    )

    fun getAllSpeedSessionCommands(): List<SessionCommand> = listOf(
        SessionCommand(ACTION_CYCLE_SPEED, Bundle.EMPTY)
    )

    fun findCurrentPreset(currentSpeed: Float): SpeedPreset =
        PRESETS.minByOrNull { kotlin.math.abs(it.speed - currentSpeed) } ?: PRESETS[1]

    fun findNextPreset(currentSpeed: Float): SpeedPreset {
        val current = findCurrentPreset(currentSpeed)
        val currentIndex = PRESETS.indexOfFirst {
            kotlin.math.abs(it.speed - current.speed) < 0.05f
        }
        val nextIndex = if (currentIndex in PRESETS.indices) {
            (currentIndex + 1) % PRESETS.size
        } else {
            1
        }
        return PRESETS[nextIndex]
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun buildCycleSpeedCommandButton(currentSpeed: Float): CommandButton {
        val activePreset = findCurrentPreset(currentSpeed)
        return CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(
                AndroidAutoStrings.get(
                    R.string.auto_playback_speed,
                    "Playback speed (${activePreset.label})",
                    activePreset.label
                )
            )
            .setSessionCommand(SessionCommand(ACTION_CYCLE_SPEED, Bundle.EMPTY))
            .setIconResId(activePreset.iconResId)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setEnabled(true)
            .build()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookAutoMediaButtonPreferences(
    hasChapters: Boolean = true,
    currentSpeed: Float = 1.0f
): List<CommandButton> = buildList {
    // Primary transport slots flanking Play/Pause: Circular -30s and +30s icons.
    add(
        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_30)
            .setSessionCommand(audiobookAutoSeekBackSessionCommand)
            .setDisplayName("Replay 30 seconds") // i18n-ignore: Android Auto accessibility label
            .setSlots(CommandButton.SLOT_BACK)
            .setEnabled(true)
            .build()
    )
    add(
        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
            .setSessionCommand(audiobookSeekForwardSessionCommand)
            .setDisplayName("Forward 30 seconds") // i18n-ignore: Android Auto accessibility label
            .setSlots(CommandButton.SLOT_FORWARD)
            .setEnabled(true)
            .build()
    )
    // Secondary custom buttons expose Previous Chapter, Next Chapter, and Cycle Playback Speed.
    if (hasChapters) {
        add(
            CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                .setSessionCommand(audiobookPreviousChapterSessionCommand)
                .setDisplayName(
                    AndroidAutoStrings.get(R.string.auto_previous_chapter, "Previous chapter")
                )
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .setEnabled(true)
                .build()
        )
        add(
            CommandButton.Builder(CommandButton.ICON_NEXT)
                .setSessionCommand(audiobookNextChapterSessionCommand)
                .setDisplayName(AndroidAutoStrings.get(R.string.auto_next_chapter, "Next chapter"))
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .setEnabled(true)
                .build()
        )
    }
    add(AndroidAutoSpeedController.buildCycleSpeedCommandButton(currentSpeed))
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookAutoPlayerCommands(
    commands: Player.Commands
): Player.Commands = audiobookExternalPlayerCommands(commands).buildUpon()
    .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
    .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
    .remove(Player.COMMAND_SEEK_TO_NEXT)
    .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
    .build()

@androidx.annotation.OptIn(UnstableApi::class)
internal fun androidAutoSessionExtras(): Bundle = Bundle().apply {
    putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, false)
    putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, false)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun dispatchAndroidAutoVehicleSkipKeyCode(
    player: Player,
    keyCode: Int,
    jumpChapters: Boolean = (player as? LagrangeLibrarySessionPlayer)?.isVehicleSkipChaptersEnabled() == true
): Boolean = when (keyCode) {
    android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS,
    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
        if (player is LagrangeLibrarySessionPlayer) {
            if (jumpChapters) player.skipToPreviousChapterOrTrack() else player.seekBackAuto()
        } else {
            player.seekBack()
        }
        true
    }
    android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
        if (player is LagrangeLibrarySessionPlayer) {
            if (jumpChapters) player.skipToNextChapterOrTrack() else player.seekForward()
        } else {
            player.seekForward()
        }
        true
    }
    else -> false
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun handleAndroidAutoMediaButtonEvent(
    session: MediaSession,
    controllerInfo: MediaSession.ControllerInfo,
    intent: android.content.Intent,
    jumpChaptersOverride: Boolean? = null
): Boolean {
    val isAuto = session.isAutoCompanionController(controllerInfo) ||
        session.isAutomotiveController(controllerInfo) ||
        controllerInfo.packageName in KNOWN_AUTOMOTIVE_PACKAGES ||
        session.connectedControllers.any {
            session.isAutoCompanionController(it) ||
                session.isAutomotiveController(it) ||
                it.packageName in KNOWN_AUTOMOTIVE_PACKAGES
        }
    if (!isAuto) return false
    val keyEvent = if (android.os.Build.VERSION.SDK_INT >= 33) {
        intent.getParcelableExtra(android.content.Intent.EXTRA_KEY_EVENT, android.view.KeyEvent::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(android.content.Intent.EXTRA_KEY_EVENT)
    } ?: return false
    if (keyEvent.action != android.view.KeyEvent.ACTION_DOWN) return false
    val player = session.player
    val jumpChapters = jumpChaptersOverride
        ?: ((player as? LagrangeLibrarySessionPlayer)?.isVehicleSkipChaptersEnabled() == true)
    return dispatchAndroidAutoVehicleSkipKeyCode(player, keyEvent.keyCode, jumpChapters)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal class LagrangeLibrarySessionPlayer(
    delegate: Player,
    private val fallbackMetadataProvider: (() -> androidx.media3.common.MediaMetadata?)? = null,
    private val sessionProvider: (() -> ReadiumAudioPlaybackService.Session?)? = null,
    private val scaleBySpeedProvider: (() -> Boolean)? = null,
    private val isAutoConnectedProvider: (() -> Boolean)? = null,
    private val contextProvider: (() -> Context?)? = null,
    private val timelineByChapterProvider: (() -> Boolean)? = null,
    private val vehicleSkipChaptersProvider: (() -> Boolean)? = null
) : ForwardingPlayer(delegate) {
    internal fun isTimelineByChapterEnabled(): Boolean {
        return timelineByChapterProvider?.invoke() == true
    }

    internal fun isVehicleSkipChaptersEnabled(): Boolean =
        vehicleSkipChaptersProvider?.invoke() == true

    @Volatile
    private var suppressNextSetMediaItems = false
    @Volatile
    private var isNotifyingMetadataChange = false
    @Volatile
    private var lastDispatchedTimelineMediaIds: List<String> = emptyList()
    private val sessionListeners = java.util.concurrent.CopyOnWriteArraySet<Player.Listener>()
    private val forwardedListeners = ConcurrentHashMap<Player.Listener, Player.Listener>()

    private var lastObservedChapterIndex = -1
    private val tickHandler = runCatching { android.os.Handler(android.os.Looper.getMainLooper()) }.getOrNull()
    private val chapterTickRunnable = object : Runnable {
        override fun run() {
            if (playbackState == Player.STATE_READY && playWhenReady) {
                val currentIdx = currentMediaItemIndex
                if (currentIdx != lastObservedChapterIndex) {
                    lastObservedChapterIndex = currentIdx
                    notifyTimelineAndMetadataChanged()
                }
                tickHandler?.postDelayed(this, 1000L)
            }
        }
    }

    private fun currentTimelineMediaIds(timeline: Timeline = currentTimeline): List<String> {
        if (timeline.isEmpty) return emptyList()
        val window = Timeline.Window()
        return (0 until timeline.windowCount).map { idx ->
            timeline.getWindow(idx, window).mediaItem.mediaId
        }
    }

    private val delegateStateListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                lastObservedChapterIndex = currentMediaItemIndex
                tickHandler?.post(chapterTickRunnable)
            } else {
                tickHandler?.removeCallbacks(chapterTickRunnable)
            }
            notifyMetadataAndPositionChanged()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            notifyMetadataAndPositionChanged()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (!isNotifyingMetadataChange && reason != Player.DISCONTINUITY_REASON_INTERNAL) {
                notifyMetadataAndPositionChanged()
            }
        }
    }

    init {
        lastDispatchedTimelineMediaIds = currentTimelineMediaIds()
        delegate.addListener(delegateStateListener)
    }

    override fun addListener(listener: Player.Listener) {
        sessionListeners.add(listener)
        // Java default callbacks are not forwarded by Kotlin interface delegation (`by`).
        // Keep these explicit or Media3 can miss playback changes and foreground promotion.
        val filteringListener = object : Player.Listener {
            private var suppressedLastTimelineEvent = false

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) =
                listener.onMediaItemTransition(mediaItem, reason)

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) =
                listener.onTracksChanged(tracks)

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) =
                listener.onMediaMetadataChanged(mediaMetadata)

            override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) =
                listener.onPlaylistMetadataChanged(mediaMetadata)

            override fun onIsLoadingChanged(isLoading: Boolean) =
                listener.onIsLoadingChanged(isLoading)

            @Suppress("DEPRECATION")
            override fun onLoadingChanged(isLoading: Boolean) =
                listener.onLoadingChanged(isLoading)

            override fun onAvailableCommandsChanged(commands: Player.Commands) =
                listener.onAvailableCommandsChanged(commands)

            override fun onTrackSelectionParametersChanged(
                parameters: androidx.media3.common.TrackSelectionParameters
            ) = listener.onTrackSelectionParametersChanged(parameters)

            @Suppress("DEPRECATION")
            override fun onPlayerStateChanged(playWhenReady: Boolean, playbackState: Int) =
                listener.onPlayerStateChanged(playWhenReady, playbackState)

            override fun onPlaybackStateChanged(playbackState: Int) =
                listener.onPlaybackStateChanged(playbackState)

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
                listener.onPlayWhenReadyChanged(playWhenReady, reason)

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) =
                listener.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)

            override fun onIsPlayingChanged(isPlaying: Boolean) =
                listener.onIsPlayingChanged(isPlaying)

            override fun onRepeatModeChanged(repeatMode: Int) =
                listener.onRepeatModeChanged(repeatMode)

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) =
                listener.onShuffleModeEnabledChanged(shuffleModeEnabled)

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) =
                listener.onPlayerError(error)

            override fun onPlayerErrorChanged(error: androidx.media3.common.PlaybackException?) =
                listener.onPlayerErrorChanged(error)

            override fun onPositionDiscontinuity(reason: Int) =
                listener.onPositionDiscontinuity(reason)

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) = listener.onPositionDiscontinuity(oldPosition, newPosition, reason)

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) =
                listener.onPlaybackParametersChanged(playbackParameters)

            override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) =
                listener.onSeekBackIncrementChanged(seekBackIncrementMs)

            override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) =
                listener.onSeekForwardIncrementChanged(seekForwardIncrementMs)

            override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) =
                listener.onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs)

            override fun onAudioSessionIdChanged(audioSessionId: Int) =
                listener.onAudioSessionIdChanged(audioSessionId)

            override fun onAudioAttributesChanged(audioAttributes: androidx.media3.common.AudioAttributes) =
                listener.onAudioAttributesChanged(audioAttributes)

            override fun onVolumeChanged(volume: Float) = listener.onVolumeChanged(volume)

            override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) =
                listener.onSkipSilenceEnabledChanged(skipSilenceEnabled)

            override fun onDeviceInfoChanged(deviceInfo: androidx.media3.common.DeviceInfo) =
                listener.onDeviceInfoChanged(deviceInfo)

            override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) =
                listener.onDeviceVolumeChanged(volume, muted)

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) =
                listener.onVideoSizeChanged(videoSize)

            override fun onSurfaceSizeChanged(width: Int, height: Int) =
                listener.onSurfaceSizeChanged(width, height)

            override fun onRenderedFirstFrame() = listener.onRenderedFirstFrame()

            override fun onCues(cues: List<androidx.media3.common.text.Cue>) = listener.onCues(cues)

            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) = listener.onCues(cueGroup)

            override fun onMetadata(metadata: androidx.media3.common.Metadata) = listener.onMetadata(metadata)

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                val effectiveTimeline = currentTimeline
                val newIds = currentTimelineMediaIds(effectiveTimeline)
                if (
                    reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE &&
                    newIds.isNotEmpty() &&
                    newIds == lastDispatchedTimelineMediaIds
                ) {
                    // Suppress redundant source-duration/buffering timeline updates so
                    // Android Auto does not rebuild the Queue and reset scroll position.
                    suppressedLastTimelineEvent = true
                    return
                }
                suppressedLastTimelineEvent = false
                lastDispatchedTimelineMediaIds = newIds
                listener.onTimelineChanged(effectiveTimeline, reason)
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (suppressedLastTimelineEvent && events.contains(Player.EVENT_TIMELINE_CHANGED)) {
                    suppressedLastTimelineEvent = false
                    val flagBuilder = androidx.media3.common.FlagSet.Builder()
                    for (i in 0 until events.size()) {
                        val event = events.get(i)
                        if (event != Player.EVENT_TIMELINE_CHANGED) {
                            flagBuilder.add(event)
                        }
                    }
                    val filteredFlags = flagBuilder.build()
                    if (filteredFlags.size() > 0) {
                        listener.onEvents(this@LagrangeLibrarySessionPlayer, Player.Events(filteredFlags))
                    }
                    return
                }
                suppressedLastTimelineEvent = false
                listener.onEvents(this@LagrangeLibrarySessionPlayer, events)
            }
        }
        forwardedListeners[listener] = filteringListener
        super.addListener(filteringListener)
    }

    override fun removeListener(listener: Player.Listener) {
        sessionListeners.remove(listener)
        val removed = forwardedListeners.remove(listener) ?: listener
        super.removeListener(removed)
    }

    fun armPrePreparedPlaylistGuard() {
        suppressNextSetMediaItems = true
    }

    private fun actualSpeed(): Float =
        super.getPlaybackParameters().speed.takeIf { it.isFinite() && it > 0f } ?: 1.0f

    private fun isScaled(): Boolean = scaleBySpeedProvider?.invoke() == true

    override fun getPlaybackParameters(): PlaybackParameters {
        val raw = super.getPlaybackParameters()
        // Report 1.0f speed to the MediaSession when speed-scaling is enabled so Android Auto's
        // local timer ticks at 1.0x real-world clock speed rather than multiplying by 1.5x.
        return if (isScaled() && kotlin.math.abs(raw.speed - 1.0f) >= 0.01f) {
            PlaybackParameters(1.0f, raw.pitch)
        } else {
            raw
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        super.setPlaybackSpeed(speed)
        notifyTimelineAndMetadataChanged()
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        super.setPlaybackParameters(playbackParameters)
        notifyTimelineAndMetadataChanged()
    }

    fun notifyMetadataAndPositionChanged() {
        if (isNotifyingMetadataChange) return
        isNotifyingMetadataChange = true
        try {
            val metadata = mediaMetadata
            val pos = currentPosition
            val idx = currentMediaItemIndex
            val posInfo = Player.PositionInfo(
                null,
                idx,
                currentMediaItem,
                null,
                idx,
                pos,
                pos,
                C.INDEX_UNSET,
                C.INDEX_UNSET
            )
            val metaEvents = runCatching {
                Player.Events(
                    androidx.media3.common.FlagSet.Builder()
                        .add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
                        .add(Player.EVENT_MEDIA_METADATA_CHANGED)
                        .add(Player.EVENT_POSITION_DISCONTINUITY)
                        .build()
                )
            }.getOrNull()
            for (listener in sessionListeners) {
                runCatching { listener.onAvailableCommandsChanged(availableCommands) }
                runCatching {
                    listener.onMediaMetadataChanged(metadata)
                    listener.onPositionDiscontinuity(
                        posInfo,
                        posInfo,
                        Player.DISCONTINUITY_REASON_INTERNAL
                    )
                    metaEvents?.let { listener.onEvents(this@LagrangeLibrarySessionPlayer, it) }
                }
            }
        } finally {
            isNotifyingMetadataChange = false
        }
    }

    fun notifyTimelineAndMetadataChanged() {
        if (isNotifyingMetadataChange) return
        isNotifyingMetadataChange = true
        try {
            val timeline = currentTimeline
            lastDispatchedTimelineMediaIds = currentTimelineMediaIds(timeline)
            val metadata = mediaMetadata
            val pos = currentPosition
            val idx = currentMediaItemIndex
            val posInfo = Player.PositionInfo(
                null,
                idx,
                currentMediaItem,
                null,
                idx,
                pos,
                pos,
                C.INDEX_UNSET,
                C.INDEX_UNSET
            )
            val tlEvents = runCatching {
                Player.Events(
                    androidx.media3.common.FlagSet.Builder()
                        .add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
                        .add(Player.EVENT_TIMELINE_CHANGED)
                        .add(Player.EVENT_MEDIA_METADATA_CHANGED)
                        .add(Player.EVENT_POSITION_DISCONTINUITY)
                        .add(Player.EVENT_MEDIA_ITEM_TRANSITION)
                        .build()
                )
            }.getOrNull()
            for (listener in sessionListeners) {
                runCatching { listener.onAvailableCommandsChanged(availableCommands) }
                runCatching {
                    listener.onTimelineChanged(timeline, Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE)
                    listener.onMediaMetadataChanged(metadata)
                    listener.onPositionDiscontinuity(
                        posInfo,
                        posInfo,
                        Player.DISCONTINUITY_REASON_INTERNAL
                    )
                    tlEvents?.let { listener.onEvents(this@LagrangeLibrarySessionPlayer, it) }
                }
            }
        } finally {
            isNotifyingMetadataChange = false
        }
    }

    private fun rawActiveChapterRemainingMs(): Long? {
        val active = sessionProvider?.invoke()
        if (active != null) {
            val chapters = active.book.audioChapters
            val absPos = active.absolutePositionMs().coerceAtLeast(0L)
            val totalMs = active.totalDurationMs().takeIf { it > 0L }
            if (chapters.isNotEmpty()) {
                val ordered = chapters.sortedBy { it.startMs }
                val chapterEndMs = audiobookChapterEndMs(ordered, absPos)
                    ?: totalMs
                if (chapterEndMs != null && chapterEndMs > absPos) {
                    return (chapterEndMs - absPos).coerceAtLeast(0L)
                }
            }
        }
        val bounds = rawActiveBookOrTrackBounds()
        if (bounds != null && bounds.second > bounds.first) {
            return (bounds.second - bounds.first).coerceAtLeast(0L)
        }
        val rawDur = super.getDuration().takeIf { it != C.TIME_UNSET && it > 0L }
        val rawPos = super.getCurrentPosition().coerceAtLeast(0L)
        if (rawDur != null && rawDur > rawPos) {
            return (rawDur - rawPos).coerceAtLeast(0L)
        }
        return null
    }

    private fun shouldFormatAndroidAutoEtaSubtitle(): Boolean =
        isScaled() && (isAutoConnectedProvider?.invoke() ?: true)

    private fun resolveSubtitleOrArtist(baseAuthor: String?): String? {
        if (!shouldFormatAndroidAutoEtaSubtitle()) return baseAuthor
        val rawRemainingMs = rawActiveChapterRemainingMs() ?: return baseAuthor
        if (rawRemainingMs <= 0L) return baseAuthor
        return formatAndroidAutoChapterEtaSubtitle(
            author = baseAuthor,
            rawRemainingMs = rawRemainingMs,
            speed = actualSpeed(),
            context = contextProvider?.invoke()
        ).takeIf { it.isNotBlank() } ?: baseAuthor
    }

    private fun rawActiveBookOrTrackBounds(): Pair<Long, Long>? {
        val active = sessionProvider?.invoke() ?: return null
        val totalMs = active.totalDurationMs().takeIf { it > 0L }
        val absPosMs = active.absolutePositionMs().coerceAtLeast(0L)
        if (active.audioFiles.size < 2 && totalMs != null) {
            return absPosMs.coerceAtMost(totalMs) to totalMs
        }
        val rawTrackDur = super.getDuration().takeIf { it != C.TIME_UNSET && it > 0L }
        val rawTrackPos = super.getCurrentPosition().coerceAtLeast(0L)
        if (rawTrackDur != null) {
            return rawTrackPos.coerceAtMost(rawTrackDur) to rawTrackDur
        }
        if (totalMs != null) {
            return absPosMs.coerceAtMost(totalMs) to totalMs
        }
        return null
    }

    private fun seekRelativeRawMs(deltaMs: Long) {
        val active = sessionProvider?.invoke()
        if (active != null) {
            val totalMs = active.totalDurationMs()
            val targetMs = (active.absolutePositionMs() + deltaMs).coerceAtLeast(0L)
            val clampedMs = if (totalMs > 0L) targetMs.coerceAtMost(totalMs) else targetMs
            active.seekToAbsolutePosition(clampedMs)
            notifyMetadataAndPositionChanged()
            return
        }
        val rawDur = super.getDuration().takeIf { it != C.TIME_UNSET && it > 0L }
        val targetMs = (super.getCurrentPosition().coerceAtLeast(0L) + deltaMs).coerceAtLeast(0L)
        super.seekTo(if (rawDur != null) targetMs.coerceAtMost(rawDur) else targetMs)
        notifyMetadataAndPositionChanged()
    }


    private fun isAutoConnected(): Boolean = isAutoConnectedProvider?.invoke() ?: false

    override fun isCommandAvailable(command: Int): Boolean {
        if (
            command == Player.COMMAND_SEEK_TO_PREVIOUS ||
            command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_TO_NEXT ||
            command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
        ) {
            return !isAutoConnected()
        }
        if (
            command == Player.COMMAND_GET_TIMELINE ||
            command == Player.COMMAND_GET_CURRENT_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_TO_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_BACK ||
            command == Player.COMMAND_SEEK_FORWARD
        ) {
            return true
        }
        return super.isCommandAvailable(command)
    }

    override fun seekBack() {
        seekRelativeRawMs(-AUDIO_SEEK_BACK_INCREMENT_MS)
    }

    fun seekBackAuto() {
        seekRelativeRawMs(-ANDROID_AUTO_SEEK_BACK_INCREMENT_MS)
    }

    override fun seekForward() {
        seekRelativeRawMs(AUDIO_SEEK_FORWARD_INCREMENT_MS)
    }





    override fun isCurrentMediaItemSeekable(): Boolean {
        if (sessionProvider?.invoke() != null) return true
        val dur = super.getDuration()
        if (dur != C.TIME_UNSET && dur > 0L) return true
        return super.isCurrentMediaItemSeekable()
    }

    override fun isCurrentMediaItemLive(): Boolean = false

    override fun isCurrentMediaItemDynamic(): Boolean = false

    override fun getMediaMetadata(): androidx.media3.common.MediaMetadata {
        val base = super.getMediaMetadata()
        val fallback = fallbackMetadataProvider?.invoke()
        val active = sessionProvider?.invoke()
        val builder = base.buildUpon()

        val rawTitle = if (!base.title.isNullOrBlank()) {
            base.title.toString()
        } else {
            fallback?.title?.toString()
        }
        if (!rawTitle.isNullOrBlank()) {
            builder.setTitle(rawTitle.sanitizeAudiobookTitle())
        }
        if (base.artworkUri == null && fallback?.artworkUri != null) {
            builder.setArtworkUri(fallback.artworkUri)
        }
        if (base.artworkData == null && fallback?.artworkData != null) {
            builder.setArtworkData(fallback.artworkData, fallback.artworkDataType)
        }
        val currentDuration = duration
        if (currentDuration != androidx.media3.common.C.TIME_UNSET && currentDuration > 0L) {
            builder.setDurationMs(currentDuration)
        }

        val book = active?.book
        val rawAuthor = base.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: fallback?.artist?.toString()?.takeIf { it.isNotBlank() }
            ?: book?.author ?: ""

        if (book == null) {
            val effectiveArtist = resolveSubtitleOrArtist(rawAuthor)
            if (!effectiveArtist.isNullOrBlank()) {
                builder.setArtist(effectiveArtist)
                if (shouldFormatAndroidAutoEtaSubtitle()) {
                    builder.setSubtitle(effectiveArtist)
                }
            }
            return builder.build()
        }

        val chapters = book.audioChapters
        val bookTitle = runCatching { book.javaClass.getMethod("getTitle").invoke(book) as? String }.getOrNull()?.takeIf { it.isNotBlank() } ?: book.title

        builder.setTitle(bookTitle.sanitizeAudiobookTitle()).setAlbumTitle(bookTitle)

        val baseSecondary = if (isTimelineByChapterEnabled() && chapters.isNotEmpty()) {
            val absPos = active.absolutePositionMs().coerceAtLeast(0L)
            val currentIdx = chapters.indexOfLast { it.startMs <= absPos + 1_000L }
            val chapTitle = if (currentIdx >= 0) {
                chapters[currentIdx].title ?: "Chapter ${currentIdx + 1}"
            } else {
                rawTitle?.takeIf { it.isNotBlank() } ?: "Chapter 1"
            }
            if (rawAuthor.isNotBlank()) "$chapTitle - $rawAuthor" else chapTitle
        } else {
            rawAuthor
        }
        
        val effectiveSecondary = resolveSubtitleOrArtist(baseSecondary)
        if (!effectiveSecondary.isNullOrBlank()) {
            builder.setSubtitle(effectiveSecondary).setArtist(effectiveSecondary)
        }
        return builder.build()
    }

    override fun getCurrentMediaItemIndex(): Int {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val absPos = active.absolutePositionMs().coerceAtLeast(0L)
            val currentIdx = chapters.indexOfLast { it.startMs <= absPos + 1_000L }
            return if (currentIdx >= 0) currentIdx else 0
        }
        return super.getCurrentMediaItemIndex()
    }

    override fun getCurrentPeriodIndex(): Int {
        val active = sessionProvider?.invoke()
        if (!active?.book?.audioChapters.isNullOrEmpty()) {
            return currentMediaItemIndex
        }
        return super.getCurrentPeriodIndex()
    }

    override fun getCurrentMediaItem(): androidx.media3.common.MediaItem? {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val idx = currentMediaItemIndex.coerceIn(chapters.indices)
            return getMediaItemAt(idx)
        }
        return super.getCurrentMediaItem()
    }

    override fun getNextMediaItemIndex(): Int {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val next = currentMediaItemIndex + 1
            return if (next < chapters.size) next else androidx.media3.common.C.INDEX_UNSET
        }
        return super.getNextMediaItemIndex()
    }

    override fun getPreviousMediaItemIndex(): Int {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val prev = currentMediaItemIndex - 1
            return if (prev >= 0) prev else androidx.media3.common.C.INDEX_UNSET
        }
        return super.getPreviousMediaItemIndex()
    }

    override fun getContentPosition(): Long {
        val active = sessionProvider?.invoke()
        if (!active?.book?.audioChapters.isNullOrEmpty() || isScaled()) {
            return currentPosition
        }
        return super.getContentPosition()
    }

    override fun getContentDuration(): Long {
        val active = sessionProvider?.invoke()
        if (!active?.book?.audioChapters.isNullOrEmpty() || isScaled()) {
            return duration
        }
        return super.getContentDuration()
    }

    override fun getMediaItemCount(): Int {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            return chapters.size
        }
        return super.getMediaItemCount()
    }

    override fun getMediaItemAt(index: Int): androidx.media3.common.MediaItem {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            if (index in chapters.indices) {
                val chap = chapters[index]
                val chapId = "chap_$index"
                return androidx.media3.common.MediaItem.Builder()
                    .setMediaId(chapId)
                    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(chap.title ?: "Chapter ${index + 1}")
                        .build())
                    .build()
            }
        }
        return super.getMediaItemAt(index)
    }

    override fun getDuration(): Long {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            if (isTimelineByChapterEnabled()) {
                val idx = currentMediaItemIndex
                if (idx in chapters.indices) {
                    val chap = chapters[idx]
                    val nextStart = if (idx + 1 < chapters.size) chapters[idx + 1].startMs else active.totalDurationMs()
                    val dur = (nextStart - chap.startMs).coerceAtLeast(0L)
                    return if (isScaled()) scaleAudioTimeMs(dur, actualSpeed(), true) else dur
                }
            } else {
                val totalMs = active.totalDurationMs()
                return if (isScaled()) scaleAudioTimeMs(totalMs, actualSpeed(), true) else totalMs
            }
        }
        val raw = super.getDuration()
        if (raw == androidx.media3.common.C.TIME_UNSET || raw < 0L) return raw
        return if (isScaled()) scaleAudioTimeMs(raw, actualSpeed(), true) else raw
    }

    override fun getCurrentPosition(): Long {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val absPos = active.absolutePositionMs().coerceAtLeast(0L)
            if (isTimelineByChapterEnabled()) {
                val idx = currentMediaItemIndex
                if (idx in chapters.indices) {
                    val chapPos = (absPos - chapters[idx].startMs).coerceAtLeast(0L)
                    return if (isScaled()) scaleAudioTimeMs(chapPos, actualSpeed(), true) else chapPos
                }
            } else {
                return if (isScaled()) scaleAudioTimeMs(absPos, actualSpeed(), true) else absPos
            }
        }
        val raw = super.getCurrentPosition().coerceAtLeast(0L)
        return if (isScaled()) scaleAudioTimeMs(raw, actualSpeed(), true) else raw
    }

    override fun getPlaylistMetadata(): androidx.media3.common.MediaMetadata {
        val active = sessionProvider?.invoke()
        if (!active?.book?.audioChapters.isNullOrEmpty()) {
            return androidx.media3.common.MediaMetadata.Builder()
                .setTitle(AndroidAutoStrings.get(R.string.auto_chapters_header, "Chapters"))
                .build()
        }
        return super.getPlaylistMetadata()
    }

    override fun getCurrentTimeline(): Timeline {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val byChapter = isTimelineByChapterEnabled()
            val totalMs = active.totalDurationMs()
            val speed = actualSpeed()
            val scaled = isScaled()
            val currentPosMs = active.absolutePositionMs().coerceAtLeast(0L)
            val activeChapterIdx = chapters.indexOfLast { it.startMs <= currentPosMs }.coerceAtLeast(0)
            val coverUri = contextProvider?.invoke()?.packageName?.let { pkg ->
                androidAutoCoverUri(pkg, active.book.id, active.book.libraryId)
            }
            val activeBookSubtitle = listOfNotNull(
                active.book.title.takeIf { it.isNotBlank() },
                active.book.author?.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            
            return object : Timeline() {
                override fun getWindowCount(): Int = chapters.size

                override fun getWindow(
                    windowIndex: Int,
                    window: Window,
                    defaultPositionProjectionUs: Long
                ): Window {
                    val chapter = chapters[windowIndex]
                    val nextStart = if (windowIndex + 1 < chapters.size) chapters[windowIndex + 1].startMs else totalMs
                    val durMs = if (byChapter) (nextStart - chapter.startMs).coerceAtLeast(0L) else totalMs
                    val effectiveDurMs = if (scaled) scaleAudioTimeMs(durMs, speed, true) else durMs
                    val chapId = "chap_$windowIndex"
                    
                    window.set(
                        chapId,
                        androidx.media3.common.MediaItem.Builder()
                            .setMediaId(chapId)
                            .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                                .setTitle(
                                    chapter.title.sanitizeAudiobookTitle().ifBlank {
                                        AndroidAutoStrings.get(
                                            R.string.auto_chapter_fallback,
                                            "Chapter ${windowIndex + 1}",
                                            windowIndex + 1
                                        )
                                    }
                                )
                                .setSubtitle(
                                    if (windowIndex == activeChapterIdx && activeBookSubtitle.isNotBlank()) {
                                        activeBookSubtitle
                                    } else {
                                        formatAndroidAutoTimestamp(chapter.startMs.coerceAtLeast(0L))
                                    }
                                )
                                .apply { if (coverUri != null) setArtworkUri(coverUri) }
                                .build())
                            .build(),
                        null,
                        androidx.media3.common.C.TIME_UNSET,
                        androidx.media3.common.C.TIME_UNSET,
                        androidx.media3.common.C.TIME_UNSET,
                        true,
                        false,
                        null,
                        0L,
                        androidx.media3.common.C.msToUs(effectiveDurMs),
                        windowIndex,
                        windowIndex,
                        0L
                    )
                    return window
                }

                override fun getPeriodCount(): Int = chapters.size

                override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period {
                    val chapter = chapters[periodIndex]
                    val nextStart = if (periodIndex + 1 < chapters.size) chapters[periodIndex + 1].startMs else totalMs
                    val durMs = if (byChapter) (nextStart - chapter.startMs).coerceAtLeast(0L) else totalMs
                    val effectiveDurMs = if (scaled) scaleAudioTimeMs(durMs, speed, true) else durMs
                    val chapId = if (setIds) "chap_$periodIndex" else null
                    
                    period.set(
                        chapId,
                        chapId,
                        periodIndex,
                        androidx.media3.common.C.msToUs(effectiveDurMs),
                        0L
                    )
                    return period
                }

                override fun getIndexOfPeriod(uid: Any): Int {
                    if (uid is String && uid.startsWith("chap_")) {
                        val num = uid.replace("chap_", "")
                        return if (num.all { it.isDigit() }) num.toIntOrNull() ?: androidx.media3.common.C.INDEX_UNSET else androidx.media3.common.C.INDEX_UNSET
                    }
                    return androidx.media3.common.C.INDEX_UNSET
                }

                override fun getUidOfPeriod(periodIndex: Int): Any {
                    return "chap_$periodIndex"
                }
            }
        }
        
        val baseTimeline = super.getCurrentTimeline()
        if (baseTimeline.isEmpty) return baseTimeline
        val currentIdx = super.getCurrentMediaItemIndex()
        val rawDur = super.getDuration()
        val effectiveDurationMs = if (rawDur != androidx.media3.common.C.TIME_UNSET && rawDur > 0L) {
            if (isScaled()) scaleAudioTimeMs(rawDur, actualSpeed(), true) else rawDur
        } else {
            return baseTimeline
        }
        val effectiveDurationUs = androidx.media3.common.C.msToUs(effectiveDurationMs)
        
        return object : Timeline() {
            override fun getWindowCount(): Int = baseTimeline.windowCount

            override fun getWindow(
                windowIndex: Int,
                window: Window,
                defaultPositionProjectionUs: Long
            ): Window {
                baseTimeline.getWindow(windowIndex, window, defaultPositionProjectionUs)
                if (windowIndex == currentIdx) {
                    window.durationUs = effectiveDurationUs
                    window.isSeekable = true
                    window.isDynamic = false
                    currentMediaItem?.let { window.mediaItem = it }
                } else if (isScaled() && window.durationUs != androidx.media3.common.C.TIME_UNSET && window.durationUs > 0L) {
                    window.durationUs = scaleAudioTimeMs(window.durationUs / 1_000L, actualSpeed(), true) * 1_000L
                    window.isSeekable = true
                }
                return window
            }

            override fun getPeriodCount(): Int = baseTimeline.periodCount

            override fun getPeriod(
                periodIndex: Int,
                period: Period,
                setIds: Boolean
            ): Period {
                baseTimeline.getPeriod(periodIndex, period, setIds)
                if (period.windowIndex == currentIdx) {
                    period.durationUs = effectiveDurationUs
                } else if (isScaled() && period.durationUs != androidx.media3.common.C.TIME_UNSET && period.durationUs > 0L) {
                    period.durationUs = scaleAudioTimeMs(period.durationUs / 1_000L, actualSpeed(), true) * 1_000L
                }
                return period
            }

            override fun getIndexOfPeriod(uid: Any): Int = baseTimeline.getIndexOfPeriod(uid)

            override fun getUidOfPeriod(periodIndex: Int): Any = baseTimeline.getUidOfPeriod(periodIndex)
        }
    }

    override fun seekTo(positionMs: Long) {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        val unscaledTargetMs = unscaleAudioTimeMs(positionMs.coerceAtLeast(0L), actualSpeed(), isScaled())
        
        if (!chapters.isNullOrEmpty()) {
            val newAbsPos = if (isTimelineByChapterEnabled()) {
                val idx = currentMediaItemIndex
                if (idx in chapters.indices) chapters[idx].startMs + unscaledTargetMs else unscaledTargetMs
            } else {
                unscaledTargetMs
            }
            active.seekToAbsolutePosition(newAbsPos.coerceAtMost(active.totalDurationMs()))
            notifyMetadataAndPositionChanged()
            return
        }

        if (active != null) {
            val totalMs = active.totalDurationMs()
            val clampedTargetMs = if (totalMs > 0L) {
                unscaledTargetMs.coerceIn(0L, totalMs)
            } else {
                unscaledTargetMs
            }
            active.seekToAbsolutePosition(clampedTargetMs)
            notifyMetadataAndPositionChanged()
            return
        }
        super.seekTo(unscaledTargetMs)
        notifyMetadataAndPositionChanged()
    }

    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            val idx = mediaItemIndex.coerceIn(chapters.indices)
            active.seekToAbsolutePosition(chapters[idx].startMs)
            notifyMetadataAndPositionChanged()
            return
        }
        
        if (mediaItemIndex == currentMediaItemIndex) {
            seekTo(0L)
            return
        }
        super.seekTo(mediaItemIndex, 0L)
        notifyMetadataAndPositionChanged()
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        val active = sessionProvider?.invoke()
        val chapters = active?.book?.audioChapters
        if (!chapters.isNullOrEmpty()) {
            if (positionMs == androidx.media3.common.C.TIME_UNSET) {
                val idx = mediaItemIndex.coerceIn(chapters.indices)
                active.seekToAbsolutePosition(chapters[idx].startMs)
                notifyMetadataAndPositionChanged()
            } else {
                val idx = mediaItemIndex.coerceIn(chapters.indices)
                val chap = chapters[idx]
                val unscaledTargetMs = unscaleAudioTimeMs(positionMs.coerceAtLeast(0L), actualSpeed(), isScaled())
                val newAbsPos = if (isTimelineByChapterEnabled()) {
                    chap.startMs + unscaledTargetMs
                } else {
                    unscaledTargetMs
                }
                active.seekToAbsolutePosition(newAbsPos.coerceAtMost(active.totalDurationMs()))
                notifyMetadataAndPositionChanged()
            }
            return
        }

        if (positionMs == androidx.media3.common.C.TIME_UNSET) {
            if (mediaItemIndex != currentMediaItemIndex && mediaItemIndex in 0 until mediaItemCount) {
                super.seekTo(mediaItemIndex, 0L)
                notifyMetadataAndPositionChanged()
            } else {
                seekTo(0L)
            }
            return
        }
        if (mediaItemIndex == currentMediaItemIndex) {
            seekTo(positionMs)
            return
        }
        val unscaledTargetMs = unscaleAudioTimeMs(positionMs.coerceAtLeast(0L), actualSpeed(), isScaled())
        super.seekTo(mediaItemIndex, unscaledTargetMs)
        notifyMetadataAndPositionChanged()
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
        if (suppressNextSetMediaItems) {
            suppressNextSetMediaItems = false
            return
        }
        super.setMediaItems(mediaItems, resetPosition)
    }

    override fun setMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ) {
        if (suppressNextSetMediaItems) {
            suppressNextSetMediaItems = false
            return
        }
        super.setMediaItems(mediaItems, startIndex, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem) {
        if (suppressNextSetMediaItems) {
            suppressNextSetMediaItems = false
            return
        }
        super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        if (suppressNextSetMediaItems) {
            suppressNextSetMediaItems = false
            return
        }
        super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        if (suppressNextSetMediaItems) {
            suppressNextSetMediaItems = false
            return
        }
        super.setMediaItem(mediaItem, resetPosition)
    }

    override fun prepare() {
        if (playbackState == Player.STATE_IDLE) {
            super.prepare()
        }
    }

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_GET_TIMELINE)
            .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_FORWARD)
            .apply {
                if (isAutoConnected()) {
                    remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                    remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    remove(Player.COMMAND_SEEK_TO_NEXT)
                    remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                } else {
                    add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    add(Player.COMMAND_SEEK_TO_NEXT)
                    add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                }
            }
            .build()

    override fun hasPreviousMediaItem(): Boolean = !isAutoConnected()

    override fun hasNextMediaItem(): Boolean = !isAutoConnected()

    override fun seekToPreviousMediaItem() {
        if (isAutoConnected()) {
            if (isVehicleSkipChaptersEnabled()) skipToPreviousChapterOrTrack() else seekBackAuto()
        } else {
            seekBack()
        }
    }

    override fun seekToNextMediaItem() {
        if (isAutoConnected() && isVehicleSkipChaptersEnabled()) {
            skipToNextChapterOrTrack()
        } else {
            seekForward()
        }
    }

    override fun seekToPrevious() {
        if (isAutoConnected()) {
            if (isVehicleSkipChaptersEnabled()) skipToPreviousChapterOrTrack() else seekBackAuto()
        } else {
            seekBack()
        }
    }

    override fun seekToNext() {
        if (isAutoConnected() && isVehicleSkipChaptersEnabled()) {
            skipToNextChapterOrTrack()
        } else {
            seekForward()
        }
    }

    fun skipToPreviousChapterOrTrack() {
        val active = sessionProvider?.invoke()
        if (active != null) {
            val chapters = active.book.audioChapters
            val absPos = active.absolutePositionMs()
            if (chapters.isNotEmpty()) {
                val currentIdx = chapters.indexOfLast { it.startMs <= absPos + 1_000L }
                val targetMs = when {
                    currentIdx < 0 -> 0L
                    absPos - chapters[currentIdx].startMs > 5_000L -> chapters[currentIdx].startMs
                    currentIdx > 0 -> chapters[currentIdx - 1].startMs
                    else -> 0L
                }
                active.seekToAbsolutePosition(targetMs)
                notifyMetadataAndPositionChanged()
                return
            }
        }
        if ((active != null && active.audioFiles.size > 1) || super.getMediaItemCount() > 1) {
            val filePos = super.getCurrentPosition().coerceAtLeast(0L)
            val currentItemIdx = super.getCurrentMediaItemIndex()
            if (filePos > 5_000L) {
                super.seekTo(currentItemIdx, 0L)
            } else if (currentItemIdx > 0) {
                super.seekTo(currentItemIdx - 1, 0L)
            } else {
                super.seekTo(0, 0L)
            }
            notifyMetadataAndPositionChanged()
            return
        }
        super.seekToPrevious()
    }

    fun skipToNextChapterOrTrack() {
        val active = sessionProvider?.invoke()
        if (active != null) {
            val chapters = active.book.audioChapters
            val absPos = active.absolutePositionMs()
            if (chapters.isNotEmpty()) {
                val nextChapter = chapters.firstOrNull { it.startMs > absPos + 1_500L }
                if (nextChapter != null) {
                    active.seekToAbsolutePosition(nextChapter.startMs)
                    notifyMetadataAndPositionChanged()
                }
                return
            }
        }
        if ((active != null && active.audioFiles.size > 1) || super.getMediaItemCount() > 1) {
            val nextItemIdx = super.getCurrentMediaItemIndex() + 1
            if (nextItemIdx < super.getMediaItemCount()) {
                super.seekTo(nextItemIdx, 0L)
                notifyMetadataAndPositionChanged()
            }
            return
        }
        super.seekToNext()
    }
}

private fun <T> CoroutineScope.futureResult(
    block: suspend CoroutineScope.() -> T
): ListenableFuture<T> {
    val future = SettableFuture.create<T>()
    val job = launch {
        try {
            future.set(block())
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            future.cancel(false)
            throw cancelled
        } catch (error: Throwable) {
            future.setException(error)
        }
    }
    future.addListener(
        {
            if (future.isCancelled) {
                job.cancel()
            }
        },
        MoreExecutors.directExecutor()
    )
    return future
}

private fun <T> paginateAndroidAutoSpecs(
    items: List<T>,
    page: Int,
    pageSize: Int
): List<T> {
    if (page < 0 || pageSize <= 0 || pageSize == Int.MAX_VALUE) return items
    val fromIndex = (page.toLong() * pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
    val toIndex = (fromIndex.toLong() + pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
    return if (fromIndex >= toIndex) emptyList() else items.subList(fromIndex, toIndex)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun handleAudiobookCustomCommand(
    session: MediaSession,
    service: ReadiumAudioPlaybackService?,
    customCommand: SessionCommand
): ListenableFuture<SessionResult>? {
    val action = customCommand.customAction
    return when {
        customCommand == audiobookSeekBackSessionCommand -> {
            session.player.seekBack()
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        customCommand == audiobookAutoSeekBackSessionCommand -> {
            val player = session.player
            if (player is LagrangeLibrarySessionPlayer) player.seekBackAuto() else player.seekBack()
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        customCommand == audiobookSeekForwardSessionCommand -> {
            session.player.seekForward()
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        customCommand == audiobookPreviousChapterSessionCommand -> {
            val player = session.player as? LagrangeLibrarySessionPlayer
            if (player != null) {
                player.skipToPreviousChapterOrTrack()
            } else {
                service?.skipActiveChapter(-1)
            }
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        customCommand == audiobookNextChapterSessionCommand -> {
            val player = session.player as? LagrangeLibrarySessionPlayer
            if (player != null) {
                player.skipToNextChapterOrTrack()
            } else {
                service?.skipActiveChapter(1)
            }
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        action == AndroidAutoSpeedController.ACTION_CYCLE_SPEED -> {
            val svc = service ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            val currentSpeed = svc.activeSession()?.player?.playbackParameters?.speed
                ?.takeIf { it > 0f }
                ?: AppPreferencesStore(svc).readAudioPlaybackSpeed()
            val nextPreset = AndroidAutoSpeedController.findNextPreset(currentSpeed)
            svc.applyAndroidAutoPlaybackSpeed(nextPreset.speed)
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        else -> null
    }
}

internal val KNOWN_AUTOMOTIVE_PACKAGES = setOf(
    "com.google.android.projection.gearhead",
    "com.google.android.googlequicksearchbox",
    "com.android.car.media",
    "com.android.car.carlauncher",
    "com.google.android.carassistant"
)

private val KNOWN_GOOGLE_CERT_SHA256 = setOf(
    "fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf",
    "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83",
    "3d7a1223019aa39d9ea0e3436ab7c0896bfb4fb679f4de5fe7c23f326c8f994a",
    "7ce83c1b71f3d572fed04c8d40c5cb10ff75e6d87d9df6fbd53f0468c2905053"
)

private fun isTrustedSystemOrSelfUid(uid: Int, isTrusted: Boolean): Boolean {
    if (isTrusted) return true
    if (uid == android.os.Process.SYSTEM_UID || uid == android.os.Process.BLUETOOTH_UID) return true
    val myUid = runCatching { android.os.Process.myUid() }.getOrDefault(-1)
    return myUid > 0 && uid == myUid
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun isAcceptedAudiobookController(
    session: MediaSession,
    service: ReadiumAudioPlaybackService?,
    controller: MediaSession.ControllerInfo
): Boolean {
    if (isTrustedSystemOrSelfUid(controller.uid, controller.isTrusted)) {
        return true
    }
    if (session.isAutoCompanionController(controller) ||
        session.isAutomotiveController(controller)
    ) {
        return true
    }
    val context = service?.applicationContext ?: return false
    val pkg = controller.packageName
    if (pkg == context.packageName) return true
    if (pkg in KNOWN_AUTOMOTIVE_PACKAGES && isSystemOrGoogleSignedPackage(context, pkg)) {
        return true
    }
    return false
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun isAuthorizedBrowseOrPlaybackController(
    service: ReadiumAudioPlaybackService?,
    controller: MediaSession.ControllerInfo
): Boolean {
    val session = service?.mediaLibrarySession
    if (session != null) {
        return isAcceptedAudiobookController(session, service, controller)
    }
    if (isTrustedSystemOrSelfUid(controller.uid, controller.isTrusted)) {
        return true
    }
    val context = service?.applicationContext ?: return false
    val pkg = controller.packageName
    return pkg == context.packageName ||
        (pkg in KNOWN_AUTOMOTIVE_PACKAGES && isSystemOrGoogleSignedPackage(context, pkg))
}

private fun isSystemOrGoogleSignedPackage(
    context: android.content.Context,
    packageName: String
): Boolean {
    val pm = context.packageManager
    val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull() ?: return false
    val isSystem = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 ||
        (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    if (isSystem) return true

    val signatures = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(
                packageName,
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signingInfo = info.signingInfo
            if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, android.content.pm.PackageManager.GET_SIGNATURES).signatures
        }
    }.getOrNull() ?: return false

    val md = java.security.MessageDigest.getInstance("SHA-256")
    return signatures.any { sig ->
        val hex = md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        hex in KNOWN_GOOGLE_CERT_SHA256
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onGetAndroidAutoLibraryRoot(
    service: ReadiumAudioPlaybackService?,
    browser: MediaSession.ControllerInfo,
    params: MediaLibraryService.LibraryParams?
): ListenableFuture<LibraryResult<MediaItem>> {
    if (!isAuthorizedBrowseOrPlaybackController(service, browser)) {
        return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
    }
    val svc = service
        ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_INVALID_STATE))
    val rootExtras = Bundle().apply {
        putInt(
            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        )
        putInt(
            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        )
        putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
    }
    val responseParams = MediaLibraryService.LibraryParams.Builder()
        .setExtras(rootExtras)
        .setRecent(params?.isRecent == true)
        .setOffline(params?.isOffline == true)
        .setSuggested(params?.isSuggested == true)
        .build()
    val rootItem = if (params?.isRecent == true) {
        AndroidAutoNodeSpec(
            mediaId = ANDROID_AUTO_TAB_CONTINUE_ID,
            title = AndroidAutoStrings.get(
                R.string.auto_group_continue_listening,
                "Continue Listening"
            ),
            isBrowsable = true,
            isPlayable = false
        ).toMediaItem(svc.packageName)
    } else {
        buildAndroidAutoRootNodeSpec().toMediaItem(svc.packageName)
    }
    return Futures.immediateFuture(LibraryResult.ofItem(rootItem, responseParams))
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onGetAndroidAutoChildren(
    service: ReadiumAudioPlaybackService?,
    browser: MediaSession.ControllerInfo,
    parentId: String,
    page: Int,
    pageSize: Int,
    params: MediaLibraryService.LibraryParams?
): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
    if (!isAuthorizedBrowseOrPlaybackController(service, browser)) {
        return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
    }
    val svc = service
        ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_INVALID_STATE))
    return svc.libraryScope.futureResult {
        val specs = AndroidAutoCatalogBridge.getInstance(svc).resolveChildren(
            parentId = parentId,
            serviceSession = svc.activeSession()
        )
        val pagedSpecs = paginateAndroidAutoSpecs(specs, page, pageSize)
        val items = pagedSpecs.map { spec ->
            spec.toMediaItem(svc.packageName).also { item ->
                grantAndroidAutoCoverUriPermission(
                    svc,
                    browser.packageName,
                    item.mediaMetadata.artworkUri
                )
            }
        }
        LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onGetAndroidAutoItem(
    service: ReadiumAudioPlaybackService?,
    browser: MediaSession.ControllerInfo,
    mediaId: String
): ListenableFuture<LibraryResult<MediaItem>> {
    if (!isAuthorizedBrowseOrPlaybackController(service, browser)) {
        return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
    }
    val svc = service
        ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_INVALID_STATE))
    return svc.libraryScope.futureResult {
        val spec = AndroidAutoCatalogBridge.getInstance(svc).resolveItem(mediaId)
            ?: return@futureResult LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        val item = spec.toMediaItem(svc.packageName)
        grantAndroidAutoCoverUriPermission(
            svc,
            browser.packageName,
            item.mediaMetadata.artworkUri
        )
        LibraryResult.ofItem(item, null)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onSearchAndroidAuto(
    session: MediaLibraryService.MediaLibrarySession,
    service: ReadiumAudioPlaybackService?,
    browser: MediaSession.ControllerInfo,
    query: String,
    params: MediaLibraryService.LibraryParams?
): ListenableFuture<LibraryResult<Void>> {
    if (!isAcceptedAudiobookController(session, service, browser)) {
        return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
    }
    val svc = service
        ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_INVALID_STATE))
    return svc.libraryScope.futureResult {
        val results = AndroidAutoCatalogBridge.getInstance(svc).search(query)
        session.notifySearchResultChanged(browser, query, results.size, params)
        LibraryResult.ofVoid(params)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onGetAndroidAutoSearchResult(
    service: ReadiumAudioPlaybackService?,
    browser: MediaSession.ControllerInfo,
    query: String,
    page: Int,
    pageSize: Int,
    params: MediaLibraryService.LibraryParams?
): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
    if (!isAuthorizedBrowseOrPlaybackController(service, browser)) {
        return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
    }
    val svc = service
        ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_INVALID_STATE))
    return svc.libraryScope.futureResult {
        val results = AndroidAutoCatalogBridge.getInstance(svc)
            .search(query)
            .map { bookToAndroidAutoNodeSpec(it) }
        val paged = paginateAndroidAutoSpecs(results, page, pageSize)
        val items = paged.map { spec ->
            spec.toMediaItem(svc.packageName).also { item ->
                grantAndroidAutoCoverUriPermission(
                    svc,
                    browser.packageName,
                    item.mediaMetadata.artworkUri
                )
            }
        }
        LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onAddAndroidAutoMediaItems(
    service: ReadiumAudioPlaybackService?,
    controller: MediaSession.ControllerInfo,
    mediaItems: List<MediaItem>
): ListenableFuture<List<MediaItem>> {
    if (!isAuthorizedBrowseOrPlaybackController(service, controller)) {
        return Futures.immediateFuture(emptyList())
    }
    val svc = service ?: return Futures.immediateFuture(mediaItems)
    return svc.libraryScope.futureResult {
        svc.handleAndroidAutoSetMediaItems(
            controller = controller,
            mediaItems = mediaItems,
            startIndex = C.INDEX_UNSET,
            startPositionMs = C.TIME_UNSET
        ).mediaItems
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onSetAndroidAutoMediaItems(
    service: ReadiumAudioPlaybackService?,
    browser: MediaSession.ControllerInfo,
    mediaItems: List<MediaItem>,
    startIndex: Int,
    startPositionMs: Long
): ListenableFuture<MediaItemsWithStartPosition> {
    if (!isAuthorizedBrowseOrPlaybackController(service, browser)) {
        return Futures.immediateFuture(MediaItemsWithStartPosition(emptyList(), 0, 0L))
    }
    val svc = service
        ?: return Futures.immediateFuture(
            MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
        )
    return svc.libraryScope.futureResult {
        svc.handleAndroidAutoSetMediaItems(
            controller = browser,
            mediaItems = mediaItems,
            startIndex = startIndex,
            startPositionMs = startPositionMs
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun onAndroidAutoPlaybackResumption(
    service: ReadiumAudioPlaybackService?,
    controller: MediaSession.ControllerInfo
): ListenableFuture<MediaItemsWithStartPosition> {
    if (!isAuthorizedBrowseOrPlaybackController(service, controller)) {
        return Futures.immediateFailedFuture(
            SecurityException("Unauthorized media controller")
        )
    }
    val svc = service
        ?: return Futures.immediateFailedFuture(
            IllegalStateException("Audiobook service is unavailable")
        )
    return svc.libraryScope.futureResult {
        svc.handleAndroidAutoPlaybackResumption(controller = controller)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun buildActiveSessionFallbackMediaMetadata(
    current: ReadiumAudioPlaybackService.Session?,
    packageName: String
): androidx.media3.common.MediaMetadata? {
    val session = current ?: return null
    val book = session.activeBookSummary()
    val builder = androidx.media3.common.MediaMetadata.Builder()
        .setTitle(book.title.sanitizeAudiobookTitle())
        .setArtist(book.author)
        .setAlbumTitle((book.seriesName ?: book.title).sanitizeAudiobookTitle())
    if (book.id.isNotBlank()) {
        builder.setArtworkUri(androidAutoCoverUri(packageName, book.id, book.libraryId))
    }
    session.cachedCoverBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
        builder.setArtworkData(
            bytes,
            androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER
        )
    }
    return builder.build()
}

internal fun grantBookCoverPermissions(
    service: ReadiumAudioPlaybackService,
    book: BookSummary
) {
    if (book.id.isNotBlank()) {
        val coverUri = androidAutoCoverUri(service.packageName, book.id, book.libraryId)
        grantAndroidAutoCoverUriPermission(
            service,
            "com.google.android.projection.gearhead",
            coverUri
        )
        grantAndroidAutoCoverUriPermission(
            service,
            "com.android.systemui",
            coverUri
        )
    }
}

internal fun preloadSessionCoverBytes(
    service: ReadiumAudioPlaybackService,
    session: ReadiumAudioPlaybackService.Session,
    isCurrentSession: () -> Boolean
) {
    val book = session.book
    if (book.id.isNotBlank()) {
        service.libraryScope.launch(Dispatchers.IO) {
            val bytes = AndroidAutoCatalogBridge.getInstance(service)
                .loadCoverBytes(book.id, book.libraryId)
            if (bytes != null && bytes.isNotEmpty() && isCurrentSession()) {
                session.cachedCoverBytes = bytes
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun ReadiumAudioPlaybackService.activeSessionHasChapters(): Boolean {
    val active = activeSession() ?: return false
    return active.book.audioChapters.isNotEmpty() || active.audioFiles.size > 1
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun ReadiumAudioPlaybackService.hasConnectedAndroidAutoController(): Boolean {
    val session = mediaLibrarySession ?: return false
    return session.connectedControllers.any { controller ->
        session.isAutoCompanionController(controller) ||
            session.isAutomotiveController(controller) ||
            controller.packageName in KNOWN_AUTOMOTIVE_PACKAGES
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun ReadiumAudioPlaybackService.skipActiveChapter(direction: Int): Boolean {
    val current = activeSession() ?: return false
    val chapters = current.book.audioChapters
    val targetMs = resolveAndroidAutoChapterSkip(
        chapters = chapters,
        currentPositionMs = current.absolutePositionMs(),
        totalDurationMs = current.totalDurationMs(),
        direction = direction
    ) ?: return false
    current.seekToAbsolutePosition(targetMs)
    return true
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun ReadiumAudioPlaybackService.applyAndroidAutoPlaybackSpeed(speed: Float) {
    val normalized = normalizeAudioPlaybackSpeed(speed)
    AppPreferencesStore(applicationContext).saveAudioPlaybackSpeed(normalized)
    val player = activeSession()?.player ?: librarySessionPlayer
    player?.setPlaybackSpeed(normalized)
    librarySessionPlayer?.notifyTimelineAndMetadataChanged()
    refreshAndroidAutoCustomLayout(normalized)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun ReadiumAudioPlaybackService.refreshAndroidAutoCustomLayout(
    speedOverride: Float? = null,
    hasChaptersOverride: Boolean? = null
) {
    AndroidAutoStrings.attach(this)
    val session = mediaLibrarySession ?: return
    val currentSpeed = speedOverride
        ?: activeSession()?.player?.playbackParameters?.speed?.takeIf { it > 0f }
        ?: AppPreferencesStore(applicationContext).readAudioPlaybackSpeed()
    val hasChapters = hasChaptersOverride ?: activeSessionHasChapters()
    val autoConnected = hasConnectedAndroidAutoController()
    val activeLayout = if (autoConnected) {
        audiobookAutoMediaButtonPreferences(
            hasChapters = hasChapters,
            currentSpeed = currentSpeed
        )
    } else {
        audiobookMediaButtonPreferences(applicationContext)
    }
    val sessionCommands = audiobookAvailableSessionCommands()
    val activePlayerCommands = if (autoConnected) {
        audiobookAutoPlayerCommands(session.player.availableCommands)
    } else {
        audiobookExternalPlayerCommands(session.player.availableCommands)
    }

    session.setSessionExtras(androidAutoSessionExtras())
    session.setMediaButtonPreferences(activeLayout)
    session.connectedControllers.forEach { controller ->
        session.setAvailableCommands(controller, sessionCommands, activePlayerCommands)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal suspend fun ReadiumAudioPlaybackService.handleAndroidAutoSetMediaItems(
    controller: MediaSession.ControllerInfo,
    mediaItems: List<MediaItem>,
    startIndex: Int,
    startPositionMs: Long
): MediaItemsWithStartPosition {
    val firstItem = mediaItems.firstOrNull()
        ?: return MediaItemsWithStartPosition(emptyList(), 0, 0L)
    val bridge = AndroidAutoCatalogBridge.getInstance(this)
    val parsedId = AndroidAutoMediaId.parse(firstItem.mediaId)
    val requestedStartMs = startPositionMs.takeIf { it != C.TIME_UNSET && it > 0L }

    when (parsedId) {
        is AndroidAutoMediaId.Chapter -> {
            val active = activeSession()
            if (active != null && active.book.id == parsedId.bookId) {
                withContext(Dispatchers.Main.immediate) {
                    active.seekToAbsolutePosition(parsedId.startMs)
                    active.player.play()
                }
                return currentSessionMediaItemsWithPosition(controller.packageName)
            }
            bridge.openBookForPlayback(
                bookId = parsedId.bookId,
                preferredFileId = parsedId.fileId,
                overridePositionMs = parsedId.startMs,
                playWhenReady = true
            )
            return currentSessionMediaItemsWithPosition(controller.packageName)
        }

        is AndroidAutoMediaId.Book -> {
            bridge.openBookForPlayback(
                bookId = parsedId.bookId,
                preferredFileId = parsedId.fileId,
                overridePositionMs = requestedStartMs,
                playWhenReady = true
            )
            return currentSessionMediaItemsWithPosition(controller.packageName)
        }

        else -> {
            val searchQuery = firstItem.requestMetadata.searchQuery?.trim().orEmpty()
            val extras = firstItem.requestMetadata.extras
            val titleExtra = extras?.getString(MediaStore.EXTRA_MEDIA_TITLE)
            val artistExtra = extras?.getString(MediaStore.EXTRA_MEDIA_ARTIST)
            val albumExtra = extras?.getString(MediaStore.EXTRA_MEDIA_ALBUM)
            if (
                searchQuery.isNotEmpty() ||
                !titleExtra.isNullOrBlank() ||
                !artistExtra.isNullOrBlank() ||
                !albumExtra.isNullOrBlank()
            ) {
                val matched = bridge.search(
                    query = searchQuery,
                    titleExtra = titleExtra,
                    artistExtra = artistExtra,
                    albumExtra = albumExtra
                ).firstOrNull() ?: bridge.findResumableBook()
                if (matched != null) {
                    bridge.openBookForPlayback(
                        bookId = matched.id,
                        preferredFileId = matched.fileId,
                        overridePositionMs = requestedStartMs,
                        playWhenReady = true
                    )
                    return currentSessionMediaItemsWithPosition(controller.packageName)
                }
            } else {
                val resumable = bridge.findResumableBook()
                if (resumable != null) {
                    bridge.openBookForPlayback(
                        bookId = resumable.id,
                        preferredFileId = resumable.fileId,
                        overridePositionMs = requestedStartMs,
                        playWhenReady = true
                    )
                    return currentSessionMediaItemsWithPosition(controller.packageName)
                }
            }
        }
    }

    return MediaItemsWithStartPosition(mediaItems, startIndex.coerceAtLeast(0), 0L)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal suspend fun ReadiumAudioPlaybackService.handleAndroidAutoPlaybackResumption(
    controller: MediaSession.ControllerInfo,
    isForPlayback: Boolean = true
): MediaItemsWithStartPosition {
    val bridge = AndroidAutoCatalogBridge.getInstance(this)
    val resumable = activeSession()?.book
        ?: bridge.findResumableBook()
        ?: throw IllegalStateException("No resumable audiobook available")

    if (!isForPlayback) {
        val item = bookToAndroidAutoNodeSpec(resumable).toMediaItem(packageName)
        grantAndroidAutoCoverUriPermission(
            this,
            controller.packageName,
            item.mediaMetadata.artworkUri
        )
        return MediaItemsWithStartPosition(
            listOf(item),
            0,
            resumable.progressPositionMs ?: 0L
        )
    }

    bridge.openBookForPlayback(
        bookId = resumable.id,
        preferredFileId = resumable.fileId,
        overridePositionMs = null,
        playWhenReady = true
    )
    return currentSessionMediaItemsWithPosition(controller.packageName)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal suspend fun ReadiumAudioPlaybackService.currentSessionMediaItemsWithPosition(
    controllerPackage: String?
): MediaItemsWithStartPosition = withContext(Dispatchers.Main.immediate) {
    val active = activeSession()
        ?: return@withContext MediaItemsWithStartPosition(emptyList(), 0, 0L)
    mediaLibrarySession?.notifyChildrenChanged(ANDROID_AUTO_TAB_CONTINUE_ID, Int.MAX_VALUE, null)
    mediaLibrarySession?.notifyChildrenChanged(ANDROID_AUTO_ACTIVE_CHAPTERS_ID, Int.MAX_VALUE, null)
    librarySessionPlayer?.notifyTimelineAndMetadataChanged()
    librarySessionPlayer?.armPrePreparedPlaylistGuard()
    val coverUri = androidAutoCoverUri(packageName, active.book.id, active.book.libraryId)
    grantAndroidAutoCoverUriPermission(this@currentSessionMediaItemsWithPosition, controllerPackage, coverUri)
    val player = librarySessionPlayer ?: active.player
    val scaledDurationMs = librarySessionPlayer?.duration?.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0L }
    val items = if (player.mediaItemCount > 0) {
        (0 until player.mediaItemCount).map { index ->
            val raw = player.getMediaItemAt(index)
            val metaBuilder = raw.mediaMetadata.buildUpon()
            if (raw.mediaMetadata.artworkUri == null) {
                metaBuilder.setArtworkUri(coverUri)
                metaBuilder.setAlbumTitle(active.book.seriesName ?: active.book.title)
            }
            if (scaledDurationMs != null) {
                metaBuilder.setDurationMs(scaledDurationMs)
            }
            raw.buildUpon()
                .setMediaMetadata(metaBuilder.build())
                .build()
        }
    } else {
        listOf(bookToAndroidAutoNodeSpec(active.book).toMediaItem(packageName))
    }
    val currentIndex = player.currentMediaItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentPos = (librarySessionPlayer?.currentPosition ?: player.currentPosition).coerceAtLeast(0L)
    MediaItemsWithStartPosition(items, currentIndex, currentPos) // i18n-ignore: AA accessibility label
}

internal fun padAndroidAutoCoverToSquare(bytes: ByteArray): ByteArray {
    if (bytes.isEmpty()) return bytes

    // Fast header check for PNG (width at bytes 16..19, height at bytes 20..23)
    if (bytes.size >= 24 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte()
    ) {
        val headerBuf = java.nio.ByteBuffer.wrap(bytes, 16, 8)
        val pngW = headerBuf.int
        val pngH = headerBuf.int
        if (pngW > 0 && pngH > 0 && pngW == pngH) {
            return bytes
        }
    }

    // 1. Android runtime path (BitmapFactory + Canvas)
    val androidResult = runCatching {
        val boundsOpts = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) return@runCatching null
        if (width == height) return bytes

        val source = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: return@runCatching null
        val srcW = source.width
        val srcH = source.height
        if (srcW <= 0 || srcH <= 0) return@runCatching null
        if (srcW == srcH) return bytes

        val size = maxOf(srcW, srcH)
        val padded = android.graphics.Bitmap.createBitmap(
            size,
            size,
            android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(padded)
        canvas.drawBitmap(source, (size - srcW) / 2f, (size - srcH) / 2f, null)
        val out = java.io.ByteArrayOutputStream()
        val compressed = padded.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        if (padded !== source) source.recycle()
        padded.recycle()
        if (compressed) out.toByteArray().takeIf { it.isNotEmpty() } else null
    }.getOrNull()

    if (androidResult != null) return androidResult

    // 2. Pure-JVM fallback for RGBA PNGs in headless unit tests (uses only java.base / java.util.zip)
    return runCatching { padRgbaPngToSquareFallback(bytes) }.getOrNull() ?: bytes
}

internal fun padRgbaPngToSquareFallback(bytes: ByteArray): ByteArray? {
    if (bytes.size < 33 ||
        bytes[0] != 0x89.toByte() ||
        bytes[1] != 0x50.toByte() ||
        bytes[2] != 0x4E.toByte() ||
        bytes[3] != 0x47.toByte()
    ) return null

    var offset = 8
    var srcW = 0
    var srcH = 0
    val idatOut = java.io.ByteArrayOutputStream()

    while (offset + 8 <= bytes.size) {
        val len = java.nio.ByteBuffer.wrap(bytes, offset, 4).int
        val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
        val dataStart = offset + 8
        if (len < 0 || dataStart + len + 4 > bytes.size) return null
        when (type) {
            "IHDR" -> {
                val buf = java.nio.ByteBuffer.wrap(bytes, dataStart, len)
                srcW = buf.int
                srcH = buf.int
                val bitDepth = buf.get().toInt() and 0xFF
                val colorType = buf.get().toInt() and 0xFF
                if (bitDepth != 8 || colorType != 6) return null
            }
            "IDAT" -> idatOut.write(bytes, dataStart, len)
            "IEND" -> break
        }
        offset = dataStart + len + 4
    }

    if (srcW <= 0 || srcH <= 0) return null
    if (srcW == srcH) return bytes

    val rawRows = java.util.zip.InflaterInputStream(
        java.io.ByteArrayInputStream(idatOut.toByteArray())
    ).use { it.readBytes() }
    val rowStride = 1 + srcW * 4
    if (rawRows.size < rowStride * srcH) return null

    val srcPixels = IntArray(srcW * srcH)
    for (y in 0 until srcH) {
        val rowStart = y * rowStride
        if (rawRows[rowStart].toInt() != 0) return null // Filter 0 (None)
        for (x in 0 until srcW) {
            val px = rowStart + 1 + x * 4
            val r = rawRows[px].toInt() and 0xFF
            val g = rawRows[px + 1].toInt() and 0xFF
            val b = rawRows[px + 2].toInt() and 0xFF
            val a = rawRows[px + 3].toInt() and 0xFF
            srcPixels[y * srcW + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    val size = maxOf(srcW, srcH)
    val left = (size - srcW) / 2
    val top = (size - srcH) / 2
    val dstPixels = IntArray(size * size)
    for (y in 0 until srcH) {
        for (x in 0 until srcW) {
            dstPixels[(top + y) * size + (left + x)] = srcPixels[y * srcW + x]
        }
    }
    return encodeRgbaPng(size, size, dstPixels)
}

internal fun encodeRgbaPng(width: Int, height: Int, argbPixels: IntArray): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

    fun writeChunk(type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        out.write(java.nio.ByteBuffer.allocate(4).putInt(data.size).array())
        out.write(typeBytes)
        out.write(data)
        val crc = java.util.zip.CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        out.write(java.nio.ByteBuffer.allocate(4).putInt(crc).array())
    }

    val ihdr = java.nio.ByteBuffer.allocate(13)
        .putInt(width)
        .putInt(height)
        .put(8.toByte()) // 8-bit depth
        .put(6.toByte()) // RGBA color type
        .put(0.toByte())
        .put(0.toByte())
        .put(0.toByte())
        .array()
    writeChunk("IHDR", ihdr)

    val rawScanlines = java.io.ByteArrayOutputStream(height * (1 + width * 4))
    for (y in 0 until height) {
        rawScanlines.write(0) // filter type 0 (None)
        for (x in 0 until width) {
            val argb = argbPixels[y * width + x]
            rawScanlines.write((argb ushr 16) and 0xFF) // R
            rawScanlines.write((argb ushr 8) and 0xFF)  // G
            rawScanlines.write(argb and 0xFF)           // B
            rawScanlines.write((argb ushr 24) and 0xFF) // A
        }
    }
    val compressed = java.io.ByteArrayOutputStream()
    java.util.zip.DeflaterOutputStream(compressed).use { it.write(rawScanlines.toByteArray()) }
    writeChunk("IDAT", compressed.toByteArray())
    writeChunk("IEND", ByteArray(0))
    return out.toByteArray()
}
