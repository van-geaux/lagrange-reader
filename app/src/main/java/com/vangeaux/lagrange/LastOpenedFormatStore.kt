package com.vangeaux.lagrange

import android.content.Context
import java.util.Locale

/** Small durable index used by Home Continue, scoped to the signed-in provider profile. */
internal class LastOpenedFormatStore(context: Context) {
    private val preferences = context.getSharedPreferences("last_opened_formats", Context.MODE_PRIVATE)

    fun read(scope: String, book: BookSummary): String? =
        preferences.getString(key(scope, book), null)?.takeIf { it.isNotBlank() }

    fun record(scope: String, book: BookSummary) {
        val format = normalizedAvailableFormats(listOf(book.format to book.mediaKind)).firstOrNull() ?: return
        preferences.edit().putString(key(scope, book), format).apply()
    }

    private fun key(scope: String, book: BookSummary): String =
        "${scope.trim().lowercase(Locale.US)}|${book.libraryId}|${book.id}"
}

internal fun continueFormatCandidate(
    providerId: String,
    book: BookSummary,
    lastOpenedFormat: String?
): String? {
    val available = normalizedAvailableFormats(
        book.availableFormats.map { it to MediaKind.UNKNOWN } + listOf(book.format to book.mediaKind)
    )
    if (available.isEmpty()) return null
    val last = lastOpenedFormat?.uppercase(Locale.US)
    if (last in available) return last

    val multiFormatProvider = providerId == PROVIDER_BOOKORBIT || providerId == PROVIDER_GRIMMORY
    if (!multiFormatProvider) {
        return normalizedAvailableFormats(listOf(book.format to book.mediaKind)).firstOrNull()
            ?: available.first()
    }

    val downloaded = downloadedFormatLabels(book).distinct()
    if (downloaded.size == 1 && downloaded.single() in available) return downloaded.single()

    return available.first()
}

internal fun BookSummary.withContinueFormat(format: String): BookSummary {
    val normalized = format.uppercase(Locale.US)
    val mediaKind = when (normalized) {
        "AUDIO" -> MediaKind.AUDIO
        "EPUB", "KEPUB" -> MediaKind.EPUB
        "PDF" -> MediaKind.PDF
        "CBZ", "CBR", "CB7" -> MediaKind.COMIC
        else -> this.mediaKind
    }
    return copy(format = normalized, mediaKind = mediaKind)
}
