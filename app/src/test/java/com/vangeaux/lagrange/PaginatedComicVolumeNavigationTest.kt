package com.vangeaux.lagrange

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaginatedComicVolumeNavigationTest {
    @Test
    fun `boundary requests only navigate before first or after last page`() {
        assertEquals(
            ComicVolumeNavigationDirection.PREVIOUS,
            comicVolumeNavigationDirectionAtBoundary(
                pageIndex = 0,
                pageCount = 5,
                pageTurn = ComicPageTurnDirection.PREVIOUS
            )
        )
        assertEquals(
            ComicVolumeNavigationDirection.NEXT,
            comicVolumeNavigationDirectionAtBoundary(
                pageIndex = 4,
                pageCount = 5,
                pageTurn = ComicPageTurnDirection.NEXT
            )
        )
        assertNull(
            comicVolumeNavigationDirectionAtBoundary(
                pageIndex = 2,
                pageCount = 5,
                pageTurn = ComicPageTurnDirection.NEXT
            )
        )
        assertNull(
            comicVolumeNavigationDirectionAtBoundary(
                pageIndex = 0,
                pageCount = 0,
                pageTurn = ComicPageTurnDirection.PREVIOUS
            )
        )
    }

    @Test
    fun `swipe direction follows reading order and ignores sub-slop gestures`() {
        assertEquals(
            ComicPageTurnDirection.PREVIOUS,
            comicPageTurnDirectionForSwipe(
                horizontalOffset = 40f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertEquals(
            ComicPageTurnDirection.NEXT,
            comicPageTurnDirectionForSwipe(
                horizontalOffset = -40f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertEquals(
            ComicPageTurnDirection.NEXT,
            comicPageTurnDirectionForSwipe(
                horizontalOffset = 40f,
                readingDirection = LibraryReadingDirection.RIGHT_TO_LEFT,
                pagingTouchSlop = 8
            )
        )
        assertEquals(
            ComicPageTurnDirection.PREVIOUS,
            comicPageTurnDirectionForSwipe(
                horizontalOffset = -40f,
                readingDirection = LibraryReadingDirection.RIGHT_TO_LEFT,
                pagingTouchSlop = 8
            )
        )
        assertNull(
            comicPageTurnDirectionForSwipe(
                horizontalOffset = 8f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
    }

    @Test
    fun `boundary swipe detects only outward horizontal gestures on first and last pages`() {
        assertEquals(
            ComicVolumeNavigationDirection.NEXT,
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 56,
                pageCount = 57,
                horizontalOffset = -40f,
                verticalOffset = 2f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertEquals(
            ComicVolumeNavigationDirection.PREVIOUS,
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 0,
                pageCount = 57,
                horizontalOffset = 40f,
                verticalOffset = 2f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertEquals(
            ComicVolumeNavigationDirection.NEXT,
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 56,
                pageCount = 57,
                horizontalOffset = 40f,
                verticalOffset = 2f,
                readingDirection = LibraryReadingDirection.RIGHT_TO_LEFT,
                pagingTouchSlop = 8
            )
        )
        assertEquals(
            ComicVolumeNavigationDirection.PREVIOUS,
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 0,
                pageCount = 57,
                horizontalOffset = -40f,
                verticalOffset = 2f,
                readingDirection = LibraryReadingDirection.RIGHT_TO_LEFT,
                pagingTouchSlop = 8
            )
        )
        assertNull(
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 56,
                pageCount = 57,
                horizontalOffset = 40f,
                verticalOffset = 2f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertNull(
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 30,
                pageCount = 57,
                horizontalOffset = -40f,
                verticalOffset = 2f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertNull(
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 56,
                pageCount = 57,
                horizontalOffset = -40f,
                verticalOffset = 39f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
        assertNull(
            paginatedComicBoundarySwipeDirection(
                startPageIndex = 56,
                pageCount = 57,
                horizontalOffset = -8f,
                verticalOffset = 0f,
                readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
                pagingTouchSlop = 8
            )
        )
    }

    @Test
    fun `adjacent comic resolver keeps series order and does not skip an unreadable neighbor`() {
        val current = comicBook("current", 2.0)
        val previous = comicBook("previous", 1.0)
        val unreadableNext = comicBook("unreadable-next", 3.0)
        val fartherNext = comicBook("farther-next", 4.0)
        val candidates = listOf(fartherNext, unreadableNext, previous)

        assertEquals(
            previous,
            adjacentPaginatedComicVolume(
                current = current,
                candidates = candidates,
                direction = ComicVolumeNavigationDirection.PREVIOUS,
                isReadableFromSelectedSource = { true }
            )
        )
        assertNull(
            adjacentPaginatedComicVolume(
                current = current,
                candidates = candidates,
                direction = ComicVolumeNavigationDirection.NEXT,
                isReadableFromSelectedSource = { it.id != "unreadable-next" }
            )
        )
    }

    @Test
    fun `adjacent volume opens at its entering edge`() {
        assertEquals(0, comicBoundaryInitialPage(ComicVolumeNavigationDirection.NEXT))
        assertEquals(Int.MAX_VALUE, comicBoundaryInitialPage(ComicVolumeNavigationDirection.PREVIOUS))
    }

    @Test
    fun `adjacent volume resumes its saved page before applying the entering edge`() {
        assertEquals(
            7,
            comicBoundaryInitialPage(
                ComicVolumeNavigationDirection.PREVIOUS,
                pageCount = 10,
                savedPageIndex = 7
            )
        )
        assertEquals(
            0,
            comicBoundaryInitialPage(
                ComicVolumeNavigationDirection.NEXT,
                pageCount = 10,
                savedPageIndex = null
            )
        )
        assertEquals(
            9,
            comicBoundaryInitialPage(
                ComicVolumeNavigationDirection.PREVIOUS,
                pageCount = 10,
                savedPageIndex = null
            )
        )
    }

    @Test
    fun `adjacent comic reader state preserves selected source and saved progress`() = runBlocking {
        val current = ReaderState(book = comicBook("current", 2.0), localFile = java.io.File("/current.cbz"))
        val targetBook = comicBook("next", 3.0).copy(progressPageIndex = 7)
        var selectedPreference: ComicReaderSourcePreference? = null

        val target = prepareAdjacentPaginatedComicReaderState(
            current = current,
            candidates = listOf(targetBook),
            direction = ComicVolumeNavigationDirection.NEXT,
            localOnly = false
        ) { book, _, sourcePreference ->
            selectedPreference = sourcePreference
            ReaderState(book = book, pageIndex = 0, comicPageCount = 10)
        }

        assertEquals(ComicReaderSourcePreference.LOCAL_ONLY, selectedPreference)
        assertEquals("next", target?.book?.id)
        assertEquals(7, target?.pageIndex)
        assertEquals(ReaderLaunchMode.NORMAL, target?.launchMode)
    }

    @Test
    fun `adjacent comic without saved progress opens at the entering edge`() = runBlocking {
        val current = ReaderState(book = comicBook("current", 2.0), comicPagesUrl = "https://example.test/pages")
        val targetBook = comicBook("previous", 1.0)

        val target = prepareAdjacentPaginatedComicReaderState(
            current = current,
            candidates = listOf(targetBook),
            direction = ComicVolumeNavigationDirection.PREVIOUS,
            localOnly = false
        ) { book, _, sourcePreference ->
            assertEquals(ComicReaderSourcePreference.REMOTE_ONLY, sourcePreference)
            ReaderState(book = book, comicPageCount = 8)
        }

        assertEquals(7, target?.pageIndex)
    }

    @Test
    fun `unreadable adjacent comic does not produce a handoff target`() = runBlocking {
        val current = ReaderState(book = comicBook("current", 2.0), comicPagesUrl = "https://example.test/pages")
        val next = comicBook("next", 3.0)

        val target = prepareAdjacentPaginatedComicReaderState(
            current = current,
            candidates = listOf(next),
            direction = ComicVolumeNavigationDirection.NEXT,
            localOnly = false
        ) { _, _, _ -> null }

        assertNull(target)
    }

    @Test
    fun `adjacent volume keeps local or remote source selection`() {
        assertEquals(
            ComicReaderSourcePreference.LOCAL_ONLY,
            comicReaderSourcePreferenceFor(isLocalSource = true)
        )
        assertEquals(
            ComicReaderSourcePreference.REMOTE_ONLY,
            comicReaderSourcePreferenceFor(isLocalSource = false)
        )
    }

    private fun comicBook(id: String, index: Double) = BookSummary(
        libraryId = "library",
        id = id,
        fileId = "file-$id",
        title = id,
        format = "cbz",
        mediaKind = MediaKind.COMIC,
        seriesId = "series",
        seriesName = "Series",
        seriesIndex = index
    )
}
