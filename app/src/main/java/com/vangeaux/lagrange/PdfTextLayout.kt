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

/** A line of page text, with its box when the PDF's layout could be read. */
internal data class PdfTextLine(val text: String, val box: PdfLineBox? = null)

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
        lines += PdfTextLine(pdfCleanLine(text.toString()), box)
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
    pdfJoinLines(lines.map(PdfTextLine::text)) { index, paragraphStart ->
        endsParagraphAfter(lines, index, paragraphStart)
    }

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
