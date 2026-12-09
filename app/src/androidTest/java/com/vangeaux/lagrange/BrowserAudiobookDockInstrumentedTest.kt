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
                            onTogglePlayback = { playing.value = !playing.value }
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
        val speed = compose.onNodeWithContentDescription("Select playback speed")
        val play = compose.onNodeWithContentDescription("Play audiobook")
        val elapsed = compose.onNodeWithText("2:00:00")
        val expand = compose.onNodeWithContentDescription("Expand audiobook player")
        val close = compose.onNodeWithContentDescription("Close audiobook player")
        val remaining = compose.onNodeWithText("−10:00:00")
        for (narrow in listOf(false, true)) {
            if (narrow) compose.runOnIdle { width.value = 280.dp; scale.value = 1.5f }
            assertCoverAndControls()
            compose.onNodeWithContentDescription("Skip back 10 seconds").assertDoesNotExist()
            compose.onNodeWithContentDescription("Skip forward 30 seconds").assertDoesNotExist()
            val panelBounds = panel.getUnclippedBoundsInRoot()
            val seek = slider.getUnclippedBoundsInRoot()
            val leftTime = elapsed.assertIsDisplayed().getUnclippedBoundsInRoot()
            val rightTime = remaining.assertIsDisplayed().getUnclippedBoundsInRoot()
            assertEquals(leftTime.top.value, rightTime.top.value, 1f)
            if (narrow) {
                assertTrue(leftTime.top >= seek.bottom - 1.dp)
                assertEquals(panelBounds.left.value, leftTime.left.value, 1f)
                assertEquals(panelBounds.right.value, rightTime.right.value, 1f)
            } else {
                assertTrue(leftTime.right <= seek.left + 1.dp)
                assertTrue(seek.right <= rightTime.left + 1.dp)
                assertTrue(leftTime.top >= seek.top && leftTime.bottom <= seek.bottom)
                val dock = compose.onNodeWithTag("browser-audiobook-dock").getUnclippedBoundsInRoot()
                assertTrue("Condensed dock exceeds 125 dp: $dock", dock.bottom - dock.top <= 125.dp)
            }
            assertTrue(seek.right - seek.left >= 72.dp)
            val thumb = compose.onNodeWithTag("browser-audiobook-seek-thumb", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val track = compose.onNodeWithTag("browser-audiobook-seek-track", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val face = compose.onNodeWithTag("browser-audiobook-play-face", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertEquals(12f, (thumb.right - thumb.left).value, 1f)
            assertEquals(12f, (thumb.bottom - thumb.top).value, 1f)
            assertEquals(3f, (track.bottom - track.top).value, 1f)
            assertEquals(36f, (face.right - face.left).value, 1f)
            assertTrue(seek.bottom - seek.top >= 47.dp)
            val playTarget = play.getUnclippedBoundsInRoot()
            assertTrue(playTarget.right - playTarget.left >= 47.dp && playTarget.bottom - playTarget.top >= 47.dp)
            val midpoint = (panelBounds.left + panelBounds.right) / 2
            val inset = if (narrow) maxOf((panelBounds.right - panelBounds.left) / 4, 48.dp)
                else (panelBounds.right - panelBounds.left) / 5
            val row = listOf(chapter, play, speed).map { it.assertIsDisplayed().getUnclippedBoundsInRoot() }
            row.forEachIndexed { index, button ->
                assertEquals((midpoint + inset * (index - 1)).value, ((button.left + button.right) / 2).value, 1f)
                assertEquals(row[1].top.value, button.top.value, 1f)
            }
            val expandBounds = expand.assertIsDisplayed().getUnclippedBoundsInRoot()
            val closeBounds = close.assertIsDisplayed().getUnclippedBoundsInRoot()
            if (narrow) {
                assertTrue(expandBounds.bottom <= seek.top + 1.dp)
            } else {
                assertEquals(playTarget.top.value, expandBounds.top.value, 1f)
                assertEquals(playTarget.top.value, closeBounds.top.value, 1f)
                assertTrue(expandBounds.right <= row.first().left + 1.dp)
                assertTrue(closeBounds.left >= row.last().right - 1.dp)
            }
        }
        chapter.performClick()
        compose.onNodeWithText("1.25x").assertIsDisplayed().performClick()
        compose.onNodeWithText("A long audiobook title that needs to fit").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Expand", substring = true).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Close", substring = true).assertIsDisplayed().performClick()
        slider.assertIsDisplayed().assertIsNotEnabled()
        compose.runOnIdle { duration.value = 43_200_000L }
        slider.assertIsEnabled().performTouchInput { swipe(centerLeft + center / 4f, centerRight - center / 4f) }
        play.performClick()
        compose.onNodeWithContentDescription("Pause", substring = true).assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(seeks.isNotEmpty() && seeks.all { it in 0f..43_200_000f })
            assertEquals(1, releases)
            assertEquals(listOf("chapter", "speed", "details", "expand", "close"), actions)
        }
    }
}
