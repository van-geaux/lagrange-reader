package com.vangeaux.lagrange

import kotlin.math.max
import kotlin.math.min

/*
 * A PDF stores a page as lines of text with no word about paragraphs, sentences that run on to the
 * next page, or which lines are the book title and page number repeated on every page. Read aloud
 * word for word, that comes out as "and then he THE GREAT GATSBY 45 walked away". This file turns
 * page text into paragraphs worth speaking.
 */

/** PDFium puts one of these where a word is split by a hyphen at the end of a line. */
internal const val PDF_HYPHEN_BREAK_MARKER = '\u0002'
private const val HYPHEN_BREAK_MARKERS = "$PDF_HYPHEN_BREAK_MARKER\uFFFE"

/** Bullets and arrow glyphs: list marks, or the pointers set before a caption. */
private const val MARK_CHARS =
    "\u2022\u2023\u2043\u2219\u25A0-\u25FF\u2190-\u21FF\u2794-\u27BF\u2B00-\u2BFF"
private val leadingBullet = Regex("^[$MARK_CHARS]")
/**
 * What a paragraph can start with that is not worth speaking: bullets, arrows, and the stray
 * punctuation or letter a symbol font's arrow comes out as, as in ", OUTER SPACE" or
 * "u ESCAPING GRAVITY". A lone lowercase letter other than "a", "i" or "o" before a capital
 * starts no English sentence.
 */
private val leadingMarks = Regex("^(?:[.,;:$MARK_CHARS]+\\s+|[b-hj-np-z]\\s+(?=\\p{Lu}))+")
/** A bullet or arrow standing on its own between words. */
private val markBetweenWords = Regex("(?<=\\s)[$MARK_CHARS]+(?=\\s)")

internal fun pdfStartsWithBullet(line: String): Boolean = leadingBullet.containsMatchIn(line)
private const val SOFT_HYPHEN = '\u00AD'
private const val LINE_END_HYPHENS = "-\u2010"

/** A line this much shorter than the page's typical line ends a paragraph or is a heading. */
private const val SHORT_LINE_RATIO = 0.7f
private const val MIN_LINES_FOR_TYPICAL_LENGTH = 4

/** Running headers and footers are short; a long repeated line is left alone. */
private const val MAX_RUNNING_LINE_LENGTH = 90

/** The most text moved back a page to finish a sentence that started there. */
private const val MAX_CARRIED_SENTENCE_LENGTH = 400

/**
 * Android's speech engines refuse more than 4000 characters at a time. A paragraph is cut well
 * short of that, so a page of figures or an index with no sentence in it can still be spoken.
 */
internal const val MAX_SPOKEN_PARAGRAPH_LENGTH = 3000

private val whitespaceRun = Regex("[\\s\\u00A0]+")
/** Dashes and bars set around a page number, as in "- 12 -". */
private const val NUMBER_ORNAMENTS = "\\s\\-\u2010-\u2015|\u00B7\u2022"
/** A line that can only be a page number. */
private val pageNumber = Regex("^[$NUMBER_ORNAMENTS]*\\d{1,5}[$NUMBER_ORNAMENTS]*$")
private const val ROMAN_NUMERAL =
    "(?=[ivxlcdm])m{0,3}(cm|cd|d?c{0,3})(xc|xl|l?x{0,3})(ix|iv|v?i{0,3})"
/**
 * A line that is a page number or the last word of a sentence: "xii", "12." and "mix." all fit. It
 * is taken for a page number only when a nearby page has one in the same place.
 */
private val possiblePageNumber =
    Regex("^[.$NUMBER_ORNAMENTS]*(\\d{1,5}|$ROMAN_NUMERAL)[.$NUMBER_ORNAMENTS]*$")
private val sentenceEnd = Regex("[.!?\u2026][\"'\u2019\u201D)\\]]*(\\s|$)")
/** Where an overlong paragraph is cut by choice: after a sentence, in any script. */
private val sentenceBreak = Regex("[.!?\u2026][\"'\u2019\u201D)\\]]*\\s|[\u3002\uFF01\uFF1F]")
private const val SENTENCE_FINAL = ".!?:;\u2026\u3002\uFF01\uFF1F"
private const val CLOSING_MARKS = "\"'\u2019\u201D)]"

/**
 * Whether there is a letter or a digit in the text, in any script. A row of dashes or stars has
 * none and is not worth speaking. Counted by whole characters: half of a rarer one is neither.
 */
internal fun pdfHasLetterOrDigit(text: CharSequence): Boolean {
    var index = 0
    while (index < text.length) {
        val codePoint = Character.codePointAt(text, index)
        if (Character.isLetterOrDigit(codePoint)) return true
        index += Character.charCount(codePoint)
    }
    return false
}

/** How many letters and digits, in any script, are in the text between [start] and [end]. */
internal fun pdfLetterOrDigitCount(
    text: CharSequence,
    start: Int = 0,
    end: Int = text.length
): Int {
    var count = 0
    var index = start
    while (index < end) {
        val codePoint = Character.codePointAt(text, index)
        if (Character.isLetterOrDigit(codePoint)) count++
        index += Character.charCount(codePoint)
    }
    return count
}

/**
 * A paragraph to speak. [glyphs] says where its letters and digits are drawn on its page, the
 * first glyph for the first letter or digit: it may stop short of the text's end, as where the
 * paragraph finishes a sentence on the next page, and is empty when that is not known.
 */
internal class PdfSpokenParagraph(val text: String, val glyphs: List<PdfGlyph> = emptyList()) {
    /** The paragraph from [start] on, as text cut from its front. */
    fun from(start: Int): PdfSpokenParagraph {
        val rest = text.substring(start).trim()
        val dropped = pdfLetterOrDigitCount(text) - pdfLetterOrDigitCount(rest)
        return PdfSpokenParagraph(rest, glyphs.drop(dropped))
    }

    fun followedBy(more: String) = PdfSpokenParagraph("$text $more", glyphs)

    /** The paragraph cut into pieces short enough to speak: see [pdfSpeakablePieces]. */
    fun pieces(): List<PdfSpokenParagraph> {
        val texts = pdfSpeakablePieces(text)
        if (texts.size == 1) return listOf(PdfSpokenParagraph(texts[0], glyphs))
        var offset = 0
        return texts.map { piece ->
            val count = pdfLetterOrDigitCount(piece)
            val own = if (offset < glyphs.size) {
                glyphs.subList(offset, min(glyphs.size, offset + count))
            } else {
                emptyList()
            }
            offset += count
            PdfSpokenParagraph(piece, own)
        }
    }
}

/** A run of text on one line of a page, in page points with y growing upwards. */
internal data class PdfTextRect(val left: Float, val right: Float, val bottom: Float, val top: Float)

/**
 * Where [sentence] is drawn, a rectangle for each line it is on, or an empty list when that is not
 * known. [sentence] is a piece of the paragraph's text and [before] the text just ahead of it, as
 * much as there is to tell where it is when the paragraph says the same words twice.
 */
internal fun pdfSentenceRects(
    paragraph: PdfSpokenParagraph,
    sentence: String,
    before: String?
): List<PdfTextRect> {
    if (paragraph.glyphs.isEmpty() || sentence.isBlank()) return emptyList()
    val text = paragraph.text
    val start = before?.takeIf { it.isNotEmpty() }
        ?.let { text.indexOf(it + sentence).takeIf { at -> at >= 0 }?.plus(it.length) }
        ?: text.indexOf(sentence).takeIf { it >= 0 }
        ?: return emptyList()
    val first = pdfLetterOrDigitCount(text, 0, start)
    val last = min(paragraph.glyphs.size, first + pdfLetterOrDigitCount(sentence))
    if (first >= last) return emptyList()
    return pdfGlyphRects(paragraph.glyphs.subList(first, last))
}

/**
 * The glyphs as rectangles, one for each run of them along a line. A glyph on another line, or
 * further down or back along the same one, as where PDFium ran two printed lines together, starts
 * a new run.
 */
internal fun pdfGlyphRects(glyphs: List<PdfGlyph>): List<PdfTextRect> {
    val rects = mutableListOf<PdfTextRect>()
    var run: PdfTextRect? = null
    var runLine = -1
    for (glyph in glyphs) {
        val current = run
        val height = current?.let { it.top - it.bottom } ?: 0f
        val continues = current != null && glyph.line == runLine &&
            glyph.bottom < current.top && glyph.top > current.bottom &&
            glyph.left >= current.left - height
        run = if (continues) {
            PdfTextRect(
                min(current!!.left, glyph.left),
                max(current.right, glyph.right),
                min(current.bottom, glyph.bottom),
                max(current.top, glyph.top)
            )
        } else {
            current?.let(rects::add)
            runLine = glyph.line
            PdfTextRect(glyph.left, glyph.right, glyph.bottom, glyph.top)
        }
    }
    run?.let(rects::add)
    return rects
}

/**
 * The lines of a page as PDFium reports them, trimmed, with an empty string where the page has a
 * blank line. Hyphen-break markers are kept for [pdfParagraphs].
 */
internal fun pdfPageLines(pageText: String): List<String> =
    pageText.split("\r\n", "\n", "\r")
        .map(::pdfCleanLine)
        .dropWhile(String::isEmpty)
        .dropLastWhile(String::isEmpty)

/** A line with its whitespace runs made single spaces, control characters dropped, trimmed. */
internal fun pdfCleanLine(line: String): String =
    // Whitespace first: a tab between two words is a control character too.
    line.replace(whitespaceRun, " ")
        .filter { char -> char in HYPHEN_BREAK_MARKERS || !char.isISOControl() }
        .trim()

/** Two lines match when they differ only in their digits, as "Chapter 3 - 44" and "- 46" do. */
private fun runningLineKey(line: String): String =
    line.lowercase().replace(Regex("\\d+"), "#").replace(whitespaceRun, " ").trim()

/**
 * Drops the page's first and last line when a nearby page starts or ends with the same line, give
 * or take its digits, and a first or last line that is only a page number. [neighbours] holds the
 * lines of the pages around this one; two pages each way covers headers that alternate between
 * left and right pages.
 */
internal fun pdfBodyLines(lines: List<String>, neighbours: List<List<String>>): List<String> =
    pdfBodyLines(lines, neighbours) { it }

internal fun <T> pdfBodyLines(
    lines: List<T>,
    neighbours: List<List<T>>,
    text: (T) -> String
): List<T> {
    var body = lines
    fun isRunning(line: String, edge: (List<T>) -> T?): Boolean {
        if (line.isEmpty() || line.length > MAX_RUNNING_LINE_LENGTH) return false
        if (pageNumber.matches(line)) return true
        val mayBeNumber = possiblePageNumber.matches(line)
        val key = runningLineKey(line)
        return neighbours.any { other ->
            val otherLine = edge(other)?.let(text) ?: return@any false
            runningLineKey(otherLine) == key ||
                (mayBeNumber && possiblePageNumber.matches(otherLine))
        }
    }
    val isEmpty = { line: T -> text(line).isEmpty() }
    if (body.isNotEmpty() && isRunning(text(body.first())) { it.firstOrNull() }) {
        body = body.drop(1).dropWhile(isEmpty)
    }
    if (body.isNotEmpty() && isRunning(text(body.last())) { it.lastOrNull() }) {
        body = body.dropLast(1).dropLastWhile(isEmpty)
    }
    return body
}

/**
 * Joins lines into paragraphs. A word split by a hyphen at the end of a line is put back
 * together. A blank line ends a paragraph, and so does a line much shorter than the page's
 * typical line: that is the last line of a paragraph or a heading. A wrong guess costs a pause.
 */
internal fun pdfParagraphs(lines: List<String>): List<String> {
    val lengths = lines.filter(String::isNotEmpty).map(String::length).sorted()
    val typicalLength = lengths.takeIf { it.size >= MIN_LINES_FOR_TYPICAL_LENGTH }
        ?.let { it[it.size / 2] }
    return pdfJoinLines(lines) { index, _ ->
        typicalLength != null && lines[index].length < typicalLength * SHORT_LINE_RATIO
    }
}

/**
 * Joins lines into paragraphs, putting back together a word split by a hyphen at the end of a
 * line. A blank line ends a paragraph, and so does a line [endsParagraphAfter] says ends one; it
 * is given the line's index and the index of the line its paragraph started with. Bullets and
 * arrows that start a paragraph or stand between its words are dropped.
 */
internal fun pdfJoinLines(
    lines: List<String>,
    endsParagraphAfter: (index: Int, paragraphStart: Int) -> Boolean
): List<String> = pdfJoinLineRanges(lines, endsParagraphAfter).map(PdfJoinedLines::text)

/** A paragraph [pdfJoinLineRanges] made, and the first and last of the lines it was made from. */
internal class PdfJoinedLines(val text: String, val firstLine: Int, val lastLine: Int)

/** [pdfJoinLines], saying which lines each paragraph was made from. */
internal fun pdfJoinLineRanges(
    lines: List<String>,
    endsParagraphAfter: (index: Int, paragraphStart: Int) -> Boolean
): List<PdfJoinedLines> {
    val paragraphs = mutableListOf<PdfJoinedLines>()
    val current = StringBuilder()
    var joinNextDirectly = false
    var paragraphStart = 0
    fun endParagraph(nextStart: Int) {
        val text = current.toString()
            // A marker PDFium left inside a line carries nothing to speak.
            .filter { char -> char !in HYPHEN_BREAK_MARKERS && char != SOFT_HYPHEN }
            .replace(markBetweenWords, " ")
            .replace(whitespaceRun, " ")
            .trim()
            .replace(leadingMarks, "")
        if (pdfHasLetterOrDigit(text)) {
            paragraphs += PdfJoinedLines(text, paragraphStart, nextStart - 1)
        }
        current.clear()
        joinNextDirectly = false
        paragraphStart = nextStart
    }
    lines.forEachIndexed { index, line ->
        if (line.isEmpty()) {
            endParagraph(index + 1)
            return@forEachIndexed
        }
        if (current.isNotEmpty() && !joinNextDirectly) current.append(' ')
        val nextStartsLowercase = lines.getOrNull(index + 1)?.firstOrNull()?.isLowerCase() == true
        val last = line.last()
        val beforeLast = line.getOrNull(line.length - 2)
        joinNextDirectly = when {
            last in HYPHEN_BREAK_MARKERS || last == SOFT_HYPHEN -> true
            last in LINE_END_HYPHENS -> beforeLast?.isLetter() == true && nextStartsLowercase
            else -> false
        }
        current.append(if (joinNextDirectly) line.dropLast(1) else line)
        if (!joinNextDirectly && endsParagraphAfter(index, paragraphStart)) endParagraph(index + 1)
    }
    endParagraph(lines.size)
    return paragraphs
}

/** Whether the text stops before its sentence does, as the last paragraph of a page often will. */
internal fun pdfEndsMidSentence(paragraph: String): Boolean {
    val last = paragraph.trimEnd().trimEnd { it in CLOSING_MARKS }.lastOrNull() ?: return false
    return last !in SENTENCE_FINAL
}

/**
 * Splits a paragraph after its first sentence end: the part that finishes a sentence begun on the
 * page before, and the rest. The first part is empty when no sentence ends soon enough.
 */
internal fun pdfLeadingSentenceEnd(paragraph: String): Pair<String, String> {
    val end = sentenceEnd.find(paragraph)?.range?.last?.plus(1)
        ?.takeIf { it <= MAX_CARRIED_SENTENCE_LENGTH }
        ?: return "" to paragraph
    return paragraph.substring(0, end).trim() to paragraph.substring(end).trim()
}

/**
 * Cuts a paragraph too long to speak in one go into pieces that are not: after a sentence where
 * there is one, else between two words.
 */
internal fun pdfSpeakablePieces(paragraph: String): List<String> {
    if (paragraph.length <= MAX_SPOKEN_PARAGRAPH_LENGTH) return listOf(paragraph)
    val pieces = mutableListOf<String>()
    var start = 0
    while (paragraph.length - start > MAX_SPOKEN_PARAGRAPH_LENGTH) {
        val window = paragraph.substring(start, start + MAX_SPOKEN_PARAGRAPH_LENGTH)
        var cut = sentenceBreak.findAll(window).lastOrNull()?.range?.last?.plus(1)
            ?: window.lastIndexOf(' ').takeIf { it > 0 }
            ?: MAX_SPOKEN_PARAGRAPH_LENGTH
        // Not between the two halves of one character.
        if (cut > 1 && window[cut - 1].isHighSurrogate()) cut--
        pieces += window.substring(0, cut).trim()
        start += cut
        while (start < paragraph.length && paragraph[start].isWhitespace()) start++
    }
    pieces += paragraph.substring(start).trim()
    return pieces.filter(String::isNotEmpty)
}

/**
 * The paragraphs to speak for each page of a document. A sentence that runs over the end of a
 * page is finished on that page, so it is spoken in one piece and the page turns after it.
 * [readLines] gives a page's lines, or null when they cannot be read.
 */
internal class PdfSpeechPages private constructor(
    private val pageCount: Int,
    private val readLines: LinesReader
) {
    /** [pageText] gives a page's raw text, or null when it cannot be read. */
    constructor(pageCount: Int, pageText: (Int) -> String?) :
        this(pageCount, LinesReader { index -> pageText(index)?.let(::pdfTextLines) })

    fun interface LinesReader {
        fun read(pageIndex: Int): List<PdfTextLine>?
    }

    private val lines = PageCache<List<PdfTextLine>>()
    private val bodies = PageCache<List<PdfSpokenParagraph>>()

    /**
     * Empty for a page with nothing to speak, such as a scan or a blank page. [startPage] is the
     * page reading aloud was started on. It keeps its first sentence even when that looks like
     * the end of one from the page before: the listener asked for this page from the top.
     */
    fun paragraphs(pageIndex: Int, startPage: Int? = null): List<String> =
        spokenParagraphs(pageIndex, startPage).map(PdfSpokenParagraph::text)

    /** [paragraphs] with where each one's letters and digits are drawn on the page. */
    fun spokenParagraphs(pageIndex: Int, startPage: Int? = null): List<PdfSpokenParagraph> {
        if (pageIndex !in 0 until pageCount) return emptyList()
        val own = ownParagraphs(pageIndex, startPage)
        val carriedIn = carriedBack(pageIndex + 1, startPage)
        val paragraphs = when {
            carriedIn.isEmpty() -> own
            own.isEmpty() -> listOf(PdfSpokenParagraph(carriedIn))
            else -> own.dropLast(1) + own.last().followedBy(carriedIn)
        }
        return paragraphs.flatMap(PdfSpokenParagraph::pieces)
    }

    /** The page's paragraphs without the sentence end that belongs to the page before. */
    private fun ownParagraphs(pageIndex: Int, startPage: Int?): List<PdfSpokenParagraph> {
        val body = body(pageIndex)
        val carried = carriedBack(pageIndex, startPage)
        if (carried.isEmpty()) return body
        val first = body.first()
        val rest = pdfLeadingSentenceEnd(first.text).second
        if (rest.isEmpty()) return body.drop(1)
        return listOf(first.from(first.text.length - rest.length)) + body.drop(1)
    }

    /** What the start of this page gives back to the page before to finish its last sentence. */
    private fun carriedBack(pageIndex: Int, startPage: Int?): String {
        if (pageIndex == startPage) return ""
        if (pageIndex !in 1 until pageCount) return ""
        val previous = body(pageIndex - 1).lastOrNull() ?: return ""
        if (!pdfEndsMidSentence(previous.text)) return ""
        val first = body(pageIndex).firstOrNull() ?: return ""
        return pdfLeadingSentenceEnd(first.text).first
    }

    private fun body(pageIndex: Int): List<PdfSpokenParagraph> = bodies.get(pageIndex) {
        val neighbours = (pageIndex - 2..pageIndex + 2)
            .filter { it != pageIndex && it in 0 until pageCount }
            .map(::lines)
        val body = pdfBodyLines(lines(pageIndex), neighbours, PdfTextLine::text)
        if (body.all { line -> line.text.isEmpty() || line.box != null }) {
            pdfLaidOutSpokenParagraphs(body)
        } else {
            pdfParagraphs(body.map(PdfTextLine::text)).map { PdfSpokenParagraph(it) }
        }
    }

    /** Text set sideways, such as a spine label or the marks on a scale, is not read. */
    private fun lines(pageIndex: Int): List<PdfTextLine> = lines.get(pageIndex) {
        readLines.read(pageIndex).orEmpty().filter { line -> line.box?.rotated != true }
    }

    companion object {
        /** [pageLines] gives a page's lines with where they sit on the page, when it can. */
        fun laidOut(pageCount: Int, pageLines: (Int) -> List<PdfTextLine>?): PdfSpeechPages =
            PdfSpeechPages(pageCount, LinesReader(pageLines))
    }

    /** Speech moves through the pages in order, so a few recent pages are all that is reused. */
    private class PageCache<T> {
        private val entries = object : LinkedHashMap<Int, T>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, T>?): Boolean =
                size > 12
        }

        @Synchronized
        fun get(pageIndex: Int, load: () -> T): T =
            entries[pageIndex] ?: load().also { entries[pageIndex] = it }
    }
}
