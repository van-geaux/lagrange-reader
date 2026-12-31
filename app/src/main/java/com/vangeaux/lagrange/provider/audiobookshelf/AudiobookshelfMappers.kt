package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.CoverAspectRatio
import com.vangeaux.lagrange.LibrarySummary
import com.vangeaux.lagrange.MediaKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal fun AudiobookshelfLibrary.toLibrarySummary(): LibrarySummary =
    LibrarySummary(id = id, name = name, coverAspectRatio = coverAspectRatio)

internal fun audiobookshelfBookSummary(
    libraryId: String,
    row: JSONObject,
    baseUrl: String,
    coverAspectRatio: CoverAspectRatio = CoverAspectRatio.PORTRAIT
): BookSummary? {
    val id = row.stringOrNull("id") ?: throw AudiobookshelfContractException("Audiobookshelf catalog item is missing id.")
    val mediaType = row.stringOrNull("mediaType") ?: row.objOrNull("media")?.stringOrNull("mediaType")
    if (mediaType != null && !mediaType.equals("book", ignoreCase = true)) return null
    val media = row.objOrNull("media") ?: throw AudiobookshelfContractException("Audiobookshelf catalog item $id is missing media.")
    val metadata = media.objOrNull("metadata") ?: JSONObject()
    val title = metadata.stringOrNull("title")
        ?.takeIf { !it.matches(Regex("\\d+")) }
        ?: row.stringOrNull("title")
        ?: id
    val audioFile = (media.arrayOrNull("tracks") ?: media.arrayOrNull("audioFiles"))?.optJSONObject(0)
    val ebookFile = media.objOrNull("ebookFile")
    val audioFormat = audioFile?.objOrNull("metadata")?.stringOrNull("format")
    val ebookFormat = media.stringOrNull("ebookFormat")
        ?: ebookFile?.stringOrNull("ebookFormat")
        ?: ebookFile?.objOrNull("metadata")?.stringOrNull("format")
    val hasAudio =
        !audioFormat.isNullOrBlank() || media.optInt("numTracks", 0) > 0 || media.optInt("numAudioFiles", 0) > 0
    val kind = when {
        hasAudio -> MediaKind.AUDIO
        !ebookFormat.isNullOrBlank() -> when (ebookFormat.lowercase(Locale.US)) {
            "pdf" -> MediaKind.PDF
            "epub" -> MediaKind.EPUB
            else -> MediaKind.UNKNOWN
        }
        else -> MediaKind.UNKNOWN
    }
    val selectedFile = if (kind == MediaKind.AUDIO) audioFile else ebookFile
    val fileId = selectedFile?.stringOrNull("ino")
    val format = if (kind == MediaKind.AUDIO) audioFormat else ebookFormat
    val mediaId = id
    val series = metadata.objOrNull("series") ?: metadata.arrayOrNull("series")?.optJSONObject(0)
    val seriesName = series?.stringOrNull("name") ?: metadata.stringOrNull("seriesName")
    val cover = audiobookshelfRootEndpoint(baseUrl, "/api/items/$id/cover")
    val trackId = audioFile?.stringOrNull("ino")
    return BookSummary(
        libraryId = libraryId,
        id = id,
        fileId = fileId,
        title = title,
        filename = selectedFile?.objOrNull("metadata")?.stringOrNull("filename"),
        author = metadata.stringOrNull("authorName") ?: metadata.arrayOrNull("authors")?.joinObjects("name"),
        language = metadata.stringOrNull("language"),
        format = format,
        mediaKind = kind,
        streamUrl = trackId?.let { audiobookshelfRootEndpoint(baseUrl, "/api/items/$mediaId/file/$it") },
        audioAssetId = trackId,
        downloadUrl = when (kind) {
            MediaKind.AUDIO -> trackId?.let { audiobookshelfRootEndpoint(baseUrl, "/api/items/$mediaId/file/$it") }
            MediaKind.EPUB, MediaKind.PDF -> audiobookshelfRootEndpoint(baseUrl, "/api/items/$mediaId/ebook/${selectedFile?.stringOrNull("ino") ?: ""}").trimEnd('/')
            else -> null
        },
        coverUrl = cover,
        audiobookCoverUrl = cover.takeIf { kind == MediaKind.AUDIO },
        coverAspectRatio = coverAspectRatio,
        seriesId = series?.stringOrNull("id"),
        seriesName = seriesName,
        seriesIndex = series?.doubleOrNull("sequence")
            ?: row.doubleOrNull("seriesSequence")
            ?: metadata.doubleOrNull("seriesSequence"),
        addedAtMillis = row.longOrNull("addedAt") ?: row.longOrNull("createdAt"),
        updatedAtMillis = row.longOrNull("updatedAt"),
        availableFormats = listOfNotNull(
            ebookFormat?.let { it to kindForFormat(it) },
            audioFormat?.let { it to MediaKind.AUDIO }
        ).let { formats -> com.vangeaux.lagrange.normalizedAvailableFormats(formats) }
    )
}

internal fun audiobookshelfInProgressBookSummaries(
    rows: List<JSONObject>,
    baseUrl: String,
    coverAspectRatios: Map<String, CoverAspectRatio>
): List<BookSummary> = rows.mapNotNull { row ->
    val mediaType = row.stringOrNull("mediaType") ?: row.objOrNull("media")?.stringOrNull("mediaType")
    if (mediaType != null && !mediaType.equals("book", ignoreCase = true)) return@mapNotNull null

    val itemId = row.stringOrNull("id") ?: "<unknown>"
    val libraryId = row.stringOrNull("libraryId")
        ?: throw AudiobookshelfContractException("Audiobookshelf in-progress item $itemId is missing libraryId.")
    val book = audiobookshelfBookSummary(
        libraryId = libraryId,
        row = row,
        baseUrl = baseUrl,
        coverAspectRatio = coverAspectRatios[libraryId] ?: CoverAspectRatio.PORTRAIT
    ) ?: return@mapNotNull null
    val progressUpdatedAt = row.longOrNull("progressLastUpdate")
    book.copy(
        lastReadAtMillis = progressUpdatedAt,
        serverLastReadAtMillis = progressUpdatedAt
    )
}.distinctBy { it.libraryId to it.id }
    .mapIndexed { index, book -> book.copy(currentlyReadingTieOrder = index) }

internal fun audiobookshelfSeriesName(row: JSONObject): String =
    row.objOrNull("metadata")?.stringOrNull("name") ?: row.stringOrNull("name") ?: row.optString("id")

private fun JSONObject.objOrNull(key: String): JSONObject? = optJSONObject(key)
private fun JSONObject.arrayOrNull(key: String): JSONArray? = optJSONArray(key)
private fun JSONObject.stringOrNull(key: String): String? = opt(key)?.takeUnless { it == JSONObject.NULL }?.toString()?.trim()?.takeIf(String::isNotEmpty)
private fun JSONObject.longOrNull(key: String): Long? = opt(key)?.takeUnless { it == JSONObject.NULL }?.toString()?.toLongOrNull()
private fun JSONObject.doubleOrNull(key: String): Double? = opt(key)?.takeUnless { it == JSONObject.NULL }?.toString()?.toDoubleOrNull()?.takeIf(Double::isFinite)
private fun JSONArray.joinObjects(key: String): String? = (0 until length()).mapNotNull { optJSONObject(it)?.stringOrNull(key) }.joinToString(", ").takeIf(String::isNotBlank)
private fun kindForFormat(value: String): MediaKind = when (value.lowercase(Locale.US)) { "epub" -> MediaKind.EPUB; "pdf" -> MediaKind.PDF; else -> MediaKind.UNKNOWN }
