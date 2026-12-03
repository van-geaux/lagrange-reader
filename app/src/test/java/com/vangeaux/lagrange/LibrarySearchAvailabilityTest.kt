package com.vangeaux.lagrange

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySearchAvailabilityTest {
    @Test
    fun advertisedSearchKeepsTheSearchActionVisible() {
        assertTrue(shouldShowBrowserSearchAction(showSearchAction = true, librarySearchAvailable = true))
    }

    @Test
    fun unavailableSearchHidesTheSearchAction() {
        assertFalse(shouldShowBrowserSearchAction(showSearchAction = true, librarySearchAvailable = false))
    }

    @Test
    fun explicitlyHiddenSearchRemainsHidden() {
        assertFalse(shouldShowBrowserSearchAction(showSearchAction = false, librarySearchAvailable = true))
    }
}
