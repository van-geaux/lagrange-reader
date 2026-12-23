package com.vangeaux.lagrange

import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.input.DragEvent
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi

@OptIn(ExperimentalReadiumApi::class)
/** Maps configured physical tap zones to the owning library's logical reading order. */
internal class LibraryDirectionalNavigationAdapter(
    private val navigator: OverflowableNavigator,
    private val readingDirection: () -> LibraryReadingDirection,
    private val tapZoneLayout: () -> ReaderTapZoneLayout = { ReaderTapZoneLayout.CURRENT_EDGES },
    private val tapZoneInvertMode: () -> ReaderTapZoneInvertMode = { ReaderTapZoneInvertMode.NONE },
    private val onMenu: () -> Unit = {},
    /** Called before a tap-zone page turn and when a swipe starts: deliberate moves by the reader. */
    private val onPageTurn: () -> Unit = {},
    /** Called when Readium rejects a tap-zone turn at a publication boundary. */
    private val onPageTurnCancelled: () -> Unit = {},
    /** Called when a tap-zone turn is rejected, with its logical reading direction. */
    private val onBoundaryTurnCancelled: (ComicPageTurnDirection) -> Unit = {},
    /** Called once Readium has distinguished a swipe from an ordinary touch. */
    private val onSwipeStarted: () -> Unit = {},
    /** Called when Readium reports the end of an observed swipe gesture. */
    private val onSwipeFinished: (horizontalOffset: Float) -> Unit = {},
    private val animatedTransition: () -> Boolean = { true },
    /** Called after Readium has accepted a tap-zone turn. */
    private val onPageTurned: () -> Unit = {}
) : InputListener {
    private var swipeInProgress = false

    override fun onTap(event: TapEvent): Boolean {
        val width = navigator.publicationView.width.toFloat().takeIf { it > 0f } ?: return false
        val height = navigator.publicationView.height.toFloat().takeIf { it > 0f } ?: return false
        return when (
            readerTapZoneAction(
                x = event.point.x,
                y = event.point.y,
                width = width,
                height = height,
                layout = tapZoneLayout(),
                readingDirection = readingDirection(),
                invertMode = tapZoneInvertMode()
            )
        ) {
            ReaderTapZoneAction.PREVIOUS -> {
                onPageTurn()
                navigator.goBackward(animatedTransition()).also { moved ->
                    if (moved) {
                        onPageTurned()
                    } else {
                        onPageTurnCancelled()
                        onBoundaryTurnCancelled(ComicPageTurnDirection.PREVIOUS)
                    }
                }
            }
            ReaderTapZoneAction.NEXT -> {
                onPageTurn()
                navigator.goForward(animatedTransition()).also { moved ->
                    if (moved) {
                        onPageTurned()
                    } else {
                        onPageTurnCancelled()
                        onBoundaryTurnCancelled(ComicPageTurnDirection.NEXT)
                    }
                }
            }
            ReaderTapZoneAction.MENU -> {
                onMenu()
                true
            }
        }
    }

    override fun onDrag(event: DragEvent): Boolean {
        when (event.type) {
            DragEvent.Type.Start -> {
                swipeInProgress = true
                onSwipeStarted()
                onPageTurn()
            }
            DragEvent.Type.End -> if (swipeInProgress) {
                swipeInProgress = false
                onSwipeFinished(event.offset.x)
            }
            DragEvent.Type.Move -> Unit
        }
        // Observed only: the navigator still performs the swipe itself.
        return false
    }
}
