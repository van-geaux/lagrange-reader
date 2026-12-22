package com.vangeaux.lagrange

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test


class EpubAnnotationSelectionTest {
    @Test
    fun `selection is captured before annotation UI opens`() = runBlocking {
        val events = mutableListOf<String>()

        val captured = captureSelectionBeforeAction(
            capture = {
                events += "capture"
                "selection"
            },
            action = {
                events += "dialog:$it"
            }
        )

        assertTrue(captured)
        assertEquals(listOf("capture", "dialog:selection"), events)
    }

    @Test
    fun `annotation UI does not open when selection capture fails`() = runBlocking {
        var opened = false

        val captured = captureSelectionBeforeAction<String>(
            capture = { null },
            action = { opened = true }
        )

        assertFalse(captured)
        assertFalse(opened)
    }

    @Test
    fun `selection menu exposes every available action in the context window`() {
        val actions = epubSelectionActions()
        assertEquals(
            listOf("Copy", "Web search", "Translate", "Create quote", "Highlight"),
            actions.map { it.label }
        )
        assertTrue(actions.all { it.presentation == EpubSelectionActionPresentation.ALWAYS })
    }

    @Test
    fun `selection menu preserves narration and TTS availability in the same action row`() {
        assertEquals(
            listOf("Copy", "Web search", "Translate", "Create quote", "Play narration", "Listen from here", "Highlight"),
            epubSelectionActions(mediaOverlayAvailable = true, textToSpeechAvailable = true).map { it.label }
        )
    }

    @Test
    fun `selection menu hides highlight when annotation actions are unavailable`() {
        assertEquals(
            listOf("Copy", "Web search", "Translate", "Create quote"),
            epubSelectionActions(highlightAvailable = false).map { it.label }
        )
    }

    @Test
    fun `selection menu only includes listen actions when available`() {
        val actions = epubSelectionActions().map { it.label }

        assertFalse("Play narration" in actions)
        assertFalse("Listen from here" in actions)
        assertTrue("Translate" in actions)
    }

    @Test
    fun `quote text wraps at words and breaks oversized tokens without dropping text`() {
        assertEquals(
            listOf("one", "long", "word"),
            wrapEpubQuoteText("one longword", maxWidth = 4f) { it.length.toFloat() }
        )
    }

    @Test
    fun `blurred quote cover preserves full resolution while softening detail`() {
        val pixels = IntArray(16) { index ->
            if ((index / 4 + index % 4) % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }

        val blurred = blurredEpubQuotePixels(pixels, 4, 4, 1)

        assertEquals(pixels.size, blurred.size)
        assertTrue(blurred.all { (it and 0xFF) in 100..155 })
    }

    @Test
    fun `selection popup prefers above selection and stays within window bounds`() {
        assertEquals(
            EpubSelectionPopupPlacement(left = 20, top = 112),
            epubSelectionPopupPlacement(
                selection = EpubSelectionBounds(left = 150, top = 200, right = 210, bottom = 240),
                popupWidth = 320,
                popupHeight = 80,
                windowWidth = 400,
                windowHeight = 800,
                safeTop = 24,
                safeBottom = 776,
                gap = 8
            )
        )
    }

    @Test
    fun `selection popup falls below and clamps to narrow window`() {
        assertEquals(
            EpubSelectionPopupPlacement(left = 0, top = 78),
            epubSelectionPopupPlacement(
                selection = EpubSelectionBounds(left = 5, top = 30, right = 45, bottom = 70),
                popupWidth = 320,
                popupHeight = 80,
                windowWidth = 360,
                windowHeight = 640,
                safeTop = 24,
                safeBottom = 616,
                gap = 8
            )
        )
    }

    @Test
    fun `selection popup respects horizontal safe margins`() {
        assertEquals(
            EpubSelectionPopupPlacement(left = 12, top = 78),
            epubSelectionPopupPlacement(
                selection = EpubSelectionBounds(left = 2, top = 30, right = 8, bottom = 70),
                popupWidth = 180,
                popupHeight = 80,
                windowWidth = 300,
                windowHeight = 640,
                safeTop = 24,
                safeBottom = 616,
                gap = 8,
                safeLeft = 12,
                safeRight = 288
            )
        )
    }

    @Test
    fun `quote text is bounded without splitting Unicode code points`() {
        assertEquals("short", boundEpubQuoteText("short", maxCodePoints = 5))
        assertEquals("12345😀…", boundEpubQuoteText("12345😀x", maxCodePoints = 6))
    }

    @Test
    fun `quote image stays square and preserves full resolution cover dimensions`() {
        assertEquals(1080, epubQuoteSquareDimension(10))
        assertEquals(2260, epubQuoteSquareDimension(30))
        assertEquals(4096, epubQuoteSquareDimension(100))
        assertEquals(3000, epubQuoteImageDimension(10, coverWidth = 3000, coverHeight = 4500))
        assertEquals(2260, epubQuoteImageDimension(30, coverWidth = null, coverHeight = null))
    }

    @Test
    fun `portrait quote cover keeps its aspect ratio and slider moves square crop vertically`() {
        val top = epubQuoteCoverDrawRect(1200, 1800, 1200, verticalPosition = 0f)
        val center = epubQuoteCoverDrawRect(1200, 1800, 1200, verticalPosition = 0.5f)
        val bottom = epubQuoteCoverDrawRect(1200, 1800, 1200, verticalPosition = 1f)

        assertEquals(1200f, top.right - top.left, 0.01f)
        assertEquals(1800f, top.bottom - top.top, 0.01f)
        assertEquals(0f, top.top, 0.01f)
        assertEquals(-300f, center.top, 0.01f)
        assertEquals(-600f, bottom.top, 0.01f)
    }

    @Test
    fun `quote cover blur slider maps zero to no blur and clamps to twelve pixels`() {
        assertEquals(0, epubQuoteCoverBlurRadiusForSlider(0))
        assertEquals(6, epubQuoteCoverBlurRadiusForSlider(6))
        assertEquals(12, epubQuoteCoverBlurRadiusForSlider(12))
        assertEquals(0, epubQuoteCoverBlurRadiusForSlider(-1))
        assertEquals(12, epubQuoteCoverBlurRadiusForSlider(30))
    }

    @Test
    fun `quote text color contrasts with solid palette backgrounds`() {
        assertEquals(0xFFFFFFFF.toInt(), epubQuoteTextColor(0xFF000000.toInt()))
        assertEquals(0xFF282724.toInt(), epubQuoteTextColor(0xFFFFFFFF.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), epubQuoteTextColor(0xFF2196F3.toInt()))
    }

    @Test
    fun `quote background offers blurred cover only when available and keeps solid color fallback`() {
        assertEquals(
            listOf(EpubQuoteBackgroundMode.SOLID_COLOR, EpubQuoteBackgroundMode.BLURRED_COVER),
            epubQuoteBackgroundModes(coverAvailable = true)
        )
        assertEquals(
            listOf(EpubQuoteBackgroundMode.SOLID_COLOR),
            epubQuoteBackgroundModes(coverAvailable = false)
        )
        assertEquals(
            listOf("cream", "black", "white", "red", "orange", "yellow", "lime", "green", "cyan", "blue", "purple", "pink"),
            epubQuoteBackgroundColors().map { it.id }
        )
        assertEquals(
            EpubQuoteBackgroundMode.SOLID_COLOR,
            effectiveEpubQuoteBackgroundMode(EpubQuoteBackgroundMode.BLURRED_COVER, coverAvailable = false)
        )
    }

    @Test
    fun `every highlight color can be combined with either decoration style`() {
        val choices = epubHighlightChoices()

        assertEquals(
            listOf("black", "white", "red", "orange", "yellow", "lime", "green", "cyan", "blue", "purple", "pink"),
            choices.map { it.color }.distinct()
        )
        assertEquals(22, choices.size)
        choices.groupBy { it.color }.values.forEach { colorChoices ->
            assertEquals(setOf("highlight", "underline"), colorChoices.map { it.style }.toSet())
        }
        assertTrue(choices.all { (it.previewColor ushr 24) == 0xFF })
    }

    @Test
    fun `annotation tint preserves every selected color at full opacity`() {
        epubHighlightChoices().distinctBy { it.color }.forEach { choice ->
            assertEquals(choice.previewColor, highlightTintForColor(choice.color))
            val underline = epubAnnotationDecorationStyle("underline", choice.color) as Decoration.Style.Underline
            assertEquals(choice.previewColor, underline.tint)
        }
    }

    @Test
    fun `full epub cfi combines selected spine item with foliate range`() {
        assertEquals(
            "epubcfi(/6/6!/4/2,/1:3,/1:9)",
            combineEpubCfi(
                spineIndex = 2,
                innerRangeCfi = "epubcfi(/4/2,/1:3,/1:9)"
            )
        )
    }

    @Test
    fun `full epub cfi rejects non-range and malformed generator values`() {
        assertEquals(null, combineEpubCfi(0, "epubcfi(/4/2/1:3)"))
        assertEquals(null, combineEpubCfi(0, "null"))
        assertEquals(null, combineEpubCfi(-1, "epubcfi(/4,/1:3,/1:9)"))
    }

    @Test
    fun `full epub point cfi combines selected spine item with foliate point`() {
        assertEquals(
            "epubcfi(/6/20!/4/2[id]/1:5)",
            combineEpubPointCfi(
                spineIndex = 9,
                innerPointCfi = "epubcfi(/4/2[id]/1:5)"
            )
        )
    }

    @Test
    fun `full epub point cfi rejects range and malformed generator values`() {
        assertEquals(null, combineEpubPointCfi(0, "epubcfi(/4/2,/1:3,/1:9)"))
        assertEquals(null, combineEpubPointCfi(0, "null"))
        assertEquals(null, combineEpubPointCfi(-1, "epubcfi(/4/2/1:3)"))
    }

    @Test
    fun `webview cfi result decodes a JSON encoded javascript string`() {
        val encoded = JSONObject.quote("epubcfi(/4/2,/1:3,/1:9)")

        assertEquals(
            "epubcfi(/4/2,/1:3,/1:9)",
            decodeJavascriptString(encoded)
        )
        assertEquals(null, decodeJavascriptString("null"))
    }

    @Test
    fun `selected resource lookup ignores query and fragment suffixes`() {
        assertEquals(
            1,
            selectedSpineIndex(
                selectedHref = "OPS/chapter-2.xhtml#paragraph-4",
                readingOrderHrefs = listOf("OPS/chapter-1.xhtml", "OPS/chapter-2.xhtml")
            )
        )
        assertEquals(null, selectedSpineIndex("OPS/missing.xhtml", listOf("OPS/chapter-1.xhtml")))
    }

    @Test
    fun `spine index is recovered from a complete epub cfi`() {
        assertEquals(2, epubCfiSpineIndex("epubcfi(/6/6!/4/2,/1:3,/1:9)"))
        assertEquals(2, epubCfiSpineIndex("epubcfi(/6/6[chapter^]one]!/4/2,/1:3,/1:9)"))
        assertEquals(null, epubCfiSpineIndex("epubcfi(/4/2,/1:3,/1:9)"))
        assertEquals(null, epubCfiSpineIndex("epubcfi(/6/6[unfinished!/4/2,/1:3,/1:9)"))
        assertEquals(null, epubCfiSpineIndex("not-a-cfi"))
    }

    @Test
    fun `restored annotation locator includes text quote for readium decoration anchoring`() {
        val json = annotationLocatorJson(
            cfi = "epubcfi(/6/2!/4/2,/1:3,/1:9)",
            chapterHref = "OPS/chapter.xhtml",
            text = "selected words"
        )

        assertEquals("selected words", json.getJSONObject("text").getString("highlight"))
    }

    @Test
    fun `annotation chapter href is derived from the cfi spine index when no explicit chapter is given`() {
        val hrefs = listOf("OPS/chapter-1.xhtml", "OPS/chapter-2.xhtml", "OPS/chapter-3.xhtml")

        assertEquals(
            "OPS/chapter-3.xhtml",
            resolveAnnotationChapterHref(
                cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
                explicitChapterIndex = null,
                readingOrderHrefs = hrefs
            )
        )
    }

    @Test
    fun `explicit annotation chapter index takes precedence over the cfi derived index`() {
        val hrefs = listOf("OPS/chapter-1.xhtml", "OPS/chapter-2.xhtml", "OPS/chapter-3.xhtml")

        assertEquals(
            "OPS/chapter-2.xhtml",
            resolveAnnotationChapterHref(
                cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
                explicitChapterIndex = 1,
                readingOrderHrefs = hrefs
            )
        )
    }

    @Test
    fun `annotation chapter href resolution falls back to the cfi when the explicit chapter index is out of range`() {
        val hrefs = listOf("OPS/chapter-1.xhtml", "OPS/chapter-2.xhtml", "OPS/chapter-3.xhtml")

        assertEquals(
            "OPS/chapter-3.xhtml",
            resolveAnnotationChapterHref(
                cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
                explicitChapterIndex = 99,
                readingOrderHrefs = hrefs
            )
        )
    }

    @Test
    fun `annotation chapter href resolution returns null for a malformed or out of range cfi`() {
        val hrefs = listOf("OPS/chapter-1.xhtml")

        assertEquals(
            null,
            resolveAnnotationChapterHref(
                cfi = "not-a-cfi",
                explicitChapterIndex = null,
                readingOrderHrefs = hrefs
            )
        )
        assertEquals(
            null,
            resolveAnnotationChapterHref(
                cfi = "epubcfi(/6/40!/4/2,/1:3,/1:9)",
                explicitChapterIndex = null,
                readingOrderHrefs = hrefs
            )
        )
    }

    @Test
    fun `initial annotation locator json resolves the cfi derived href and includes the selected text`() {
        val hrefs = listOf("OPS/chapter-1.xhtml", "OPS/chapter-2.xhtml", "OPS/chapter-3.xhtml")

        val json = resolveInitialAnnotationLocatorJson(
            cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
            explicitChapterIndex = null,
            text = "selected words",
            readingOrderHrefs = hrefs
        )

        assertEquals("OPS/chapter-3.xhtml", json?.getString("href"))
        assertEquals("selected words", json?.getJSONObject("text")?.getString("highlight"))
    }

    @Test
    fun `initial annotation locator json returns null for a malformed or out of range cfi`() {
        val hrefs = listOf("OPS/chapter-1.xhtml")

        assertEquals(
            null,
            resolveInitialAnnotationLocatorJson(
                cfi = "not-a-cfi",
                explicitChapterIndex = null,
                text = null,
                readingOrderHrefs = hrefs
            )
        )
    }

    @Test
    fun `preview annotation target renders only the tapped annotation`() {
        val target = previewAnnotationTarget(
            annotationId = "annotation-1",
            bookId = "book-1",
            cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
            text = "selected words",
            chapterIndex = 2,
            color = "yellow",
            style = "highlight"
        )

        assertEquals("annotation-1", target?.id)
        assertEquals("book-1", target?.bookId)
        assertEquals("epubcfi(/6/6!/4/2,/1:3,/1:9)", target?.cfi)
        assertEquals("selected words", target?.text)
        assertEquals(2, target?.chapterIndex)
        assertEquals("yellow", target?.color)
        assertEquals("highlight", target?.style)
    }

    @Test
    fun `preview annotation target returns none for ordinary preview without a tapped annotation`() {
        assertEquals(
            null,
            previewAnnotationTarget(
                annotationId = null,
                bookId = "book-1",
                cfi = "epubcfi(/6/6!/4/2,/1:3,/1:9)",
                text = null,
                chapterIndex = null,
                color = null,
                style = null
            )
        )
    }

    @Test
    fun `preview annotation target returns none when the cfi is missing`() {
        assertEquals(
            null,
            previewAnnotationTarget(
                annotationId = "annotation-1",
                bookId = "book-1",
                cfi = null,
                text = null,
                chapterIndex = null,
                color = null,
                style = null
            )
        )
    }

    @Test
    fun `annotation loading continues while total has not been reached`() {
        assertTrue(shouldLoadNextAnnotationPage(loadedCount = 30, total = 61, receivedCount = 30, pageSize = 30))
        assertTrue(shouldLoadNextAnnotationPage(loadedCount = 60, total = 61, receivedCount = 30, pageSize = 30))
    }

    @Test
    fun `annotation loading stops at total or a short page`() {
        assertTrue(!shouldLoadNextAnnotationPage(loadedCount = 61, total = 61, receivedCount = 1, pageSize = 30))
        assertTrue(!shouldLoadNextAnnotationPage(loadedCount = 12, total = null, receivedCount = 12, pageSize = 30))
        assertTrue(!shouldLoadNextAnnotationPage(loadedCount = 30, total = 61, receivedCount = 0, pageSize = 30))
    }
}
