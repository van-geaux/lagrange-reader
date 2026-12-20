package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AudiobookPlayerPlaybackOptionsInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun playbackOptionsOverlayMirrorsSettingsAndLeavesPlayerOpen() {
        var preferences by mutableStateOf(AppPreferences())
        var showOptions by mutableStateOf(true)

        compose.setContent {
            BookOrbitTheme {
                Box(Modifier.fillMaxSize().testTag("player-under-options")) {
                    if (showOptions) {
                        FullPlayerPlaybackOptionsDialog(
                            preferences = preferences,
                            onPreferencesChange = { preferences = it },
                            onDismiss = { showOptions = false }
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag("audiobook-player-playback-options-dialog").assertIsDisplayed()
        listOf(
            "audiobook-options-scale-progress-speed",
            "audiobook-options-aa-timeline-by-chapter",
            "audiobook-options-open-full-player-on-start",
            "audiobook-options-confirm-seek",
            "audiobook-options-pause-interruptions",
            "audiobook-options-aa-vehicle-skip-chapters"
        ).forEach { compose.onAllNodesWithTag(it).assertCountEquals(1) }

        compose.onNodeWithTag("audiobook-options-scale-progress-speed").performClick()
        compose.runOnIdle { assertTrue(preferences.scaleProgressByPlaybackSpeed) }
        compose.onNodeWithTag("audiobook-options-aa-timeline-by-chapter").performClick()
        compose.runOnIdle { assertTrue(preferences.androidAutoTimelineByChapter) }
        compose.onNodeWithText("Close").performClick()

        compose.onAllNodesWithTag("audiobook-player-playback-options-dialog").assertCountEquals(0)
        compose.onAllNodesWithTag("player-under-options").assertCountEquals(1)
        compose.runOnIdle { assertFalse(showOptions) }
    }
}
