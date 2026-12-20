package com.vangeaux.lagrange

internal const val EPUB_READER_STATUS_PAGE_MIN_WIDTH_DP = 144
internal const val EPUB_READER_STATUS_TIME_MIN_WIDTH_DP = 96
internal const val EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP = 128
internal const val EPUB_READER_STATUS_TABLET_SINGLE_ROW_MIN_WIDTH_DP = 600
internal const val EPUB_READER_STATUS_HORIZONTAL_SPACING_DP = 8
internal const val EPUB_READER_STATUS_ROW_HEIGHT_DP = 18
internal const val EPUB_READER_STATUS_VERTICAL_PADDING_DP = 6
internal const val EPUB_READER_STATUS_ROW_SPACING_DP = 2

internal data class EpubReaderStatusRows(
    val showPageProgress: Boolean = true,
    val showTimeAndBattery: Boolean,
    val showChapterTitle: Boolean,
    val isSingleRow: Boolean = false
)

/** Keeps the page summary first, then time/battery, then the lower-priority chapter label. */
internal fun epubReaderStatusRows(
    availableWidthDp: Int,
    showTimeAndBattery: Boolean,
    showChapterTitle: Boolean,
    showPageProgress: Boolean = true,
    progressReady: Boolean = true,
    chapterTitleAvailable: Boolean = true
): EpubReaderStatusRows {
    val width = availableWidthDp.coerceAtLeast(0)
    val pageProgressVisible = showPageProgress && progressReady
    val timeVisible = showTimeAndBattery && width >= EPUB_READER_STATUS_TIME_MIN_WIDTH_DP
    val chapterVisible = showChapterTitle && chapterTitleAvailable &&
        width >= EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP
    val visibleItemCount = listOf(pageProgressVisible, timeVisible, chapterVisible).count { it }
    val minimumSingleRowWidth =
        (if (pageProgressVisible) EPUB_READER_STATUS_PAGE_MIN_WIDTH_DP else 0) +
            (if (timeVisible) EPUB_READER_STATUS_TIME_MIN_WIDTH_DP else 0) +
            (if (chapterVisible) EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP else 0) +
            ((visibleItemCount - 1).coerceAtLeast(0) * EPUB_READER_STATUS_HORIZONTAL_SPACING_DP)
    val isSingleRow = visibleItemCount == 1 || (
        visibleItemCount > 1 &&
            width >= EPUB_READER_STATUS_TABLET_SINGLE_ROW_MIN_WIDTH_DP &&
            width >= minimumSingleRowWidth
        )
    return EpubReaderStatusRows(
        showPageProgress = pageProgressVisible,
        showTimeAndBattery = timeVisible,
        showChapterTitle = chapterVisible,
        isSingleRow = isSingleRow
    )
}

internal fun epubReaderProgressFooterHeightDp(
    showTimeAndBattery: Boolean,
    showChapterTitle: Boolean,
    availableWidthDp: Int,
    showPageProgress: Boolean = true,
    progressReady: Boolean = true,
    chapterTitleAvailable: Boolean = true
): Int = epubReaderProgressFooterHeightDp(
    epubReaderStatusRows(
        availableWidthDp = availableWidthDp,
        showTimeAndBattery = showTimeAndBattery,
        showChapterTitle = showChapterTitle,
        showPageProgress = showPageProgress,
        progressReady = progressReady,
        chapterTitleAvailable = chapterTitleAvailable
    )
)

internal fun epubReaderProgressFooterHeightDp(rows: EpubReaderStatusRows): Int {
    val visibleRowCount = listOf(
        rows.showPageProgress,
        rows.showTimeAndBattery,
        rows.showChapterTitle
    ).count { it }
    if (visibleRowCount == 0) return 0
    val rowCount = if (rows.isSingleRow) 1 else visibleRowCount
    return (rowCount * EPUB_READER_STATUS_ROW_HEIGHT_DP) +
        ((rowCount - 1) * EPUB_READER_STATUS_ROW_SPACING_DP) +
        (2 * EPUB_READER_STATUS_VERTICAL_PADDING_DP)
}
