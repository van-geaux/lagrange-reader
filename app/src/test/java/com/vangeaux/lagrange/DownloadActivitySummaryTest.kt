package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadActivitySummaryTest {
    @Test
    fun noDownloadStateHasNoActivity() {
        val summary = downloadActivitySummary(browserState())

        assertEquals(0, summary.activeCount)
        assertEquals(0, summary.waitingCount)
        assertEquals(0, summary.attentionCount)
        assertFalse(summary.hasActivity)
        assertFalse(summary.hasAttention)
    }

    @Test
    fun activeWaitingAndAttentionSetsAreCountedSeparately() {
        val summary = downloadActivitySummary(
            browserState().copy(
                downloadingFileIds = setOf("active-1", "active-2"),
                queuedDownloadFileIds = setOf("queued-1"),
                failedDownloadFileIds = setOf("failed-1", "shared"),
                permissionDeniedDownloadFileIds = setOf("denied-1", "shared")
            )
        )

        assertEquals(2, summary.activeCount)
        assertEquals(1, summary.waitingCount)
        assertEquals(3, summary.attentionCount)
        assertTrue(summary.hasActivity)
        assertTrue(summary.hasAttention)
    }

    private fun browserState() = BrowserState(
        serverUrl = "https://books.example.test",
        libraries = emptyList(),
        selectedLibraryId = null,
        books = emptyList()
    )
}
