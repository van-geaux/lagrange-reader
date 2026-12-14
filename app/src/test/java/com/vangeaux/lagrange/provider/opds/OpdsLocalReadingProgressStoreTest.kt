package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.MediaKind
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class OpdsLocalReadingProgressStoreTest {
    @Test
    fun progressPersistsAcrossStoreInstancesAndIsScopedByDownloadAndFileIdentity() = runTest {
        val directory = Files.createTempDirectory("opds-reading-progress").toFile()
        try {
            val book = downloadedBook(fileId = "https://feed.example/acquire?id=private-token")
            val progress = OpdsLocalReadingProgress(2_400L, 4, 35f, 123_000L, hasStarted = true)
            OpdsLocalReadingProgressStore(directory).write("scope-one", book, progress)

            val reopened = OpdsLocalReadingProgressStore(directory)
            assertEquals(progress, reopened.read("scope-one", book))
            assertNull(reopened.read("scope-two", book))
            assertNull(reopened.read("scope-one", book.copy(fileId = "other-file")))
            assertFalse(File(directory, "opds_local_reading_progress.json").readText().contains("private-token"))
        } finally {
            File(directory, "opds_local_reading_progress.json").delete()
            directory.delete()
        }
    }

    @Test
    fun laterZeroPositionWriteDoesNotEraseStartedState() = runTest {
        val directory = Files.createTempDirectory("opds-reading-progress-started").toFile()
        try {
            val book = downloadedBook(fileId = "file-one")
            val store = OpdsLocalReadingProgressStore(directory)
            store.write("scope", book, OpdsLocalReadingProgress(0L, 0, 0f, 100L, hasStarted = true))
            store.write("scope", book, OpdsLocalReadingProgress(0L, 0, 0f, 200L))

            val saved = requireNotNull(store.read("scope", book))
            assertEquals(200L, saved.lastReadAtMillis)
            assertEquals(true, saved.hasStarted)
        } finally {
            File(directory, "opds_local_reading_progress.json").delete()
            directory.delete()
        }
    }

    @Test
    fun olderProgressWriteCannotReplaceNewerSavedProgress() = runTest {
        val directory = Files.createTempDirectory("opds-reading-progress-order").toFile()
        try {
            val book = downloadedBook(fileId = "file-one")
            val store = OpdsLocalReadingProgressStore(directory)
            val newer = OpdsLocalReadingProgress(5_000L, 7, 65f, 200_000L)
            store.write("scope", book, newer)
            store.write("scope", book, OpdsLocalReadingProgress(1_000L, 2, 20f, 100_000L))

            assertEquals(newer.copy(hasStarted = true), store.read("scope", book))
        } finally {
            File(directory, "opds_local_reading_progress.json").delete()
            directory.delete()
        }
    }

    private fun downloadedBook(fileId: String) = BookSummary(
        libraryId = "",
        id = "book-1",
        fileId = fileId,
        title = "Downloaded book",
        mediaKind = MediaKind.EPUB,
        localPath = "/books/book-1.epub"
    )
}
