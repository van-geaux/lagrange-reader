package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun `primary and subpage transitions use separate motion tokens`() {
        assertEquals(200, PageTransitionTokens.PrimaryNavigation.DurationMillis)
        assertEquals(0.25f, PageTransitionTokens.Subpage.UnderPageTravel, 0f)
    }

    @Test
    fun `series previous transition is opposite to next transition`() {
        assertEquals(1, seriesBookTransitionDirection(isPrevious = false))
        assertEquals(-1, seriesBookTransitionDirection(isPrevious = true))
    }

    @Test
    fun `subpage slide duration uses window width tiers`() {
        assertEquals(280, resolveSubpageSlideDurationMillis(360))
        assertEquals(280, resolveSubpageSlideDurationMillis(839))
        assertEquals(350, resolveSubpageSlideDurationMillis(840))
        assertEquals(350, resolveSubpageSlideDurationMillis(1200))
    }

    @Test
    fun `colour e ink disables navigation motion regardless of reduce motion`() {
        assertFalse(navigationMotionDisabled(reduceMotion = false, colorEinkTheme = false))
        assertTrue(navigationMotionDisabled(reduceMotion = true, colorEinkTheme = false))
        assertTrue(navigationMotionDisabled(reduceMotion = false, colorEinkTheme = true))
        assertTrue(navigationMotionDisabled(reduceMotion = true, colorEinkTheme = true))
    }
}
