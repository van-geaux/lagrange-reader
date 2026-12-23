package com.vangeaux.lagrange

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.ContentService
import org.readium.r2.shared.publication.services.content.content

/**
 * Read aloud takes a PDF's text from the PDFium build the viewer ships, through a small native
 * library of the app's own. Only a device can show that the two fit together.
 */
@OptIn(ExperimentalReadiumApi::class)
@RunWith(AndroidJUnit4::class)
class PdfReadAloudTextInstrumentedTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val firstPage = listOf("The quick brown fox", "jumps over the lazy dog.")
    private val lastPage = listOf("Second page of words.")

    @Test
    fun readsEachPagesTextFromTheViewersPdfium() {
        val file = textPdf(listOf(firstPage, emptyList(), lastPage))
        val source = PdfiumPageTextSource(context, file)

        assertNotNull(pdfiumCoreLock())
        assertEquals(3, source.pageCount)
        assertEquals(firstPage, pdfPageLines(requireNotNull(source.pageText(0))))
        assertEquals("", source.pageText(1))
        assertEquals(lastPage, pdfPageLines(requireNotNull(source.pageText(2))))
        assertNull(source.pageText(3))
        assertNull(source.pageText(-1))
        assertEquals(0, source.firstPageWithText(0))
        assertEquals(2, source.firstPageWithText(1))
        assertNull(source.firstPageWithText(3))
        file.delete()
    }

    @Test
    fun readsEachLineWithWhereItSitsOnThePage() {
        val file = textPdf(listOf(firstPage))
        val source = PdfiumPageTextSource(context, file)

        val lines = requireNotNull(source.pageLines(0))
        assertEquals(firstPage, lines.map(PdfTextLine::text))
        val boxes = lines.map { line -> requireNotNull(line.box) }
        boxes.forEach { box ->
            assertTrue(box.width > 0f && box.height > 0f && box.glyphHeight > 0f)
            assertFalse(box.rotated)
        }
        // PDF pages count upwards: the second line sits below the first.
        assertTrue(boxes[1].top < boxes[0].bottom)
        assertNull(source.pageLines(1))
        file.delete()
    }

    @Test
    fun mapsWhereALineSitsToTheDrawnPage() {
        val file = textPdf(listOf(firstPage))
        val source = PdfiumPageTextSource(context, file)

        val lines = requireNotNull(source.pageLines(0))
        val toView = requireNotNull(source.pageToView(0))
        val first = lines[0].glyphs
        val second = lines[1].glyphs
        assertEquals(pdfLetterOrDigitCount(firstPage[0]), first.size)
        val firstRect = pdfViewRect(pdfGlyphRects(first).single(), toView)
        val secondRect = pdfViewRect(pdfGlyphRects(second).single(), toView)
        listOf(firstRect, secondRect).forEach { rect ->
            assertTrue(rect.left >= 0f && rect.right <= 1f && rect.left < rect.right)
            assertTrue(rect.top >= 0f && rect.bottom <= 1f && rect.top < rect.bottom)
        }
        // Drawn pages count downwards: the second line is lower on the screen.
        assertTrue(secondRect.top > firstRect.top)
        assertNull(source.pageToView(1))
        file.delete()
    }

    @Test
    fun aPageOfCharactersThatTakeTwoUnitsIsReadToItsEnd() {
        // PDFium counts a maths letter once and writes it as two units. Room for one each would
        // lose the end of the page, after writing past the room there was.
        val file = pdfWithLetterANamed("u1D400", "A".repeat(120) + " end")
        val source = PdfiumPageTextSource(context, file)

        assertEquals(MATHS_BOLD_A.repeat(120) + " end", source.pageText(0)?.trim())
        file.delete()
    }

    @Test
    fun aPdfOpenedForReadingOffersItsParagraphsToReadAloud() {
        runBlocking {
            val file = textPdf(listOf(firstPage, emptyList(), lastPage))
            val publication = (openReadiumPdf(context, file) as ReadiumPdfOpenResult.Opened)
                .publication
            val service = publication.findService(ContentService::class) as PdfTextContentService

            val iterator = requireNotNull(publication.content()).iterator()
            val spoken = buildList {
                while (iterator.hasNext()) {
                    val element = iterator.next() as Content.TextElement
                    add(element.locator.locations.position to element.text)
                }
            }

            assertEquals(
                listOf(
                    1 to "The quick brown fox jumps over the lazy dog.",
                    3 to "Second page of words."
                ),
                spoken
            )
            // Back from the end, the way the previous-sentence button asks.
            assertTrue(iterator.hasPrevious())
            assertEquals(
                "The quick brown fox jumps over the lazy dog.",
                (iterator.previous() as Content.TextElement).text
            )
            assertEquals(0, service.firstPageWithSpeech(0))
            assertEquals(2, service.firstPageWithSpeech(1))
            publication.close()
            file.delete()
        }
    }

    @Test
    fun aPdfOfPicturesHasNothingToReadAloud() {
        runBlocking {
            val file = textPdf(listOf(emptyList(), emptyList()))
            val publication = (openReadiumPdf(context, file) as ReadiumPdfOpenResult.Opened)
                .publication
            val service = publication.findService(ContentService::class) as PdfTextContentService

            assertNull(service.firstPageWithSpeech(0))
            assertTrue(!requireNotNull(publication.content()).iterator().hasNext())
            publication.close()
            file.delete()
        }
    }

    @Test
    fun readsTextWhileTheViewerHasTheSameDocumentOpen() {
        val pages = List(6) { index -> listOf("Words on page ${index + 1}.") }
        val file = textPdf(pages)
        val source = PdfiumPageTextSource(context, file)
        val failure = AtomicReference<Throwable?>(null)

        ActivityScenario.launch<ReadiumPdfReaderActivity>(
            ReadiumPdfReaderActivity.createIntent(
                context = context,
                file = file,
                title = "PDF read aloud",
                readerKey = "instrumented-pdf-read-aloud-${System.nanoTime()}",
                launchMode = ReaderLaunchMode.PREVIEW,
                initialPage = 0
            )
        ).use { scenario ->
            awaitNavigator(scenario)
            val reader = thread {
                runCatching {
                    repeat(30) { round ->
                        val page = round % pages.size
                        assertEquals(pages[page], pdfPageLines(requireNotNull(source.pageText(page))))
                    }
                }.onFailure(failure::set)
            }
            // The viewer renders other pages meanwhile, through the same lock.
            repeat(pages.size) { page ->
                scenario.onActivity { activity ->
                    val navigator = activity.supportFragmentManager
                        .findFragmentByTag("readium_pdf_navigator") as
                        org.readium.r2.navigator.pdf.PdfNavigatorFragment<*, *>
                    val document = navigator.childFragmentManager.fragments.first() as
                        org.readium.adapter.pdfium.navigator.PdfiumDocumentFragment
                    document.goToPageIndex(page, false)
                }
                SystemClock.sleep(150)
            }
            reader.join(20_000)
            assertTrue(!reader.isAlive)
        }
        failure.get()?.let { throw it }
        file.delete()
    }

    private fun awaitNavigator(scenario: ActivityScenario<ReadiumPdfReaderActivity>) {
        repeat(40) {
            var ready = false
            scenario.onActivity { activity ->
                ready = activity.supportFragmentManager
                    .findFragmentByTag("readium_pdf_navigator") is
                    org.readium.r2.navigator.pdf.PdfNavigatorFragment<*, *>
            }
            if (ready) return
            SystemClock.sleep(250)
        }
        error("The PDF navigator did not become ready")
    }

    /** A PDF with real text, one drawn line per entry; a page without entries has no text. */
    private fun textPdf(pages: List<List<String>>): File {
        val file = File(context.cacheDir, "read-aloud-${System.nanoTime()}.pdf")
        val document = PdfDocument()
        val paint = Paint().apply { textSize = 14f }
        pages.forEachIndexed { index, lines ->
            val page = document.startPage(
                PdfDocument.PageInfo.Builder(400, 600, index + 1).create()
            )
            lines.forEachIndexed { line, text ->
                page.canvas.drawText(text, 40f, 60f + line * 24f, paint)
            }
            document.finishPage(page)
        }
        file.outputStream().use(document::writeTo)
        document.close()
        return file
    }

    /**
     * A one-page PDF written out by hand, showing [text] in a font whose letter A is the glyph
     * named [glyphName]. Android's own PDF writer cannot be made to put a chosen character in the
     * text layer.
     */
    private fun pdfWithLetterANamed(glyphName: String, text: String): File {
        val content = "BT /F1 2 Tf 40 500 Td ($text) Tj ET"
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 400 600] /Contents 4 0 R " +
                "/Resources << /Font << /F1 5 0 R >> >> >>",
            "<< /Length ${content.length} >>\nstream\n$content\nendstream",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica " +
                "/Encoding << /Type /Encoding /Differences [65 /$glyphName] >> >>"
        )
        // Plain ASCII throughout, so a character offset is a byte offset.
        val pdf = StringBuilder("%PDF-1.4\n")
        val offsets = objects.mapIndexed { index, body ->
            pdf.length.also { pdf.append("${index + 1} 0 obj\n$body\nendobj\n") }
        }
        val crossReference = pdf.length
        pdf.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { pdf.append("${it.toString().padStart(10, '0')} 00000 n \n") }
        pdf.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\n")
        pdf.append("startxref\n$crossReference\n%%EOF\n")
        return File(context.cacheDir, "read-aloud-${System.nanoTime()}.pdf").apply {
            writeText(pdf.toString(), Charsets.US_ASCII)
        }
    }

    private companion object {
        /** Mathematical bold capital A, outside the basic plane. */
        const val MATHS_BOLD_A = "\uD835\uDC00"
    }
}
