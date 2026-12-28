package com.vangeaux.lagrange

import androidx.compose.ui.res.stringResource

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import android.content.res.Configuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
private data class FullAudioSnapshot(
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val speed: Float
)

private fun fullAudioSnapshot(session: ReadiumAudioPlaybackService.Session): FullAudioSnapshot =
    FullAudioSnapshot(
        isPlaying = session.player.isPlaying,
        positionMs = session.absolutePositionMs(),
        durationMs = session.totalDurationMs(),
        speed = session.player.playbackParameters.speed
    )

internal data class FullPlayerPalette(
    val background: Color,
    val content: Color,
    val secondaryContent: Color,
    val inactiveTrack: Color
)

internal fun fullPlayerPalette(colorScheme: ColorScheme): FullPlayerPalette = FullPlayerPalette(
    background = colorScheme.background,
    content = colorScheme.onBackground,
    secondaryContent = colorScheme.onSurfaceVariant,
    inactiveTrack = colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
)

internal fun fullPlayerLockIcon(playerLocked: Boolean): androidx.compose.ui.graphics.vector.ImageVector =
    if (playerLocked) Icons.Default.Lock else Icons.Default.LockOpen

internal fun fullPlayerSeekEnabled(playerLocked: Boolean, seekAvailable: Boolean): Boolean =
    !playerLocked && seekAvailable

internal fun fullPlayerActionEnabled(playerLocked: Boolean, actionAvailable: Boolean = true): Boolean =
    !playerLocked && actionAvailable

@Composable
internal fun FullPlayerHeader(
    status: String,
    playerLocked: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayerLock: () -> Unit,
    onClosePlayer: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("audiobook-player-header"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onCollapse,
            enabled = !playerLocked,
            modifier = Modifier.testTag("audiobook-player-minimize-button")
        ) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.audio_collapse_player)
            )
        }
        Spacer(Modifier.width(48.dp))
        Text(
            text = status,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(
            onClick = onTogglePlayerLock,
            modifier = Modifier.testTag("audiobook-player-lock-button")
        ) {
            Icon(
                fullPlayerLockIcon(playerLocked),
                contentDescription = stringResource(
                    if (playerLocked) R.string.audio_unlock_player else R.string.audio_lock_player
                )
            )
        }
        IconButton(
            onClick = onClosePlayer,
            enabled = !playerLocked,
            modifier = Modifier.testTag("audiobook-player-close-button")
        ) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.audio_close_player))
        }
    }
}

internal fun audiobookChapterBounds(
    chapters: List<AudiobookChapter>,
    positionMs: Long,
    totalDurationMs: Long
): Pair<Long, Long>? {
    if (chapters.isEmpty() || totalDurationMs <= 0L) return null
    val index = chapters.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    val startMs = chapters[index].startMs.coerceIn(0L, totalDurationMs)
    val endMs = chapters.getOrNull(index + 1)?.startMs?.coerceIn(startMs, totalDurationMs)
        ?: totalDurationMs
    return (startMs to endMs).takeIf { (start, end) -> end > start }
}

internal fun audiobookChapterEndMs(
    chapters: List<AudiobookChapter>,
    positionMs: Long
): Long? = chapters.getOrNull(chapters.indexOfLast { it.startMs <= positionMs } + 1)?.startMs

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReadiumFullAudioPlayer(
    controller: ReadiumAudioPlaybackController,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit,
    onCollapse: () -> Unit,
    onBookDetails: (BookSummary) -> Unit,
    onClosePlayer: () -> Unit,
    loadSessionHistory: suspend (BookSummary) -> List<AudiobookSessionEvent>,
    clearSessionHistory: (BookSummary) -> Unit,
    loadServerReadingSessions: suspend (String) -> BookReadingSessionsResult,
    loadServerReadingAttempts: suspend (String) -> ReadingAttemptsResult,
    confirmAudiobookSeek: Boolean = true,
    onConfirmAudiobookSeekChange: (Boolean) -> Unit = {}
) {
    val playerLocked by controller.playerLocked.collectAsState()
    var showPlaybackOptions by remember { mutableStateOf(false) }
    val palette = fullPlayerPalette(MaterialTheme.colorScheme)
    val playerScope = rememberCoroutineScope()
    val closePlayer = {
        playerScope.launch {
            controller.close()
            onClosePlayer()
        }
    }
    BackHandler(onBack = { if (!playerLocked) onCollapse() })
    val session by produceState<ReadiumAudioPlaybackService.Session?>(null, controller) {
        controller.session().collect { value = it }
    }
    val current = session
    if (current == null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = palette.background,
            contentColor = palette.content
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(stringResource(R.string.audio_preparing))
            }
        }
        return
    }
    val activeBook = current.activeBookSummary()
    val playback by produceState(fullAudioSnapshot(current), current.player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                value = fullAudioSnapshot(current)
            }
        }
        current.player.addListener(listener)
        try {
            while (isActive) {
                value = fullAudioSnapshot(current)
                delay(500L)
            }
        } finally {
            current.player.removeListener(listener)
        }
    }
    val chapters = current.book.audioChapters
    val bounds = audiobookChapterBounds(chapters, playback.positionMs, playback.durationMs)
    val activeChapterIndex = chapters.indexOfLast { it.startMs <= playback.positionMs }.coerceAtLeast(0)
    val chapterStartMs = bounds?.first ?: 0L
    val chapterEndMs = bounds?.second ?: 0L
    val chapterPositionMs = (playback.positionMs - chapterStartMs).coerceIn(0L, chapterEndMs - chapterStartMs)
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        FullPlayerLandscape(
            controller = controller,
            current = current,
            activeBook = activeBook,
            playback = playback,
            chapters = chapters,
            activeChapterIndex = activeChapterIndex,
            chapterStartMs = chapterStartMs,
            chapterEndMs = chapterEndMs,
            chapterPositionMs = chapterPositionMs,
            chapterBoundsAvailable = bounds != null,
            playerLocked = playerLocked,
            appPreferences = appPreferences,
            onAppPreferencesChange = onAppPreferencesChange,
            onShowPlaybackOptions = { showPlaybackOptions = true },
            onCollapse = onCollapse,
            onBookDetails = onBookDetails,
            onClosePlayer = onClosePlayer,
            loadSessionHistory = loadSessionHistory,
            clearSessionHistory = clearSessionHistory,
            loadServerReadingSessions = loadServerReadingSessions,
            loadServerReadingAttempts = loadServerReadingAttempts,
            confirmAudiobookSeek = confirmAudiobookSeek,
            onConfirmAudiobookSeekChange = onConfirmAudiobookSeekChange
        )
        if (showPlaybackOptions) {
            FullPlayerPlaybackOptionsDialog(
                preferences = appPreferences,
                onPreferencesChange = onAppPreferencesChange,
                onDismiss = { showPlaybackOptions = false }
            )
        }
        return
    }
    val sleepTimer by controller.sleepTimer.collectAsState()
    val context = LocalContext.current
    val preferences = remember { AppPreferencesStore(context) }
    val scaleBySpeed = appPreferences.scaleProgressByPlaybackSpeed
    var skipBackSeconds by remember { mutableIntStateOf(preferences.readAudioSkipBackSeconds()) }
    var skipForwardSeconds by remember { mutableIntStateOf(preferences.readAudioSkipForwardSeconds()) }
    var intervalDirection by remember { mutableStateOf<SkipDirection?>(null) }
    var sleepMenuExpanded by remember { mutableStateOf(false) }
    var speedOverlayVisible by remember { mutableStateOf(false) }
    var showSessionHistory by remember { mutableStateOf(false) }
    var sessionHistory by remember(current.book.id, current.book.fileId) { mutableStateOf(emptyList<AudiobookSessionEvent>()) }
    var serverReadingSessions by remember(current.book.id, current.book.fileId) { mutableStateOf<BookReadingSessionsResult?>(null) }
    var serverReadingAttempts by remember(current.book.id, current.book.fileId) { mutableStateOf<ReadingAttemptsResult?>(null) }
    var loadingServerReadingHistory by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var showChapterList by remember { mutableStateOf(false) }
    var showCoverViewer by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var overallSeekPosition by remember { mutableFloatStateOf(playback.positionMs.toFloat()) }
    var chapterSeekPosition by remember { mutableFloatStateOf(chapterPositionMs.toFloat()) }
    var isSeekingOverall by remember { mutableStateOf(false) }
    var isSeekingChapter by remember { mutableStateOf(false) }
    var confirmSeekEnabled by remember { mutableStateOf(confirmAudiobookSeek) }
    var pendingSeek by remember { mutableStateOf<AudiobookSeekTransaction?>(null) }
    var confirmationAnchorBounds by remember { mutableStateOf<IntRect?>(null) }
    fun requestSeek(targetPositionMs: Long) {
        val previousPositionMs = current.absolutePositionMs()
        current.seekToAbsolutePosition(targetPositionMs)
        pendingSeek = audiobookSeekTransactionOrNull(
            previousPositionMs,
            targetPositionMs,
            confirmSeekEnabled
        )
    }
    LaunchedEffect(confirmAudiobookSeek) {
        confirmSeekEnabled = confirmAudiobookSeek
    }
    LaunchedEffect(playback.positionMs, isSeekingOverall, isSeekingChapter) {
        if (!isSeekingOverall) overallSeekPosition = playback.positionMs.toFloat()
        if (!isSeekingChapter) chapterSeekPosition = chapterPositionMs.toFloat()
    }
    LaunchedEffect(showSessionHistory, current.book.id, current.book.fileId) {
        if (showSessionHistory) {
            sessionHistory = loadSessionHistory(current.book)
            loadingServerReadingHistory = true
            serverReadingSessions = loadServerReadingSessions(current.book.id)
            serverReadingAttempts = loadServerReadingAttempts(current.book.id)
            loadingServerReadingHistory = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background,
        contentColor = palette.content
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val groupScale = fullPlayerGroupScale(maxHeight.value, landscape = false)
            val contentPadding = (24f * groupScale).coerceAtLeast(16f).dp
            val verticalPadding = (8f * groupScale).coerceAtLeast(4f).dp
            val sectionGap = (4f * groupScale).coerceAtLeast(2f).dp
            val controlGap = (6f * groupScale).coerceAtLeast(2f).dp
            val coverFraction = (0.5f * groupScale).coerceAtLeast(0.36f)
            val primaryControlSize = (76f * groupScale).coerceAtLeast(64f).dp
            val secondaryControlSize = (76f * groupScale).coerceAtLeast(64f).dp
            val titleStyle = MaterialTheme.typography.titleLarge.copy(
                fontSize = MaterialTheme.typography.titleLarge.fontSize * groupScale
            )
            Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = contentPadding, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FullPlayerHeader(
                status = stringResource(
                    if (current.book.isDownloaded) R.string.audio_local_file else R.string.audio_stream
                ),
                playerLocked = playerLocked,
                onCollapse = onCollapse,
                onTogglePlayerLock = { controller.setPlayerLocked(!playerLocked) },
                onClosePlayer = { closePlayer() }
            )
            Spacer(Modifier.height(4.dp))
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val coverHeight = minOf(
                    maxHeight * coverFraction,
                    maxWidth / activeBook.coverAspectRatio.widthToHeight
                )
                CompactAudiobookCover(
                    book = activeBook,
                    coverLoader = controller::loadCover,
                    modifier = Modifier
                        .width(coverHeight * activeBook.coverAspectRatio.widthToHeight)
                        .height(coverHeight)
                        .onGloballyPositioned { coordinates ->
                            val bounds = coordinates.boundsInWindow()
                            confirmationAnchorBounds = IntRect(
                                bounds.left.roundToInt(), bounds.top.roundToInt(),
                                bounds.right.roundToInt(), bounds.bottom.roundToInt()
                            )
                        },
                    coverHeight = null,
                    onClick = { showCoverViewer = true },
                    enabled = fullPlayerActionEnabled(playerLocked)
                )
                pendingSeek?.let { transaction ->
                    AudiobookSeekConfirmationOverlay(
                        onKeepPosition = { pendingSeek = null },
                        onReturnToPrevious = {
                            current.seekToAbsolutePosition(transaction.previousPositionMs)
                            pendingSeek = null
                        },
                        onDontShowAgainChange = { dontShowAgain ->
                            confirmSeekEnabled = !dontShowAgain
                            onConfirmAudiobookSeekChange(!dontShowAgain)
                        },
                        anchorBounds = confirmationAnchorBounds,
                        placement = AudiobookSeekConfirmationPlacement.OVER_ANCHOR
                    )
                }
            }
            Spacer(Modifier.height(sectionGap))
            Text(
                text = current.book.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE)
                    .clickable(enabled = fullPlayerActionEnabled(playerLocked)) { onBookDetails(current.book) },
                style = titleStyle,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = current.book.seriesName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { series ->
                        val index = current.book.seriesIndex?.let(::formatFullPlayerSeriesIndex)
                        if (index == null) series else "$series · #$index"
                    }
                    .orEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = fullPlayerActionEnabled(playerLocked, !current.book.seriesName.isNullOrBlank())) {
                        onBookDetails(current.book)
                    },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize * groupScale
                ),
                color = palette.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = chapters.getOrNull(activeChapterIndex)?.title ?: stringResource(R.string.audio_audiobook),
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = MaterialTheme.typography.titleMedium.fontSize * groupScale
                ),
                color = palette.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(sectionGap))
            ModernMediaSurface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.Transparent,
                tonalElevation = 0.dp
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    AudioSeekBar(
                        positionMs = overallSeekPosition,
                        durationMs = playback.durationMs,
                        onSeeking = { isSeekingOverall = true; overallSeekPosition = it },
                        onSeekFinished = { requestSeek(overallSeekPosition.toLong()); isSeekingOverall = false },
                        leading = formatPlaybackTime(scaleAudioTimeMs(overallSeekPosition.toLong(), playback.speed, scaleBySpeed)),
                        trailing = "−${formatPlaybackTime(scaleAudioTimeMs((playback.durationMs - overallSeekPosition).toLong().coerceAtLeast(0L), playback.speed, scaleBySpeed))}",
                        label = formatFullPlayerProgressLabel(
                            stringResource(R.string.audio_book_progress),
                            absoluteProgressPercent(overallSeekPosition.toLong(), playback.durationMs)
                        ),
                        layoutScale = groupScale,
                        description = stringResource(R.string.audio_seek_audiobook),
                        enabled = fullPlayerSeekEnabled(playerLocked, playback.durationMs > 0L),
                        testTag = "audiobook-player-portrait-book-seek"
                    )
                    AudioSeekBar(
                        positionMs = chapterSeekPosition,
                        durationMs = (chapterEndMs - chapterStartMs).coerceAtLeast(0L),
                        onSeeking = { isSeekingChapter = true; chapterSeekPosition = it },
                        onSeekFinished = {
                            requestSeek(chapterStartMs + chapterSeekPosition.toLong())
                            isSeekingChapter = false
                        },
                        leading = formatPlaybackTime(scaleAudioTimeMs(chapterSeekPosition.toLong(), playback.speed, scaleBySpeed)),
                        trailing = "−${formatPlaybackTime(scaleAudioTimeMs((chapterEndMs - chapterStartMs - chapterSeekPosition).toLong().coerceAtLeast(0L), playback.speed, scaleBySpeed))}",
                        label = formatFullPlayerProgressLabel(
                            stringResource(R.string.audio_chapter_progress),
                            chapterProgressPercent(
                                chapterSeekPosition.toLong(),
                                (chapterEndMs - chapterStartMs).coerceAtLeast(0L)
                            )
                        ),
                        layoutScale = groupScale,
                        description = stringResource(R.string.audio_seek_chapter),
                        enabled = fullPlayerSeekEnabled(playerLocked, bounds != null),
                        testTag = "audiobook-player-portrait-chapter-seek"
                    )
                }
            }
            Spacer(Modifier.height(controlGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FullPlayerIconButton(
                    icon = Icons.Default.SkipPrevious,
                    description = stringResource(R.string.audio_previous_chapter),
                    enabled = fullPlayerActionEnabled(playerLocked),
                    testTag = "audiobook-player-portrait-previous-chapter",
                    onClick = {
                        val previous = chapters.getOrNull(activeChapterIndex - 1)?.startMs
                        if (previous != null) current.seekToAbsolutePosition(previous) else current.seekToAbsolutePosition(chapterStartMs)
                    }
                )
                FullPlayerIconButton(
                    icon = Icons.Default.Replay10,
                    description = stringResource(R.string.audio_skip_back_seconds, skipBackSeconds),
                    enabled = fullPlayerActionEnabled(playerLocked),
                    testTag = "audiobook-player-portrait-rewind",
                    onClick = {
                        current.seekToAbsolutePosition((current.absolutePositionMs() - skipBackSeconds * 1000L).coerceAtLeast(0L))
                    },
                    onLongClick = { intervalDirection = SkipDirection.BACK }
                )
                ModernMediaPlayButton(
                    isPlaying = playback.isPlaying,
                    description = stringResource(
                        if (playback.isPlaying) R.string.audio_pause else R.string.audio_play
                    ),
                    onClick = { if (playback.isPlaying) current.player.pause() else current.player.play() },
                    buttonSize = primaryControlSize,
                    modifier = Modifier.size(primaryControlSize)
                )
                FullPlayerIconButton(
                    icon = Icons.Default.Forward30,
                    description = stringResource(R.string.audio_skip_forward_seconds, skipForwardSeconds),
                    enabled = fullPlayerActionEnabled(playerLocked),
                    testTag = "audiobook-player-portrait-forward",
                    onClick = {
                        current.seekToAbsolutePosition(
                            (current.absolutePositionMs() + skipForwardSeconds * 1000L)
                                .coerceAtMost(playback.durationMs)
                        )
                    },
                    onLongClick = { intervalDirection = SkipDirection.FORWARD }
                )
                FullPlayerIconButton(
                    icon = Icons.Default.SkipNext,
                    description = stringResource(R.string.audio_next_chapter),
                    enabled = fullPlayerActionEnabled(playerLocked),
                    testTag = "audiobook-player-portrait-next-chapter",
                    onClick = {
                        chapters.getOrNull(activeChapterIndex + 1)?.startMs?.let(current::seekToAbsolutePosition)
                    }
                )
            }
            Spacer(Modifier.height(controlGap))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    IconButton(
                        onClick = { showChapterList = true },
                        enabled = fullPlayerActionEnabled(playerLocked, chapters.isNotEmpty()),
                        modifier = Modifier.fillMaxWidth().height(secondaryControlSize).testTag("audiobook-player-portrait-chapter-button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = stringResource(R.string.audio_chapter)
                        )
                    }
                }
                Box(Modifier.weight(1f)) {
                    IconButton(
                        onClick = { showSessionHistory = true },
                        enabled = fullPlayerActionEnabled(playerLocked),
                        modifier = Modifier.fillMaxWidth().height(secondaryControlSize).testTag("audiobook-player-portrait-history-button")
                    ) {
                        Icon(Icons.Default.History, contentDescription = stringResource(R.string.audio_session_history))
                    }
                }
                Box(Modifier.weight(1f)) {
                    TextButton(
                        onClick = { speedOverlayVisible = true },
                        modifier = Modifier.fillMaxWidth().height(secondaryControlSize),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "${formatPlaybackSpeed(playback.speed.toDouble())}×",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(stringResource(R.string.audio_speed), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    IconButton(
                        onClick = { sleepMenuExpanded = true },
                        enabled = fullPlayerActionEnabled(playerLocked),
                        modifier = Modifier.fillMaxWidth().height(secondaryControlSize).testTag("audiobook-player-portrait-sleep-button")
                    ) {
                        Icon(Icons.Default.Bedtime, contentDescription = stringResource(R.string.audio_sleep))
                    }
                    DropdownMenu(expanded = sleepMenuExpanded, onDismissRequest = { sleepMenuExpanded = false }) {
                        AudioSleepTimerOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    val remaining = sleepTimer.remainingMs
                                    Text(
                                        if (option == sleepTimer.option && remaining != null) {
                                            "${stringResource(option.labelRes)} · ${formatPlaybackTime(remaining)}"
                                        } else {
                                            stringResource(option.labelRes)
                                        }
                                    )
                                },
                                onClick = { sleepMenuExpanded = false; controller.setSleepTimer(option) }
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    IconButton(
                        onClick = { showPlaybackOptions = true },
                        enabled = fullPlayerActionEnabled(playerLocked),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(secondaryControlSize)
                            .testTag("audiobook-player-portrait-playback-options-button")
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = stringResource(R.string.settings_category_playback)
                        )
                    }
                }
            }
            if (sleepTimer.option != AudioSleepTimerOption.OFF) {
                Text(
                    text = stringResource(
                        R.string.audio_sleep_timer_status,
                        stringResource(sleepTimer.option.labelRes),
                        sleepTimer.remainingMs?.let(::formatPlaybackTime).orEmpty()
                    ),
                    color = palette.secondaryContent,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        }
    }

    if (showPlaybackOptions) {
        FullPlayerPlaybackOptionsDialog(
            preferences = appPreferences,
            onPreferencesChange = onAppPreferencesChange,
            onDismiss = { showPlaybackOptions = false }
        )
    }
    if (speedOverlayVisible) {
        AudiobookPlaybackSpeedOverlay(
            speed = playback.speed,
            onSpeedChange = { speed -> controller.setPlaybackSpeed(current.player, speed) },
            onDismiss = { speedOverlayVisible = false }
        )
    }
    if (showSessionHistory) {
        FullPlayerSessionHistoryDialog(
            bookTitle = current.book.title,
            events = sessionHistory,
            isLoadingServerReadingHistory = loadingServerReadingHistory,
            serverReadingSessions = serverReadingSessions,
            serverReadingAttempts = serverReadingAttempts,
            onEventClick = { event ->
                current.seekToAbsolutePosition(event.positionMs)
                showSessionHistory = false
            },
            onClearClick = {
                sessionHistory = emptyList<AudiobookSessionEvent>()
                clearSessionHistory(current.book)
            },
            onCloseClick = { showSessionHistory = false }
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
    if (showCoverViewer) {
        FullScreenCoverViewer(
            book = activeBook,
            coverLoader = controller::loadCover,
            onDismiss = { showCoverViewer = false }
        )
    }

    intervalDirection?.let { direction ->
        AlertDialog(
            onDismissRequest = { intervalDirection = null },
            title = { Text(stringResource(if (direction == SkipDirection.BACK) R.string.audio_rewind_interval else R.string.audio_forward_interval)) },
            text = {
                Column {
                    AUDIO_SKIP_SECONDS_OPTIONS.forEach { seconds ->
                        TextButton(
                            onClick = {
                                if (direction == SkipDirection.BACK) {
                                    skipBackSeconds = seconds
                                    preferences.saveAudioSkipBackSeconds(seconds)
                                } else {
                                    skipForwardSeconds = seconds
                                    preferences.saveAudioSkipForwardSeconds(seconds)
                                }
                                intervalDirection = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.audio_seconds, seconds)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { intervalDirection = null }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }
}

@Composable
internal fun FullPlayerPlaybackOptionsDialog(
    preferences: AppPreferences,
    onPreferencesChange: (AppPreferences) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 480.dp)
                .heightIn(max = 620.dp)
                .testTag("audiobook-player-playback-options-dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_category_playback),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_close))
                    }
                }
                FullPlayerPreferenceSwitchRow(
                    title = stringResource(R.string.auto_settings_scale_progress_title),
                    summary = stringResource(R.string.auto_settings_scale_progress_summary),
                    checked = preferences.scaleProgressByPlaybackSpeed,
                    testTag = "audiobook-options-scale-progress-speed",
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(scaleProgressByPlaybackSpeed = it))
                    }
                )
                FullPlayerPreferenceSwitchRow(
                    title = stringResource(R.string.auto_settings_timeline_by_chapter_title),
                    summary = stringResource(R.string.auto_settings_timeline_by_chapter_summary),
                    checked = preferences.androidAutoTimelineByChapter,
                    testTag = "audiobook-options-aa-timeline-by-chapter",
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(androidAutoTimelineByChapter = it))
                    }
                )
                FullPlayerPreferenceSwitchRow(
                    title = stringResource(R.string.settings_open_full_audiobook_player),
                    summary = stringResource(R.string.settings_open_full_audiobook_player_summary),
                    checked = preferences.openFullAudioPlayerOnStart,
                    testTag = "audiobook-options-open-full-player-on-start",
                    onCheckedChange = {
                        onPreferencesChange(
                            preferences.copy(openFullAudioPlayerOnStart = it)
                        )
                    }
                )
                FullPlayerPreferenceSwitchRow(
                    title = stringResource(R.string.settings_confirm_audiobook_seek),
                    summary = stringResource(R.string.settings_confirm_audiobook_seek_summary),
                    checked = preferences.confirmAudiobookSeek,
                    testTag = "audiobook-options-confirm-seek",
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(confirmAudiobookSeek = it))
                    }
                )
                FullPlayerPreferenceSwitchRow(
                    title = stringResource(R.string.settings_pause_audiobook),
                    summary = stringResource(R.string.settings_pause_audiobook_summary),
                    checked = preferences.pauseAudiobookForAudioInterruptions,
                    testTag = "audiobook-options-pause-interruptions",
                    onCheckedChange = {
                        onPreferencesChange(
                            preferences.copy(pauseAudiobookForAudioInterruptions = it)
                        )
                    }
                )
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        stringResource(R.string.auto_settings_steering_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.auto_settings_steering_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FullPlayerPreferenceSwitchRow(
                    title = stringResource(R.string.auto_settings_vehicle_skip_title),
                    summary = stringResource(R.string.auto_settings_vehicle_skip_summary),
                    checked = preferences.vehicleSkipButtonsJumpChapters,
                    testTag = "audiobook-options-aa-vehicle-skip-chapters",
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(vehicleSkipButtonsJumpChapters = it))
                    }
                )
            }
        }
    }
}

@Composable
private fun FullPlayerPreferenceSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable { onCheckedChange(!checked) }
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun FullPlayerSessionHistoryDialog(
    bookTitle: String,
    events: List<AudiobookSessionEvent>,
    isLoadingServerReadingHistory: Boolean,
    serverReadingSessions: BookReadingSessionsResult?,
    serverReadingAttempts: ReadingAttemptsResult?,
    onEventClick: (AudiobookSessionEvent) -> Unit,
    onClearClick: () -> Unit,
    onCloseClick: () -> Unit
) {
    val palette = fullPlayerPalette(MaterialTheme.colorScheme)
    Dialog(
        onDismissRequest = onCloseClick,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = palette.background,
            contentColor = palette.content
        ) {
            AudiobookSessionHistory(
                bookTitle = bookTitle,
                events = events,
                isLoadingServerReadingHistory = isLoadingServerReadingHistory,
                serverReadingSessions = serverReadingSessions,
                serverReadingAttempts = serverReadingAttempts,
                onEventClick = onEventClick,
                onClearClick = onClearClick,
                onCloseClick = onCloseClick,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FullPlayerChapterListSheet(
    chapters: List<AudiobookChapter>,
    activeChapterIndex: Int,
    onChapterSelected: (AudiobookChapter) -> Unit,
    onClose: () -> Unit
) {
    val palette = fullPlayerPalette(MaterialTheme.colorScheme)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        modifier = Modifier
            .fillMaxHeight()
            .testTag("audiobook-chapter-sheet"),
        shape = RectangleShape,
        containerColor = palette.background,
        contentColor = palette.content,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("audiobook-chapter-sheet-content")
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.audio_close_chapter_list))
                }
                Text(
                    text = stringResource(R.string.audio_chapters),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("audiobook-chapter-list"),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                itemsIndexed(chapters) { index, chapter ->
                    AudiobookChapterMenuItem(
                        index = index,
                        title = chapter.title,
                        selected = index == activeChapterIndex,
                        onClick = { onChapterSelected(chapter) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AudiobookChapterMenuItem(
    index: Int,
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                stringResource(R.string.audio_chapter_number, index + 1),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium
            )
            Text(
                title.ifBlank { stringResource(R.string.audio_chapter_number, index + 1) },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullPlayerLandscape(
    controller: ReadiumAudioPlaybackController,
    current: ReadiumAudioPlaybackService.Session,
    activeBook: BookSummary,
    playback: FullAudioSnapshot,
    chapters: List<AudiobookChapter>,
    activeChapterIndex: Int,
    chapterStartMs: Long,
    chapterEndMs: Long,
    chapterPositionMs: Long,
    chapterBoundsAvailable: Boolean,
    playerLocked: Boolean,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit,
    onShowPlaybackOptions: () -> Unit,
    onCollapse: () -> Unit,
    onBookDetails: (BookSummary) -> Unit,
    onClosePlayer: () -> Unit,
    loadSessionHistory: suspend (BookSummary) -> List<AudiobookSessionEvent>,
    clearSessionHistory: (BookSummary) -> Unit,
    loadServerReadingSessions: suspend (String) -> BookReadingSessionsResult,
    loadServerReadingAttempts: suspend (String) -> ReadingAttemptsResult,
    confirmAudiobookSeek: Boolean,
    onConfirmAudiobookSeekChange: (Boolean) -> Unit
) {
    val playerScope = rememberCoroutineScope()
    val palette = fullPlayerPalette(MaterialTheme.colorScheme)
    val closePlayer = {
        playerScope.launch {
            controller.close()
            onClosePlayer()
        }
    }
    BackHandler(onBack = { if (!playerLocked) onCollapse() })
    val context = LocalContext.current
    val preferences = remember { AppPreferencesStore(context) }
    val scaleBySpeed = appPreferences.scaleProgressByPlaybackSpeed
    val sleepTimer by controller.sleepTimer.collectAsState()
    var showCoverViewer by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var speedOverlayVisible by remember { mutableStateOf(false) }
    var sleepMenuExpanded by remember { mutableStateOf(false) }
    var showSessionHistory by remember { mutableStateOf(false) }
    var sessionHistory by remember(current.book.id, current.book.fileId) { mutableStateOf(emptyList<AudiobookSessionEvent>()) }
    var serverReadingSessions by remember(current.book.id, current.book.fileId) { mutableStateOf<BookReadingSessionsResult?>(null) }
    var serverReadingAttempts by remember(current.book.id, current.book.fileId) { mutableStateOf<ReadingAttemptsResult?>(null) }
    var loadingServerReadingHistory by remember(current.book.id, current.book.fileId) { mutableStateOf(false) }
    var showChapterList by remember { mutableStateOf(false) }
    var intervalDirection by remember { mutableStateOf<SkipDirection?>(null) }
    var skipBackSeconds by remember { mutableIntStateOf(preferences.readAudioSkipBackSeconds()) }
    var skipForwardSeconds by remember { mutableIntStateOf(preferences.readAudioSkipForwardSeconds()) }
    var overallPosition by remember { mutableFloatStateOf(playback.positionMs.toFloat()) }
    var chapterPosition by remember { mutableFloatStateOf(chapterPositionMs.toFloat()) }
    var isSeekingOverall by remember { mutableStateOf(false) }
    var isSeekingChapter by remember { mutableStateOf(false) }
    var confirmSeekEnabled by remember { mutableStateOf(confirmAudiobookSeek) }
    var pendingSeek by remember { mutableStateOf<AudiobookSeekTransaction?>(null) }
    var confirmationAnchorBounds by remember { mutableStateOf<IntRect?>(null) }
    fun requestSeek(targetPositionMs: Long) {
        val previousPositionMs = current.absolutePositionMs()
        current.seekToAbsolutePosition(targetPositionMs)
        pendingSeek = audiobookSeekTransactionOrNull(
            previousPositionMs,
            targetPositionMs,
            confirmSeekEnabled
        )
    }
    LaunchedEffect(confirmAudiobookSeek) {
        confirmSeekEnabled = confirmAudiobookSeek
    }
    LaunchedEffect(playback.positionMs, isSeekingOverall, isSeekingChapter) {
        if (!isSeekingOverall) overallPosition = playback.positionMs.toFloat()
        if (!isSeekingChapter) chapterPosition = chapterPositionMs.toFloat()
    }
    LaunchedEffect(showSessionHistory, current.book.id, current.book.fileId) {
        if (showSessionHistory) {
            sessionHistory = loadSessionHistory(current.book)
            loadingServerReadingHistory = true
            serverReadingSessions = loadServerReadingSessions(current.book.id)
            serverReadingAttempts = loadServerReadingAttempts(current.book.id)
            loadingServerReadingHistory = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background,
        contentColor = palette.content
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val groupScale = fullPlayerGroupScale(maxHeight.value, landscape = true)
            val contentPadding = (16f * groupScale).coerceAtLeast(8f).dp
            val controlGap = (4f * groupScale).coerceAtLeast(1f).dp
            val secondaryControlSize = 64.dp
            val primaryControlSize = (72f * groupScale).coerceAtLeast(64f).dp
            val titleStyle = MaterialTheme.typography.titleLarge.copy(
                fontSize = MaterialTheme.typography.titleLarge.fontSize * groupScale
            )
            Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = contentPadding, vertical = (8f * groupScale).coerceAtLeast(2f).dp),
            horizontalArrangement = Arrangement.spacedBy((20f * groupScale).coerceAtLeast(10f).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                val coverHeight = minOf(
                    maxHeight,
                    maxWidth / activeBook.coverAspectRatio.widthToHeight
                )
                CompactAudiobookCover(
                    book = activeBook,
                    coverLoader = controller::loadCover,
                    modifier = Modifier
                        .width(coverHeight * activeBook.coverAspectRatio.widthToHeight)
                        .height(coverHeight)
                        .onGloballyPositioned { coordinates ->
                            val bounds = coordinates.boundsInWindow()
                            confirmationAnchorBounds = IntRect(
                                bounds.left.roundToInt(), bounds.top.roundToInt(),
                                bounds.right.roundToInt(), bounds.bottom.roundToInt()
                            )
                        },
                    coverHeight = null,
                    onClick = { showCoverViewer = true },
                    enabled = fullPlayerActionEnabled(playerLocked)
                )
                pendingSeek?.let { transaction ->
                    AudiobookSeekConfirmationOverlay(
                        onKeepPosition = { pendingSeek = null },
                        onReturnToPrevious = {
                            current.seekToAbsolutePosition(transaction.previousPositionMs)
                            pendingSeek = null
                        },
                        onDontShowAgainChange = { dontShowAgain ->
                            confirmSeekEnabled = !dontShowAgain
                            onConfirmAudiobookSeekChange(!dontShowAgain)
                        },
                        anchorBounds = confirmationAnchorBounds,
                        placement = AudiobookSeekConfirmationPlacement.OVER_ANCHOR
                    )
                }
            }
            Column(
                modifier = Modifier.weight(0.58f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(controlGap)
            ) {
                FullPlayerHeader(
                    status = stringResource(
                        if (current.book.isDownloaded) R.string.audio_local_file else R.string.audio_stream
                    ),
                    playerLocked = playerLocked,
                    onCollapse = onCollapse,
                    onTogglePlayerLock = { controller.setPlayerLocked(!playerLocked) },
                    onClosePlayer = { closePlayer() }
                )
                Text(
                    text = current.book.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE)
                        .clickable(enabled = fullPlayerActionEnabled(playerLocked)) { onBookDetails(current.book) },
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = current.book.seriesName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { series ->
                            val index = current.book.seriesIndex?.let(::formatFullPlayerSeriesIndex)
                            if (index == null) series else "$series · #$index"
                        }
                        .orEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = fullPlayerActionEnabled(playerLocked, !current.book.seriesName.isNullOrBlank())) {
                            onBookDetails(current.book)
                        },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = MaterialTheme.typography.bodyLarge.fontSize * groupScale
                    ),
                    color = palette.secondaryContent,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = chapters.getOrNull(activeChapterIndex)?.title ?: stringResource(R.string.audio_audiobook),
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = MaterialTheme.typography.titleMedium.fontSize * groupScale
                    ),
                    color = palette.secondaryContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height((2f * groupScale).coerceAtLeast(1f).dp))
                ModernMediaSurface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Transparent,
                    tonalElevation = 0.dp
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        AudioSeekBar(
                            positionMs = overallPosition,
                            durationMs = playback.durationMs,
                            onSeeking = { isSeekingOverall = true; overallPosition = it },
                            onSeekFinished = { requestSeek(overallPosition.toLong()); isSeekingOverall = false },
                            leading = formatPlaybackTime(scaleAudioTimeMs(overallPosition.toLong(), playback.speed, scaleBySpeed)),
                            trailing = "−${formatPlaybackTime(scaleAudioTimeMs((playback.durationMs - overallPosition).toLong().coerceAtLeast(0L), playback.speed, scaleBySpeed))}",
                            label = formatFullPlayerProgressLabel(
                                stringResource(R.string.audio_book_progress),
                                absoluteProgressPercent(overallPosition.toLong(), playback.durationMs)
                            ),
                            layoutScale = groupScale,
                            description = stringResource(R.string.audio_seek_audiobook),
                            enabled = fullPlayerSeekEnabled(playerLocked, playback.durationMs > 0L),
                            testTag = "audiobook-player-landscape-book-seek"
                        )
                        AudioSeekBar(
                            positionMs = chapterPosition,
                            durationMs = (chapterEndMs - chapterStartMs).coerceAtLeast(0L),
                            onSeeking = { isSeekingChapter = true; chapterPosition = it },
                            onSeekFinished = {
                                requestSeek(chapterStartMs + chapterPosition.toLong())
                                isSeekingChapter = false
                            },
                            leading = formatPlaybackTime(scaleAudioTimeMs(chapterPosition.toLong(), playback.speed, scaleBySpeed)),
                            trailing = "−${formatPlaybackTime(scaleAudioTimeMs((chapterEndMs - chapterStartMs - chapterPosition).toLong().coerceAtLeast(0L), playback.speed, scaleBySpeed))}",
                            label = formatFullPlayerProgressLabel(
                                stringResource(R.string.audio_chapter_progress),
                                chapterProgressPercent(
                                    chapterPosition.toLong(),
                                    (chapterEndMs - chapterStartMs).coerceAtLeast(0L)
                                )
                            ),
                            layoutScale = groupScale,
                            description = stringResource(R.string.audio_seek_chapter),
                            enabled = fullPlayerSeekEnabled(playerLocked, chapterBoundsAvailable),
                            testTag = "audiobook-player-landscape-chapter-seek"
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FullPlayerIconButton(
                        icon = Icons.Default.SkipPrevious,
                        description = stringResource(R.string.audio_previous_chapter),
                        enabled = fullPlayerActionEnabled(playerLocked),
                        testTag = "audiobook-player-landscape-previous-chapter",
                        onClick = {
                            chapters.getOrNull(activeChapterIndex - 1)?.startMs?.let(current::seekToAbsolutePosition)
                        }
                    )
                    FullPlayerIconButton(
                        icon = Icons.Default.Replay10,
                        description = stringResource(R.string.audio_skip_back_seconds, skipBackSeconds),
                        enabled = fullPlayerActionEnabled(playerLocked),
                        testTag = "audiobook-player-landscape-rewind",
                        onClick = {
                            current.seekToAbsolutePosition((current.absolutePositionMs() - skipBackSeconds * 1000L).coerceAtLeast(0L))
                        },
                        onLongClick = { intervalDirection = SkipDirection.BACK }
                    )
                    ModernMediaPlayButton(
                        isPlaying = playback.isPlaying,
                        description = stringResource(
                            if (playback.isPlaying) R.string.audio_pause else R.string.audio_play
                        ),
                        onClick = { if (playback.isPlaying) current.player.pause() else current.player.play() },
                        buttonSize = primaryControlSize,
                        modifier = Modifier.size(primaryControlSize)
                    )
                    FullPlayerIconButton(
                        icon = Icons.Default.Forward30,
                        description = stringResource(R.string.audio_skip_forward_seconds, skipForwardSeconds),
                        enabled = fullPlayerActionEnabled(playerLocked),
                        testTag = "audiobook-player-landscape-forward",
                        onClick = {
                            current.seekToAbsolutePosition((current.absolutePositionMs() + skipForwardSeconds * 1000L).coerceAtMost(playback.durationMs))
                        },
                        onLongClick = { intervalDirection = SkipDirection.FORWARD }
                    )
                    FullPlayerIconButton(
                        icon = Icons.Default.SkipNext,
                        description = stringResource(R.string.audio_next_chapter),
                        enabled = fullPlayerActionEnabled(playerLocked),
                        testTag = "audiobook-player-landscape-next-chapter",
                        onClick = { chapters.getOrNull(activeChapterIndex + 1)?.startMs?.let(current::seekToAbsolutePosition) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        IconButton(
                            onClick = { showChapterList = true },
                            enabled = fullPlayerActionEnabled(playerLocked, chapters.isNotEmpty()),
                            modifier = Modifier.fillMaxWidth().height(secondaryControlSize).testTag("audiobook-player-landscape-chapter-button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.List,
                                contentDescription = stringResource(R.string.audio_chapter)
                            )
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        IconButton(
                            onClick = { showSessionHistory = true },
                            enabled = fullPlayerActionEnabled(playerLocked),
                            modifier = Modifier.fillMaxWidth().height(secondaryControlSize).testTag("audiobook-player-landscape-history-button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = stringResource(R.string.audio_session_history))
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        TextButton(
                            onClick = { speedOverlayVisible = true },
                            modifier = Modifier.fillMaxWidth().height(secondaryControlSize),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    "${formatPlaybackSpeed(playback.speed.toDouble())}×",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(stringResource(R.string.audio_speed), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        IconButton(
                            onClick = { sleepMenuExpanded = true },
                            enabled = fullPlayerActionEnabled(playerLocked),
                            modifier = Modifier.fillMaxWidth().height(secondaryControlSize).testTag("audiobook-player-landscape-sleep-button")
                        ) {
                            Icon(Icons.Default.Bedtime, contentDescription = stringResource(R.string.audio_sleep))
                        }
                        DropdownMenu(expanded = sleepMenuExpanded, onDismissRequest = { sleepMenuExpanded = false }) {
                            AudioSleepTimerOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.labelRes)) },
                                    onClick = { sleepMenuExpanded = false; controller.setSleepTimer(option) }
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        IconButton(
                            onClick = onShowPlaybackOptions,
                            enabled = fullPlayerActionEnabled(playerLocked),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(secondaryControlSize)
                                .testTag("audiobook-player-landscape-playback-options-button")
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = stringResource(R.string.settings_category_playback)
                            )
                        }
                    }
                }
                if (sleepTimer.option != AudioSleepTimerOption.OFF) {
                    Text(
                        text = stringResource(
                        R.string.audio_sleep_timer_status,
                        stringResource(sleepTimer.option.labelRes),
                        sleepTimer.remainingMs?.let(::formatPlaybackTime).orEmpty()
                    ),
                        color = palette.secondaryContent,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        }
    }
    if (speedOverlayVisible) {
        AudiobookPlaybackSpeedOverlay(
            speed = playback.speed,
            onSpeedChange = { speed -> controller.setPlaybackSpeed(current.player, speed) },
            onDismiss = { speedOverlayVisible = false }
        )
    }
    if (showSessionHistory) {
        FullPlayerSessionHistoryDialog(
            bookTitle = current.book.title,
            events = sessionHistory,
            isLoadingServerReadingHistory = loadingServerReadingHistory,
            serverReadingSessions = serverReadingSessions,
            serverReadingAttempts = serverReadingAttempts,
            onEventClick = { event ->
                current.seekToAbsolutePosition(event.positionMs)
                showSessionHistory = false
            },
            onClearClick = {
                sessionHistory = emptyList<AudiobookSessionEvent>()
                clearSessionHistory(current.book)
            },
            onCloseClick = { showSessionHistory = false }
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
    if (showCoverViewer) {
        FullScreenCoverViewer(book = activeBook, coverLoader = controller::loadCover) {
            showCoverViewer = false
        }
    }
    intervalDirection?.let { direction ->
        AlertDialog(
            onDismissRequest = { intervalDirection = null },
            title = { Text(stringResource(if (direction == SkipDirection.BACK) R.string.audio_rewind_interval else R.string.audio_forward_interval)) },
            text = {
                Column {
                    AUDIO_SKIP_SECONDS_OPTIONS.forEach { seconds ->
                        TextButton(
                            onClick = {
                                if (direction == SkipDirection.BACK) {
                                    skipBackSeconds = seconds
                                    preferences.saveAudioSkipBackSeconds(seconds)
                                } else {
                                    skipForwardSeconds = seconds
                                    preferences.saveAudioSkipForwardSeconds(seconds)
                                }
                                intervalDirection = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.audio_seconds, seconds)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { intervalDirection = null }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }
}

private enum class SkipDirection { BACK, FORWARD }

internal fun fullPlayerGroupScale(availableHeightDp: Float, landscape: Boolean): Float {
    if (!availableHeightDp.isFinite() || availableHeightDp <= 0f) return 1f
    val designHeightDp = if (landscape) 520f else 780f
    val minimumScale = if (landscape) 0.68f else 0.76f
    return (availableHeightDp / designHeightDp).coerceIn(minimumScale, 1f)
}

internal fun formatFullPlayerSeriesIndex(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

internal fun formatFullPlayerProgressLabel(label: String, percent: Float?): String =
    percent?.let {
        "$label · ${String.format(Locale.US, "%.0f", it.coerceIn(0f, 100f))}%"
    } ?: label

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FullPlayerIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .size(52.dp)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                }
            )
            .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = if (enabled) scheme.secondaryContainer else scheme.onSurface.copy(alpha = 0.12f),
        contentColor = if (enabled) scheme.onSecondaryContainer else scheme.onSurface.copy(alpha = 0.38f),
        tonalElevation = if (enabled) 1.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
internal fun AudioSeekBar(
    positionMs: Float,
    durationMs: Long,
    onSeeking: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    leading: String,
    trailing: String,
    label: String,
    layoutScale: Float,
    description: String,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val palette = fullPlayerPalette(MaterialTheme.colorScheme)
    val safeDurationMs = durationMs.coerceAtLeast(1L)
    Column(modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }) {
        val timestampStyle = MaterialTheme.typography.labelMedium.copy(
            fontSize = (MaterialTheme.typography.labelMedium.fontSize.value * layoutScale).coerceAtLeast(10f).sp
        )
        val progressLabelStyle = MaterialTheme.typography.labelSmall.copy(
            fontSize = (MaterialTheme.typography.labelSmall.fontSize.value * layoutScale).coerceAtLeast(9f).sp
        )
        Box(modifier = Modifier.fillMaxWidth().height((20f * layoutScale).coerceAtLeast(16f).dp)) {
            Text(
                leading,
                modifier = Modifier.align(Alignment.CenterStart),
                style = timestampStyle
            )
            Text(
                label,
                modifier = Modifier.align(Alignment.Center),
                style = progressLabelStyle,
                color = palette.secondaryContent
            )
            Text(
                trailing,
                modifier = Modifier.align(Alignment.CenterEnd),
                style = timestampStyle
            )
        }
        Slider(
            value = positionMs.coerceIn(0f, safeDurationMs.toFloat()),
            onValueChange = onSeeking,
            onValueChangeFinished = onSeekFinished,
            valueRange = 0f..safeDurationMs.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = palette.inactiveTrack,
                thumbColor = MaterialTheme.colorScheme.primary,
                disabledActiveTrackColor = MaterialTheme.colorScheme.primary,
                disabledInactiveTrackColor = palette.inactiveTrack,
                disabledThumbColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height((32f * layoutScale).coerceAtLeast(24f).dp)
                .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
        )
    }
}
