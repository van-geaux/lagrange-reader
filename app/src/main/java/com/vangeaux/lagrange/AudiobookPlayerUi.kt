package com.vangeaux.lagrange

import androidx.compose.ui.res.stringResource

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.KeyboardArrowUp

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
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
    onBookDetails: ((BookSummary) -> Unit)? = null,
    browserDock: Boolean = false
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
    fun togglePlayback() {
        if (playback.playWhenReady) current.player.pause() else current.player.play()
    }
    fun skipBy(deltaMs: Long) {
        val target = (current.absolutePositionMs() + deltaMs).coerceAtLeast(0L)
        current.seekToAbsolutePosition(durationMs?.let(target::coerceAtMost) ?: target)
    }
    fun updateSeek(position: Float) {
        isSeeking = true
        seekPositionMs = position
    }
    fun commitSeek() {
        val duration = durationMs
        if (isSeeking && duration != null) {
            val requested = seekPositionMs.toLong().coerceIn(0L, duration)
            val previous = current.absolutePositionMs()
            current.seekToAbsolutePosition(requested)
            pendingSeek = audiobookSeekTransactionOrNull(previous, requested, confirmSeekEnabled)
        }
        isSeeking = false
    }
    Box(modifier = modifier) {
        ModernMediaSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (browserDock) 2.dp else 4.dp)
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
            if (browserDock) {
                val openDetails = { (onBookDetails ?: onCoverClick)(activeBook) }
                BrowserAudiobookDock(
                    title = activeBook.title,
                    durationMs = durationMs,
                    positionMs = if (isSeeking) seekPositionMs else positionMs.toFloat(),
                    elapsed = formatPlaybackTime(displayedPositionMs),
                    remaining = remainingMs?.let { "−${formatPlaybackTime(it)}" } ?: "–",
                    isPlaying = playback.playWhenReady,
                    speed = playback.speed.toDouble(),
                    hasChapters = chapters.isNotEmpty(),
                    onDetails = openDetails,
                    onExpand = { onCoverClick(activeBook) },
                    onClose = { scope.launch { controller.close(); onClosed(current.book, current.launchMode) } },
                    onChapter = { showChapterList = true },
                    onSpeed = { speedOverlayVisible = true },
                    onSeek = ::updateSeek,
                    onSeekFinished = ::commitSeek,
                    onTogglePlayback = ::togglePlayback
                ) { coverModifier ->
                    CompactAudiobookCover(
                        book = activeBook,
                        coverLoader = controller::loadCover,
                        onClick = openDetails,
                        modifier = coverModifier.clip(RoundedCornerShape(8.dp)),
                        coverHeight = null
                    )
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                            onClick = ::togglePlayback,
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
                                    skipBy(-10_000L)
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.audio_skip_forward_30)) }, onClick = {
                                    showDockMenu = false
                                    skipBy(30_000L)
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.audio_close_player_a11y)) }, onClick = {
                                    showDockMenu = false
                                    scope.launch { controller.close(); onClosed(current.book, current.launchMode) }
                                })
                            }
                        }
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
                        onValueChange = ::updateSeek,
                        onValueChangeFinished = {
                            showSeek = false
                            commitSeek()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserAudiobookDock(
    title: String,
    durationMs: Long?,
    positionMs: Float,
    elapsed: String,
    remaining: String,
    isPlaying: Boolean,
    speed: Double,
    hasChapters: Boolean,
    onDetails: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onChapter: () -> Unit,
    onSpeed: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onTogglePlayback: () -> Unit,
    cover: @Composable (Modifier) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("browser-audiobook-dock")
        .padding(horizontal = 8.dp, vertical = 2.dp)) {
        val target = 48.dp
        val gap = 8.dp
        // Preserve the existing cover proportions independently of the transport layout.
        val preferredPanelWidth = if (maxWidth >= 320.dp) 240.dp else 144.dp
        val coverSize = (maxWidth - preferredPanelWidth - gap).coerceIn(0.dp, 144.dp)
            .coerceAtMost(maxWidth * 0.42f)
        val panelWidth = maxWidth - coverSize - gap
        val compactHeader = panelWidth >= target * 5
        val inlineTimes = panelWidth >= 200.dp && LocalDensity.current.fontScale <= 1.2f
        val chapter: @Composable () -> Unit = {
            IconButton(onClick = onChapter, enabled = hasChapters, modifier = Modifier.size(target)) {
                Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.audio_select_chapter))
            }
        }
        val rateLabel = stringResource(R.string.audio_select_speed)
        val rate: @Composable () -> Unit = {
            TextButton(onClick = onSpeed, modifier = Modifier.size(target).semantics { contentDescription = rateLabel },
                contentPadding = PaddingValues(0.dp)) {
                Text(formatPlaybackSpeed(speed) + "x", maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
        }
        val seekDescription = stringResource(R.string.audio_seek_audiobook)
        val limit = durationMs?.takeIf { it > 0L }?.toFloat()
        val playedColor = MaterialTheme.colorScheme.primary
        val unplayedColor = MaterialTheme.colorScheme.outlineVariant
        val timeStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
        val seek: @Composable (Modifier) -> Unit = { modifier ->
            Slider(
                value = if (limit != null) positionMs.coerceIn(0f, limit) else 0f,
                onValueChange = onSeek,
                onValueChangeFinished = onSeekFinished,
                valueRange = 0f..(limit ?: 1f),
                enabled = limit != null,
                modifier = modifier.heightIn(min = target).testTag("browser-audiobook-seek")
                    .semantics { contentDescription = seekDescription },
                thumb = {
                    Box(Modifier.size(width = 12.dp, height = target), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(12.dp).testTag("browser-audiobook-seek-thumb")
                            .background(if (limit != null) playedColor else unplayedColor, CircleShape))
                    }
                },
                track = { state ->
                    Canvas(Modifier.fillMaxWidth().height(3.dp).testTag("browser-audiobook-seek-track")) {
                        val start = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width
                        val end = size.width - start
                        val fraction = if (limit != null) (state.value / limit).coerceIn(0f, 1f) else 0f
                        drawLine(unplayedColor, Offset(start, center.y), Offset(end, center.y),
                            strokeWidth = size.height, cap = StrokeCap.Round)
                        if (fraction > 0f) {
                            drawLine(playedColor, Offset(start, center.y),
                                Offset(start + (end - start) * fraction, center.y),
                                strokeWidth = size.height, cap = StrokeCap.Round)
                        }
                    }
                }
            )
        }
        val time: @Composable (String) -> Unit = { label ->
            Text(label, style = timeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        val play: @Composable () -> Unit = {
            IconButton(onClick = onTogglePlayback, modifier = Modifier.size(target)) {
                Box(Modifier.size(36.dp).testTag("browser-audiobook-play-face")
                    .background(playedColor, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.audio_pause else R.string.audio_play),
                        modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        val expand: @Composable () -> Unit = {
            IconButton(onClick = onExpand, modifier = Modifier.size(target)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.audio_expand_player),
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val close: @Composable () -> Unit = {
            IconButton(onClick = onClose, modifier = Modifier.size(target)) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.audio_close_player_a11y),
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            cover(Modifier.size(coverSize).testTag("browser-audiobook-cover"))
            Column(Modifier.weight(1f).testTag("browser-audiobook-panel")) {
                Row(Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f).clickable(onClick = onDetails),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (!compactHeader) {
                        expand()
                        close()
                    }
                }
                if (inlineTimes) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.widthIn(max = panelWidth * 0.26f)) { time(elapsed) }
                        // Account for the slider's expanded touch bounds.
                        seek(Modifier.weight(1f).padding(horizontal = 12.dp))
                        Box(Modifier.widthIn(max = panelWidth * 0.26f)) { time(remaining) }
                    }
                } else {
                    seek(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        time(elapsed)
                        time(remaining)
                    }
                }
                if (compactHeader) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        for (action in listOf(expand, chapter, play, rate, close)) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { action() }
                        }
                    }
                } else if (panelWidth >= target * 3) {
                    // Aim for the quarter points, moving outward only to avoid overlapping targets.
                    val inset = maxOf(panelWidth / 4, target)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(Modifier.offset(x = -inset)) { chapter() }
                        play()
                        Box(Modifier.offset(x = inset)) { rate() }
                    }
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { play() }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        chapter()
                        rate()
                    }
                }
            }
        }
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
