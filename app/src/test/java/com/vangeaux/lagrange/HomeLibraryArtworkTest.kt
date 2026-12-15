package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLibraryArtworkTest {
    @Test
    fun placeholderArtworkIsUsedWhenEitherReducedMotionOrColourEinkIsEnabled() {
        assertEquals(true, homeLibraryArtworkUsesPlaceholder(reduceMotion = true, colorEink = false))
        assertEquals(true, homeLibraryArtworkUsesPlaceholder(reduceMotion = false, colorEink = true))
        assertEquals(true, homeLibraryArtworkUsesPlaceholder(reduceMotion = true, colorEink = true))
        assertEquals(false, homeLibraryArtworkUsesPlaceholder(reduceMotion = false, colorEink = false))
    }

    @Test
    fun homeBannerCandidatesAreLimitedBeforeRendering() {
        val libraries = (1..6).map { LibrarySummary("$it", "Library $it") }
        assertEquals(libraries.take(4), homeLibraryPreview(libraries))
        assertEquals(libraries.take(3), homeLibraryPreview(libraries.take(3)))
    }

    @Test
    fun artworkRotationTriesThePreviousCoverLast() {
        val books = (1..4).map { BookSummary("mine", "$it", null, "$it") }
        val orders = (0..10).map { seed ->
            homeLibraryArtworkOrder(books, "1", kotlin.random.Random(seed)).map { it.id }
        }
        assertEquals(true, orders.all { it.last() == "1" && it.toSet() == setOf("1", "2", "3", "4") })
        assertEquals(true, orders.distinct().size > 1)
    }

    @Test
    fun candidatesAreLibraryScopedDeduplicatedAndBounded() {
        fun book(id: String, library: String = "mine") = BookSummary(libraryId = library, id = id, fileId = null, title = id)
        val first = book("first")
        val snapshot = listOf(book("other", "theirs"), first, book("second"))
        val catalog = listOf(first.copy(title = "Duplicate"), book("third"), book("fourth"), book("fifth"))
        assertEquals(listOf("first", "second", "third", "fourth"),
            homeLibraryArtworkCandidates("mine", snapshot, catalog).map { it.id })
        assertEquals(emptyList<BookSummary>(), homeLibraryArtworkCandidates("empty", snapshot, catalog))
    }
}
