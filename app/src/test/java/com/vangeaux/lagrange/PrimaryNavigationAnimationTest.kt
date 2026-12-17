package com.vangeaux.lagrange

import com.vangeaux.lagrange.navigation.CollectionDetailDestination
import com.vangeaux.lagrange.navigation.NavigationState
import com.vangeaux.lagrange.navigation.PrimaryRoot
import com.vangeaux.lagrange.navigation.primaryNavigationDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrimaryNavigationAnimationTest {
    @Test
    fun `slide direction follows phone primary navigation order`() {
        assertEquals(
            1,
            primaryNavigationDirection(
                PrimaryRoot.HOME,
                PrimaryRoot.LIBRARIES,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                PrimaryRoot.LIBRARIES,
                PrimaryRoot.SEARCH,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                PrimaryRoot.HOME,
                PrimaryRoot.ME,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                PrimaryRoot.ME,
                PrimaryRoot.SEARCH,
                tabletLayoutEnabled = false
            )
        )
        assertEquals(
            -1,
            primaryNavigationDirection(
                PrimaryRoot.SEARCH,
                PrimaryRoot.HOME,
                tabletLayoutEnabled = false
            )
        )
    }

    @Test
    fun `slide direction follows tablet primary navigation order`() {
        assertEquals(
            -1,
            primaryNavigationDirection(
                PrimaryRoot.HOME,
                PrimaryRoot.SEARCH,
                tabletLayoutEnabled = true
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                PrimaryRoot.SEARCH,
                PrimaryRoot.HOME,
                tabletLayoutEnabled = true
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                PrimaryRoot.HOME,
                PrimaryRoot.LIBRARIES,
                tabletLayoutEnabled = true
            )
        )
        assertEquals(
            1,
            primaryNavigationDirection(
                PrimaryRoot.LIBRARIES,
                PrimaryRoot.ME,
                tabletLayoutEnabled = true
            )
        )
    }

    @Test
    fun `child navigation does not change the active primary`() {
        val state = NavigationState.initial(PrimaryRoot.HOME)
            .navigate(CollectionDetailDestination(BookCollectionKind.COLLECTION, "favorites"))

        assertEquals(PrimaryRoot.HOME, state.activePrimary)
        assertEquals(2, state.currentStack.size)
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
    fun `return transition keeps the exiting page above and faster than the parent`() {
        val halfway = 0.5f

        assertEquals(1f, browserOutgoingZIndex(BrowserTransitionMotion.BACK))
        assertEquals(0f, browserOutgoingZIndex(BrowserTransitionMotion.FORWARD))
        assertEquals(
            halfway,
            browserOutgoingTranslationFraction(
                BrowserTransitionMotion.BACK,
                primaryDirection = 0,
                progress = halfway
            ),
            0.0001f
        )
        assertEquals(
            -PageTransitionTokens.Subpage.UnderPageTravel * halfway,
            browserIncomingTranslationFraction(
                BrowserTransitionMotion.BACK,
                primaryDirection = 0,
                progress = halfway
            ),
            0.0001f
        )
    }

    @Test
    fun `primary and forward fractions preserve their original directions`() {
        assertEquals(
            0.5f,
            browserIncomingTranslationFraction(
                BrowserTransitionMotion.PRIMARY,
                primaryDirection = 1,
                progress = 0.5f
            ),
            0.0001f
        )
        assertEquals(
            -0.5f,
            browserOutgoingTranslationFraction(
                BrowserTransitionMotion.PRIMARY,
                primaryDirection = 1,
                progress = 0.5f
            ),
            0.0001f
        )
        assertEquals(
            -0.125f,
            browserOutgoingTranslationFraction(
                BrowserTransitionMotion.FORWARD,
                primaryDirection = 0,
                progress = 0.5f
            ),
            0.0001f
        )
    }

    @Test
    fun `colour e ink disables navigation motion regardless of reduce motion`() {
        assertFalse(navigationMotionDisabled(reduceMotion = false, colorEinkTheme = false))
        assertTrue(navigationMotionDisabled(reduceMotion = true, colorEinkTheme = false))
        assertTrue(navigationMotionDisabled(reduceMotion = false, colorEinkTheme = true))
        assertTrue(navigationMotionDisabled(reduceMotion = true, colorEinkTheme = true))
    }
}
