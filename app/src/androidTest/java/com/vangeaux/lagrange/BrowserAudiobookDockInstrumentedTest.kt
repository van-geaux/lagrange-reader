package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BrowserAudiobookDockInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun pillDockKeepsOnlyChapterSeekSpeedPlayCloseAndOpensFullPlayerElsewhere() {
        var opened = 0
        var closed = 0
        var chapters = 0
        var speeds = 0
        var playing by mutableStateOf(false)
        val seeks = mutableListOf<Float>()
        var releases = 0
        compose.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    BrowserAudiobookDock(
                        title = "A long audiobook title that needs to fit",
                        subtitle = "Day 105: Morning",
                        durationMs = 43_200_000L,
                        positionMs = 7_200_000f,
                        isPlaying = playing,
                        speed = 1.25,
                        hasChapters = true,
                        onDetails = { opened++ },
                        onClose = { closed++ },
                        onChapter = { chapters++ },
                        onSpeed = { speeds++ },
                        onSeek = { seeks += it },
                        onSeekFinished = { releases++ },
                        onTogglePlayback = { playing = !playing }
                    ) { modifier -> Box(modifier) }
                }
            }
        }
        compose.onNodeWithTag("browser-audiobook-dock").assertIsDisplayed()
        compose.onNodeWithTag("browser-audiobook-cover", useUnmergedTree = true).assertIsDisplayed().performClick()
        compose.onNodeWithText("A long audiobook title that needs to fit").performClick()
        compose.onNodeWithContentDescription("Select audiobook chapter").performClick()
        compose.onNodeWithContentDescription("Select playback speed").performClick()
        compose.onNodeWithTag("browser-audiobook-play").performClick()
        compose.onNodeWithContentDescription("Close audiobook player").performClick()
        val seek = compose.onNodeWithTag("browser-audiobook-seek")
        seek.assertIsEnabled().performTouchInput { swipe(centerLeft, centerRight) }
        compose.onNodeWithContentDescription("Expand audiobook player").assertDoesNotExist()
        compose.onNodeWithContentDescription("Skip back 10 seconds").assertDoesNotExist()
        compose.onNodeWithContentDescription("Skip forward 30 seconds").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(2, opened)
            assertEquals(1, closed)
            assertEquals(1, chapters)
            assertEquals(1, speeds)
        }
        val cover = compose.onNodeWithTag("browser-audiobook-cover", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val seekBounds = seek.getUnclippedBoundsInRoot()
        assertTrue(cover.right < seekBounds.left || cover.bottom <= seekBounds.top)
    }
}
