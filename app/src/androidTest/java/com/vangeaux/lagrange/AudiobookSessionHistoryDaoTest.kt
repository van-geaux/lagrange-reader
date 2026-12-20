package com.vangeaux.lagrange

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudiobookSessionHistoryDaoTest {
    private lateinit var database: AudiobookSessionHistoryDatabase
    private lateinit var dao: AudiobookSessionHistoryDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AudiobookSessionHistoryDatabase::class.java
        ).build()
        dao = database.historyDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun bookHistoryAcrossFilesIncludesOnlySameServerAndBookAndClearRemovesItsFiles() = runBlocking {
        dao.insert(event(serverUrl = SERVER, bookId = BOOK, fileId = "file-1", occurredAtMillis = 1L))
        dao.insert(event(serverUrl = SERVER, bookId = BOOK, fileId = "file-2", occurredAtMillis = 2L))
        dao.insert(event(serverUrl = SERVER, bookId = "other-book", fileId = "file-3", occurredAtMillis = 3L))
        dao.insert(event(serverUrl = "https://other.example", bookId = BOOK, fileId = "file-4", occurredAtMillis = 4L))

        assertEquals(listOf("file-2", "file-1"), dao.readForBookAcrossFiles(SERVER, BOOK).map { it.fileId })

        dao.clearBookAcrossFiles(SERVER, BOOK)

        assertEquals(listOf("file-3"), dao.readForBookAcrossFiles(SERVER, "other-book").map { it.fileId })
        assertEquals(listOf("file-4"), dao.readForBookAcrossFiles("https://other.example", BOOK).map { it.fileId })
        assertEquals(emptyList<String>(), dao.readForBookAcrossFiles(SERVER, BOOK).map { it.fileId })
    }

    private fun event(serverUrl: String, bookId: String, fileId: String, occurredAtMillis: Long) =
        AudiobookSessionEventEntity(
            serverUrl = serverUrl,
            bookId = bookId,
            fileId = fileId,
            title = "Book",
            type = AudiobookSessionEventType.PLAY.name,
            occurredAtMillis = occurredAtMillis,
            positionMs = 1_000L
        )

    private companion object {
        const val SERVER = "https://books.example"
        const val BOOK = "book-1"
    }
}
