package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalReadingSessionHistoryStoreTest {
    @Test
    fun `history retention is newest-first and isolated by server book and file`() {
        val events = listOf(
            event("server-a", "book-a", "file-a", 1),
            event("server-a", "book-a", "file-a", 3),
            event("server-a", "book-a", "file-a", 2),
            event("server-a", "book-a", "file-b", 4),
            event("server-a", "book-b", "file-a", 5),
            event("server-b", "book-a", "file-a", 6)
        )

        val retained = trimLocalReadingSessionHistory(events, maxPerFile = 2)

        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), retained.map { it.endedAtMillis })
    }

    private fun event(server: String, book: String, file: String, ended: Long) = LocalReadingSessionEvent(
        serverUrl = server,
        bookId = book,
        fileId = file,
        title = book,
        sessionId = "$server-$book-$file-$ended",
        startedAtMillis = ended - 1,
        endedAtMillis = ended,
        durationSeconds = 30,
        progressDelta = 1.0,
        endProgress = 50.0
    )
}
