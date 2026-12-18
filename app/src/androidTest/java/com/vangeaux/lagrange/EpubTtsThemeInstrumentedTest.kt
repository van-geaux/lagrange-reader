package com.vangeaux.lagrange

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EpubTtsThemeInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ttsPanelSurfaceTracksTheSelectedReaderTheme() {
        val selectedTheme = mutableStateOf(EpubReaderTheme.Light)
        composeRule.setContent {
            EpubReaderOverlayTheme(selectedTheme.value) {
                EpubTtsControls(
                    settings = EpubTtsSettings(),
                    isPlaying = false,
                    canGoPrevious = true,
                    canGoNext = true,
                    onPlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onSettingsChange = {},
                    onClose = {}
                )
            }
        }

        listOf(EpubReaderTheme.Light, EpubReaderTheme.Dark, EpubReaderTheme.OledBlack).forEach { theme ->
            composeRule.runOnIdle { selectedTheme.value = theme }
            composeRule.waitForIdle()

            val pixels = composeRule.onNodeWithTag("epub-tts-controls-panel")
                .captureToImage()
                .toPixelMap()
            val actual = pixels[pixels.width - 6, pixels.height / 2]
            val expected = Color(theme.readerOptionsPalette().container)

            assertEquals("${theme.name} TTS panel surface", expected, actual)
        }
    }

    @Test
    fun ttsSettingsDialogSurfaceTracksTheSelectedReaderTheme() {
        val selectedTheme = mutableStateOf(EpubReaderTheme.Light)
        composeRule.setContent {
            EpubReaderOverlayTheme(selectedTheme.value) {
                EpubTtsControls(
                    settings = EpubTtsSettings(),
                    isPlaying = false,
                    canGoPrevious = true,
                    canGoNext = true,
                    onPlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onSettingsChange = {},
                    onClose = {}
                )
            }
        }
        composeRule.onNodeWithTag("epub-tts-settings").performClick()

        listOf(EpubReaderTheme.Light, EpubReaderTheme.Dark, EpubReaderTheme.OledBlack).forEach { theme ->
            composeRule.runOnIdle { selectedTheme.value = theme }
            composeRule.waitForIdle()

            val pixels = composeRule.onNodeWithTag("epub-tts-settings-dialog")
                .captureToImage()
                .toPixelMap()
            val actual = pixels[pixels.width - 6, pixels.height / 2]
            val expected = Color(theme.readerOptionsPalette().container)

            assertEquals("${theme.name} TTS settings surface", expected, actual)
        }
    }

    @Test
    fun ttsVoiceDialogSurfaceTracksTheSelectedReaderTheme() {
        val selectedTheme = mutableStateOf(EpubReaderTheme.Light)
        composeRule.setContent {
            EpubReaderOverlayTheme(selectedTheme.value) {
                EpubTtsControls(
                    settings = EpubTtsSettings(),
                    isPlaying = false,
                    canGoPrevious = true,
                    canGoNext = true,
                    voiceLanguageTag = "en-US",
                    voices = listOf(
                        EpubTtsVoice(
                            id = "en-us-test",
                            languageTag = "en-US",
                            quality = "high",
                            requiresNetwork = false
                        )
                    ),
                    onPlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onSettingsChange = {},
                    onClose = {}
                )
            }
        }
        composeRule.onNodeWithTag("epub-tts-settings").performClick()
        composeRule.onNodeWithTag("epub-tts-voice-selector").performClick()

        listOf(EpubReaderTheme.Light, EpubReaderTheme.Dark, EpubReaderTheme.OledBlack).forEach { theme ->
            composeRule.runOnIdle { selectedTheme.value = theme }
            composeRule.waitForIdle()

            val pixels = composeRule.onNodeWithTag("epub-tts-voice-dialog")
                .captureToImage()
                .toPixelMap()
            val actual = pixels[pixels.width - 6, pixels.height / 2]
            val expected = Color(theme.readerOptionsPalette().container)

            assertEquals("${theme.name} TTS voice surface", expected, actual)
        }
    }
}
