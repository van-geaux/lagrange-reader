package com.vangeaux.lagrange

internal enum class ReaderFooterPresentation {
    HIDDEN,
    PAGE_PROGRESS,
    PREVIEW_BANNER
}

internal fun readerFooterPresentation(
    isPreview: Boolean,
    progressReady: Boolean,
    showPageProgress: Boolean,
    controlsVisible: Boolean
): ReaderFooterPresentation = when {
    isPreview -> ReaderFooterPresentation.PREVIEW_BANNER
    !progressReady -> ReaderFooterPresentation.HIDDEN
    showPageProgress || controlsVisible -> ReaderFooterPresentation.PAGE_PROGRESS
    else -> ReaderFooterPresentation.HIDDEN
}

internal fun epubReaderFooterPresentation(
    isPreview: Boolean,
    progressReady: Boolean,
    showPageProgress: Boolean,
    showTimeAndBattery: Boolean,
    showChapterTitle: Boolean,
    chapterTitleAvailable: Boolean,
    availableWidthDp: Int
): ReaderFooterPresentation = epubReaderFooterPresentation(
    isPreview = isPreview,
    rows = epubReaderStatusRows(
        availableWidthDp = availableWidthDp,
        showTimeAndBattery = showTimeAndBattery,
        showChapterTitle = showChapterTitle,
        showPageProgress = showPageProgress,
        progressReady = progressReady,
        chapterTitleAvailable = chapterTitleAvailable
    )
)

internal fun epubReaderFooterPresentation(
    isPreview: Boolean,
    rows: EpubReaderStatusRows
): ReaderFooterPresentation {
    if (isPreview) return ReaderFooterPresentation.PREVIEW_BANNER
    return if (rows.showPageProgress || rows.showTimeAndBattery || rows.showChapterTitle) {
        ReaderFooterPresentation.PAGE_PROGRESS
    } else {
        ReaderFooterPresentation.HIDDEN
    }
}
