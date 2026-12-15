package com.vangeaux.lagrange

internal const val EPUB_READER_STATUS_TIME_MIN_WIDTH_DP = 96
internal const val EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP = 128
internal const val EPUB_READER_STATUS_ROW_HEIGHT_DP = 18
internal const val EPUB_READER_STATUS_VERTICAL_PADDING_DP = 6
internal const val EPUB_READER_STATUS_ROW_SPACING_DP = 2

internal data class EpubReaderStatusRows(
    val showPageProgress: Boolean = true,
    val showTimeAndBattery: Boolean,
    val showChapterTitle: Boolean
)

/** Keeps the page summary first, then time/battery, then the lower-priority chapter label. */
internal fun epubReaderStatusRows(
    availableWidthDp: Int,
    showTimeAndBattery: Boolean,
    showChapterTitle: Boolean
): EpubReaderStatusRows {
    val width = availableWidthDp.coerceAtLeast(0)
    val timeVisible = showTimeAndBattery && width >= EPUB_READER_STATUS_TIME_MIN_WIDTH_DP
    val chapterVisible = showChapterTitle && width >= EPUB_READER_STATUS_CHAPTER_MIN_WIDTH_DP
    return EpubReaderStatusRows(
        showTimeAndBattery = timeVisible,
        showChapterTitle = chapterVisible
    )
}

internal fun epubReaderProgressFooterHeightDp(
    showTimeAndBattery: Boolean,
    showChapterTitle: Boolean,
    availableWidthDp: Int
): Int {
    val rows = epubReaderStatusRows(
        availableWidthDp = availableWidthDp,
        showTimeAndBattery = showTimeAndBattery,
        showChapterTitle = showChapterTitle
    )
    val rowCount = 1 +
        (if (rows.showTimeAndBattery) 1 else 0) +
        (if (rows.showChapterTitle) 1 else 0)
    return (rowCount * EPUB_READER_STATUS_ROW_HEIGHT_DP) +
        ((rowCount - 1) * EPUB_READER_STATUS_ROW_SPACING_DP) +
        (2 * EPUB_READER_STATUS_VERTICAL_PADDING_DP)
}
