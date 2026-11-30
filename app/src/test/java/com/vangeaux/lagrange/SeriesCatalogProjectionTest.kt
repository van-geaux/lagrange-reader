package com.vangeaux.lagrange

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeriesCatalogProjectionTest {
    private val series = SeriesSummary(id = "series", name = "Series")
    private val book = BookSummary(
        "lib", "b", "f", "Book", seriesId = series.id, format = "epub",
        coverAspectRatio = CoverAspectRatio.SQUARE
    )

    @Test
    fun `projection waits for its worker and retains enriched rows while appending`() = runTest {
        val worker = StandardTestDispatcher(testScheduler)
        var result: SeriesCatalogProjection? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            result = projectSeriesCatalog(listOf(series), listOf(book), worker)
        }
        assertFalse(job.isCompleted)
        runCurrent()
        val projected = requireNotNull(result)
        assertEquals(listOf("EPUB"), projected.displayItem(0, series).availableFormats)
        assertEquals(CoverAspectRatio.SQUARE, projected.displayItem(0, series).coverAspectRatio)
        val appended = SeriesSummary(id = "next", name = "Next")
        assertEquals(appended, projected.displayItem(1, appended))
        val replaced = series.copy(name = "Different series")
        assertEquals(replaced, projected.displayItem(0, replaced))
    }

    @Test
    fun `cancelled projection does not publish a result`() = runTest {
        val worker = StandardTestDispatcher(testScheduler)
        var published = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            projectSeriesCatalog(listOf(series), listOf(book), worker)
            published = true
        }
        job.cancel()
        runCurrent()
        assertFalse(published)
    }
}
