package com.vangeaux.lagrange

internal enum class EpubSeriesVolumeDirection {
    PREVIOUS,
    NEXT
}

internal data class EpubVolumeBoundaryPosition(
    val resourceIndex: Int,
    val progression: Double?
)

internal fun adjacentEpubSeriesVolume(
    current: BookSummary,
    seriesBooks: List<BookSummary>,
    direction: EpubSeriesVolumeDirection
): BookSummary? {
    if (current.mediaKind != MediaKind.EPUB) return null
    val candidatesInCurrentLibrary = seriesBooks.filter {
        it.libraryId == current.libraryId && it.mediaKind == MediaKind.EPUB
    }
    val seriesDirection = when (direction) {
        EpubSeriesVolumeDirection.PREVIOUS -> ContinuousSeriesDirection.PREVIOUS
        EpubSeriesVolumeDirection.NEXT -> ContinuousSeriesDirection.NEXT
    }
    return continuousAdjacentSeriesBook(current, candidatesInCurrentLibrary, seriesDirection)
}

private const val EPUB_VOLUME_START_PROGRESS_THRESHOLD = 0.005
private const val EPUB_VOLUME_END_PROGRESS_THRESHOLD = 0.995
private const val EPUB_VOLUME_START_APPROACH_MAX_PROGRESS = 0.10
private const val EPUB_VOLUME_END_APPROACH_MIN_PROGRESS = 0.90

/** Detects user movement into a publication edge, not a locator that opens there. */
internal fun epubVolumeBoundaryDirection(
    previous: EpubVolumeBoundaryPosition?,
    current: EpubVolumeBoundaryPosition,
    resourceCount: Int,
    hasPreviousVolume: Boolean,
    hasNextVolume: Boolean
): EpubSeriesVolumeDirection? {
    if (resourceCount <= 0) return null
    fun EpubVolumeBoundaryPosition.overallPosition(): Double? {
        if (resourceIndex !in 0 until resourceCount) return null
        val value = progression?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
        return resourceIndex.toDouble() + value
    }

    val currentProgression = current.progression?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
    val previousState = previous ?: return null
    val previousProgression = previousState.progression?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
    val previousPosition = previousState.overallPosition() ?: return null
    val currentPosition = current.overallPosition() ?: return null
    return when {
        hasNextVolume &&
            previousState.resourceIndex == resourceCount - 1 &&
            previousProgression >= EPUB_VOLUME_END_APPROACH_MIN_PROGRESS &&
            current.resourceIndex == resourceCount - 1 &&
            currentProgression >= EPUB_VOLUME_END_PROGRESS_THRESHOLD &&
            currentPosition > previousPosition -> EpubSeriesVolumeDirection.NEXT
        hasPreviousVolume &&
            previousState.resourceIndex == 0 &&
            previousProgression <= EPUB_VOLUME_START_APPROACH_MAX_PROGRESS &&
            current.resourceIndex == 0 &&
            currentProgression <= EPUB_VOLUME_START_PROGRESS_THRESHOLD &&
            currentPosition < previousPosition -> EpubSeriesVolumeDirection.PREVIOUS
        else -> null
    }
}
