package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTextLayoutTest {
    @Test
    fun `characters become lines boxed around what they draw`() {
        val chars = Chars()
            .text("Hi", left = 10f, bottom = 100f, height = 8f)
            .generated(' ')
            .text("you", left = 30f, bottom = 99f, height = 9f)
            .lineBreak()
            .text("next", left = 10f, bottom = 88f, height = 8f)
            .build()

        val lines = pdfLinesFromChars(chars)

        assertEquals(listOf("Hi you", "next"), lines.map(PdfTextLine::text))
        val first = requireNotNull(lines[0].box)
        assertEquals(10f, first.left)
        assertEquals(30f + 3 * CHAR_WIDTH, first.right)
        assertEquals(99f, first.bottom)
        assertEquals(108f, first.top)
        assertEquals(9f, first.glyphHeight)
        assertFalse(first.rotated)
    }

    @Test
    fun `a hyphen splitting a word becomes the marker the paragraphs join on`() {
        val chars = Chars()
            .text("extra", left = 10f, bottom = 100f, height = 8f)
            .hyphen()
            .lineBreak()
            .text("ordinary", left = 10f, bottom = 88f, height = 8f)
            .build()

        val lines = pdfLinesFromChars(chars)

        assertEquals("extra$PDF_HYPHEN_BREAK_MARKER", lines[0].text)
        assertEquals(listOf("extraordinary"), pdfLaidOutParagraphs(lines))
    }

    @Test
    fun `sideways text is marked and lines without drawn characters have no box`() {
        val chars = Chars()
            .text("OBSERVING", left = 10f, bottom = 100f, height = 8f, angle = 1.57f)
            .lineBreak()
            .generated(' ')
            .lineBreak()
            .text("level", left = 10f, bottom = 80f, height = 8f, angle = 6.2f)
            .build()

        val lines = pdfLinesFromChars(chars)

        assertTrue(requireNotNull(lines[0].box).rotated)
        assertEquals("", lines[1].text)
        assertNull(lines[1].box)
        assertFalse(requireNotNull(lines[2].box).rotated)
    }

    @Test
    fun `a narrow ragged caption is one paragraph`() {
        // The lines of a caption beside a picture, each much shorter than the page's text.
        val caption = listOf(
            line("ROLL This is", 118f, 171f, 412f),
            line("a slow, rotating", 118f, 175f, 400f),
            line("movement used", 118f, 175f, 390f),
            line("to stop any part", 118f, 176f, 377f),
            line("from getting", 117f, 163f, 366f),
            line("or too cold.", 118f, 158f, 355f)
        )

        assertEquals(
            listOf(
                "ROLL This is a slow, rotating movement used to stop any part from getting " +
                    "or too cold."
            ),
            pdfLaidOutParagraphs(caption)
        )
    }

    @Test
    fun `blocks in other places on the page are separate paragraphs`() {
        val lines = listOf(
            line("He or she would be unable to breathe, but would still", 70f, 300f, 600f),
            line("have time to reach safety before losing consciousness", 70f, 300f, 588f),
            // A caption in another column, further up the page.
            line("THE ATMOSPHERE protects Earth from harmful", 480f, 680f, 700f),
            line("radiation and the full heat of the Sun.", 480f, 670f, 688f),
            // Another caption in the same column, far below it.
            line("OUTER SPACE Even in places far from stars,", 480f, 680f, 500f),
            line("space contains a few hydrogen atoms.", 480f, 660f, 488f)
        )

        // The captions' column starts well above the text on the left, so it is read first.
        assertEquals(
            listOf(
                "THE ATMOSPHERE protects Earth from harmful radiation and the full heat of the Sun.",
                "OUTER SPACE Even in places far from stars, space contains a few hydrogen atoms.",
                "He or she would be unable to breathe, but would still have time to reach " +
                    "safety before losing consciousness"
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `titles and headings in capitals end before the text under them`() {
        val lines = listOf(
            line("What is space?", 240f, 556f, 690f, glyph = 50f),
            line("We live on a small, blue planet called Earth. It has", 240f, 535f, 663f),
            line("a surface of liquid water and rock.", 240f, 430f, 651f),
            line("THE EDGE OF SPACE", 340f, 479f, 620f),
            line("Earth's atmosphere does not end suddenly but gets", 340f, 529f, 608f),
            line("thinner as you travel up from the ground.", 340f, 500f, 596f)
        )

        assertEquals(
            listOf(
                "What is space?",
                "We live on a small, blue planet called Earth. It has a surface of liquid water " +
                    "and rock.",
                "THE EDGE OF SPACE",
                "Earth's atmosphere does not end suddenly but gets thinner as you travel up " +
                    "from the ground."
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `a caption's opening words in capitals run on into it`() {
        val lines = listOf(
            line("WE CAN USE", 34f, 103f, 735f),
            line("light energy to measure", 34f, 118f, 722f),
            line("the composition", 34f, 91f, 711f),
            line("BARBECUE", 118f, 178f, 423f),
            line("ROLL This is a slow", 118f, 175f, 412f)
        )

        assertEquals(
            listOf(
                "WE CAN USE light energy to measure the composition",
                "BARBECUE ROLL This is a slow"
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `a heading in capitals ends before a one-letter first word`() {
        val lines = listOf(
            line("IN A VACUUM", 119f, 210f, 728f),
            line("A place without any air or gas is called a", 119f, 320f, 709f),
            line("vacuum.", 119f, 160f, 695f)
        )

        assertEquals(
            listOf("IN A VACUUM", "A place without any air or gas is called a vacuum."),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `a sentence ending short of the block ends the paragraph and a full line does not`() {
        val lines = listOf(
            line("The first paragraph runs the full width of the text.", 40f, 360f, 500f),
            line("It ends here.", 40f, 120f, 488f),
            line("A second one starts with a line as wide as the rest.", 40f, 360f, 476f),
            line("It goes on to the very end of the text column here.", 40f, 358f, 464f),
            line("and finishes.", 40f, 120f, 452f)
        )

        assertEquals(
            listOf(
                "The first paragraph runs the full width of the text. It ends here.",
                "A second one starts with a line as wide as the rest. It goes on to the very " +
                    "end of the text column here. and finishes."
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `lines PDFium ran together do not count as a title`() {
        val lines = listOf(
            line("an old agency that housed a number of research", 38f, 360f, 171f),
            // Three printed lines in one box: tall, but its letters are the same size.
            PdfTextLine(
                "laboratories to advance the field of aeronautics. Another place was the",
                PdfLineBox(38f, 360f, 129f, 167f, glyphHeight = 10f)
            ),
            line("satellite as part of a large international undertaking", 38f, 360f, 115f)
        )

        assertEquals(1, pdfLaidOutParagraphs(lines).size)
    }

    @Test
    fun `bullets start paragraphs and are not spoken`() {
        val lines = listOf(
            line("\u25A0 In the US, anyone who flies above an altitude of", 70f, 300f, 600f),
            line("60 miles gets a special badge.", 70f, 290f, 588f),
            line("\u25A0 Our most common name for people who travel into", 70f, 300f, 576f),
            line("space is astronauts.", 70f, 200f, 564f)
        )

        assertEquals(
            listOf(
                "In the US, anyone who flies above an altitude of 60 miles gets a special badge.",
                "Our most common name for people who travel into space is astronauts."
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `arrows a symbol font turns into punctuation or a letter are not spoken`() {
        assertEquals(
            listOf("OUTER SPACE Even far from stars"),
            pdfParagraphs(listOf(", OUTER SPACE Even far from stars"))
        )
        assertEquals(listOf("BARBECUE ROLL"), pdfParagraphs(listOf(". BARBECUE ROLL")))
        assertEquals(listOf("The Sun's light"), pdfParagraphs(listOf("u The Sun's light")))
        assertEquals(listOf("a small step"), pdfParagraphs(listOf("a small step")))
        assertEquals(listOf("I Robot"), pdfParagraphs(listOf("I Robot")))
        assertEquals(listOf("o Brother"), pdfParagraphs(listOf("o Brother")))
    }

    @Test
    fun `laid out pages leave out sideways text and fall back to text without boxes`() {
        val laidOut = PdfSpeechPages.laidOut(1) {
            listOf(
                line("OBSERVING THE UNIVERSE", 589f, 597f, 528f, rotated = true),
                line("FACT FILE", 108f, 155f, 729f),
                line("In the US, anyone who flies above an altitude of", 70f, 300f, 700f),
                line("60 miles gets a special badge.", 70f, 290f, 688f)
            )
        }
        assertEquals(
            listOf(
                "FACT FILE",
                "In the US, anyone who flies above an altitude of 60 miles gets a special badge."
            ),
            laidOut.paragraphs(0)
        )

        val textOnly = PdfSpeechPages.laidOut(1) { pdfTextLines("A short caption\nover two lines") }
        assertEquals(listOf("A short caption over two lines"), textOnly.paragraphs(0))
    }

    @Test
    fun `columns under a title are read one after the other`() {
        val lines = listOf(
            // Drawn right column first, as an illustrated page often is.
            line("The right column has its own text in it.", 320f, 560f, 600f),
            line("", 0f, 0f, 0f),
            line("The left column starts here and", 40f, 280f, 600f),
            line("goes on for a second line.", 40f, 270f, 588f),
            line("", 0f, 0f, 0f),
            line("Space", 40f, 300f, 700f, glyph = 30f),
            line("", 0f, 0f, 0f),
            line("Its second paragraph is lower down.", 40f, 280f, 560f)
        )

        assertEquals(
            listOf(
                "Space",
                "The left column starts here and goes on for a second line.",
                "Its second paragraph is lower down.",
                "The right column has its own text in it."
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `headings side by side each go with the text under them`() {
        val lines = listOf(
            line("EARTH AND MOON", 60f, 190f, 173f),
            line("THE SOLAR SYSTEM", 286f, 420f, 173f),
            line("Earth's nearest neighbor is the Moon, our", 60f, 250f, 160f),
            line("planet's only natural satellite.", 60f, 240f, 148f),
            line("Earth is one of many objects that orbit the", 286f, 560f, 160f),
            line("star we call the Sun.", 286f, 500f, 148f)
        )

        assertEquals(
            listOf(
                "EARTH AND MOON",
                "Earth's nearest neighbor is the Moon, our planet's only natural satellite.",
                "THE SOLAR SYSTEM",
                "Earth is one of many objects that orbit the star we call the Sun."
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `a box low on the left is read after the text higher up`() {
        val lines = listOf(
            line("ESCAPING GRAVITY", 35f, 92f, 140f),
            line("", 0f, 0f, 0f),
            line("IN A VACUUM", 120f, 210f, 728f),
            line("A place without any air is a vacuum.", 120f, 350f, 712f)
        )

        assertEquals(
            listOf("IN A VACUUM", "A place without any air is a vacuum.", "ESCAPING GRAVITY"),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `a table of single lines reads a row at a time`() {
        val lines = listOf(
            line("Diameter", 40f, 90f, 500f),
            line("", 0f, 0f, 0f),
            line("12,756 km", 200f, 250f, 500f),
            line("", 0f, 0f, 0f),
            line("Moons", 40f, 80f, 485f),
            line("", 0f, 0f, 0f),
            line("1", 200f, 205f, 485f)
        )

        assertEquals(listOf("Diameter", "12,756 km", "Moons", "1"), pdfLaidOutParagraphs(lines))
    }

    @Test
    fun `blocks that overlap are read from the top down`() {
        val lines = listOf(
            // Reaching up beside the paragraph's last line.
            line("PYRAMID This temple has 365 steps.", 180f, 400f, 145f),
            line("", 0f, 0f, 0f),
            line("Ancient peoples watched the sky with care", 40f, 240f, 160f),
            line("and kept calendars by what they saw.", 40f, 230f, 148f)
        )

        assertEquals(
            listOf(
                "Ancient peoples watched the sky with care and kept calendars by what they saw.",
                "PYRAMID This temple has 365 steps."
            ),
            pdfLaidOutParagraphs(lines)
        )
    }

    @Test
    fun `each letter and digit keeps where it is drawn`() {
        val chars = Chars()
            .text("Hi", left = 10f, bottom = 100f, height = 8f)
            .generated(' ')
            .text("you2", left = 30f, bottom = 99f, height = 9f)
            .build()

        val glyphs = pdfLinesFromChars(chars).single().glyphs

        assertEquals(6, glyphs.size)
        assertEquals(30f, glyphs[2].left)
        assertEquals(30f + CHAR_WIDTH, glyphs[2].right)
        assertEquals(99f, glyphs[5].bottom)
    }

    @Test
    fun `the sentence being read is found on each line it is on`() {
        val chars = Chars()
            .text("The Sun is a star. It", left = 10f, bottom = 100f, height = 8f)
            .lineBreak()
            .text("shines. The end.", left = 10f, bottom = 88f, height = 8f)
            .build()
        val paragraph = PdfSpeechPages.laidOut(1) { pdfLinesFromChars(chars) }
            .spokenParagraphs(0)
            .single()

        val rects = pdfSentenceRects(paragraph, "It shines.", before = "The Sun is a star. ")

        assertEquals(
            listOf(
                PdfTextRect(10f + 19 * CHAR_WIDTH, 10f + 21 * CHAR_WIDTH, 100f, 108f),
                PdfTextRect(10f, 10f + 6 * CHAR_WIDTH, 88f, 96f)
            ),
            rects
        )
    }

    @Test
    fun `a sentence said twice is told apart by the text before it`() {
        val chars = Chars().text("Go on. Go on. Stop.", left = 10f, bottom = 100f, height = 8f).build()
        val paragraph = PdfSpeechPages.laidOut(1) { pdfLinesFromChars(chars) }
            .spokenParagraphs(0)
            .single()

        val second = pdfSentenceRects(paragraph, "Go on.", before = "Go on. ")
        val unknown = pdfSentenceRects(paragraph, "Not here.", before = null)

        assertEquals(listOf(PdfTextRect(10f + 7 * CHAR_WIDTH, 10f + 12 * CHAR_WIDTH, 100f, 108f)), second)
        assertTrue(unknown.isEmpty())
    }

    @Test
    fun `glyphs follow a sentence finished on the next page`() {
        val pages = listOf(
            Chars().text("It ran over", left = 10f, bottom = 100f, height = 8f).build(),
            Chars().text("the page. Next one.", left = 10f, bottom = 700f, height = 8f).build()
        )
        val speech = PdfSpeechPages.laidOut(2) { index -> pdfLinesFromChars(pages[index]) }

        val first = speech.spokenParagraphs(0).single()
        val second = speech.spokenParagraphs(1).single()

        assertEquals("It ran over the page.", first.text)
        // Only "It ran over" is on the first page.
        assertEquals(9, first.glyphs.size)
        assertEquals("Next one.", second.text)
        assertEquals(10f + 10 * CHAR_WIDTH, second.glyphs.first().left)
    }

    @Test
    fun `page points map to the drawn page with room around the letters`() {
        val toView = PdfPageToView.plain(width = 600f, height = 800f)

        val rect = pdfViewRect(PdfTextRect(60f, 300f, 700f, 720f), toView)

        assertEquals(0.095f, rect.left, 0.0001f)
        assertEquals(0.505f, rect.right, 0.0001f)
        assertEquals(1f - 723f / 800f, rect.top, 0.0001f)
        assertEquals(1f - 697f / 800f, rect.bottom, 0.0001f)
    }

    private fun line(
        text: String,
        left: Float,
        right: Float,
        bottom: Float,
        glyph: Float = 9f,
        rotated: Boolean = false
    ) = PdfTextLine(
        text,
        PdfLineBox(left, right, bottom, bottom + glyph, glyphHeight = glyph, rotated = rotated)
    )

    /** Builds the values nativePageChars returns, one character at a time. */
    private class Chars {
        private val values = mutableListOf<Float>()

        fun text(text: String, left: Float, bottom: Float, height: Float, angle: Float = 0f): Chars {
            text.forEachIndexed { index, char ->
                val charLeft = left + index * CHAR_WIDTH
                add(char.code, charLeft, charLeft + CHAR_WIDTH, bottom, bottom + height, angle, 0)
            }
            return this
        }

        fun generated(char: Char): Chars = apply { add(char.code, 0f, 0f, 0f, 0f, 0f, 1) }

        fun hyphen(): Chars = apply { add('-'.code, 50f, 53f, 100f, 104f, 0f, 2) }

        fun lineBreak(): Chars = generated('\r').generated('\n')

        fun build(): FloatArray = values.toFloatArray()

        private fun add(
            codePoint: Int,
            left: Float,
            right: Float,
            bottom: Float,
            top: Float,
            angle: Float,
            flags: Int
        ) {
            values += listOf(
                codePoint.toFloat(), left, right, bottom, top, 1f, angle, flags.toFloat()
            )
        }
    }

    private companion object {
        const val CHAR_WIDTH = 5f
    }
}
