package com.vangeaux.lagrange

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/*
 * Plain page text cannot tell a narrow caption from the end of a paragraph, or a box beside the
 * text from the text itself: a magazine-style page comes out with a caption spoken a line at a
 * time and unrelated boxes run together. Where PDFium can say where each character sits, lines
 * are grouped by their place on the page instead.
 */

/** Where a line of PDF text sits, in page points, with y growing upwards as PDF has it. */
internal data class PdfLineBox(
    val left: Float,
    val right: Float,
    val bottom: Float,
    val top: Float,
    /**
     * The height of the line's tallest character, a capital or a letter such as "h" or "g": its
     * type size, which unlike the box's height does not grow when PDFium runs two printed lines
     * together as one, and is much the same for a line in capitals and one in lowercase.
     */
    val glyphHeight: Float = top - bottom,
    /** Set sideways or upside down, as a spine label or the marks on a scale are. */
    val rotated: Boolean = false
) {
    val width: Float get() = right - left
    val height: Float get() = top - bottom

    /** The line's height for spacing, at most what one printed line of its type would take. */
    val lineHeight: Float get() = min(height, MAX_LINE_TO_GLYPH_HEIGHT * glyphHeight)
}

/** A printed line is rarely more than this many times taller than its tallest character. */
private const val MAX_LINE_TO_GLYPH_HEIGHT = 2f

/** Where one letter or digit is drawn, in page points, and which line of the page it is on. */
internal class PdfGlyph(
    val left: Float,
    val right: Float,
    val bottom: Float,
    val top: Float,
    val line: Int
)

/**
 * A line of page text, with its box when the PDF's layout could be read. [glyphs] holds where each
 * letter or digit of [text] is drawn, in order, and is empty when that is not known.
 */
internal data class PdfTextLine(
    val text: String,
    val box: PdfLineBox? = null,
    val glyphs: List<PdfGlyph> = emptyList()
)

/** Lines from text alone, without boxes: read aloud then goes by line lengths. */
internal fun pdfTextLines(pageText: String): List<PdfTextLine> =
    pdfPageLines(pageText).map { line -> PdfTextLine(line) }

/** Values per character from the native library: see nativePageChars in pdf_page_text.c. */
internal const val PDF_CHAR_FIELDS = 8
private const val CHAR_FLAG_GENERATED = 1
private const val CHAR_FLAG_HYPHEN = 2

/** A character turned more than this far from level, in radians, is set sideways. */
private const val ROTATED_ANGLE = 0.3

/**
 * Builds the page's lines from PDFium's characters, with a box around the characters each line
 * actually draws. Spaces and line breaks PDFium added have no place on the page and are left out
 * of the box. A hyphen PDFium found splitting a word at a line end becomes the marker
 * [pdfParagraphs] expects, as it is in PDFium's plain text.
 */
internal fun pdfLinesFromChars(chars: FloatArray): List<PdfTextLine> {
    val lines = mutableListOf<PdfTextLine>()
    val text = StringBuilder()
    var left = Float.POSITIVE_INFINITY
    var right = Float.NEGATIVE_INFINITY
    var bottom = Float.POSITIVE_INFINITY
    var top = Float.NEGATIVE_INFINITY
    var placed = 0
    var rotated = 0
    var tallestGlyph = 0f
    // Left, right, bottom and top of each letter or digit of the line, in order.
    val glyphEdges = mutableListOf<Float>()
    fun endLine() {
        val box = if (placed > 0) {
            PdfLineBox(
                left,
                right,
                bottom,
                top,
                glyphHeight = tallestGlyph,
                rotated = rotated * 2 > placed
            )
        } else {
            null
        }
        tallestGlyph = 0f
        val lineText = pdfCleanLine(text.toString())
        val lineIndex = lines.size
        val glyphs = if (box != null && glyphEdges.size / 4 == pdfLetterOrDigitCount(lineText)) {
            List(glyphEdges.size / 4) { i ->
                PdfGlyph(
                    glyphEdges[4 * i],
                    glyphEdges[4 * i + 1],
                    glyphEdges[4 * i + 2],
                    glyphEdges[4 * i + 3],
                    lineIndex
                )
            }
        } else {
            emptyList()
        }
        lines += PdfTextLine(lineText, box, glyphs)
        glyphEdges.clear()
        text.clear()
        left = Float.POSITIVE_INFINITY
        right = Float.NEGATIVE_INFINITY
        bottom = Float.POSITIVE_INFINITY
        top = Float.NEGATIVE_INFINITY
        placed = 0
        rotated = 0
    }
    var afterCarriageReturn = false
    var index = 0
    while (index + PDF_CHAR_FIELDS <= chars.size) {
        val codePoint = chars[index].toInt()
        val charLeft = chars[index + 1]
        val charRight = chars[index + 2]
        val charBottom = chars[index + 3]
        val charTop = chars[index + 4]
        val angle = chars[index + 6]
        val flags = chars[index + 7].toInt()
        index += PDF_CHAR_FIELDS
        when (codePoint) {
            '\r'.code -> {
                endLine()
                afterCarriageReturn = true
                continue
            }
            '\n'.code -> {
                if (!afterCarriageReturn) endLine()
                afterCarriageReturn = false
                continue
            }
        }
        afterCarriageReturn = false
        if (codePoint <= 0 || !Character.isValidCodePoint(codePoint)) continue
        if (flags and CHAR_FLAG_HYPHEN != 0) {
            text.append(PDF_HYPHEN_BREAK_MARKER)
            continue
        }
        text.appendCodePoint(codePoint)
        if (Character.isLetterOrDigit(codePoint)) {
            glyphEdges += charLeft
            glyphEdges += charRight
            glyphEdges += charBottom
            glyphEdges += charTop
        }
        val drawn = flags and CHAR_FLAG_GENERATED == 0 &&
            !Character.isWhitespace(codePoint) &&
            charRight > charLeft && charTop > charBottom
        if (!drawn) continue
        left = min(left, charLeft)
        right = max(right, charRight)
        bottom = min(bottom, charBottom)
        top = max(top, charTop)
        tallestGlyph = max(tallestGlyph, charTop - charBottom)
        placed++
        if (angle >= 0f && min(angle.toDouble(), 2 * PI - angle) > ROTATED_ANGLE) rotated++
    }
    endLine()
    return lines
        .dropWhile { it.text.isEmpty() }
        .dropLastWhile { it.text.isEmpty() }
}

/**
 * A line whose characters are this many times taller than the next line's is in another type
 * size: a title over smaller text.
 */
private const val TYPE_SIZE_RATIO = 1.6f
/** The next line more than this many line heights below starts another block. */
private const val BLOCK_GAP = 1.0f
/** Two lines of one block share at least this much of the narrower one's width. */
private const val MIN_COLUMN_OVERLAP = 0.5f
/** A line ending a sentence this much narrower than its block ends the paragraph. */
private const val SENTENCE_END_WIDTH = 0.85f
/** A line this much narrower than its block, before a capital, is a heading or a last line. */
private const val HEADING_WIDTH = 0.6f

private val SENTENCE_END = Regex("[.!?:\u2026][\"'\u2019\u201D)\\]]*$")

/**
 * Joins laid-out lines into paragraphs. A paragraph ends where the next line belongs to another
 * block, as a caption or a box beside the text does: it starts higher up the page, further down
 * than lines are spaced, or in another column. It also ends after a title, a heading in
 * capitals, a line that ends its sentence well short of the block's width, and before a bullet.
 * Lines without a box, and blank lines, are treated as [pdfParagraphs] treats them.
 */
internal fun pdfLaidOutParagraphs(lines: List<PdfTextLine>): List<String> =
    pdfLaidOutSpokenParagraphs(lines).map(PdfSpokenParagraph::text)

/**
 * [pdfLaidOutParagraphs] with where each paragraph's letters and digits are drawn, in reading
 * order: see [pdfReadingOrder].
 */
internal fun pdfLaidOutSpokenParagraphs(lines: List<PdfTextLine>): List<PdfSpokenParagraph> {
    val joined = pdfJoinLineRanges(lines.map(PdfTextLine::text)) { index, paragraphStart ->
        endsParagraphAfter(lines, index, paragraphStart)
    }
    val blocks = joined.map { paragraph ->
        val own = lines.subList(paragraph.firstLine, paragraph.lastLine + 1)
        PdfTextBlock(
            PdfSpokenParagraph(paragraph.text, paragraphGlyphs(paragraph.text, own)),
            enclosingBox(own),
            lineCount = own.count { it.text.isNotEmpty() }
        )
    }
    return pdfReadingOrder(blocks).map(PdfTextBlock::paragraph)
}

/** A paragraph with the box around its lines, null when a line has none. */
internal class PdfTextBlock(
    val paragraph: PdfSpokenParagraph,
    val box: PdfLineBox?,
    val lineCount: Int = 1
)

/**
 * The paragraph's glyphs, one for each of its letters and digits. Text dropped from the start of
 * a paragraph, such as an arrow that came out as "u", had glyphs of its own: they are skipped.
 */
private fun paragraphGlyphs(text: String, lines: List<PdfTextLine>): List<PdfGlyph> {
    if (lines.any { line -> line.glyphs.isEmpty() && pdfHasLetterOrDigit(line.text) }) {
        return emptyList()
    }
    val glyphs = lines.flatMap(PdfTextLine::glyphs)
    val dropped = glyphs.size - pdfLetterOrDigitCount(text)
    return if (dropped < 0) emptyList() else glyphs.drop(dropped)
}

private fun enclosingBox(lines: List<PdfTextLine>): PdfLineBox? {
    val boxes = lines.filter { it.text.isNotEmpty() }.map { it.box ?: return null }
    if (boxes.isEmpty()) return null
    return PdfLineBox(
        left = boxes.minOf(PdfLineBox::left),
        right = boxes.maxOf(PdfLineBox::right),
        bottom = boxes.minOf(PdfLineBox::bottom),
        top = boxes.maxOf(PdfLineBox::top),
        glyphHeight = boxes.maxOf(PdfLineBox::glyphHeight)
    )
}

/**
 * Puts a page's blocks in the order a reader takes them: the page's title first, then from the
 * top down and from the left, a column at a time. A PDF stores text in whatever order it was
 * drawn, which on an illustrated page jumps between boxes. The page is cut at its widest gap that
 * no block crosses, a gutter between columns or a space between rows, and each part is cut again.
 * Blocks that no cut can part, as where one overlaps another, go from the top down.
 */
internal fun pdfReadingOrder(blocks: List<PdfTextBlock>): List<PdfTextBlock> {
    if (blocks.size < 2 || blocks.any { it.box == null }) return blocks
    val typeSize = blocks.map { it.box!!.glyphHeight }.sorted()[blocks.size / 2]
    val ordered = readingOrder(blocks, unit = max(typeSize, 1f))
    // The title stays among the blocks while they are ordered: its column starts at the top.
    val title = pageTitle(blocks, typeSize) ?: return ordered
    return listOf(title) + (ordered - title)
}

/** The block in much larger type than the page's text at the very top, if there is one. */
private fun pageTitle(blocks: List<PdfTextBlock>, typeSize: Float): PdfTextBlock? {
    val highest = blocks.maxOf { it.box!!.top }
    return blocks
        .filter { block ->
            val box = block.box!!
            box.glyphHeight >= TYPE_SIZE_RATIO * typeSize &&
                box.top >= highest - TITLE_REACH * box.glyphHeight
        }
        .maxByOrNull { it.box!!.glyphHeight }
}

/** A title this many of its own character heights below the page's highest text is still at the top. */
private const val TITLE_REACH = 2f
/** Rows are parted by a space at least this many character heights tall: not a heading's gap. */
private const val MIN_ROW_GAP = 1f
/** A part that starts this many character heights higher than the one left of it is read first. */
private const val HIGHER_START = 4f

private fun readingOrder(blocks: List<PdfTextBlock>, unit: Float): List<PdfTextBlock> {
    if (blocks.size < 2) return blocks
    val columns = partAlong(blocks, minGap = 0f, start = { it.left }, end = { it.right })
        ?.takeUnless { isTableRows(it.parts) }
    // Rows from the top down: y grows upwards, so a row's start is its top, negated.
    val rows = partAlong(
        blocks,
        minGap = MIN_ROW_GAP * unit,
        start = { -it.top },
        end = { -it.bottom }
    )
    val parts = when {
        columns == null -> rows?.parts
        rows == null || columns.widestGap >= rows.widestGap -> columnsInReadingOrder(columns.parts, unit)
        else -> rows.parts
    } ?: return blocks.sortedByDescending { it.box!!.top }
    return parts.flatMap { readingOrder(it, unit) }
}

/** Columns from the left, unless one starts well above the others, as a box low on the left does. */
private fun columnsInReadingOrder(
    columns: List<List<PdfTextBlock>>,
    unit: Float
): List<List<PdfTextBlock>> {
    val tops = columns.map { column -> column.maxOf { it.box!!.top } }
    if (tops.max() - tops.min() <= HIGHER_START * unit) return columns
    return columns.indices.sortedByDescending { tops[it] }.map(columns::get)
}

private class PdfParting(val parts: List<List<PdfTextBlock>>, val widestGap: Float)

/**
 * Parts the blocks in two at the widest gap along one axis that no block crosses, if it is wider
 * than [minGap]: the part before it along the axis first. Each part keeps the blocks in the order
 * they came in, and is parted again in its turn. Null when there is no such gap.
 */
private fun partAlong(
    blocks: List<PdfTextBlock>,
    minGap: Float,
    start: (PdfLineBox) -> Float,
    end: (PdfLineBox) -> Float
): PdfParting? {
    val sorted = blocks.indices.sortedBy { start(blocks[it].box!!) }
    var reach = Float.NEGATIVE_INFINITY
    var widestGap = minGap
    var cut = -1
    sorted.forEachIndexed { position, index ->
        val box = blocks[index].box!!
        val gap = start(box) - reach
        if (position > 0 && gap > widestGap) {
            widestGap = gap
            cut = position
        }
        reach = max(reach, end(box))
    }
    if (cut < 0) return null
    val parts = listOf(sorted.subList(0, cut), sorted.subList(cut, sorted.size))
    return PdfParting(parts.map { part -> part.sorted().map(blocks::get) }, widestGap)
}

/**
 * Columns of single lines side by side, row for row, are a table such as a fact box, "Diameter"
 * beside "12,756 km": it reads across, a row at a time, not down each column.
 */
private fun isTableRows(columns: List<List<PdfTextBlock>>): Boolean {
    if (columns.any { column -> column.any { it.lineCount > 1 } }) return false
    val all = columns.flatten()
    val besideAnother = all.count { block ->
        val box = block.box!!
        columns.any { column ->
            block !in column && column.any { other ->
                val otherBox = other.box!!
                val overlap = min(box.top, otherBox.top) - max(box.bottom, otherBox.bottom)
                overlap > TABLE_ROW_OVERLAP * min(box.height, otherBox.height)
            }
        }
    }
    return besideAnother >= TABLE_ROW_SHARE * all.size
}

/** Two single lines that share this much of their height sit on one row. */
private const val TABLE_ROW_OVERLAP = 0.5f
/** At least this share of single lines in columns sit on a row with another: a table. */
private const val TABLE_ROW_SHARE = 0.8f

private fun endsParagraphAfter(lines: List<PdfTextLine>, index: Int, paragraphStart: Int): Boolean {
    val line = lines[index]
    val next = lines.getOrNull(index + 1) ?: return true
    if (next.text.isEmpty()) return true
    if (pdfStartsWithBullet(next.text)) return true
    val a = line.box ?: return false
    val b = next.box ?: return false
    val unit = max(max(a.lineHeight, b.lineHeight), 1f)
    val larger = max(a.glyphHeight, b.glyphHeight)
    if (larger > TYPE_SIZE_RATIO * max(min(a.glyphHeight, b.glyphHeight), 0.1f)) return true
    // Further up the page than this line: the start of another block or column.
    if (b.bottom > a.bottom + unit / 2) return true
    if (a.bottom - b.top > BLOCK_GAP * unit) return true
    val overlap = min(a.right, b.right) - max(a.left, b.left)
    if (overlap < MIN_COLUMN_OVERLAP * min(a.width, b.width)) return true
    if (isCapitalsHeading(line.text) && startsWithCapitalisedWord(next.text)) return true
    var blockWidth = b.width
    for (i in paragraphStart..index) {
        lines[i].box?.let { box -> blockWidth = max(blockWidth, box.width) }
    }
    if (SENTENCE_END.containsMatchIn(line.text) && a.width < SENTENCE_END_WIDTH * blockWidth) {
        return true
    }
    val nextStart = next.text.firstOrNull { it.isLetterOrDigit() }
    return a.width < HEADING_WIDTH * blockWidth &&
        nextStart != null && (nextStart.isUpperCase() || nextStart.isDigit())
}

/**
 * Whether the line starts with a word like "Earth" rather than "earth" or "ROLL". Words in
 * capitals that go on in lowercase or in more capitals, as in "WE CAN USE / light energy" or
 * "BARBECUE / ROLL This is", are a caption's opening words, not a heading.
 */
private fun startsWithCapitalisedWord(text: String): Boolean {
    val start = text.trimStart { !it.isLetter() }
    val word = start.takeWhile(Char::isLetter)
    if (word.firstOrNull()?.isUpperCase() != true) return false
    if (word.length > 1) return word.drop(1).any(Char::isLowerCase)
    // "A" or "I": capitalised when the sentence goes on in lowercase, as in "A place without".
    val following = start.drop(1).trimStart().takeWhile(Char::isLetter)
    return following.firstOrNull()?.isLowerCase() == true
}

/** A line of at least two letters, none of them lowercase, such as "THE EDGE OF SPACE". */
private fun isCapitalsHeading(text: String): Boolean {
    val letters = text.filter(Char::isLetter)
    return letters.length >= 2 && letters.none(Char::isLowerCase) && letters.any(Char::isUpperCase)
}
