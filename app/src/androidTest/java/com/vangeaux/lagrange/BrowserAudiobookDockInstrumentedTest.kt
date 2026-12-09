package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BrowserAudiobookDockInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun inlineSeekAndTransportStayUsableAtNarrowWidthAndLargeText() {
        val duration = mutableStateOf<Long?>(null)
        val playing = mutableStateOf(false)
        val width = mutableStateOf(360.dp)
        val scale = mutableStateOf(1f)
        val actions = mutableListOf<String>()
        val seeks = mutableListOf<Float>()
        val skips = mutableListOf<Long>()
        var releases = 0
        compose.setContent {
            BookOrbitTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                    Box(Modifier.width(width.value)) {
                        BrowserAudiobookDock(
                            title = "A long audiobook title that needs to fit",
                            speed = 1.25,
                            hasChapters = true,
                            onDetails = { actions += "details" },
                            onExpand = { actions += "expand" },
                            onClose = { actions += "close" },
                            onChapter = { actions += "chapter" },
                            onSpeed = { actions += "speed" },
                            durationMs = duration.value,
                            positionMs = 7_200_000f,
                            elapsed = "2:00:00",
                            remaining = "−10:00:00",
                            isPlaying = playing.value,
                            onSeek = { seeks += it },
                            onSeekFinished = { releases++ },
                            onTogglePlayback = { playing.value = !playing.value },
                            onSkip = { skips += it }
                        ) { modifier -> Box(modifier) }
                    }
                }
            }
        }
        val slider = compose.onNodeWithTag("browser-audiobook-seek")
        val cover = compose.onNodeWithTag("browser-audiobook-cover")
        val panel = compose.onNodeWithTag("browser-audiobook-panel")
        fun assertCoverAndControls() {
            val artwork = cover.assertIsDisplayed().getUnclippedBoundsInRoot()
            val controls = panel.getUnclippedBoundsInRoot()
            val side = artwork.right - artwork.left
            assertEquals(side.value, (artwork.bottom - artwork.top).value, 1f)
            assertTrue(side >= 72.dp && artwork.right < controls.left)
            val seekBounds = slider.getUnclippedBoundsInRoot()
            assertTrue("Seek $seekBounds must stay inside $controls", seekBounds.left + 1.dp >= controls.left &&
                seekBounds.right <= controls.right + 1.dp)
        }
        assertCoverAndControls()
        val chapter = compose.onNodeWithContentDescription("Select audiobook chapter")
        val back = compose.onNodeWithContentDescription("Skip back 10 seconds")
        assertEquals(chapter.getUnclippedBoundsInRoot().top.value, back.getUnclippedBoundsInRoot().top.value, 1f)
        compose.runOnIdle { width.value = 280.dp; scale.value = 1.5f }
        assertCoverAndControls()
        assertTrue(chapter.getUnclippedBoundsInRoot().top > back.getUnclippedBoundsInRoot().top)
        chapter.performClick()
        compose.onNodeWithText("1.25x").assertIsDisplayed().performClick()
        compose.onNodeWithText("A long audiobook title that needs to fit").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Expand", substring = true).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Close", substring = true).assertIsDisplayed().performClick()
        slider.assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("2:00:00").assertIsDisplayed()
        compose.onNodeWithText("−10:00:00").assertIsDisplayed()
        compose.runOnIdle { duration.value = 43_200_000L }
        slider.assertIsEnabled().performTouchInput { swipe(centerLeft + center / 4f, centerRight - center / 4f) }
        compose.onNodeWithContentDescription("Skip back 10 seconds").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Skip forward 30 seconds").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Play", substring = true).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Pause", substring = true).assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(seeks.isNotEmpty() && seeks.all { it in 0f..43_200_000f })
            assertEquals(1, releases)
            assertEquals(listOf("chapter", "speed", "details", "expand", "close"), actions)
            assertEquals(listOf(-10_000L, 30_000L), skips)
        }
    }
}
