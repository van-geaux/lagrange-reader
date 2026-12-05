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

    @Test
    fun `failed online series discovery propagates when cached catalog has no adjacent source`() = runTest {
        val current = book(id = "current", index = 2.0)
        var failure: Throwable? = null

        try {
            continuousComicSeriesReaderStates(
                current = ReaderState(book = current, localFile = File("current.cbz")),
                offline = false,
                loadSeriesBooks = { throw IllegalStateException("temporary catalog failure") },
                loadCachedBooks = { emptyList() },
                buildState = { candidate, _ -> ReaderState(book = candidate, localFile = File("${candidate.id}.cbz")) }
            )
        } catch (error: Throwable) {
            failure = error
        }

        assertEquals(IllegalStateException::class.java, failure?.javaClass)
    }

    @Test
    fun `failed online series discovery still returns readable cached neighbors`() = runTest {
        val current = book(id = "current", index = 2.0)
        val previous = book(id = "previous", index = 1.0)

        val states = continuousComicSeriesReaderStates(
            current = ReaderState(book = current, localFile = File("current.cbz")),
            offline = false,
            loadSeriesBooks = { throw IllegalStateException("temporary catalog failure") },
            loadCachedBooks = { listOf(previous) },
            buildState = { candidate, _ -> ReaderState(book = candidate, localFile = File("${candidate.id}.cbz")) }
        )

        assertEquals(listOf("previous", "current"), states.map { it.book.id })
    }

    @Test
    fun `restoration chooses the saved adjacent source and local page`() {
        val selected = descriptor(bookId = "selected", fileId = "selected-file")
        val adjacent = descriptor(bookId = "adjacent", fileId = "adjacent-file")

        val target = continuousComicRestorationTarget(
            descriptors = listOf(selected, adjacent),
            bookId = "adjacent",
            fileId = "adjacent-file",
            pageIndex = 7
        )

        assertEquals(ContinuousComicRestorationTarget(adjacent, 7), target)
    }

    @Test
    fun `restoration does not guess when saved file identity is absent`() {
        val descriptor = descriptor(bookId = "book", fileId = "file")

        assertNull(
            continuousComicRestorationTarget(
                descriptors = listOf(descriptor),
                bookId = "book",
                fileId = null,
                pageIndex = 4
            )
        )
    }

    private fun descriptor(bookId: String, fileId: String) = ContinuousComicSourceDescriptor(
        bookId = bookId,
        fileId = fileId,
        libraryId = "library",
        title = bookId,
        author = null,
        readerKey = "$bookId|$fileId",
        localFilePath = "/books/$bookId.cbz",
        pagesUrl = null,
        archiveExtension = "cbz",
        pageCount = 10,
        pageMediaType = null,
        initialPage = 0
    )

    @Test
    fun `lazy source descriptors preserve current local book without preparing remote neighbors`() {
        val current = book(id = "current", index = 1.0)
        val adjacent = book(id = "adjacent", index = 2.0)
        val descriptors = continuousComicSourceDescriptors(
            sources = listOf(
                ContinuousComicReaderSource(current, File("/local/current.cbz"), null, null, 0),
                ContinuousComicReaderSource(adjacent, null, "https://server/adjacent/pages", null, 0)
            ),
            currentBook = current,
            currentPreparation = ReadiumComicPreparationResult.Local(File("/local/current.cbz"))
        )

        assertEquals(listOf("current", "adjacent"), descriptors.map { it.bookId })
        assertEquals("/local/current.cbz", descriptors.first().localFilePath)
        assertEquals("https://server/adjacent/pages", descriptors.last().pagesUrl)
        assertEquals(0, descriptors.last().pageCount)
        assertNull(descriptors.last().pageMediaType)
    }

    @Test
    fun `adjacent source selection walks nearest unattempted source in each direction`() {
        assertEquals(2, continuousComicAdjacentSourceIndex(setOf(3), setOf(3), 5, -1))
        assertEquals(5, continuousComicAdjacentSourceIndex(setOf(3), setOf(3, 4), 6, 1))
        assertNull(continuousComicAdjacentSourceIndex(setOf(0), setOf(0), 3, -1))
        assertNull(continuousComicAdjacentSourceIndex(setOf(1), setOf(1), 3, 0))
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
                archiveExtension = "cbz",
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
                archiveExtension = "cbz",
                pageCount = 7,
                pageMediaType = "image/png",
                initialPage = 0
            )
        )

        assertEquals(expected, decodeContinuousComicSourceDescriptors(encodeContinuousComicSourceDescriptors(expected)))
        assertEquals(emptyList<ContinuousComicSourceDescriptor>(), decodeContinuousComicSourceDescriptors("not-json"))
    }

    @Test
    fun `lazy remote descriptor round trips before page metadata is fetched`() {
        val descriptor = ContinuousComicSourceDescriptor(
            bookId = "remote-book",
            fileId = "remote-file",
            libraryId = "library",
            title = "Remote",
            author = null,
            readerKey = "remote-book|remote-file",
            localFilePath = null,
            pagesUrl = "https://server/remote/pages",
            archiveExtension = "cbz",
            pageCount = 0,
            pageMediaType = null,
            initialPage = 0
        )

        assertEquals(
            listOf(descriptor),
            decodeContinuousComicSourceDescriptors(encodeContinuousComicSourceDescriptors(listOf(descriptor)))
        )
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
    fun `page keys remain stable when earlier sources are inserted`() {
        val before = continuousComicStreamPages(
            listOf(ContinuousComicStreamBook("book-b", "file-b", 2))
        )
        val after = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 3),
                ContinuousComicStreamBook("book-b", "file-b", 2)
            )
        )

        assertEquals(
            continuousComicPageKey(before[1]),
            continuousComicPageKey(after[4])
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
    fun `display rows insert a full-height transition between adjacent books`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 2),
                ContinuousComicStreamBook("book-b", "file-b", 1)
            )
        )

        assertEquals(
            listOf(
                ContinuousComicReaderItem.Page(0, pages[0]),
                ContinuousComicReaderItem.Page(1, pages[1]),
                ContinuousComicReaderItem.Transition(
                    previousBookId = "book-a",
                    previousFileId = "file-a",
                    nextBookId = "book-b",
                    nextFileId = "file-b",
                    previousTitle = "Book A",
                    nextTitle = "Book B"
                ),
                ContinuousComicReaderItem.Page(2, pages[2])
            ),
            continuousComicReaderItems(
                pages,
                mapOf(("book-a" to "file-a") to "Book A", ("book-b" to "file-b") to "Book B")
            )
        )
    }

    @Test
    fun `display rows omit a leading transition and preserve stable page keys`() {
        val before = continuousComicStreamPages(
            listOf(ContinuousComicStreamBook("book-b", "file-b", 1))
        )
        val after = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 1),
                ContinuousComicStreamBook("book-b", "file-b", 1)
            )
        )
        val beforeRows = continuousComicReaderItems(before, mapOf(("book-b" to "file-b") to "Book B"))
        val afterRows = continuousComicReaderItems(
            after,
            mapOf(("book-a" to "file-a") to "Book A", ("book-b" to "file-b") to "Book B")
        )

        assertEquals(ContinuousComicReaderItem.Page(0, before[0]).key, beforeRows.first().key)
        assertEquals(ContinuousComicReaderItem.Page(1, after[1]).key, afterRows.last().key)
        assertEquals(1, afterRows.count { it is ContinuousComicReaderItem.Transition })
    }

    @Test
    fun `single book display rows contain no transition`() {
        val pages = continuousComicStreamPages(listOf(ContinuousComicStreamBook("book-a", "file-a", 2)))

        assertEquals(
            listOf(ContinuousComicReaderItem.Page(0, pages[0]), ContinuousComicReaderItem.Page(1, pages[1])),
            continuousComicReaderItems(pages, mapOf(("book-a" to "file-a") to "Book A"))
        )
    }

    @Test
    fun `lazy row mapping keeps transitions outside page progress indices`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 2),
                ContinuousComicStreamBook("book-b", "file-b", 1)
            )
        )
        val rows = continuousComicReaderItems(
            pages,
            mapOf(("book-a" to "file-a") to "Book A", ("book-b" to "file-b") to "Book B")
        )

        assertEquals(0, continuousComicStreamPageIndexAtRow(rows, 0))
        assertEquals(1, continuousComicStreamPageIndexAtRow(rows, 1))
        assertNull(continuousComicStreamPageIndexAtRow(rows, 2))
        assertEquals(2, continuousComicStreamPageIndexAtRow(rows, 3))
        assertEquals(3, continuousComicReaderRowIndexForStreamPage(rows, 2))
        assertEquals(2, continuousComicPrefetchAnchorStreamIndex(rows, 2))
        assertEquals(listOf(1, 2), continuousComicPrefetchPageIndices(rows, 0, 2, pages.size))
        assertEquals(listOf(0, 1, 2), continuousComicPrefetchPageIndices(rows, 2, 2, pages.size))
    }

    @Test
    fun `same book file boundaries do not create a book transition`() {
        val pages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 2),
                ContinuousComicStreamBook("book-a", "file-b", 1)
            )
        )

        val items = continuousComicReaderItems(pages, emptyMap())

        assertEquals(3, items.size)
        assertEquals(listOf(0, 1, 2), items.filterIsInstance<ContinuousComicReaderItem.Page>().map { it.streamIndex })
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
    fun `adding a previous source keeps active page identity and does not complete the active book`() {
        val currentPages = continuousComicStreamPages(
            listOf(ContinuousComicStreamBook("book-b", "file-b", 3))
        )
        val tracker = ContinuousComicProgressTracker(currentPages, initialStreamIndex = 1)
        tracker.recordPage(1)
        val expandedPages = continuousComicStreamPages(
            listOf(
                ContinuousComicStreamBook("book-a", "file-a", 2),
                ContinuousComicStreamBook("book-b", "file-b", 3)
            )
        )

        tracker.updatePages(expandedPages)
        tracker.recordPage(1)

        assertEquals(
            listOf(
                ContinuousComicStreamPage("book-b", "file-b", 1, 3),
                ContinuousComicStreamPage("book-a", "file-a", 1, 2)
            ),
            tracker.progressPages()
        )
    }

    @Test
    fun `recreated tracker retains earlier adjacent progress while that source is unloaded`() {
        val saved = ReadiumComicProgressResult(
            pageIndex = 2,
            pageCount = 4,
            percent = 66.7f,
            bookId = "book-a",
            fileId = "file-a"
        )
        val currentPages = continuousComicStreamPages(
            listOf(ContinuousComicStreamBook("book-b", "file-b", 3))
        )
        val tracker = ContinuousComicProgressTracker(
            initialPages = currentPages,
            restoredProgress = listOf(saved),
            initialStreamIndex = 0
        )

        tracker.recordPage(0)

        assertEquals(
            listOf(
                ContinuousComicStreamPage("book-a", "file-a", 2, 4),
                ContinuousComicStreamPage("book-b", "file-b", 0, 3)
            ),
            tracker.progressPages()
        )
    }

    @Test
    fun `lazy source insertion restores saved progress for a neighbor when it becomes available`() {
        val saved = ReadiumComicProgressResult(
            pageIndex = 2,
            pageCount = 4,
            percent = 66.7f,
            bookId = "book-a",
            fileId = "file-a"
        )
        val currentPages = continuousComicStreamPages(
            listOf(ContinuousComicStreamBook("book-b", "file-b", 3))
        )
        val tracker = ContinuousComicProgressTracker(
            initialPages = currentPages,
            restoredProgress = listOf(saved),
            initialStreamIndex = 0
        )

        tracker.updatePages(
            continuousComicStreamPages(
                listOf(
                    ContinuousComicStreamBook("book-a", "file-a", 4),
                    ContinuousComicStreamBook("book-b", "file-b", 3)
                )
            )
        )

        assertEquals(
            listOf(ContinuousComicStreamPage("book-a", "file-a", 2, 4)),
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
            initialPages = pages,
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
