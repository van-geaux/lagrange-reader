package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class PrimaryNavigationAnimationTest {
    @Test
    fun `slide direction follows primary navigation order`() {
        assertEquals(
            1,
            primaryNavigationDirection(
                BrowserDestination.HOME,
                BrowserDestination.LIBRARY
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                BrowserDestination.HOME,
                BrowserDestination.MY
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                BrowserDestination.MY,
                BrowserDestination.LIBRARY
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                BrowserDestination.LIBRARY,
                BrowserDestination.HOME
            )
        )
    }

    @Test
    fun `primary navigation direction uses the current destination group`() {
        assertEquals(
            1,
            primaryNavigationDirection(
                BrowserDestination.HOME,
                BrowserDestination.COLLECTIONS
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                BrowserDestination.OPTIONS,
                BrowserDestination.HOME
            )
        )
        assertEquals(
            0,
            primaryNavigationDirection(
                BrowserDestination.MY,
                BrowserDestination.MY
            )
        )
    }

    @Test
    fun `subpage depth separates forward and return transitions`() {
        assertEquals(0, BrowserDestination.HOME.browserPageDepth())
        assertEquals(0, BrowserDestination.LIBRARY.browserPageDepth())
        assertEquals(0, BrowserDestination.MY.browserPageDepth())
        assertEquals(1, BrowserDestination.OPTIONS.browserPageDepth())
        assertEquals(1, BrowserDestination.COLLECTIONS.browserPageDepth())
        assertEquals(1, BrowserDestination.RECENTLY_ADDED_BOOKS.browserPageDepth())
    }
}
