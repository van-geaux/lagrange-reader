package com.vangeaux.lagrange

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EpubQuoteCoverPreviewInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun portraitCoverShowsVerticalPositionBesideSquareAndBlurBelow() {
        val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
        composeRule.setContent {
            MaterialTheme {
                EpubQuoteCoverPreview(
                    bitmap = bitmap,
                    previewRevision = 0,
                    coverMode = true,
                    portraitCover = true,
                    verticalPosition = 0.5f,
                    blurRadius = 0,
                    onVerticalPositionChange = {},
                    onVerticalPositionChangeFinished = {},
                    onBlurRadiusChange = {},
                    onBlurRadiusChangeFinished = {},
                    modifier = Modifier.size(width = 320.dp, height = 500.dp)
                )
            }
        }

        val image = composeRule.onNodeWithTag("epub-quote-preview-image")
        val position = composeRule.onNodeWithTag("epub-quote-cover-position-slider")
        val blur = composeRule.onNodeWithTag("epub-quote-cover-blur-slider")
        image.assertIsDisplayed()
        position.assertIsDisplayed()
        blur.assertIsDisplayed()
        val imageBounds = image.fetchSemanticsNode().boundsInRoot
        val positionBounds = position.fetchSemanticsNode().boundsInRoot
        val blurBounds = blur.fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(imageBounds.width - imageBounds.height) < 1f)
        assertTrue(positionBounds.left >= imageBounds.right - 1f)
        assertTrue(
            "position slider should be centered beside preview: position=$positionBounds, image=$imageBounds",
            kotlin.math.abs(
                (positionBounds.top + positionBounds.bottom) / 2f -
                    (imageBounds.top + imageBounds.bottom) / 2f
            ) < 1f
        )
        assertTrue(positionBounds.top >= 0f)
        assertTrue(positionBounds.height >= imageBounds.height)
        assertTrue(positionBounds.width < imageBounds.width)
        assertTrue(blurBounds.top > imageBounds.bottom)
    }

    @Test
    fun draggingPositionSliderRequestsPreviewUpdateBeforeRelease() {
        val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
        val position = mutableFloatStateOf(0.5f)
        val previewRevision = mutableIntStateOf(0)
        var revisionAtRelease = -1
        composeRule.setContent {
            MaterialTheme {
                EpubQuoteCoverPreview(
                    bitmap = bitmap,
                    previewRevision = previewRevision.intValue,
                    coverMode = true,
                    portraitCover = true,
                    verticalPosition = position.floatValue,
                    blurRadius = 0,
                    onVerticalPositionChange = { value ->
                        updateEpubQuoteCoverPosition(
                            value,
                            setPosition = { position.floatValue = it },
                            schedulePreviewUpdate = { previewRevision.intValue++ }
                        )
                    },
                    onVerticalPositionChangeFinished = { revisionAtRelease = previewRevision.intValue },
                    onBlurRadiusChange = {},
                    onBlurRadiusChangeFinished = {},
                    modifier = Modifier.size(width = 320.dp, height = 500.dp)
                )
            }
        }

        val slider = composeRule.onNodeWithTag("epub-quote-cover-position-slider")
        val sliderHeight = slider.fetchSemanticsNode().boundsInRoot.height
        slider.performTouchInput {
            val start = center
            down(start)
            moveTo(start + androidx.compose.ui.geometry.Offset(0f, -sliderHeight / 3f))
            advanceEventTime(100)
        }

        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertTrue("drag should change cover position", position.floatValue != 0.5f)
            assertTrue("cover preview should update while the thumb is down", previewRevision.intValue > 0)
            assertTrue("release callback must not run during the drag", revisionAtRelease == -1)
        }
        slider.performTouchInput { up() }
        composeRule.runOnIdle {
            assertTrue("release should observe the latest preview", revisionAtRelease > 0)
        }
    }

    @Test
    fun solidBackgroundHidesCoverAdjustmentSliders() {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        composeRule.setContent {
            MaterialTheme {
                EpubQuoteCoverPreview(
                    bitmap = bitmap,
                    previewRevision = 0,
                    coverMode = false,
                    portraitCover = true,
                    verticalPosition = 0.5f,
                    blurRadius = 0,
                    onVerticalPositionChange = {},
                    onVerticalPositionChangeFinished = {},
                    onBlurRadiusChange = {},
                    onBlurRadiusChangeFinished = {},
                    modifier = Modifier.size(width = 320.dp, height = 500.dp)
                )
            }
        }

        composeRule.onNodeWithTag("epub-quote-preview-image").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-quote-cover-position-slider").assertDoesNotExist()
        composeRule.onNodeWithTag("epub-quote-cover-blur-slider").assertDoesNotExist()
    }

    @Test
    fun landscapeCoverShowsBlurButNoVerticalPositionSlider() {
        val bitmap = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888)
        composeRule.setContent {
            MaterialTheme {
                EpubQuoteCoverPreview(
                    bitmap = bitmap,
                    previewRevision = 0,
                    coverMode = true,
                    portraitCover = false,
                    verticalPosition = 0.5f,
                    blurRadius = 0,
                    onVerticalPositionChange = {},
                    onVerticalPositionChangeFinished = {},
                    onBlurRadiusChange = {},
                    onBlurRadiusChangeFinished = {},
                    modifier = Modifier.size(width = 320.dp, height = 500.dp)
                )
            }
        }

        composeRule.onNodeWithTag("epub-quote-preview-image").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-quote-cover-position-slider").assertDoesNotExist()
        composeRule.onNodeWithTag("epub-quote-cover-blur-slider").assertIsDisplayed()
    }
}
