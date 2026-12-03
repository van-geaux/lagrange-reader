package com.vangeaux.lagrange

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinuousComicStreamTest {
    @Test
    fun `offline series reader states use cached books and keep only locally openable volumes`() = runTest {
        val current = book(id = "current", index = 2.0)
        val previous = book(id = "previous", index = 1.0)
        val next = book(id = "next", index = 3.0)
        var onlineCatalogCalls = 0
        val built = mutableListOf<String>()

        val states = continuousComicSeriesReaderStates(
            current = ReaderState(book = current, localFile = File("current.cbz")),
            offline = true,
            loadSeriesBooks = {
                onlineCatalogCalls++
                listOf(next)
            },
            loadCachedBooks = { listOf(next, previous) },
            buildState = { candidate, localOnly ->
                assertEquals(true, localOnly)
                built += candidate.id
                when (candidate.id) {
                    "previous" -> ReaderState(book = candidate, localFile = File("previous.cbz"))
                    "next" -> ReaderState(book = candidate, comicPagesUrl = "https://server/next/pages")
                    else -> null
                }
            }
        )

        assertEquals(0, onlineCatalogCalls)
        assertEquals(listOf("previous", "current"), states.map { it.book.id })
        assertEquals(listOf("previous", "next"), built)
    }

    private fun book(id: String, index: Double) = BookSummary(
        libraryId = "library",
        id = id,
        fileId = "$id-file",
        title = id,
        mediaKind = MediaKind.COMIC,
        seriesId = "series",
        seriesName = "Series",
        seriesIndex = index
    )

    @Test
    fun `prepared stream source descriptors round trip and reject malformed payloads`() {
        val expected = listOf(
            ContinuousComicSourceDescriptor(
                bookId = "book/one",
                fileId = "file-one",
                libraryId = "library",
                title = "Title",
                author = "Author",
                readerKey = "book/one|file-one",
                localFilePath = "/books/one.cbz",
                pagesUrl = null,
                pageCount = 4,
                pageMediaType = null,
                initialPage = 2
            ),
            ContinuousComicSourceDescriptor(
                bookId = "book-two",
                fileId = "file-two",
                libraryId = "library",
                title = "Title 2",
                author = null,
                readerKey = "book-two|file-two",
                localFilePath = null,
                pagesUrl = "https://server/pages?token=x",
                pageCount = 7,
                pageMediaType = "image/png",
                initialPage = 0
            )
        )

        assertEquals(expected, decodeContinuousComicSourceDescriptors(encodeContinuousComicSourceDescriptors(expected)))
        assertEquals(emptyList<ContinuousComicSourceDescriptor>(), decodeContinuousComicSourceDescriptors("not-json"))
    }

    @Test
    fun `flattened pages keep their owning book and local page positions`() {
        assertEquals(
            listOf(
                ContinuousComicStreamPage("book-a", "file-a", 0, 2),
                ContinuousComicStreamPage("book-a", "file-a", 1, 2),
                ContinuousComicStreamPage("book-b", "file-b", 0, 3),
                ContinuousComicStreamPage("book-b", "file-b", 1, 3),
                ContinuousComicStreamPage("book-b", "file-b", 2, 3)
            ),
            continuousComicStreamPages(
                listOf(
                    ContinuousComicStreamBook("book-a", "file-a", 2),
                    ContinuousComicStreamBook("book-b", "file-b", 3)
                )
            )
        )
    }

    @Test
    fun `initial stream page offsets the local page by preceding volume lengths`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 2),
                ContinuousComicStreamBook("book-b", "file-b", 3),
                ContinuousComicStreamBook("book-c", "file-c", 4)
            )
        )

        assertEquals(3, continuousComicInitialPage(pages, "book-b", "file-b", 1))
        assertEquals(7, continuousComicInitialPage(pages, "book-c", "file-c", 2))
        assertNull(continuousComicInitialPage(pages, "missing", null, 0))
    }

    @Test
    fun `page progress remains local to its source book`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 2),
                ContinuousComicStreamBook("book-b", "file-b", 3)
            )
        )

        assertEquals(100f, pages[1].progressPercent(), 0.001f)
        assertEquals(0f, pages[2].progressPercent(), 0.001f)
        assertEquals(100f, pages[4].progressPercent(), 0.001f)
    }

    @Test
    fun `stream boundary resolves the next page to its owning book`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 1),
                ContinuousComicStreamBook("book-b", "file-b", 2)
            )
        )

        assertEquals(ContinuousComicStreamPage("book-b", "file-b", 0, 2), continuousComicPageAt(pages, 1))
        assertNull(continuousComicPageAt(pages, pages.size))
    }

    @Test
    fun `opened current volume retains its catalog position in the adjacent stream`() {
        val ordered = listOf(
            ContinuousComicStreamBook("before", "before-file", 2),
            ContinuousComicStreamBook("current", "current-file", 1),
            ContinuousComicStreamBook("after", "after-file", 3)
        )
        val expected = listOf(
            ordered[0],
            ContinuousComicStreamBook("current", "current-file", 4),
            ordered[2]
        )

        assertEquals(
            expected,
            continuousComicOrderedBooks(
                ordered,
                ContinuousComicStreamBook("current", "current-file", 4)
            )
        )
        assertEquals(
            listOf(ContinuousComicStreamBook("current", "current-file", 4)),
            continuousComicOrderedBooks(
                listOf(ordered.first(), ordered.last()),
                ContinuousComicStreamBook("current", "current-file", 4)
            )
        )
    }

    @Test
    fun `tap navigation can cross volume seams without moving past stream ends`() {
        assertEquals(2, continuousComicStreamNavigationTarget(1, 1, 4))
        assertEquals(1, continuousComicStreamNavigationTarget(2, -1, 4))
        assertNull(continuousComicStreamNavigationTarget(0, -1, 4))
        assertNull(continuousComicStreamNavigationTarget(3, 1, 4))
        assertNull(continuousComicStreamNavigationTarget(0, 1, 0))
    }

    @Test
    fun `forward transition completes outgoing volume and retains incoming page`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 3),
                ContinuousComicStreamBook("book-b", "file-b", 2)
            )
        )
        val tracker = ContinuousComicProgressTracker(pages)

        tracker.recordPage(0)
        tracker.recordPage(1)
        tracker.recordPage(3)

        assertEquals(
            listOf(
                ContinuousComicStreamPage("book-a", "file-a", 2, 3),
                ContinuousComicStreamPage("book-b", "file-b", 0, 2)
            ),
            tracker.progressPages()
        )
    }

    @Test
    fun `backward source transition does not mark outgoing volume complete`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 3),
                ContinuousComicStreamBook("book-b", "file-b", 3)
            )
        )
        val tracker = ContinuousComicProgressTracker(pages)

        tracker.recordPage(1)
        tracker.recordPage(3)
        tracker.recordPage(0)

        assertEquals(
            listOf(
                ContinuousComicStreamPage("book-a", "file-a", 0, 3),
                ContinuousComicStreamPage("book-b", "file-b", 0, 3)
            ),
            tracker.progressPages()
        )
    }

    @Test
    fun `restored tracker keeps earlier completions across activity recreation`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 3),
                ContinuousComicStreamBook("book-b", "file-b", 3),
                ContinuousComicStreamBook("book-c", "file-c", 2)
            )
        )
        val beforeRecreation = ContinuousComicProgressTracker(pages)
        beforeRecreation.recordPage(0)
        beforeRecreation.recordPage(3)
        val savedResults = continuousComicProgressResultPayload(beforeRecreation.progressPages())
        val restoredResults = continuousComicProgressResultsFromPayload(savedResults, fallback = null)
        val afterRecreation = ContinuousComicProgressTracker(
            pages = pages,
            restoredProgress = restoredResults,
            initialStreamIndex = 3
        )

        afterRecreation.recordPage(6)

        assertEquals(
            listOf(
                ContinuousComicStreamPage("book-a", "file-a", 2, 3),
                ContinuousComicStreamPage("book-b", "file-b", 2, 3),
                ContinuousComicStreamPage("book-c", "file-c", 0, 2)
            ),
            afterRecreation.progressPages()
        )
    }

    @Test
    fun `continuous progress results route each volume to its own book and restore page`() {
        val firstBook = book("book-a", 1.0)
        val secondBook = book("book-b", 2.0)
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook(firstBook.id, firstBook.fileId, 3),
                ContinuousComicStreamBook(secondBook.id, secondBook.fileId, 2)
            )
        )
        val tracker = ContinuousComicProgressTracker(pages)
        tracker.recordPage(0)
        tracker.recordPage(3)
        val storedResults = continuousComicProgressResultPayload(tracker.progressPages())
        val output = ByteArrayOutputStream()
        ObjectOutputStream(output).use { it.writeObject(storedResults) }
        val serializedPayload = ObjectInputStream(ByteArrayInputStream(output.toByteArray())).use {
            it.readObject() as java.io.Serializable
        }
        val restoredResults = continuousComicProgressResultsFromPayload(serializedPayload, fallback = null)
        val legacyResult = ReadiumComicProgressResult(4, 5, 100f)
        assertEquals(
            listOf(legacyResult),
            continuousComicProgressResultsFromPayload(payload = null, fallback = legacyResult)
        )

        val updates = continuousComicProgressUpdates(
            progressResults = restoredResults,
            continuousSources = listOf(
                ContinuousComicReaderSource(firstBook, null, null, 3, 0),
                ContinuousComicReaderSource(secondBook, null, null, 2, 0)
            ),
            fallbackBook = secondBook
        )

        assertEquals(listOf(firstBook.id, secondBook.id), updates.map { it.book.id })
        assertEquals(listOf(2, 0), updates.map { it.pageIndex })
        assertEquals(listOf(100f, 0f), updates.map { it.percent })
        assertEquals(
            2,
            continuousComicInitialPage(
                pages,
                updates.first().book.id,
                updates.first().book.fileId,
                updates.first().pageIndex
            )
        )
    }
}
