package com.vangeaux.lagrange

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.distinctUntilChanged
import org.readium.navigator.web.reflowable.ReflowableWebRendition
import org.readium.navigator.web.reflowable.ReflowableWebRenditionController
import org.readium.navigator.web.reflowable.ReflowableWebRenditionState
import org.readium.navigator.common.InputListener
import org.readium.navigator.common.TapContext
import org.readium.navigator.common.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Locator

internal fun shouldUseContinuousReadiumEpubRoute(
    layoutMode: ReaderLayoutMode,
    publicationLayout: Layout?,
    continuousAutoNavigation: Boolean = true
): Boolean =
    continuousAutoNavigation && layoutMode == ReaderLayoutMode.CONTINUOUS && publicationLayout != Layout.FIXED

/** The app applies its saved padding to the reader container, so Readium must not add a second margin. */
internal fun continuousEpubMinMargins(): Double = 0.0

/** The experimental Readium web navigator rendered in true vertical resource-scroll mode. */
@OptIn(ExperimentalReadiumApi::class)
@Composable
internal fun ContinuousReadiumEpubNavigator(
    state: ReflowableWebRenditionState,
    tapZoneLayout: ReaderTapZoneLayout,
    readingDirection: LibraryReadingDirection,
    tapZoneInvertMode: ReaderTapZoneInvertMode,
    onTapAction: (ReaderTapZoneAction) -> Unit,
    onLocatorChanged: (Locator) -> Unit,
    onControllerChanged: (ReflowableWebRenditionController?) -> Unit,
) {
    val currentOnTapAction = rememberUpdatedState(onTapAction)
    val inputListener = remember(tapZoneLayout, readingDirection, tapZoneInvertMode) {
        object : InputListener {
            override fun onTap(event: TapEvent, context: TapContext) {
                currentOnTapAction.value(
                    readerTapZoneAction(
                        x = event.offset.x.value,
                        y = event.offset.y.value,
                        width = context.viewport.width.value,
                        height = context.viewport.height.value,
                        layout = tapZoneLayout,
                        readingDirection = readingDirection,
                        invertMode = tapZoneInvertMode,
                    )
                )
            }
        }
    }
    ReflowableWebRendition(
        state = state,
        modifier = Modifier.fillMaxSize(),
        inputListener = inputListener,
    )
    LaunchedEffect(state) {
        snapshotFlow { state.controller }
            .distinctUntilChanged()
            .collect(onControllerChanged)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.controller?.location }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { location -> onLocatorChanged(location.toLocator()) }
    }
}
