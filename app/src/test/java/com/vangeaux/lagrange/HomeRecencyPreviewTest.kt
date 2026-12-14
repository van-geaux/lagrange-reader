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
class HomeRecencyPreviewTest {
    private val books = listOf(
        BookSummary("lib", "old", "1", "Old", seriesId = "s", seriesName = "Saga", addedAtMillis = 1, updatedAtMillis = 9),
        BookSummary("lib", "new", "2", "New", seriesId = "s", seriesName = "Saga", addedAtMillis = 4, updatedAtMillis = 7),
        BookSummary("lib", "tie", "3", "Tie", seriesId = "t", seriesName = "Other", addedAtMillis = 4, updatedAtMillis = 1),
        BookSummary("lib", "missing", "4", "Missing")
    )

    @Test
    fun `preview runs on worker and preserves ranking and representative`() = runTest {
        val worker = StandardTestDispatcher(testScheduler)
        var result: HomeRecencyPreview? = null
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            result = projectHomeRecencyPreview(books, 2, worker)
        }
        assertFalse(job.isCompleted)
        runCurrent()
        val preview = requireNotNull(result)
        assertEquals(listOf("new", "tie"), preview.addedBooks.map { it.id })
        assertEquals(listOf("Saga" to books[0], "Other" to books[2]), preview.updatedSeries)
    }

    @Test
    fun `cancelled snapshot does not publish a preview`() = runTest {
        val worker = StandardTestDispatcher(testScheduler)
        var published = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            projectHomeRecencyPreview(books, 1, worker)
            published = true
        }
        job.cancel()
        runCurrent()
        assertFalse(published)
    }
}
