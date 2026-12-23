package com.vangeaux.lagrange

import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.ContentService
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType

/** A paragraph of a PDF, counted from the first paragraph of its page. */
internal data class PdfSpeechPosition(val pageIndex: Int, val paragraphIndex: Int)

/**
 * How far through the document a paragraph is, as the progression of its locator. Pages count
 * equally and so do the paragraphs of a page, which is enough to find the paragraph again.
 */
internal fun pdfSpeechProgression(
    position: PdfSpeechPosition,
    paragraphCount: Int,
    pageCount: Int
): Double {
    if (pageCount <= 0) return 0.0
    val withinPage = if (paragraphCount <= 0) {
        0.0
    } else {
        position.paragraphIndex.coerceIn(0, paragraphCount - 1).toDouble() / paragraphCount
    }
    return (position.pageIndex + withinPage) / pageCount
}

/** The page a locator points at: its position when it has one, as the reader's page locators do. */
internal fun pdfSpeechStartPage(position: Int?, progression: Double?, pageCount: Int): Int {
    if (pageCount <= 0) return 0
    val page = position?.minus(1)
        ?: progression?.let { (it * pageCount + PROGRESSION_ROUNDING_SLACK).toInt() }
        ?: 0
    return page.coerceIn(0, pageCount - 1)
}

/** The first paragraph of page 3 must not land on page 2 for being 2.9999999999999996. */
private const val PROGRESSION_ROUNDING_SLACK = 1e-9

/**
 * The paragraph of [pageIndex] a locator points at. A locator made by [pdfSpeechProgression]
 * leads back to its paragraph; one for the page as a whole starts at the top.
 */
internal fun pdfSpeechStartParagraph(
    progression: Double?,
    pageIndex: Int,
    pageCount: Int,
    paragraphCount: Int
): Int {
    if (progression == null || pageCount <= 0 || paragraphCount <= 0) return 0
    val withinPage = progression * pageCount - pageIndex
    if (withinPage <= 0.0 || withinPage >= 1.0) return 0
    return (withinPage * paragraphCount).roundToInt().coerceIn(0, paragraphCount - 1)
}

/**
 * Steps through the paragraphs of a document the way Readium's own content iterators do: it rests
 * on the paragraph it gave last, so stepping back after stepping forward gives the paragraph
 * before, not the same one again. Until its first step it rests just ahead of [start], which is
 * therefore the first paragraph forward. Pages without paragraphs are passed over.
 */
internal class PdfSpeechCursor(
    private val pageCount: Int,
    private val start: PdfSpeechPosition
) {
    private var current: PdfSpeechPosition? = null

    /** Null at the end of the document; the cursor then stays where it was. */
    fun next(paragraphCount: (pageIndex: Int) -> Int): PdfSpeechPosition? {
        var page = current?.pageIndex ?: start.pageIndex
        var paragraph = current?.let { it.paragraphIndex + 1 } ?: start.paragraphIndex
        while (page in 0 until pageCount) {
            if (paragraph < paragraphCount(page)) {
                return PdfSpeechPosition(page, paragraph).also { current = it }
            }
            page++
            paragraph = 0
        }
        return null
    }

    /** Null at the start of the document; the cursor then stays where it was. */
    fun previous(paragraphCount: (pageIndex: Int) -> Int): PdfSpeechPosition? {
        var page = current?.pageIndex ?: start.pageIndex
        var paragraph = (current?.paragraphIndex ?: start.paragraphIndex) - 1
        while (paragraph < 0) {
            page--
            if (page !in 0 until pageCount) return null
            paragraph = paragraphCount(page) - 1
        }
        return PdfSpeechPosition(page, paragraph).also { current = it }
    }
}

/**
 * Gives a PDF publication the text content Readium's read aloud needs. Readium's own PDF support
 * has none, so without this it reports a PDF as something that cannot be read aloud.
 */
@OptIn(ExperimentalReadiumApi::class)
internal class PdfTextContentServiceFactory(
    private val textSource: PdfPageTextSource
) : (Publication.Service.Context) -> Publication.Service? {
    override fun invoke(context: Publication.Service.Context): Publication.Service? {
        val link = context.manifest.readingOrder.firstOrNull() ?: return null
        return PdfTextContentService(
            href = link.url(),
            mediaType = link.mediaType ?: MediaType.PDF,
            textSource = textSource
        )
    }
}

@OptIn(ExperimentalReadiumApi::class)
internal class PdfTextContentService(
    private val href: Url,
    private val mediaType: MediaType,
    private val textSource: PdfPageTextSource
) : ContentService {
    // Both read the file, so neither is touched before an iterator runs off the main thread.
    private val pageCount by lazy { textSource.pageCount }
    private val speech by lazy {
        PdfSpeechPages.laidOut(pageCount, textSource::pageLines)
    }

    /** The page reading aloud was started on, see [startAt]. */
    @Volatile
    private var startPage: Int? = null

    override fun content(start: Locator?): Content = object : Content {
        override fun iterator(): Content.Iterator = PdfTextIterator(start)
    }

    /**
     * Notes the page of [locator] as the one reading aloud starts on, before the content is asked
     * for, and returns it. That page is spoken from its first word, see
     * [PdfSpeechPages.paragraphs]. Reads the file: not for the main thread.
     */
    fun startAt(locator: Locator?): Int =
        pdfSpeechStartPage(locator?.locations?.position, locator?.locations?.progression, pageCount)
            .also { startPage = it }

    /**
     * The first page from [fromPageIndex] on with something to speak, or null when there is none,
     * as in a scanned book. Reads the file: not for the main thread.
     */
    fun firstPageWithSpeech(fromPageIndex: Int, isActive: () -> Boolean = { true }): Int? {
        var from = fromPageIndex
        while (isActive()) {
            val page = textSource.firstPageWithText(from, isActive) ?: return null
            // Text that is only a line repeated on every page is not something to speak.
            if (paragraphs(page).isNotEmpty()) return page
            from = page + 1
        }
        return null
    }

    private fun paragraphs(pageIndex: Int): List<String> = speech.paragraphs(pageIndex, startPage)

    private fun element(position: PdfSpeechPosition): Content.Element {
        val paragraphs = paragraphs(position.pageIndex)
        val progression = pdfSpeechProgression(position, paragraphs.size, pageCount)
        val locator = Locator(
            href = href,
            mediaType = mediaType,
            locations = Locator.Locations(
                fragments = listOf("page=${position.pageIndex + 1}"),
                progression = progression,
                position = position.pageIndex + 1,
                totalProgression = progression
            )
        )
        return Content.TextElement(
            locator = locator,
            role = Content.TextElement.Role.Body,
            segments = listOf(
                Content.TextElement.Segment(
                    locator = locator,
                    text = paragraphs[position.paragraphIndex],
                    attributes = emptyList()
                )
            )
        )
    }

    private inner class PdfTextIterator(private val start: Locator?) : Content.Iterator {
        private var cursor: PdfSpeechCursor? = null
        private var found: Content.Element? = null
        private var foundForward = false

        override suspend fun hasNext(): Boolean = has(forward = true)

        override fun next(): Content.Element = take(forward = true)

        override suspend fun hasPrevious(): Boolean = has(forward = false)

        override fun previous(): Content.Element = take(forward = false)

        /** Asking twice without taking the element gives the same answer, not the one after. */
        private suspend fun has(forward: Boolean): Boolean {
            if (found != null && foundForward == forward) return true
            found = withContext(Dispatchers.IO) {
                val cursor = cursor ?: PdfSpeechCursor(pageCount, startPosition()).also {
                    cursor = it
                }
                val paragraphCount = { page: Int ->
                    ensureActive()
                    paragraphs(page).size
                }
                val position = if (forward) {
                    cursor.next(paragraphCount)
                } else {
                    cursor.previous(paragraphCount)
                }
                position?.let(::element)
            }
            foundForward = forward
            return found != null
        }

        private fun take(forward: Boolean): Content.Element {
            val element = found.takeIf { foundForward == forward }
                ?: throw NoSuchElementException()
            found = null
            return element
        }

        private fun startPosition(): PdfSpeechPosition {
            val locations = start?.locations
            val page = pdfSpeechStartPage(locations?.position, locations?.progression, pageCount)
            return PdfSpeechPosition(
                pageIndex = page,
                paragraphIndex = pdfSpeechStartParagraph(
                    progression = locations?.progression,
                    pageIndex = page,
                    pageCount = pageCount,
                    paragraphCount = paragraphs(page).size
                )
            )
        }
    }
}
