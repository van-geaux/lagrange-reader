package com.vangeaux.lagrange

import androidx.annotation.StringRes
import kotlin.math.roundToInt

/** How a PDF page is scaled to the reading area. */
enum class PdfPageFit(
    val displayName: String,
    @StringRes val displayNameRes: Int
) {
    /** The page is as wide as the reading area. */
    WIDTH("Fit width", R.string.label_pdf_page_fit_width),

    /** The page is as tall as the reading area. */
    HEIGHT("Fit height", R.string.label_pdf_page_fit_height),

    /** The whole page is inside the reading area. */
    PAGE("Fit page", R.string.label_pdf_page_fit_page),

    /** The page covers the reading area, leaving no empty border. */
    FILL("Fill", R.string.label_pdf_page_fit_fill)
}

internal fun pdfPageFitStorageValue(value: PdfPageFit): String = value.name.lowercase()

internal fun pdfPageFitFromStorage(value: String?): PdfPageFit =
    when (value?.trim()?.lowercase()) {
        "height" -> PdfPageFit.HEIGHT
        "page" -> PdfPageFit.PAGE
        "fill" -> PdfPageFit.FILL
        else -> PdfPageFit.WIDTH
    }

/** The scaling asked of the PDF viewer. WIDTH is the viewer's own default and is never set. */
internal enum class PdfViewerFit { WIDTH, HEIGHT, BOTH }

/** Width over height, or null for a size that has no usable shape. */
internal fun pdfAspectRatio(width: Float, height: Float): Float? =
    if (width > 0f && height > 0f) (width / height).takeIf { it.isFinite() && it > 0f } else null

/**
 * A page shape within this share of the reading area's shape counts as the same shape, so a small
 * change of the reading area does not flip Fill between its two scalings.
 */
internal const val PDF_FILL_ASPECT_TOLERANCE = 0.03f

/**
 * Resolves the chosen page fit to a viewer scaling.
 *
 * Fill covers the reading area: a page relatively wider than the area is fitted to its height and
 * one relatively taller to its width. It needs the document's typical page shape and falls back
 * to the default while that is unknown.
 */
internal fun pdfViewerFitFor(
    pageFit: PdfPageFit,
    typicalPageAspect: Float?,
    viewAspect: Float?,
    previousFill: PdfViewerFit? = null
): PdfViewerFit = when (pageFit) {
    PdfPageFit.WIDTH -> PdfViewerFit.WIDTH
    PdfPageFit.HEIGHT -> PdfViewerFit.HEIGHT
    PdfPageFit.PAGE -> PdfViewerFit.BOTH
    PdfPageFit.FILL -> when {
        typicalPageAspect == null || viewAspect == null -> PdfViewerFit.WIDTH
        typicalPageAspect > viewAspect * (1f + PDF_FILL_ASPECT_TOLERANCE) -> PdfViewerFit.HEIGHT
        typicalPageAspect < viewAspect * (1f - PDF_FILL_ASPECT_TOLERANCE) -> PdfViewerFit.WIDTH
        else -> previousFill?.takeIf { it != PdfViewerFit.BOTH } ?: PdfViewerFit.WIDTH
    }
}

internal const val PDF_PAGE_ASPECT_SAMPLES = 5

/** Evenly spaced pages, first and last included, that stand in for the whole document. */
internal fun pdfPageAspectSampleIndices(
    pageCount: Int,
    maxSamples: Int = PDF_PAGE_ASPECT_SAMPLES
): List<Int> = when {
    pageCount <= 0 || maxSamples <= 0 -> emptyList()
    pageCount <= maxSamples -> (0 until pageCount).toList()
    maxSamples == 1 -> listOf(0)
    else -> (0 until maxSamples).map { sample ->
        (sample.toLong() * (pageCount - 1) / (maxSamples - 1)).toInt()
    }
}

/** The lower median, so the answer is the shape of a real page and a lone cover does not skew it. */
internal fun typicalPdfPageAspect(aspects: List<Float>): Float? {
    val usable = aspects.filter { it.isFinite() && it > 0f }.sorted()
    return usable.getOrNull((usable.size - 1) / 2)
}

/** Keeps the spacing mark below half a dp, so the viewer still rounds to the chosen gap. */
internal const val PDF_RELOAD_GENERATIONS = 100

/**
 * The page spacing handed to Readium for a viewer scaling.
 *
 * Readium reloads the PDF viewer only when its own settings change, and the scaling set through
 * the viewer hook is not one of them. A scaling other than the default is therefore marked in the
 * fraction of the spacing: the viewer rounds the spacing to whole dp, so the gap on screen is the
 * same, while Readium sees a new value and reloads. The default scaling keeps the plain gap.
 */
internal fun pdfiumPageSpacing(
    gapDp: Double,
    viewerFit: PdfViewerFit,
    reloadGeneration: Int = 0
): Double {
    if (viewerFit == PdfViewerFit.WIDTH) return gapDp
    val mark = viewerFit.ordinal +
        PdfViewerFit.entries.size * Math.floorMod(reloadGeneration, PDF_RELOAD_GENERATIONS)
    return gapDp.roundToInt() + mark * 0.001
}

/**
 * Whether the viewer gives every page a slot as wide as the view, so a page narrower than the view
 * is shown on its own. Only the non-default scalings can leave pages that narrow, and only while
 * paging sideways. The viewer's slot maths counts on a neighbouring page: a lone page would be
 * shifted by half the page gap, and is centred by the viewer without a slot anyway.
 */
internal fun pdfViewerSeparatesPages(
    viewerFit: PdfViewerFit,
    paged: Boolean,
    pageCount: Int
): Boolean = viewerFit != PdfViewerFit.WIDTH && paged && pageCount > 1

/**
 * The viewer X offset that centres a page narrower than the view, or null when the page is at
 * least as wide as the view and the viewer's own edge alignment applies.
 *
 * A programmatic jump puts the page's left edge at the view's left edge, so a narrower page would
 * sit off-centre until the next touch.
 */
internal fun pdfCenteredPageXOffset(
    pageOffset: Float,
    pageLength: Float,
    viewLength: Float
): Float? {
    if (pageLength <= 0f || viewLength <= 0f || pageLength >= viewLength) return null
    return -(pageOffset - (viewLength - pageLength) / 2f)
}

/**
 * Tracks one viewer load. The viewer sizes its pages when a load starts and only resizes them once
 * it has drawn, so a size change in between leaves the pages sized for the old view.
 */
internal class PdfViewerLoadTracker {
    private var drawn = false
    private var sizeChangedWhileLoading = false

    fun onLoadStarted() {
        drawn = false
        sizeChangedWhileLoading = false
    }

    /** A view without a size has not started to load, so its first size is not a change. */
    fun onViewSizeChanged(hadSize: Boolean) {
        if (!drawn && hadSize) sizeChangedWhileLoading = true
    }

    /** Returns true when this first draw shows pages sized for an earlier view size. */
    fun onDrawn(): Boolean {
        if (drawn) return false
        drawn = true
        val stale = sizeChangedWhileLoading
        sizeChangedWhileLoading = false
        return stale
    }
}
