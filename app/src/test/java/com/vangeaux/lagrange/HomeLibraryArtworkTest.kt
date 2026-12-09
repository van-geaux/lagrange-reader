package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLibraryArtworkTest {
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
