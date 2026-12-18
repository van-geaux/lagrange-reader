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
