package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchHistoryTest {
    @Test
    fun recordsNewestFirstTrimsAndDeduplicatesCaseInsensitively() {
        assertEquals(
            listOf("dune", "Foundation", "Neuromancer"),
            recordRecentSearch(listOf(" Foundation ", "DUNE", "Neuromancer"), " dune ")
        )
    }

    @Test
    fun ignoresBlankSearchAndCapsHistory() {
        val searches = (1..RECENT_SEARCH_HISTORY_LIMIT).map { "Book $it" }
        assertEquals(searches, recordRecentSearch(searches, "  "))
        assertEquals(
            RECENT_SEARCH_HISTORY_LIMIT,
            recordRecentSearch(searches, "Newest").size
        )
        assertEquals("Newest", recordRecentSearch(searches, "Newest").first())
    }

    @Test
    fun removesMatchingSearchAndNormalizesStoredValues() {
        assertEquals(
            listOf("Foundation"),
            removeRecentSearch(listOf(" Dune ", "dune", "Foundation"), "DUNE")
        )
    }
}