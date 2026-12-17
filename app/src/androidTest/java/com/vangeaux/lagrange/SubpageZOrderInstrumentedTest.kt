package com.vangeaux.lagrange

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vangeaux.lagrange.navigation.HomeDestination
import com.vangeaux.lagrange.navigation.NavEntry
import com.vangeaux.lagrange.navigation.NavEntryId
import com.vangeaux.lagrange.navigation.PrimaryRoot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubpageZOrderInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun returnTransitionRendersExitingPageAboveEnteringParent() {
        val initial = BrowserTransitionTarget(
            primary = PrimaryRoot.HOME,
            entry = NavEntry(NavEntryId(1L), HomeDestination),
            motion = BrowserTransitionMotion.NONE,
            sequence = 0
        )
        val returning = BrowserTransitionTarget(
            primary = PrimaryRoot.HOME,
            entry = NavEntry(NavEntryId(2L), HomeDestination),
            motion = BrowserTransitionMotion.BACK,
            sequence = 1
        )
        var target by mutableStateOf(initial)
        var outgoing by mutableStateOf<BrowserTransitionTarget?>(null)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            BrowserTransitionHost(
                target = target,
                outgoing = outgoing,
                navigationMotionDisabled = false,
                subpageSlideDurationMillis = 1000,
                tabletLayoutEnabled = false,
                onFinished = { sequence ->
                    if (target.sequence == sequence) outgoing = null
                }
            ) { entry ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (entry.id.value == 1L) Color.Red else Color.Blue)
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.runOnIdle {
            outgoing = initial
            target = returning
        }
        composeRule.mainClock.advanceTimeBy(100)
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        assertEquals(
            android.graphics.Color.RED,
            bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        )
    }
}
