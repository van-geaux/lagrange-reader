package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AudiobookPlayerPlaybackOptionsInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun headerCentersStatusAndPlacesLockBeforeClose() {
        var playerLocked by mutableStateOf(false)

        compose.setContent {
            BookOrbitTheme {
                Box(Modifier.width(360.dp)) {
                    FullPlayerHeader(
                        status = "LOCAL FILE",
                        playerLocked = playerLocked,
                        onCollapse = {},
                        onTogglePlayerLock = { playerLocked = !playerLocked },
                        onClosePlayer = {}
                    )
                }
            }
        }

        compose.onNodeWithTag("audiobook-player-header").assertIsDisplayed()
        val statusBounds = compose.onNodeWithText("LOCAL FILE").getUnclippedBoundsInRoot()
        assertEquals(180f, statusBounds.left.value + (statusBounds.right.value - statusBounds.left.value) / 2f, 1f)
        val lockBounds = compose.onNodeWithTag("audiobook-player-lock-button").getUnclippedBoundsInRoot()
        val closeBounds = compose.onNodeWithTag("audiobook-player-close-button").getUnclippedBoundsInRoot()
        assertTrue(lockBounds.left < closeBounds.left)
        compose.onNodeWithTag("audiobook-player-close-button").assertIsEnabled()

        compose.onNodeWithTag("audiobook-player-lock-button").performClick()
        compose.onNodeWithTag("audiobook-player-close-button").assertIsNotEnabled()
        compose.onNodeWithTag("audiobook-player-minimize-button").assertIsNotEnabled()
        compose.runOnIdle { assertTrue(playerLocked) }
    }

    @Test
    fun lockingDisablesBookAndChapterSeekBarsAndUnlockingRestoresThem() {
        var playerLocked by mutableStateOf(false)
        var bookPosition by mutableStateOf(1_000f)
        var chapterPosition by mutableStateOf(500f)
        val bookTag = "audiobook-player-book-seek-test"
        val chapterTag = "audiobook-player-chapter-seek-test"

        compose.setContent {
            BookOrbitTheme {
                androidx.compose.foundation.layout.Column {
                    AudioSeekBar(
                        positionMs = bookPosition,
                        durationMs = 10_000L,
                        onSeeking = { bookPosition = it },
                        onSeekFinished = {},
                        leading = "0:01",
                        trailing = "−0:09",
                        label = "Book progress · 10%",
                        layoutScale = 1f,
                        description = "Seek audiobook",
                        enabled = fullPlayerSeekEnabled(playerLocked, seekAvailable = true),
                        testTag = bookTag
                    )
                    AudioSeekBar(
                        positionMs = chapterPosition,
                        durationMs = 5_000L,
                        onSeeking = { chapterPosition = it },
                        onSeekFinished = {},
                        leading = "0:00",
                        trailing = "−0:04",
                        label = "Chapter progress · 10%",
                        layoutScale = 1f,
                        description = "Seek chapter",
                        enabled = fullPlayerSeekEnabled(playerLocked, seekAvailable = true),
                        testTag = chapterTag
                    )
                    androidx.compose.material3.TextButton(onClick = { playerLocked = !playerLocked }) {
                        androidx.compose.material3.Text("Toggle lock")
                    }
                }
            }
        }

        compose.onNodeWithTag(bookTag).assertIsEnabled()
        compose.onNodeWithTag(chapterTag).assertIsEnabled()
        compose.onNodeWithText("Toggle lock").performClick()
        compose.onNodeWithTag(bookTag).assertIsNotEnabled()
        compose.onNodeWithTag(chapterTag).assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1_000f, bookPosition)
            assertEquals(500f, chapterPosition)
            assertEquals(
                1_000f,
                compose.onNodeWithTag(bookTag).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            )
            assertEquals(
                500f,
                compose.onNodeWithTag(chapterTag).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            )
        }
        compose.onNodeWithText("Toggle lock").performClick()
        compose.onNodeWithTag(bookTag).assertIsEnabled()
        compose.onNodeWithTag(chapterTag).assertIsEnabled()
    }

    @Test
    fun lockKeepsTransportButtonsVisibleButDisablesAllPlayerActions() {
        var playerLocked by mutableStateOf(false)
        val tags = listOf(
            "lock-test-previous-chapter",
            "lock-test-rewind",
            "lock-test-forward",
            "lock-test-next-chapter",
            "lock-test-chapter",
            "lock-test-history",
            "lock-test-settings",
            "lock-test-sleep",
            "lock-test-cover",
            "lock-test-title",
            "lock-test-series"
        )

        compose.setContent {
            BookOrbitTheme {
                androidx.compose.foundation.layout.Column {
                    listOf(
                        "lock-test-previous-chapter",
                        "lock-test-rewind",
                        "lock-test-forward",
                        "lock-test-next-chapter"
                    ).forEach { tag ->
                        FullPlayerIconButton(
                            icon = fullPlayerLockIcon(playerLocked),
                            description = tag,
                            enabled = fullPlayerActionEnabled(playerLocked),
                            testTag = tag,
                            onClick = {}
                        )
                    }
                    listOf("chapter", "history", "settings", "sleep").forEach { name ->
                        androidx.compose.material3.IconButton(
                            enabled = fullPlayerActionEnabled(playerLocked),
                            modifier = Modifier.testTag("lock-test-$name"),
                            onClick = {}
                        ) {
                            androidx.compose.material3.Text(name)
                        }
                    }
                    listOf("cover", "title", "series").forEach { name ->
                        Box(
                            modifier = Modifier
                                .testTag("lock-test-$name")
                                .clickable(enabled = fullPlayerActionEnabled(playerLocked)) {}
                        )
                    }
                    androidx.compose.material3.TextButton(
                        onClick = {},
                        modifier = Modifier.testTag("lock-test-speed")
                    ) {
                        androidx.compose.material3.Text("Speed")
                    }
                    androidx.compose.material3.TextButton(
                        onClick = { playerLocked = !playerLocked },
                        modifier = Modifier.testTag("lock-test-toggle")
                    ) {
                        androidx.compose.material3.Text("Toggle lock")
                    }
                }
            }
        }

        tags.forEach { compose.onNodeWithTag(it).assertIsDisplayed().assertIsEnabled() }
        compose.onNodeWithTag("lock-test-speed").assertIsEnabled()
        compose.onNodeWithTag("lock-test-toggle").performClick()
        tags.forEach { compose.onNodeWithTag(it).assertIsDisplayed().assertIsNotEnabled() }
        compose.onNodeWithTag("lock-test-speed").assertIsEnabled()
        compose.onNodeWithTag("lock-test-toggle").performClick()
        tags.forEach { compose.onNodeWithTag(it).assertIsEnabled() }
        compose.onNodeWithTag("lock-test-speed").assertIsEnabled()
    }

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
