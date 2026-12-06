package com.vangeaux.lagrange

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginatedComicVolumeHandoffRegistryTest {
    @Test
    fun `prepared adjacent state is returned once only after confirmation`() = runBlocking {
        val targetState = ReaderState(book = comicBook("next", "Next volume"))
        val registry = PaginatedComicVolumeHandoffRegistry()
        registry.register("current-reader") { direction ->
            assertEquals(ComicVolumeNavigationDirection.NEXT, direction)
            targetState
        }

        val request = registry.prepare("current-reader", ComicVolumeNavigationDirection.NEXT)

        assertEquals("Next volume", request?.title)
        assertTrue(request?.token?.isNotBlank() == true)
        assertNull(registry.consume("current-reader", "not-the-token"))
        assertSame(targetState, registry.consume("current-reader", requireNotNull(request).token))
        assertNull(registry.consume("current-reader", request.token))
    }

    @Test
    fun `dismissing adjacent confirmation discards target without consuming it`() = runBlocking {
        val registry = PaginatedComicVolumeHandoffRegistry()
        registry.register("current-reader") {
            ReaderState(book = comicBook("previous", "Previous volume"))
        }
        val request = requireNotNull(
            registry.prepare("current-reader", ComicVolumeNavigationDirection.PREVIOUS)
        )

        registry.dismiss("current-reader", request.token)

        assertNull(registry.consume("current-reader", request.token))
    }

    @Test
    fun `missing readable neighbor creates no confirmation request`() = runBlocking {
        val registry = PaginatedComicVolumeHandoffRegistry()
        registry.register("current-reader") { null }

        assertNull(registry.prepare("current-reader", ComicVolumeNavigationDirection.NEXT))
    }

    private fun comicBook(id: String, title: String) = BookSummary(
        libraryId = "library",
        id = id,
        fileId = "file-$id",
        title = title,
        format = "cbz",
        mediaKind = MediaKind.COMIC
    )
}
