package com.vangeaux.lagrange

import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfSpeechTextTest {
    private val fullLine = "It was a bright cold day in April and the clocks were striking"

    private companion object {
        const val MATHS_BOLD_A = "\uD835\uDC00"
    }

    @Test
    fun `page lines are trimmed and keep blank lines between them`() {
        assertEquals(
            listOf("First line", "second line", "", "After a gap"),
            pdfPageLines("\r\n  First line \r\nsecond\u00A0 line\r\n\r\n\u0000After a gap\r\n\r\n")
        )
        assertEquals(listOf("one", "two", "three"), pdfPageLines("one\ntwo\rthree"))
        // A tab keeps two words apart.
        assertEquals(listOf("Name Value"), pdfPageLines("Name\tValue"))
        assertTrue(pdfPageLines("").isEmpty())
        assertTrue(pdfPageLines(" \r\n \r\n").isEmpty())
    }

    @Test
    fun `a word split at the end of a line is put back together`() {
        // PDFium marks the hyphen it found at a line end.
        assertEquals(
            listOf("an extraordinary thing"),
            pdfParagraphs(listOf("an extra\u0002", "ordinary thing"))
        )
        assertEquals(
            listOf("an extraordinary thing"),
            pdfParagraphs(listOf("an extra\uFFFE", "ordinary thing"))
        )
        assertEquals(
            listOf("an extraordinary thing"),
            pdfParagraphs(listOf("an extra\u00AD", "ordinary thing"))
        )
        assertEquals(
            listOf("an extraordinary thing"),
            pdfParagraphs(listOf("an extra-", "ordinary thing"))
        )
        // A dash before a capital or after a space is not a split word.
        assertEquals(
            listOf("north- South divide"),
            pdfParagraphs(listOf("north-", "South divide"))
        )
        assertEquals(
            listOf("he paused - then spoke"),
            pdfParagraphs(listOf("he paused -", "then spoke"))
        )
        // A marker left inside a line is not spoken.
        assertEquals(listOf("cooperate"), pdfParagraphs(listOf("co\u00ADoperate")))
    }

    @Test
    fun `a short line or a blank line ends the paragraph`() {
        val lines = listOf(
            "Chapter One",
            fullLine,
            fullLine,
            "thirteen.",
            fullLine,
            fullLine,
            "",
            fullLine
        )

        assertEquals(
            listOf(
                "Chapter One",
                "$fullLine $fullLine thirteen.",
                "$fullLine $fullLine",
                fullLine
            ),
            pdfParagraphs(lines)
        )
    }

    @Test
    fun `too few lines to know a typical length stay one paragraph`() {
        assertEquals(
            listOf("A short caption over two lines"),
            pdfParagraphs(listOf("A short caption", "over two lines"))
        )
    }

    @Test
    fun `lines with nothing to say are not spoken`() {
        assertEquals(listOf("Real words"), pdfParagraphs(listOf("* * *", "", "Real words")))
        assertTrue(pdfParagraphs(listOf("---", "", "...")).isEmpty())
        assertTrue(pdfParagraphs(emptyList()).isEmpty())
        // A letter that takes two chars, here a bold maths A, is a letter all the same.
        assertEquals(listOf(MATHS_BOLD_A), pdfParagraphs(listOf(MATHS_BOLD_A)))
        assertTrue(pdfTextHasWords(MATHS_BOLD_A))
        assertFalse(pdfTextHasWords("* * *"))
        assertFalse(pdfTextHasWords(null))
    }

    @Test
    fun `a header or footer repeated on nearby pages is dropped`() {
        val page = listOf("The Great Novel 44", fullLine, fullLine, "45")
        val next = listOf("The Great Novel 46", "other text", "47")

        assertEquals(listOf(fullLine, fullLine), pdfBodyLines(page, listOf(next)))
        // Left and right pages often alternate their headers.
        val facing = listOf("Chapter Three", "facing page text", "- 46 -")
        val sameSide = listOf("the great novel 48", "more text", "- 48 -")
        assertEquals(
            listOf(fullLine, fullLine),
            pdfBodyLines(page, listOf(facing, sameSide))
        )
    }

    @Test
    fun `a page number alone at the top or bottom is dropped without neighbours`() {
        assertEquals(listOf(fullLine), pdfBodyLines(listOf("12", fullLine), emptyList()))
        assertEquals(listOf(fullLine), pdfBodyLines(listOf(fullLine, "- 12 -"), emptyList()))
        // A number inside the page, or a first line of words, stays.
        assertEquals(
            listOf("Twelve angry men", "12", fullLine),
            pdfBodyLines(listOf("Twelve angry men", "12", fullLine), emptyList())
        )
    }

    @Test
    fun `a line that could be a word is a page number only when nearby pages have one too`() {
        val numbered = listOf("other text", "xiii")
        val unnumbered = listOf("other text", "and more of it")

        assertEquals(listOf(fullLine), pdfBodyLines(listOf(fullLine, "", "xii"), listOf(numbered)))
        assertEquals(listOf(fullLine), pdfBodyLines(listOf(fullLine, "12."), listOf(numbered)))
        assertEquals(
            listOf(fullLine),
            pdfBodyLines(listOf(fullLine, "xii"), listOf(unnumbered, listOf("text", "- 14 -")))
        )
        // The last words of a sentence, alone on the last line of the page.
        for (lastLine in listOf("xii", "mix.", "1984.", "vi.")) {
            assertEquals(
                listOf(fullLine, lastLine),
                pdfBodyLines(listOf(fullLine, lastLine), listOf(unnumbered))
            )
            assertEquals(
                listOf(fullLine, lastLine),
                pdfBodyLines(listOf(fullLine, lastLine), emptyList())
            )
        }
        // Made of the letters of roman numerals without being one: never a page number.
        for (word in listOf("did.", "mild", "civil.", "dim")) {
            assertEquals(
                listOf(fullLine, word),
                pdfBodyLines(listOf(fullLine, word), listOf(numbered))
            )
        }
    }

    @Test
    fun `text that opens and closes two pages alike by chance is kept when long`() {
        val long = "x".repeat(120)
        assertEquals(
            listOf(long, fullLine),
            pdfBodyLines(listOf(long, fullLine), listOf(listOf(long, "other")))
        )
    }

    @Test
    fun `a page that stops before its sentence does is recognised`() {
        assertTrue(pdfEndsMidSentence("and then he"))
        assertTrue(pdfEndsMidSentence("and then he, "))
        assertFalse(pdfEndsMidSentence("and then he left."))
        assertFalse(pdfEndsMidSentence("\"Why?\""))
        assertFalse(pdfEndsMidSentence("the following:"))
        assertFalse(pdfEndsMidSentence("he left\u2026"))
        assertFalse(pdfEndsMidSentence(""))
    }

    @Test
    fun `the end of a sentence is split from what follows it`() {
        assertEquals(
            "walked away." to "Then it rained. Hard.",
            pdfLeadingSentenceEnd("walked away. Then it rained. Hard.")
        )
        assertEquals(
            "left,\" she said." to "Nobody moved.",
            pdfLeadingSentenceEnd("left,\" she said. Nobody moved.")
        )
        assertEquals("the end." to "", pdfLeadingSentenceEnd("the end."))
        // No sentence end, or none soon enough: nothing is moved.
        assertEquals("" to "CHAPTER TWO", pdfLeadingSentenceEnd("CHAPTER TWO"))
        val endless = "word ".repeat(100) + "end. More."
        assertEquals("" to endless, pdfLeadingSentenceEnd(endless))
    }

    @Test
    fun `a sentence that runs over the page is finished on the page it starts on`() {
        val pages = listOf(
            "My Book 1\r\n$fullLine\r\n$fullLine\r\n$fullLine\r\nand then he",
            "My Book 2\r\nwalked away. Then it rained all night and the river rose\r\n" +
                "$fullLine\r\n$fullLine\r\nthirteen.",
            "My Book 3\r\n$fullLine\r\n$fullLine\r\n$fullLine\r\nthe end of it."
        )
        val speech = PdfSpeechPages(pages.size, pages::get)

        // The running title is gone, and the sentence cut by the page break is whole.
        assertEquals(
            listOf("$fullLine $fullLine $fullLine and then he walked away."),
            speech.paragraphs(0)
        )
        assertEquals(
            listOf(
                "Then it rained all night and the river rose $fullLine $fullLine thirteen."
            ),
            speech.paragraphs(1)
        )
        assertEquals(
            listOf("$fullLine $fullLine $fullLine the end of it."),
            speech.paragraphs(2)
        )
    }

    @Test
    fun `nothing is moved when the page ends with its sentence`() {
        val pages = listOf("One sentence here.", "Another one there.")
        val speech = PdfSpeechPages(pages.size, pages::get)

        assertEquals(listOf("One sentence here."), speech.paragraphs(0))
        assertEquals(listOf("Another one there."), speech.paragraphs(1))
    }

    @Test
    fun `the page reading starts on is spoken from its first word`() {
        // The caption has no full stop, so the next page's first sentence looks like its end.
        val pages = listOf(
            "Some text here.\r\n\r\nFigure 3 The old mill",
            "The river rose all night. Nobody slept.",
            "A new day."
        )
        val speech = PdfSpeechPages(pages.size, pages::get)

        // Read through from page one, the sentence goes with the page before.
        assertEquals(
            listOf("Some text here.", "Figure 3 The old mill The river rose all night."),
            speech.paragraphs(0)
        )
        assertEquals(listOf("Nobody slept."), speech.paragraphs(1))
        // Started on page two, it is not lost.
        assertEquals(
            listOf("The river rose all night. Nobody slept."),
            speech.paragraphs(1, startPage = 1)
        )
        assertEquals(
            listOf("Some text here.", "Figure 3 The old mill"),
            speech.paragraphs(0, startPage = 1)
        )
        assertEquals(listOf("A new day."), speech.paragraphs(2, startPage = 1))
    }

    @Test
    fun `a paragraph too long to speak at once is cut after a sentence or between words`() {
        val sentence = "The quick brown fox jumps over the lazy dog. "
        val prose = sentence.repeat(150).trim()
        val figures = List(1500) { "$it" }.joinToString(" ")
        // An emoji takes two chars, and the letter puts a cut between the two unless it is moved.
        // The other is three Chinese characters ending in a full stop.
        val unbroken = "a" + "\uD83D\uDE00".repeat(MAX_SPOKEN_PARAGRAPH_LENGTH)
        val chinese = "\u4E2D\u6587\u3002".repeat(2500)

        assertEquals(listOf("Short."), pdfSpeakablePieces("Short."))
        for (text in listOf(prose, figures, unbroken, chinese)) {
            val pieces = pdfSpeakablePieces(text)

            assertTrue(pieces.size > 1)
            assertTrue(pieces.all { it.isNotEmpty() && it.length <= MAX_SPOKEN_PARAGRAPH_LENGTH })
            // Nothing is lost or repeated, and no character is cut in half.
            assertEquals(text.replace(" ", ""), pieces.joinToString("").replace(" ", ""))
            assertFalse(pieces.any { it.last().isHighSurrogate() || it.first().isLowSurrogate() })
        }
        assertTrue(pdfSpeakablePieces(prose).dropLast(1).all { it.endsWith("dog.") })
        assertTrue(pdfSpeakablePieces(chinese).all { it.endsWith("\u3002") })

        // A page that is one long run of lines comes out as pieces too.
        val line = "12 345 6789 0123 4567 8901 2345 6789 0123 4567 8901 2345 678"
        val page = List(80) { line }.joinToString("\r\n")
        val paragraphs = PdfSpeechPages(1) { page }.paragraphs(0)
        assertTrue(paragraphs.size > 1)
        assertTrue(paragraphs.all { it.length <= MAX_SPOKEN_PARAGRAPH_LENGTH })
    }

    @Test
    fun `a page whose only text finishes the page before has nothing left to speak`() {
        val pages = listOf("It was not until", "much later.", "A new start.")
        val speech = PdfSpeechPages(pages.size, pages::get)

        assertEquals(listOf("It was not until much later."), speech.paragraphs(0))
        assertTrue(speech.paragraphs(1).isEmpty())
        assertEquals(listOf("A new start."), speech.paragraphs(2))
    }

    @Test
    fun `scanned, unreadable and missing pages have nothing to speak`() {
        val pages = listOf<String?>("Words before the plate", "", null, "Words after it.")
        var reads = 0
        val speech = PdfSpeechPages(pages.size) { page ->
            reads++
            pages[page]
        }

        assertEquals(listOf("Words before the plate"), speech.paragraphs(0))
        assertTrue(speech.paragraphs(1).isEmpty())
        assertTrue(speech.paragraphs(2).isEmpty())
        assertEquals(listOf("Words after it."), speech.paragraphs(3))
        assertTrue(speech.paragraphs(-1).isEmpty())
        assertTrue(speech.paragraphs(4).isEmpty())
        // Each page is read from the file once however often its neighbours ask.
        assertEquals(pages.size, reads)
    }

    @Test
    fun `the PDFium wrapper still has the lock that text reading shares`() {
        // Without initialising the class: that would load the native library.
        val field = Class.forName("com.shockwave.pdfium.PdfiumCore", false, javaClass.classLoader)
            .getDeclaredField(PDFIUM_CORE_LOCK_FIELD)

        assertTrue(Modifier.isStatic(field.modifiers))
        assertEquals(Any::class.java, field.type)
    }
}
