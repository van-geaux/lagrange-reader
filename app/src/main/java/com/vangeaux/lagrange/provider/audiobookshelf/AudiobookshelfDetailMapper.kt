package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.AudiobookChapter
import com.vangeaux.lagrange.BookDetailInfo
import com.vangeaux.lagrange.BookFileOption
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.MediaKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal fun audiobookshelfDetailInfo(libraryId: String, root: JSONObject, baseUrl: String): BookDetailInfo {
    val item = root
    val media = item.optJSONObject("media") ?: throw AudiobookshelfContractException("Audiobookshelf item detail is missing media.")
    val metadata = media.optJSONObject("metadata") ?: JSONObject()
    val summary = audiobookshelfBookSummary(libraryId, item, baseUrl)
        ?: throw AudiobookshelfContractException("Audiobookshelf item is not a book.")
    val audioFiles = media.optJSONArray("tracks") ?: media.optJSONArray("audioFiles") ?: JSONArray()
    val ebookFile = media.optJSONObject("ebookFile")
    val files = buildList {
        for (index in 0 until audioFiles.length()) {
            val file = audioFiles.optJSONObject(index)
                ?: throw AudiobookshelfContractException("Audiobookshelf audio file list contains an invalid entry.")
            val fileId = file.optString("ino").takeIf(String::isNotBlank)
                ?: throw AudiobookshelfContractException("Audiobookshelf audio file is missing its inode id.")
            val fileMetadata = file.optJSONObject("metadata") ?: JSONObject()
            val filename = fileMetadata.optString("filename").takeIf(String::isNotBlank)
            val fileExtension = fileMetadata.optString("ext")
                .takeIf(String::isNotBlank)
                ?.substringAfterLast('.')
                ?.takeIf(String::isNotBlank)
                ?: filename?.substringAfterLast('.', "")?.takeIf(String::isNotBlank)
            val format = fileExtension
                ?: file.optString("mimeType").takeIf(String::isNotBlank)
                ?: "audio"
            val fileBook = summary.copy(
                fileId = fileId,
                filename = filename,
                format = format,
                mediaKind = MediaKind.AUDIO,
                streamUrl = audiobookshelfRootEndpoint(baseUrl, "/api/items/${summary.id}/file/$fileId"),
                downloadUrl = audiobookshelfRootEndpoint(baseUrl, "/api/items/${summary.id}/file/$fileId"),
                audioAssetId = fileId
            )
            add(BookFileOption(
                book = fileBook,
                filename = fileBook.filename,
                sizeBytes = fileMetadata.optLong("size", 0L).takeIf { it > 0L },
                role = if (index == 0) "primary" else "alternate",
                updatedAtMillis = fileMetadata.optLong("mtimeMs", 0L).takeIf { it > 0L },
                durationMs = file.optDouble("duration", 0.0).takeIf { it > 0.0 }?.times(1000.0)?.toLong(),
                audioAssetId = fileId,
                audioTrackIndex = index,
                audioCumulativeStartMs = file.optDouble("startOffset", 0.0).takeIf { it >= 0.0 }?.times(1000.0)?.toLong() ?: 0L
            ))
        }
        if (ebookFile != null) {
            val ebookId = ebookFile.optString("ino").takeIf(String::isNotBlank)
            val ebookMetadata = ebookFile.optJSONObject("metadata") ?: JSONObject()
            val format = ebookFile.optString("ebookFormat").takeIf(String::isNotBlank)
                ?: ebookMetadata.optString("format").takeIf(String::isNotBlank)
            val ebookBook = summary.copy(
                fileId = ebookId,
                filename = ebookMetadata.optString("filename").takeIf(String::isNotBlank),
                format = format,
                mediaKind = when (format?.lowercase(Locale.US)) {
                    "epub" -> MediaKind.EPUB
                    "pdf" -> MediaKind.PDF
                    else -> MediaKind.UNKNOWN
                },
                downloadUrl = audiobookshelfRootEndpoint(baseUrl, "/api/items/${summary.id}/ebook/${ebookId.orEmpty()}").trimEnd('/')
            )
            add(BookFileOption(book = ebookBook, filename = ebookBook.filename, sizeBytes = ebookMetadata.optLong("size", 0L).takeIf { it > 0 }))
        }
    }
    val chapters = media.optJSONArray("chapters")?.mapChapters().orEmpty()
    return BookDetailInfo(
        book = summary.copy(
            mediaKind = when {
                audioFiles.length() > 0 -> MediaKind.AUDIO
                ebookFile != null -> when (ebookFile.optString("ebookFormat").lowercase(Locale.US)) {
                    "epub" -> MediaKind.EPUB
                    "pdf" -> MediaKind.PDF
                    else -> summary.mediaKind
                }
                else -> summary.mediaKind
            },
            audioChapters = chapters,
            availableFormats = files.map { it.format to it.mediaKind }.let { com.vangeaux.lagrange.normalizedAvailableFormats(it) }
        ),
        subtitle = metadata.optString("subtitle").takeIf(String::isNotBlank),
        synopsis = metadata.optString("description").takeIf(String::isNotBlank),
        publisher = metadata.optString("publisher").takeIf(String::isNotBlank),
        publishedDate = metadata.optString("publishedDate").takeIf(String::isNotBlank)
            ?: metadata.optString("publishedYear").takeIf(String::isNotBlank),
        language = metadata.optString("language").takeIf(String::isNotBlank),
        isbn13 = metadata.optString("isbn").takeIf(String::isNotBlank),
        genres = metadata.optJSONArray("genres").stringValues(),
        tags = item.optJSONArray("tags").stringValues(),
        narrators = metadata.optJSONArray("narrators").stringValues(),
        fileCount = files.size,
        availableFiles = files,
        totalSizeBytes = media.optLong("size", 0L).takeIf { it > 0L },
        durationSeconds = media.optDouble("duration", 0.0).takeIf { it > 0.0 }?.toLong(),
        audioChapters = chapters
    )
}

internal fun BookDetailInfo.withAudiobookshelfSelectedFile(requested: BookSummary): BookDetailInfo {
    val exactFile = requested.fileId?.let { fileId -> availableFiles.firstOrNull { it.fileId == fileId } }
    val uniqueFormatMatch = if (requested.fileId == null && requested.mediaKind != MediaKind.UNKNOWN) {
        availableFiles.filter { option ->
            option.mediaKind == requested.mediaKind &&
                (requested.format.isNullOrBlank() || option.format.equals(requested.format, ignoreCase = true))
        }.singleOrNull()
    } else {
        null
    }
    val selectedBook = when {
        exactFile != null -> exactFile.book
        uniqueFormatMatch != null -> uniqueFormatMatch.book
        requested.fileId == null && requested.mediaKind == book.mediaKind -> book
        requested.mediaKind != MediaKind.UNKNOWN -> requested
        else -> book
    }
    return copy(
        book = selectedBook.copy(
            localPath = requested.localPath ?: selectedBook.localPath,
            progressLabel = requested.progressLabel ?: selectedBook.progressLabel,
            progressPercent = requested.progressPercent ?: selectedBook.progressPercent,
            progressPositionMs = requested.progressPositionMs ?: selectedBook.progressPositionMs,
            audioProgressPosition = requested.audioProgressPosition ?: selectedBook.audioProgressPosition,
            progressPageIndex = requested.progressPageIndex ?: selectedBook.progressPageIndex,
            lastReadAtMillis = requested.lastReadAtMillis ?: selectedBook.lastReadAtMillis,
            readStatus = requested.readStatus ?: selectedBook.readStatus,
            isRead = requested.isRead || selectedBook.isRead,
            updatedAtMillis = requested.updatedAtMillis ?: selectedBook.updatedAtMillis,
            downloadedSourceUpdatedAtMillis = requested.downloadedSourceUpdatedAtMillis
                ?: selectedBook.downloadedSourceUpdatedAtMillis,
            serverProgressPercent = requested.serverProgressPercent ?: selectedBook.serverProgressPercent,
            serverProgressPageIndex = requested.serverProgressPageIndex ?: selectedBook.serverProgressPageIndex,
            readerPageIndex = requested.readerPageIndex ?: selectedBook.readerPageIndex,
            readerPageCount = requested.readerPageCount ?: selectedBook.readerPageCount,
            readerLocatorJson = requested.readerLocatorJson ?: selectedBook.readerLocatorJson,
            audioChapters = selectedBook.audioChapters.ifEmpty { audioChapters.ifEmpty { requested.audioChapters } },
            audiobookCoverUrl = selectedBook.audiobookCoverUrl ?: book.audiobookCoverUrl
                ?: selectedBook.coverUrl.takeIf { selectedBook.mediaKind == MediaKind.AUDIO },
            coverAspectRatio = requested.coverAspectRatio,
            availableFormats = selectedBook.availableFormats.ifEmpty { book.availableFormats }
        )
    )
}

private fun JSONArray?.mapChapters(): List<AudiobookChapter> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            val chapter = optJSONObject(index)
                ?: throw AudiobookshelfContractException("Audiobookshelf chapter list contains an invalid entry.")
            val title = chapter.optString("title").takeIf(String::isNotBlank) ?: "Chapter ${index + 1}"
            val startSeconds = chapter.optDouble("start", Double.NaN)
            if (!startSeconds.isFinite() || startSeconds < 0.0) {
                throw AudiobookshelfContractException("Audiobookshelf chapter has an invalid start position.")
            }
            add(AudiobookChapter(title, (startSeconds * 1000.0).toLong()))
        }
    }
}

private fun JSONArray?.stringValues(): List<String> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) {
            val value = opt(index)?.toString()?.trim().orEmpty()
            if (value.isNotEmpty()) add(value)
        }
    }
}
