package com.vangeaux.lagrange

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinuousComicTransitionLayoutTest {
    @Test
    fun automaticVerticalPaddingGrowsWithViewportButKeepsFiftyDpFloor() {
        assertEquals(250.dp, continuousComicAutomaticTransitionPadding(1000.dp))
        assertEquals(150.dp, continuousComicAutomaticTransitionPadding(600.dp))
        assertEquals(50.dp, continuousComicAutomaticTransitionPadding(160.dp))
    }
}
