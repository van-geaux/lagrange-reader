package com.vangeaux.lagrange

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal fun updateEpubQuoteCoverPosition(
    value: Float,
    setPosition: (Float) -> Unit,
    schedulePreviewUpdate: () -> Unit
) {
    setPosition(value.coerceIn(0f, 1f))
    schedulePreviewUpdate()
}

internal fun updateEpubQuoteCoverBlurRadius(
    value: Int,
    setBlurRadius: (Int) -> Unit,
    schedulePreviewUpdate: () -> Unit
) {
    setBlurRadius(value.coerceIn(0, 12))
    schedulePreviewUpdate()
}

@Composable
internal fun EpubQuoteCoverPreview(
    bitmap: Bitmap,
    readerTheme: EpubReaderTheme = EpubReaderTheme.Light,
    previewRevision: Int,
    coverMode: Boolean,
    portraitCover: Boolean,
    verticalPosition: Float,
    blurRadius: Int,
    onVerticalPositionChange: (Float) -> Unit,
    onVerticalPositionChangeFinished: () -> Unit,
    onBlurRadiusChange: (Int) -> Unit,
    onBlurRadiusChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val positionDescription = stringResource(R.string.epub_selection_quote_cover_position)
    val blurDescription = stringResource(R.string.epub_selection_quote_cover_blur)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val showPosition = coverMode && portraitCover
        val positionSlot = if (showPosition) 48.dp else 0.dp
        val positionGap = if (showPosition) 8.dp else 0.dp
        val previewSize = (maxWidth - positionSlot - positionGap)
            .coerceAtMost(260.dp)
            .coerceAtLeast(1.dp)

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (showPosition) 10.dp else 0.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                key(previewRevision) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.epub_selection_quote_preview),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .size(previewSize)
                            .testTag("epub-quote-preview-image")
                    )
                }
                if (showPosition) {
                    Spacer(Modifier.width(positionGap))
                    Box(
                        modifier = Modifier
                            .width(positionSlot)
                            .height(previewSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Slider(
                            value = verticalPosition.coerceIn(0f, 1f),
                            onValueChange = { onVerticalPositionChange(it.coerceIn(0f, 1f)) },
                            onValueChangeFinished = onVerticalPositionChangeFinished,
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .requiredSize(width = previewSize, height = 48.dp)
                                .rotate(90f)
                                .semantics { contentDescription = positionDescription }
                                .testTag("epub-quote-cover-position-slider")
                        )
                    }
                }
            }

            if (coverMode) {
                Text(
                    text = stringResource(R.string.epub_selection_quote_cover_blur),
                    style = MaterialTheme.typography.bodySmall,
                    color = readerTheme.readerDialogColorScheme().onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("epub-quote-cover-blur-label")
                )
                Slider(
                    value = epubQuoteCoverBlurRadiusForSlider(blurRadius).toFloat(),
                    onValueChange = { onBlurRadiusChange(epubQuoteCoverBlurRadiusForSlider(it.roundToInt())) },
                    onValueChangeFinished = onBlurRadiusChangeFinished,
                    valueRange = 0f..12f,
                    steps = 11,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = blurDescription }
                        .testTag("epub-quote-cover-blur-slider")
                )
            }
        }
    }
}
