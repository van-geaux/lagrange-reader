package com.vangeaux.lagrange

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EpubColorSwatchPaletteInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun swatchesWrapIntoRowsAndKeepAccessibleColorTargets() {
        composeRule.setContent {
            MaterialTheme {
                EpubColorSwatchPalette(
                    colors = epubPaletteColors(),
                    selectedId = "yellow",
                    onSelected = {},
                    modifier = Modifier.width(180.dp)
                )
            }
        }

        val black = composeRule.onNodeWithTag("epub-color-swatch-black")
        val red = composeRule.onNodeWithTag("epub-color-swatch-red")
        val orange = composeRule.onNodeWithTag("epub-color-swatch-orange")
        black.assertIsDisplayed()
        red.assertIsDisplayed()
        orange.assertIsDisplayed()

        val blackBounds = black.fetchSemanticsNode().boundsInRoot
        val redBounds = red.fetchSemanticsNode().boundsInRoot
        val orangeBounds = orange.fetchSemanticsNode().boundsInRoot
        assertEquals(blackBounds.top, redBounds.top, 0.5f)
        assertTrue(orangeBounds.top > redBounds.top)
        assertTrue(with(composeRule.density) { blackBounds.width.toDp() >= 40.dp })
        assertTrue(with(composeRule.density) { blackBounds.height.toDp() >= 40.dp })
    }
}
