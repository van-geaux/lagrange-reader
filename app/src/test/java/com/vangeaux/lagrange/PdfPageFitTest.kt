package com.vangeaux.lagrange

import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.navigator.preferences.Axis
import org.readium.r2.navigator.preferences.Fit

class PdfPageFitTest {
    @Test
    fun `page fit defaults to width and persists per library`() {
        assertEquals(PdfPageFit.WIDTH, LibraryReaderPreferences().pdfPageFit)

        val decoded = libraryReaderPreferencesFromStorage(
            libraryReaderPreferencesStorageValue(
                PdfPageFit.entries.associate { fit ->
                    fit.name to LibraryReaderPreferences(pdfPageFit = fit)
                }
            )
        )

        PdfPageFit.entries.forEach { fit ->
            assertEquals(fit, decoded.getValue(fit.name).pdfPageFit)
        }
    }

    @Test
    fun `a profile saved before page fit existed keeps fit width`() {
        val legacy = libraryReaderPreferencesFromStorage(
            """{"version":5,"profiles":{"library":{"pdfLayout":"paginated"}}}"""
        ).getValue("library")

        assertEquals(PdfPageFit.WIDTH, legacy.pdfPageFit)
        assertEquals(PdfPageFit.WIDTH, pdfPageFitFromStorage(null))
        assertEquals(PdfPageFit.WIDTH, pdfPageFitFromStorage(""))
        assertEquals(PdfPageFit.WIDTH, pdfPageFitFromStorage("cover"))
        assertEquals(PdfPageFit.FILL, pdfPageFitFromStorage(" Fill "))
    }

    @Test
    fun `width, height and page map straight to a viewer scaling`() {
        // The page shape and the reading area do not matter for these three.
        listOf(null, 0.5f, 2f).forEach { aspect ->
            assertEquals(
                PdfViewerFit.WIDTH,
                pdfViewerFitFor(PdfPageFit.WIDTH, aspect, aspect)
            )
            assertEquals(
                PdfViewerFit.HEIGHT,
                pdfViewerFitFor(PdfPageFit.HEIGHT, aspect, aspect)
            )
            assertEquals(
                PdfViewerFit.BOTH,
                pdfViewerFitFor(PdfPageFit.PAGE, aspect, aspect)
            )
        }
    }

    @Test
    fun `fill scales to whichever side covers the reading area`() {
        val squarishScreen = 3f / 4f
        val tallScreen = 9f / 19f
        val portraitPage = 1f / 1.414f
        val landscapePage = 1.414f

        // A page relatively taller than the area covers it at full width.
        assertEquals(
            PdfViewerFit.WIDTH,
            pdfViewerFitFor(PdfPageFit.FILL, portraitPage, squarishScreen)
        )
        // A page relatively wider than the area covers it at full height.
        assertEquals(
            PdfViewerFit.HEIGHT,
            pdfViewerFitFor(PdfPageFit.FILL, portraitPage, tallScreen)
        )
        assertEquals(
            PdfViewerFit.HEIGHT,
            pdfViewerFitFor(PdfPageFit.FILL, landscapePage, squarishScreen)
        )
    }

    @Test
    fun `fill falls back to the default until both shapes are known`() {
        assertEquals(PdfViewerFit.WIDTH, pdfViewerFitFor(PdfPageFit.FILL, null, 0.75f))
        assertEquals(PdfViewerFit.WIDTH, pdfViewerFitFor(PdfPageFit.FILL, 1.4f, null))
        assertEquals(
            PdfViewerFit.WIDTH,
            pdfViewerFitFor(PdfPageFit.FILL, null, null, previousFill = PdfViewerFit.HEIGHT)
        )
    }

    @Test
    fun `fill keeps its scaling while the two shapes are nearly the same`() {
        val view = 0.75f
        val nearlySame = view * (1f + PDF_FILL_ASPECT_TOLERANCE / 2f)

        assertEquals(PdfViewerFit.WIDTH, pdfViewerFitFor(PdfPageFit.FILL, nearlySame, view))
        assertEquals(
            PdfViewerFit.HEIGHT,
            pdfViewerFitFor(PdfPageFit.FILL, nearlySame, view, previousFill = PdfViewerFit.HEIGHT)
        )
        assertEquals(
            PdfViewerFit.WIDTH,
            pdfViewerFitFor(PdfPageFit.FILL, nearlySame, view, previousFill = PdfViewerFit.WIDTH)
        )
        // A scaling left over from another page fit is not one of Fill's two.
        assertEquals(
            PdfViewerFit.WIDTH,
            pdfViewerFitFor(PdfPageFit.FILL, nearlySame, view, previousFill = PdfViewerFit.BOTH)
        )
        // Outside the tolerance the shapes decide, whatever came before.
        assertEquals(
            PdfViewerFit.HEIGHT,
            pdfViewerFitFor(
                PdfPageFit.FILL,
                view * (1f + PDF_FILL_ASPECT_TOLERANCE * 2f),
                view,
                previousFill = PdfViewerFit.WIDTH
            )
        )
        assertEquals(
            PdfViewerFit.WIDTH,
            pdfViewerFitFor(
                PdfPageFit.FILL,
                view * (1f - PDF_FILL_ASPECT_TOLERANCE * 2f),
                view,
                previousFill = PdfViewerFit.HEIGHT
            )
        )
    }

    @Test
    fun `aspect ratio is null for a size without a shape`() {
        assertEquals(0.75f, pdfAspectRatio(600f, 800f)!!, 0.0001f)
        assertNull(pdfAspectRatio(0f, 800f))
        assertNull(pdfAspectRatio(600f, 0f))
        assertNull(pdfAspectRatio(-600f, 800f))
        assertNull(pdfAspectRatio(Float.NaN, 800f))
        assertNull(pdfAspectRatio(Float.POSITIVE_INFINITY, 800f))
    }

    @Test
    fun `page shape samples are spread over the whole document`() {
        assertEquals(emptyList<Int>(), pdfPageAspectSampleIndices(0))
        assertEquals(emptyList<Int>(), pdfPageAspectSampleIndices(-3))
        assertEquals(listOf(0), pdfPageAspectSampleIndices(1))
        assertEquals(listOf(0, 1, 2), pdfPageAspectSampleIndices(3))
        assertEquals(listOf(0, 1, 2, 3, 4), pdfPageAspectSampleIndices(5))
        assertEquals(listOf(0, 25, 50, 75, 100), pdfPageAspectSampleIndices(101))
        assertEquals(listOf(0), pdfPageAspectSampleIndices(101, maxSamples = 1))

        val huge = pdfPageAspectSampleIndices(Int.MAX_VALUE)
        assertEquals(PDF_PAGE_ASPECT_SAMPLES, huge.size)
        assertEquals(0, huge.first())
        assertEquals(Int.MAX_VALUE - 1, huge.last())
        assertEquals(huge.sorted(), huge)
    }

    @Test
    fun `typical page shape is a real page and ignores a lone cover`() {
        val portrait = 0.707f
        val wideCover = 1.5f

        assertEquals(
            portrait,
            typicalPdfPageAspect(listOf(wideCover, portrait, portrait, portrait, portrait))!!,
            0f
        )
        // With an even count the lower of the two middle pages is used, not their average.
        assertEquals(0.6f, typicalPdfPageAspect(listOf(1.4f, 0.6f, 0.5f, 1.5f))!!, 0f)
        assertEquals(0.8f, typicalPdfPageAspect(listOf(Float.NaN, 0.8f, 0f, -1f))!!, 0f)
        assertNull(typicalPdfPageAspect(emptyList()))
        assertNull(typicalPdfPageAspect(listOf(Float.NaN, 0f)))
    }

    @Test
    fun `fit width keeps the plain page gap`() {
        listOf(0.0, 4.0, 12.0, 48.0).forEach { gap ->
            assertEquals(gap, pdfiumPageSpacing(gap, PdfViewerFit.WIDTH), 0.0)
            assertEquals(
                gap,
                pdfiumPageSpacing(gap, PdfViewerFit.WIDTH, reloadGeneration = 7),
                0.0
            )
        }
    }

    @Test
    fun `other scalings mark the spacing without changing the gap the viewer uses`() {
        val gaps = listOf(0.0, 4.0, 12.0, 48.0)
        gaps.forEach { gap ->
            val seen = mutableSetOf(pdfiumPageSpacing(gap, PdfViewerFit.WIDTH))
            for (generation in 0 until PDF_RELOAD_GENERATIONS) {
                listOf(PdfViewerFit.HEIGHT, PdfViewerFit.BOTH).forEach { fit ->
                    val spacing = pdfiumPageSpacing(gap, fit, generation)
                    assertTrue(spacing >= 0.0)
                    // The viewer rounds the spacing to whole dp.
                    assertEquals(gap.roundToInt(), spacing.roundToInt())
                    // Every scaling and generation is a different Readium setting.
                    assertTrue("$fit generation $generation at gap $gap", seen.add(spacing))
                }
            }
        }
    }

    @Test
    fun `a new reload generation always changes the spacing`() {
        for (generation in -3..(PDF_RELOAD_GENERATIONS * 2 + 3)) {
            assertNotEquals(
                pdfiumPageSpacing(12.0, PdfViewerFit.HEIGHT, generation),
                pdfiumPageSpacing(12.0, PdfViewerFit.HEIGHT, generation + 1),
                0.0
            )
            assertEquals(
                12,
                pdfiumPageSpacing(12.0, PdfViewerFit.BOTH, generation).roundToInt()
            )
        }
    }

    @Test
    fun `Readium preferences carry the scaling only when it is not the default`() {
        val profile = LibraryReaderPreferences(
            pdfLayoutMode = ReaderLayoutMode.PAGINATED,
            pdfPageGapDp = 12f
        )

        val default = pdfiumPreferencesFor(profile)
        assertNull(default.fit)
        assertEquals(12.0, default.pageSpacing)
        assertEquals(default, pdfiumPreferencesFor(profile, PdfViewerFit.WIDTH, 5))

        val height = pdfiumPreferencesFor(profile, PdfViewerFit.HEIGHT)
        val page = pdfiumPreferencesFor(profile, PdfViewerFit.BOTH)
        // Paging sideways, Readium's own fit is left to resolve to contain.
        assertNull(height.fit)
        assertNull(page.fit)
        assertEquals(12, height.pageSpacing!!.roundToInt())
        assertEquals(12, page.pageSpacing!!.roundToInt())
        // Readium reloads the viewer only for a different setting.
        assertNotEquals(default, height)
        assertNotEquals(default, page)
        assertNotEquals(height, page)
        assertNotEquals(height, pdfiumPreferencesFor(profile, PdfViewerFit.HEIGHT, 1))
        assertEquals(default.scrollAxis, height.scrollAxis)
        assertEquals(default.readingProgression, height.readingProgression)

        val joined = pdfiumPreferencesFor(
            profile.copy(joinPdfFacingPages = true),
            PdfViewerFit.HEIGHT
        )
        assertEquals(0, joined.pageSpacing!!.roundToInt())
    }

    @Test
    fun `continuous layout scrolls down the pages and keeps the chosen scaling`() {
        val profile = LibraryReaderPreferences(
            pdfLayoutMode = ReaderLayoutMode.CONTINUOUS,
            pdfPageGapDp = 12f,
            joinPdfFacingPages = true
        )

        val default = pdfiumPreferencesFor(profile)
        // Without scroll Readium pages sideways whatever the axis says.
        assertEquals(true, default.scroll)
        assertEquals(Axis.VERTICAL, default.scrollAxis)
        assertNull(default.fit)
        assertEquals(12.0, default.pageSpacing)

        // Readium would zoom each load to the page width and undo the other scalings.
        listOf(PdfViewerFit.HEIGHT, PdfViewerFit.BOTH).forEach { viewerFit ->
            val scaled = pdfiumPreferencesFor(profile, viewerFit)
            assertEquals(Fit.CONTAIN, scaled.fit)
            assertEquals(true, scaled.scroll)
            assertEquals(12, scaled.pageSpacing!!.roundToInt())
        }

        val paginated = pdfiumPreferencesFor(profile.copy(pdfLayoutMode = ReaderLayoutMode.PAGINATED))
        assertEquals(false, paginated.scroll)
        assertEquals(Axis.HORIZONTAL, paginated.scrollAxis)
    }

    @Test
    fun `the viewer pages sideways unless Readium is told to scroll down`() {
        assertTrue(
            pdfiumLayoutIsPaged(
                pdfiumPreferencesFor(
                    LibraryReaderPreferences(pdfLayoutMode = ReaderLayoutMode.PAGINATED)
                )
            )
        )
        assertFalse(
            pdfiumLayoutIsPaged(
                pdfiumPreferencesFor(
                    LibraryReaderPreferences(pdfLayoutMode = ReaderLayoutMode.CONTINUOUS)
                )
            )
        )
        assertTrue(pdfiumLayoutIsPaged(PdfiumPreferences()))
        assertTrue(
            pdfiumLayoutIsPaged(PdfiumPreferences(scroll = true, scrollAxis = Axis.HORIZONTAL))
        )
        assertFalse(
            pdfiumLayoutIsPaged(PdfiumPreferences(scroll = true, scrollAxis = Axis.VERTICAL))
        )
    }

    @Test
    fun `pages are reversed only when paging sideways right to left`() {
        val rightToLeft = LibraryReaderPreferences(
            readingDirection = LibraryReadingDirection.RIGHT_TO_LEFT,
            pdfLayoutMode = ReaderLayoutMode.PAGINATED
        )

        assertTrue(pdfiumPagesAreReversed(pdfiumPreferencesFor(rightToLeft)))
        assertTrue(pdfiumPagesAreReversed(pdfiumPreferencesFor(rightToLeft, PdfViewerFit.BOTH)))
        assertFalse(
            pdfiumPagesAreReversed(
                pdfiumPreferencesFor(
                    rightToLeft.copy(pdfLayoutMode = ReaderLayoutMode.CONTINUOUS)
                )
            )
        )
        assertFalse(
            pdfiumPagesAreReversed(
                pdfiumPreferencesFor(
                    rightToLeft.copy(readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT)
                )
            )
        )
    }

    @Test
    fun `a viewer holding reversed pages counts them from the far end`() {
        assertEquals(0, pdfiumMirroredPageIndex(pageIndex = 9, pageCount = 10, reversed = true))
        assertEquals(9, pdfiumMirroredPageIndex(pageIndex = 0, pageCount = 10, reversed = true))
        assertEquals(6, pdfiumMirroredPageIndex(pageIndex = 3, pageCount = 10, reversed = true))
        assertEquals(0, pdfiumMirroredPageIndex(pageIndex = 0, pageCount = 1, reversed = true))
        assertEquals(3, pdfiumMirroredPageIndex(pageIndex = 3, pageCount = 10, reversed = false))
        // The same sum converts back.
        (0 until 10).forEach { page ->
            val viewerPage = pdfiumMirroredPageIndex(page, pageCount = 10, reversed = true)
            assertEquals(page, pdfiumMirroredPageIndex(viewerPage, pageCount = 10, reversed = true))
        }
    }

    @Test
    fun `pages get their own slot only for other scalings, paged, with a neighbour`() {
        listOf(PdfViewerFit.HEIGHT, PdfViewerFit.BOTH).forEach { fit ->
            assertTrue(pdfViewerSeparatesPages(fit, paged = true, pageCount = 2))
            assertTrue(pdfViewerSeparatesPages(fit, paged = true, pageCount = 300))
            // The viewer shifts a lone page by half the page gap when it is given a slot.
            assertFalse(pdfViewerSeparatesPages(fit, paged = true, pageCount = 1))
            assertFalse(pdfViewerSeparatesPages(fit, paged = true, pageCount = 0))
            assertFalse(pdfViewerSeparatesPages(fit, paged = false, pageCount = 300))
        }
        // The default scaling is never touched.
        assertFalse(pdfViewerSeparatesPages(PdfViewerFit.WIDTH, paged = true, pageCount = 300))
    }

    @Test
    fun `a page narrower than the view is centred`() {
        // View 1000 wide, page 600 wide starting 2000 into the strip: 200 free on each side.
        assertEquals(-1800f, pdfCenteredPageXOffset(2000f, 600f, 1000f)!!, 0f)
        // The first page of an auto-spaced strip already starts half its free space in.
        assertEquals(0f, pdfCenteredPageXOffset(200f, 600f, 1000f)!!, 0f)
    }

    @Test
    fun `a page at least as wide as the view is left to the viewer`() {
        assertNull(pdfCenteredPageXOffset(2000f, 1000f, 1000f))
        assertNull(pdfCenteredPageXOffset(2000f, 1400f, 1000f))
        assertNull(pdfCenteredPageXOffset(2000f, 0f, 1000f))
        assertNull(pdfCenteredPageXOffset(2000f, 600f, 0f))
    }

    @Test
    fun `a size change during a load makes the first draw stale`() {
        val tracker = PdfViewerLoadTracker()

        tracker.onLoadStarted()
        tracker.onViewSizeChanged(hadSize = true)
        assertTrue(tracker.onDrawn())
        // Only the first draw of a load reports it.
        assertFalse(tracker.onDrawn())
    }

    @Test
    fun `the first size of a view and changes after a draw are not stale`() {
        val tracker = PdfViewerLoadTracker()

        // The viewer waits for its first size before it loads.
        tracker.onLoadStarted()
        tracker.onViewSizeChanged(hadSize = false)
        assertFalse(tracker.onDrawn())

        // Once drawn, the viewer resizes its pages itself.
        tracker.onViewSizeChanged(hadSize = true)
        assertFalse(tracker.onDrawn())

        // A reload starts clean.
        tracker.onLoadStarted()
        assertFalse(tracker.onDrawn())

        tracker.onLoadStarted()
        tracker.onViewSizeChanged(hadSize = true)
        tracker.onLoadStarted()
        assertFalse(tracker.onDrawn())
    }
}
