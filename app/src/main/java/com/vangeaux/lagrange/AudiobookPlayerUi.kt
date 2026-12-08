package com.vangeaux.lagrange

import androidx.compose.ui.res.stringResource

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Forward30

import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

internal fun shouldShowAudiobookPreviewBanner(launchMode: ReaderLaunchMode): Boolean =
    launchMode == ReaderLaunchMode.PREVIEW

internal const val AUDIOBOOK_PREVIEW_MODE_LABEL = "Preview mode · Tap to enable listening progress"

private data class AudioPlayerSnapshot(
    val playWhenReady: Boolean,
    val positionMs: Long,
    val durationMs: Long?,
    val speed: Float
)

private fun audioPlayerSnapshot(session: ReadiumAudioPlaybackService.Session): AudioPlayerSnapshot =
    AudioPlayerSnapshot(
        playWhenReady = session.player.playWhenReady,
        positionMs = session.absolutePositionMs(),
        durationMs = session.totalDurationMs().takeIf { it > 0L },
        speed = session.player.playbackParameters.speed
    )

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ReadiumCompactAudioPlayer(
    controller: ReadiumAudioPlaybackController,
    confirmAudiobookSeek: Boolean = true,
    onConfirmAudiobookSeekChange: (Boolean) -> Unit = {},
    onClosed: (BookSummary, ReaderLaunchMode) -> Unit = { _, _ -> },
    onCoverClick: (BookSummary) -> Unit = {},
    modifier: Modifier = Modifier,
    onBookDetails: ((BookSummary) -> Unit)? = null
) {
    val session by produceState<ReadiumAudioPlaybackService.Session?>(null, controller) {
        controller.session().collect { value = it }
    }
    val preparingSession by controller.preparingSession.collectAsState()
    val currentSession = session
    if (currentSession == null) {
        val preparing = preparingSession ?: return
        val scope = rememberCoroutineScope()
        val preparingDescription = stringResource(
            R.string.audio_preparing_for,
            preparing.book.title
        )
        ModernMediaSurface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics {
                    contentDescription = preparingDescription
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactAudiobookCover(
                    book = preparing.book,
                    coverLoader = controller::loadCover
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                ) {
                    Text(
                        preparing.book.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.audio_preparing),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.size(40.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            controller.close()
                            onClosed(preparing.book, preparing.launchMode)
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.audio_close_player_a11y))
                }
            }
        }
        return
    }
    val current = requireNotNull(currentSession)
    val playerDescription = stringResource(R.string.audio_player_for, current.book.title)
    val playingStateDescription = stringResource(R.string.audio_playing)
    val pausedStateDescription = stringResource(R.string.audio_paused)
    val selectPlaybackSpeedDescription = stringResource(R.string.audio_select_speed)
    val playback by produceState(audioPlayerSnapshot(current), current.player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                value = audioPlayerSnapshot(current)
            }
        }
        current.player.addListener(listener)
        try {
            while (isActive) {
                value = audioPlayerSnapshot(current)
                delay(500L)
            }
        } finally {
            current.player.removeListener(listener)
        }
    }
    val activeBook = current.activeBookSummary()
    val positionMs = playback.positionMs
    val durationMs = playback.durationMs
    val scope = rememberCoroutineScope()
    var showChapterList by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var speedOverlayVisible by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var isSeeking by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var seekPositionMs by remember(current.book.id, current.book.fileId) {
        mutableStateOf(positionMs.toFloat())
    }
    var confirmSeekEnabled by remember { mutableStateOf(confirmAudiobookSeek) }
    var pendingSeek by remember { mutableStateOf<AudiobookSeekTransaction?>(null) }
    var confirmationAnchorBounds by remember { mutableStateOf<IntRect?>(null) }
    LaunchedEffect(confirmAudiobookSeek) {
        confirmSeekEnabled = confirmAudiobookSeek
    }
    LaunchedEffect(positionMs, isSeeking) {
        if (!isSeeking) seekPositionMs = positionMs.toFloat()
    }
    val context = LocalContext.current
    val scaleBySpeed = remember(context, playback.speed, positionMs) {
        AppPreferencesStore(context).read().scaleProgressByPlaybackSpeed
    }
    val chapters = current.book.audioChapters
    val activeChapterIndex = chapters.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    val displayedPositionMs = scaleAudioTimeMs(
        if (isSeeking) seekPositionMs.toLong() else positionMs,
        playback.speed,
        scaleBySpeed
    )
    val remainingMs = durationMs
        ?.minus(if (isSeeking) seekPositionMs.toLong() else positionMs)
        ?.coerceAtLeast(0L)
        ?.let { scaleAudioTimeMs(it, playback.speed, scaleBySpeed) }

    var showDockMenu by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var showSeek by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    Box(modifier = modifier) {
        ModernMediaSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInWindow()
                    confirmationAnchorBounds = IntRect(bounds.left.roundToInt(), bounds.top.roundToInt(),
                        bounds.right.roundToInt(), bounds.bottom.roundToInt())
                }
                .semantics {
                    contentDescription = playerDescription
                    stateDescription = if (playback.playWhenReady) playingStateDescription else pausedStateDescription
                }
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val openDetails = { (onBookDetails ?: onCoverClick)(activeBook) }
                Row(Modifier.weight(1f).clickable(onClick = openDetails),
                    verticalAlignment = Alignment.CenterVertically) {
                    CompactAudiobookCover(book = activeBook, coverLoader = controller::loadCover,
                        onClick = openDetails, coverHeight = 46.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(current.book.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(formatPlaybackTime(displayedPositionMs), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ModernMediaPlayButton(
                    isPlaying = playback.playWhenReady,
                    description = stringResource(if (playback.playWhenReady) R.string.audio_pause else R.string.audio_play),
                    onClick = { if (playback.playWhenReady) current.player.pause() else current.player.play() },
                    buttonSize = 48.dp
                )
                if (onBookDetails != null) {
                    IconButton(onClick = { onCoverClick(activeBook) }) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.audio_expand_player))
                    }
                }
                Box {
                    IconButton(onClick = { showDockMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.audio_more_actions))
                    }
                    DropdownMenu(expanded = showDockMenu, onDismissRequest = { showDockMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.audio_seek_audiobook)) },
                            enabled = durationMs != null, onClick = { showDockMenu = false; showSeek = true })
                        DropdownMenuItem(text = { Text(stringResource(R.string.audio_select_chapter)) },
                            enabled = chapters.isNotEmpty(), onClick = { showDockMenu = false; showChapterList = true })
                        DropdownMenuItem(text = { Text(selectPlaybackSpeedDescription) },
                            onClick = { showDockMenu = false; speedOverlayVisible = true })
                        DropdownMenuItem(text = { Text(stringResource(R.string.audio_skip_back_10)) }, onClick = {
                            showDockMenu = false
                            current.seekToAbsolutePosition((current.absolutePositionMs() - 10_000L).coerceAtLeast(0L))
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.audio_skip_forward_30)) }, onClick = {
                            showDockMenu = false
                            val target = current.absolutePositionMs() + 30_000L
                            current.seekToAbsolutePosition(playback.durationMs?.let(target::coerceAtMost) ?: target)
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.audio_close_player_a11y)) }, onClick = {
                            showDockMenu = false
                            scope.launch { controller.close(); onClosed(current.book, current.launchMode) }
                        })
                    }
                }
            }
        }
        if (showSeek) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showSeek = false; isSeeking = false },
                title = { Text(stringResource(R.string.audio_seek_audiobook)) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatPlaybackTime(displayedPositionMs))
                    Slider(
                        value = seekPositionMs.coerceIn(0f, (durationMs ?: 1L).toFloat()),
                        onValueChange = {
                            isSeeking = true
                            seekPositionMs = it
                        },
                        onValueChangeFinished = {
                            showSeek = false
                            val requestedPositionMs = seekPositionMs.toLong()
                            val previousPositionMs = current.absolutePositionMs()
                            current.seekToAbsolutePosition(requestedPositionMs)
                            pendingSeek = audiobookSeekTransactionOrNull(
                                previousPositionMs,
                                requestedPositionMs,
                                confirmSeekEnabled
                            )
                            isSeeking = false
                        },
                        valueRange = 0f..(durationMs ?: 1L).toFloat(),
                        enabled = durationMs != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .padding(horizontal = 4.dp)
                    )
                        Text(remainingMs?.let { "−${formatPlaybackTime(it)}" }.orEmpty())
                    }
                },
                confirmButton = { TextButton(onClick = { showSeek = false; isSeeking = false }) {
                    Text(stringResource(R.string.common_cancel))
                } }
            )
        }
        pendingSeek?.let { transaction ->
            AudiobookSeekConfirmationOverlay(
                onKeepPosition = { pendingSeek = null },
                onReturnToPrevious = {
                    current.seekToAbsolutePosition(transaction.previousPositionMs)
                    pendingSeek = null
                },
                onDontShowAgainChange = { enabled ->
                    confirmSeekEnabled = !enabled
                    onConfirmAudiobookSeekChange(!enabled)
                },
                anchorBounds = confirmationAnchorBounds,
                placement = AudiobookSeekConfirmationPlacement.ABOVE_ANCHOR
            )
        }
    }

    if (speedOverlayVisible) {
        AudiobookPlaybackSpeedOverlay(
            speed = playback.speed,
            onSpeedChange = { speed -> controller.setPlaybackSpeed(current.player, speed) },
            onDismiss = { speedOverlayVisible = false }
        )
    }

    if (showChapterList) {
        FullPlayerChapterListSheet(
            chapters = chapters,
            activeChapterIndex = activeChapterIndex,
            onChapterSelected = { chapter ->
                current.seekToAbsolutePosition(chapter.startMs)
                showChapterList = false
            },
            onClose = { showChapterList = false }
        )
    }
}

internal fun formatPlaybackSpeed(speed: Double): String =
    String.format(Locale.US, "%.2f", speed)

@Composable
internal fun AudiobookPlaybackSpeedOverlay(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSpeed by remember { mutableFloatStateOf(normalizeAudioPlaybackSpeed(speed)) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clickable(onClick = {}),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.audio_playback_speed),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.audio_close_speed_controls))
                        }
                    }
                    PlaybackRateAdjustmentRow(
                        value = selectedSpeed,
                        minHundredths = AUDIO_PLAYBACK_SPEED_MIN_HUNDREDTHS,
                        maxHundredths = AUDIO_PLAYBACK_SPEED_MAX_HUNDREDTHS,
                        rateDescription = stringResource(R.string.audio_playback_speed),
                        onValueChange = { adjustedSpeed ->
                            selectedSpeed = adjustedSpeed
                            onSpeedChange(adjustedSpeed)
                        }
                    )
                }
            }
        }
    }
}

internal fun formatPlaybackTime(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Composable
internal fun CompactAudiobookCover(
    book: BookSummary,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    coverHeight: androidx.compose.ui.unit.Dp? = 72.dp
) {
    val bitmap by produceState<Bitmap?>(null, book.id, book.coverUrl, book.updatedAtMillis) {
        value = runCatching { coverLoader(book) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }
    val detailsDescription = stringResource(R.string.audio_open_details, book.title)
    Box(
        modifier = modifier
            .then(coverHeight?.let(Modifier::height) ?: Modifier)
            .aspectRatio(book.coverAspectRatio.widthToHeight)
            .background(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = detailsDescription },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = requireNotNull(bitmap).asImageBitmap(),
                contentDescription = stringResource(R.string.audio_cover_for, book.title),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                book.title.take(1).uppercase(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}
