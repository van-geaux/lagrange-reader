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
    fun `nested destinations do not trigger primary navigation slides`() {
        assertEquals(
            0,
            primaryNavigationDirection(
                BrowserDestination.HOME,
                BrowserDestination.COLLECTIONS
            )
        )
        assertEquals(
            0,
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
}
