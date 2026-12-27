package com.vangeaux.lagrange

import android.content.Context
import android.os.ParcelFileDescriptor
import com.shockwave.pdfium.PdfiumCore
import java.io.File

/** The text layer of a PDF, a page at a time. */
internal interface PdfPageTextSource {
    /** Zero when the file cannot be read. */
    val pageCount: Int

    /**
     * The text of the page as the PDF stores it: empty for a page without a text layer, such as a
     * scan, and null when text cannot be read at all. Reads the file: not for the main thread.
     */
    fun pageText(pageIndex: Int): String?

    /**
     * The page's lines, with where each sits on the page when that can be read, for read aloud
     * to tell paragraphs, captions and boxes apart. Null as for [pageText].
     */
    fun pageLines(pageIndex: Int): List<PdfTextLine>? = pageText(pageIndex)?.let(::pdfTextLines)

    /**
     * How the page's points map to the page as the viewer draws it, or null when that cannot be
     * read. Reads the file: not for the main thread.
     */
    fun pageToView(pageIndex: Int): PdfPageToView? = null

    /**
     * The first page from [fromPageIndex] on that has any words in it, or null when none does, as
     * in a scanned book. Gives up with null once [isActive] says the answer is no longer wanted.
     */
    fun firstPageWithText(fromPageIndex: Int, isActive: () -> Boolean = { true }): Int? {
        var page = fromPageIndex.coerceAtLeast(0)
        while (page < pageCount && isActive()) {
            if (pdfTextHasWords(pageText(page))) return page
            page++
        }
        return null
    }
}

internal fun pdfTextHasWords(pageText: String?): Boolean =
    pageText != null && pdfHasLetterOrDigit(pageText)

/**
 * Maps a point in page points, y growing upwards, to where the viewer draws it: as fractions of
 * the drawn page's width from its left edge and of its height from its top.
 */
internal class PdfPageToView(private val values: FloatArray) {
    init {
        require(values.size == 6)
    }

    fun across(x: Float, y: Float): Float = values[0] * x + values[1] * y + values[2]

    fun down(x: Float, y: Float): Float = values[3] * x + values[4] * y + values[5]

    companion object {
        /** A page of [width] by [height] points with no crop box offset or rotation. */
        fun plain(width: Float, height: Float) =
            PdfPageToView(floatArrayOf(1f / width, 0f, 0f, 0f, -1f / height, 1f))
    }
}

/**
 * The PDFium wrapper serialises all of its calls on one private lock. PDFium is not thread-safe,
 * so reading text must take the same lock or it would race the viewer's rendering. Null when the
 * wrapper no longer has that lock: text is then not read at all rather than read unsafely.
 */
internal fun pdfiumCoreLock(): Any? = runCatching {
    PdfiumCore::class.java
        .getDeclaredField(PDFIUM_CORE_LOCK_FIELD)
        .apply { isAccessible = true }
        .get(null)
}.getOrNull()

/** Kept by name in the R8 rules. */
internal const val PDFIUM_CORE_LOCK_FIELD = "lock"

/** Calls into the small native library that reaches PDFium's text functions. */
internal object PdfiumPageTextNative {
    private val loaded: Boolean by lazy {
        runCatching { System.loadLibrary("lagrangepdftext") }.isSuccess
    }

    /** [pagePointer] is an open page as the wrapper's `openPage` returns it. */
    fun pageText(pagePointer: Long): String? = if (loaded) nativePageText(pagePointer) else null

    /** The page's characters with their boxes, as [pdfLinesFromChars] reads them, or null. */
    fun pageChars(pagePointer: Long): FloatArray? = if (loaded) nativePageChars(pagePointer) else null

    /** How the page's points map to the drawn page, or null. */
    fun pageToView(pagePointer: Long): PdfPageToView? =
        if (loaded) nativePageToView(pagePointer)?.let(::PdfPageToView) else null

    @JvmStatic
    private external fun nativePageText(pagePointer: Long): String?

    @JvmStatic
    private external fun nativePageChars(pagePointer: Long): FloatArray?

    @JvmStatic
    private external fun nativePageToView(pagePointer: Long): FloatArray?
}

/**
 * Reads page text with the PDFium build the viewer ships. Each read opens the file, reads one
 * page and closes it again: the wrapper cannot close a single page, so a document kept open
 * would hold every page read so far, and a page is only needed every minute or so of speech.
 */
internal class PdfiumPageTextSource(
    context: Context,
    private val file: File
) : PdfPageTextSource {
    private val appContext = context.applicationContext
    private val lock = pdfiumCoreLock()
    private val pdfiumCore by lazy { PdfiumCore(appContext) }

    override val pageCount: Int by lazy {
        withDocument { core, document -> core.getPageCount(document) } ?: 0
    }

    override fun pageText(pageIndex: Int): String? = withDocument { core, document ->
        if (pageIndex !in 0 until core.getPageCount(document)) {
            null
        } else {
            PdfiumPageTextNative.pageText(core.openPage(document, pageIndex))
        }
    }

    /** Goes by the text alone when the characters' boxes cannot be read. */
    override fun pageLines(pageIndex: Int): List<PdfTextLine>? = withDocument { core, document ->
        if (pageIndex !in 0 until core.getPageCount(document)) {
            null
        } else {
            val page = core.openPage(document, pageIndex)
            PdfiumPageTextNative.pageChars(page)?.let(::pdfLinesFromChars)
                ?: PdfiumPageTextNative.pageText(page)?.let(::pdfTextLines)
        }
    }

    override fun pageToView(pageIndex: Int): PdfPageToView? = withDocument { core, document ->
        if (pageIndex !in 0 until core.getPageCount(document)) {
            null
        } else {
            PdfiumPageTextNative.pageToView(core.openPage(document, pageIndex))
        }
    }

    /**
     * Looks through a run of pages with the file open once, since a scanned book has hundreds of
     * pages to rule out. The run is kept short: the wrapper holds every page it opens until the
     * document closes, and the viewer waits for the lock meanwhile.
     */
    override fun firstPageWithText(fromPageIndex: Int, isActive: () -> Boolean): Int? {
        var next = fromPageIndex.coerceAtLeast(0)
        while (next < pageCount && isActive()) {
            val run = next until minOf(pageCount, next + PAGES_PER_SEARCH_RUN)
            val found = withDocument { core, document ->
                run.firstOrNull { page ->
                    // A page that will not load is passed over like a page without text.
                    pdfTextHasWords(
                        runCatching {
                            PdfiumPageTextNative.pageText(core.openPage(document, page))
                        }.getOrNull()
                    )
                } ?: NO_PAGE
            } ?: return null
            if (found != NO_PAGE) return found
            next = run.last + 1
        }
        return null
    }

    private fun <T> withDocument(
        block: (PdfiumCore, com.shockwave.pdfium.PdfDocument) -> T?
    ): T? {
        val lock = lock ?: return null
        return runCatching {
            synchronized(lock) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    .use { descriptor ->
                        val document = pdfiumCore.newDocument(descriptor)
                        try {
                            block(pdfiumCore, document)
                        } finally {
                            pdfiumCore.closeDocument(document)
                        }
                    }
            }
        }.getOrNull()
    }

    private companion object {
        const val PAGES_PER_SEARCH_RUN = 16
        const val NO_PAGE = -1
    }
}
