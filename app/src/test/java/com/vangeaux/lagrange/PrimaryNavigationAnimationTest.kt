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
                BrowserDestination.LIBRARY,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                BrowserDestination.HOME,
                BrowserDestination.MY,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                BrowserDestination.MY,
                BrowserDestination.LIBRARY,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                BrowserDestination.LIBRARY,
                BrowserDestination.HOME,
                tabletLayoutEnabled = false
            )
        )
    }

    @Test
    fun `primary navigation direction uses the current destination group`() {
        assertEquals(
            1,
            primaryNavigationDirection(
                BrowserDestination.HOME,
                BrowserDestination.COLLECTIONS,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                BrowserDestination.OPTIONS,
                BrowserDestination.HOME,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            0,
            primaryNavigationDirection(
                BrowserDestination.MY,
                BrowserDestination.MY,
                tabletLayoutEnabled = false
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

    @Test
    fun `search direction follows phone navigation order`() {
        assertEquals(
            1,
            primaryNavigationDirection(
                initial = BrowserDestination.HOME,
                target = BrowserDestination.HOME,
                tabletLayoutEnabled = false,
                initialSearchOpen = false,
                targetSearchOpen = true
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                initial = BrowserDestination.LIBRARY,
                target = BrowserDestination.LIBRARY,
                tabletLayoutEnabled = false,
                initialSearchOpen = false,
                targetSearchOpen = true
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                initial = BrowserDestination.MY,
                target = BrowserDestination.MY,
                tabletLayoutEnabled = false,
                initialSearchOpen = false,
                targetSearchOpen = true
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                initial = BrowserDestination.HOME,
                target = BrowserDestination.HOME,
                tabletLayoutEnabled = false,
                initialSearchOpen = true,
                targetSearchOpen = false
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                initial = BrowserDestination.LIBRARY,
                target = BrowserDestination.LIBRARY,
                tabletLayoutEnabled = false,
                initialSearchOpen = true,
                targetSearchOpen = false
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                initial = BrowserDestination.MY,
                target = BrowserDestination.MY,
                tabletLayoutEnabled = false,
                initialSearchOpen = true,
                targetSearchOpen = false
            )
        )
    }

    @Test
    fun `search direction follows tablet navigation order`() {
        assertEquals(
            -1,
            primaryNavigationDirection(
                initial = BrowserDestination.HOME,
                target = BrowserDestination.HOME,
                tabletLayoutEnabled = true,
                initialSearchOpen = false,
                targetSearchOpen = true
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                initial = BrowserDestination.LIBRARY,
                target = BrowserDestination.LIBRARY,
                tabletLayoutEnabled = true,
                initialSearchOpen = false,
                targetSearchOpen = true
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                initial = BrowserDestination.MY,
                target = BrowserDestination.MY,
                tabletLayoutEnabled = true,
                initialSearchOpen = false,
                targetSearchOpen = true
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                initial = BrowserDestination.HOME,
                target = BrowserDestination.HOME,
                tabletLayoutEnabled = true,
                initialSearchOpen = true,
                targetSearchOpen = false
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                initial = BrowserDestination.LIBRARY,
                target = BrowserDestination.LIBRARY,
                tabletLayoutEnabled = true,
                initialSearchOpen = true,
                targetSearchOpen = false
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                initial = BrowserDestination.MY,
                target = BrowserDestination.MY,
                tabletLayoutEnabled = true,
                initialSearchOpen = true,
                targetSearchOpen = false
            )
        )
    }

    @Test
    fun `settings category and sub-destination add transition depth`() {
        assertEquals(0, optionsNavigationDepth(category = null, subDestination = null))
        assertEquals(1, optionsNavigationDepth(OptionsCategory.GENERAL, subDestination = null))
        assertEquals(
            2,
            optionsNavigationDepth(OptionsCategory.PLAYBACK, subDestination = "android_auto")
        )
    }

    @Test
    fun `primary and subpage transitions use separate motion tokens`() {
        assertEquals(200, PageTransitionTokens.PrimaryNavigation.DurationMillis)
        assertEquals(260, PageTransitionTokens.Subpage.DurationMillis)
        assertEquals(0.94f, PageTransitionTokens.Subpage.ExitScale, 0f)
        assertEquals(0.32f, PageTransitionTokens.Subpage.SiblingExitScrimAlpha, 0f)
    }
}
