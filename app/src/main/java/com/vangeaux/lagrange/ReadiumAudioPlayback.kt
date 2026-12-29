package com.vangeaux.lagrange

import androidx.annotation.StringRes

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService

import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import java.io.File
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vangeaux.lagrange.provider.resolveActiveProviderAuthenticatedMediaModule
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.readium.adapter.exoplayer.audio.ExoPlayerEngineProvider
import org.readium.adapter.exoplayer.audio.ExoPlayerEngine
import org.readium.adapter.exoplayer.audio.ExoPlayerPreferences
import org.readium.adapter.exoplayer.audio.ExoPlayerSettings
import org.readium.navigator.media.audio.AudioNavigator
import org.readium.navigator.media.audio.AudioNavigatorFactory
import org.readium.navigator.media.common.DefaultMediaMetadataProvider
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.DelicateReadiumApi
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import kotlin.coroutines.resume

internal const val AUDIO_OPEN_CANCELLED_MESSAGE = "Audiobook opening was cancelled."
internal const val AUDIO_SEEK_BACK_INCREMENT_MS = 10_000L
internal const val AUDIO_SEEK_FORWARD_INCREMENT_MS = 30_000L
internal const val AUDIO_SEEK_BACK_SESSION_ACTION = "com.vangeaux.lagrange.AUDIO_SEEK_BACK_10"
internal const val AUDIO_SEEK_BACK_30_SESSION_ACTION = "com.vangeaux.lagrange.AUDIO_SEEK_BACK_30"
internal const val AUDIO_SEEK_FORWARD_SESSION_ACTION = "com.vangeaux.lagrange.AUDIO_SEEK_FORWARD_30"
private const val AUDIO_SERVICE_BIND_TIMEOUT_MILLIS = 10_000L
private const val AUDIO_ENGINE_PREPARATION_TIMEOUT_MILLIS = 30_000L
private const val READALONG_SESSION_PREFIX = "epub-readalong:"
private const val READALONG_PREVIOUS_ACTION = "com.vangeaux.lagrange.READALONG_PREVIOUS"
private const val READALONG_NEXT_ACTION = "com.vangeaux.lagrange.READALONG_NEXT"

internal val audiobookSeekBackSessionCommand = SessionCommand(
    AUDIO_SEEK_BACK_SESSION_ACTION,
    Bundle()
)
internal val audiobookAutoSeekBackSessionCommand = SessionCommand(
    AUDIO_SEEK_BACK_30_SESSION_ACTION,
    Bundle()
)
internal val audiobookSeekForwardSessionCommand = SessionCommand(
    AUDIO_SEEK_FORWARD_SESSION_ACTION,
    Bundle()
)
internal val audiobookPreviousChapterSessionCommand = SessionCommand(
    AUDIO_PREVIOUS_CHAPTER_SESSION_ACTION,
    Bundle()
)
internal val audiobookNextChapterSessionCommand = SessionCommand(
    AUDIO_NEXT_CHAPTER_SESSION_ACTION,
    Bundle()
)

private val readAlongPreviousSessionCommand = SessionCommand(READALONG_PREVIOUS_ACTION, Bundle())
private val readAlongNextSessionCommand = SessionCommand(READALONG_NEXT_ACTION, Bundle())

internal fun audiobookMedia3AudioAttributes(): AudioAttributes =
    AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
        .build()

internal fun configureAudiobookAudioFocus(
    setAudioAttributes: (AudioAttributes, Boolean) -> Unit,
    pauseForAudioInterruptions: Boolean
) {
    setAudioAttributes(
        audiobookMedia3AudioAttributes(),
        pauseForAudioInterruptions
    )
}

internal fun applyAudiobookAudioFocusPolicy(
    player: Player,
    pauseForAudioInterruptions: Boolean
) {
    (player as? ExoPlayer)?.let { exoPlayer ->
        configureAudiobookAudioFocus(
            setAudioAttributes = exoPlayer::setAudioAttributes,
            pauseForAudioInterruptions = pauseForAudioInterruptions
        )
    }
}

internal fun audiobookReadiumEngineConfiguration(): ExoPlayerEngine.Configuration =
    ExoPlayerEngine.Configuration(
        seekBackwardIncrement = 10.seconds,
        seekForwardIncrement = 30.seconds
    )

@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookMediaButtonPreferences(): List<CommandButton> = listOf(
    CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
        .setSessionCommand(audiobookSeekBackSessionCommand)
        .setDisplayName("Replay 10 seconds") // i18n-ignore: test-stable fallback without context
        .setSlots(CommandButton.SLOT_BACK)
        .build(),
    CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
        .setSessionCommand(audiobookSeekForwardSessionCommand)
        .setDisplayName("Forward 30 seconds") // i18n-ignore: test-stable fallback without context
        .setSlots(CommandButton.SLOT_FORWARD)
        .build()
)

/** Localized variant for the media notification and session surfaces; the plain form above is test-stable. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookMediaButtonPreferences(context: Context): List<CommandButton> = listOf(
    CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
        .setSessionCommand(audiobookSeekBackSessionCommand)
        .setDisplayName(context.getString(R.string.notif_audiobook_seek_back))
        .setSlots(CommandButton.SLOT_BACK)
        .build(),
    CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
        .setSessionCommand(audiobookSeekForwardSessionCommand)
        .setDisplayName(context.getString(R.string.notif_audiobook_seek_forward))
        .setSlots(CommandButton.SLOT_FORWARD)
        .build()
)

@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookAvailableSessionCommands(): SessionCommands =
    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
        .add(audiobookSeekBackSessionCommand)
        .add(audiobookAutoSeekBackSessionCommand)
        .add(audiobookSeekForwardSessionCommand)
        .add(audiobookPreviousChapterSessionCommand)
        .add(audiobookNextChapterSessionCommand)
        .apply {
            AndroidAutoSpeedController.getAllSpeedSessionCommands().forEach { add(it) }
        }
        .build()

@androidx.annotation.OptIn(UnstableApi::class)
private fun audiobookCompactViewExtras(index: Int): Bundle = Bundle().apply {
    putInt(DefaultMediaNotificationProvider.COMMAND_KEY_COMPACT_VIEW_INDEX, index)
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun publishAudiobookNotification(
    notification: Notification,
    updateNotification: (Int, Notification) -> Unit
) {
    updateNotification(
        DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID,
        notification
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookExternalPlayerCommands(
    commands: Player.Commands
): Player.Commands = commands.buildUpon()
    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
    .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
    .add(Player.COMMAND_SEEK_BACK)
    .add(Player.COMMAND_SEEK_FORWARD)
    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
    .add(Player.COMMAND_SEEK_TO_NEXT)
    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
    .build()

@androidx.annotation.OptIn(UnstableApi::class)
internal fun audiobookNotificationMediaButtons(
    playerCommands: Player.Commands,
    defaultButtons: List<CommandButton>,
    context: Context? = null
): ImmutableList<CommandButton> {
    val buttons = mutableListOf<CommandButton>()
    val seekButtons = context?.let { audiobookMediaButtonPreferences(it) }
        ?: audiobookMediaButtonPreferences()
    if (playerCommands.contains(Player.COMMAND_SEEK_BACK)) {
        buttons += seekButtons[0].withCompactViewIndex(0)
    }
    defaultButtons.firstOrNull { it.playerCommand == Player.COMMAND_PLAY_PAUSE }
        ?.let { playPause -> buttons += playPause.withCompactViewIndex(1) }
    if (playerCommands.contains(Player.COMMAND_SEEK_FORWARD)) {
        buttons += seekButtons[1].withCompactViewIndex(2)
    }
    return ImmutableList.copyOf(buttons)
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun CommandButton.withCompactViewIndex(index: Int): CommandButton =
    CommandButton.Builder(icon).apply {
        val command = sessionCommand
        if (command != null) {
            setSessionCommand(command)
        } else {
            setPlayerCommand(playerCommand)
        }
        setDisplayName(displayName)
        setEnabled(isEnabled)
        setExtras(audiobookCompactViewExtras(index))
    }.build()

@androidx.annotation.OptIn(UnstableApi::class)
private class AudiobookMediaNotificationProvider(
    context: Context
) : DefaultMediaNotificationProvider(context) {
    /** The service context is not wrapped by [AppLocale]; the application context carries its locale. */
    private val appContext: Context = context.applicationContext

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(
                    DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID,
                    appContext.getString(
                        DefaultMediaNotificationProvider.DEFAULT_CHANNEL_NAME_RESOURCE_ID
                    ),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    override fun getMediaButtons(
        mediaSession: MediaSession,
        playerCommands: Player.Commands,
        customLayout: ImmutableList<CommandButton>,
        showPauseButton: Boolean
    ): ImmutableList<CommandButton> = audiobookNotificationMediaButtons(
        playerCommands = playerCommands,
        defaultButtons = super.getMediaButtons(
            mediaSession,
            playerCommands,
            customLayout,
            showPauseButton
        ),
        context = appContext
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
private class ReadAlongMediaNotificationProvider(
    private val context: Context
) : MediaNotification.Provider {
    private val audiobookProvider = AudiobookMediaNotificationProvider(context)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    /**
     * Runs inside the playback service, which is not wrapped by [AppLocale]; the application
     * context carries the locale selected inside the app.
     */
    private val localizedContext: Context
        get() = context.applicationContext

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager?.createNotificationChannel(
                NotificationChannel(
                    EPUB_NARRATION_NOTIFICATION_CHANNEL_ID,
                    localizedContext.getString(R.string.extras_readalong_playback_channel),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = localizedContext.getString(
                        R.string.extras_readalong_playback_channel_description
                    )
                }
            )
        }
    }

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationCommitted: MediaNotification.Provider.Callback
    ): MediaNotification {
        if (!mediaSession.id.startsWith(READALONG_SESSION_PREFIX)) {
            return audiobookProvider.createNotification(
                mediaSession,
                customLayout,
                actionFactory,
                onNotificationCommitted
            )
        }

        val player = mediaSession.player
        val previous = actionFactory.createCustomAction(
            mediaSession,
            IconCompat.createWithResource(context, android.R.drawable.ic_media_previous),
            localizedContext.getString(R.string.extras_readalong_previous_sentence_cd),
            readAlongPreviousSessionCommand.customAction,
            readAlongPreviousSessionCommand.customExtras
        ).actionIntent?.takeIf { player.currentMediaItemIndex > 0 }
        val next = actionFactory.createCustomAction(
            mediaSession,
            IconCompat.createWithResource(context, android.R.drawable.ic_media_next),
            localizedContext.getString(R.string.extras_readalong_next_sentence_cd),
            readAlongNextSessionCommand.customAction,
            readAlongNextSessionCommand.customExtras
        ).actionIntent?.takeIf { player.currentMediaItemIndex + 1 < player.mediaItemCount }
        val playPause = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(
                context,
                if (player.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            localizedContext.getString(
                if (player.isPlaying) R.string.extras_readalong_pause_cd
                else R.string.extras_readalong_play_cd
            ),
            Player.COMMAND_PLAY_PAUSE
        ).actionIntent ?: error("Read-along play/pause action was unavailable")
        val close = actionFactory.createMediaAction(
            mediaSession,
            IconCompat.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
            localizedContext.getString(R.string.extras_close_narration),
            Player.COMMAND_STOP
        ).actionIntent ?: playPause
        val sessionActivity = mediaSession.sessionActivity
            ?: error("Read-along session activity was unavailable")
        val actions = EpubNarrationNotificationActions(previous, playPause, next, close)
        return MediaNotification(
            EPUB_NARRATION_NOTIFICATION_ID,
            buildEpubNarrationNotification(
                localizedContext,
                player.mediaMetadata.title?.toString()
                    ?: localizedContext.getString(R.string.extras_readalong_title),
                player.mediaMetadata.artist?.toString()
                    ?: localizedContext.getString(R.string.extras_readalong_title),
                player.isPlaying,
                sessionActivity,
                actions
            )
        )
    }

    companion object {
        fun cancelSentenceNotification(context: Context) {
            context.getSystemService(NotificationManager::class.java)
                ?.apply {
                    cancel(EPUB_NARRATION_NOTIFICATION_ID)
                    cancel(EPUB_NARRATION_MEDIA_NOTIFICATION_ID)
                }
        }
    }

    override fun handleCustomCommand(
        mediaSession: MediaSession,
        action: String,
        extras: Bundle
    ): Boolean = audiobookProvider.handleCustomCommand(mediaSession, action, extras)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        audiobookProvider.getNotificationChannelInfo()
}

@androidx.annotation.OptIn(UnstableApi::class)
private class ReadAlongMediaSessionCallback : MediaSession.Callback {
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): MediaSession.ConnectionResult {
        if (!controller.isTrusted && controller.uid != android.os.Process.myUid()) {
            return MediaSession.ConnectionResult.reject()
        }
        val commands = session.player.availableCommands.buildUpon()
            .remove(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .remove(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
            .remove(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
            .remove(Player.COMMAND_SEEK_BACK)
            .remove(Player.COMMAND_SEEK_FORWARD)
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(
                SessionCommands.Builder()
                    .add(readAlongPreviousSessionCommand)
                    .add(readAlongNextSessionCommand)
                    .build()
            )
            .setAvailablePlayerCommands(commands)
            .build()
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
    ): ListenableFuture<SessionResult> {
        val direction = when (customCommand.customAction) {
            READALONG_PREVIOUS_ACTION -> -1
            READALONG_NEXT_ACTION -> 1
            else -> return Futures.immediateFuture(
                SessionResult(SessionError(SessionError.ERROR_BAD_VALUE, "Unknown read-along action"))
            )
        }
        val player = session.player
        val wasPlaying = player.isPlaying
        val targetIndex = (player.currentMediaItemIndex + direction)
            .takeIf { it in 0 until player.mediaItemCount }
        if (targetIndex != null) {
            player.seekTo(targetIndex, 0L)
            if (wasPlaying) player.play() else player.pause()
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal class AudiobookMediaSessionCallback(
    private val appContext: Context? = null,
    private val serviceProvider: () -> ReadiumAudioPlaybackService? = { null }
) : MediaLibraryService.MediaLibrarySession.Callback {
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): MediaSession.ConnectionResult {
        if (!isAcceptedAudiobookController(session, serviceProvider(), controller)) {
            return MediaSession.ConnectionResult.reject()
        }
        // Connection can arrive after a language change; refresh the localized Auto context before
        // building the custom layout that contains playback button labels.
        serviceProvider()?.let { AndroidAutoStrings.attach(it) }
        val isAutoController = session.isAutoCompanionController(controller) ||
            session.isAutomotiveController(controller) ||
            controller.packageName in KNOWN_AUTOMOTIVE_PACKAGES ||
            serviceProvider()?.hasConnectedAndroidAutoController() == true
        val service = serviceProvider()
        val playerCommands = if (isAutoController) {
            audiobookAutoPlayerCommands(session.player.availableCommands)
        } else {
            audiobookExternalPlayerCommands(session.player.availableCommands)
        }
        val buttonPreferences = if (isAutoController) {
            val currentSpeed = service?.activeSession()?.player?.playbackParameters?.speed
                ?.takeIf { it > 0f }
                ?: appContext?.let { AppPreferencesStore(it).readAudioPlaybackSpeed() }
                ?: 1.0f
            val hasChapters = service?.activeSessionHasChapters() ?: true
            audiobookAutoMediaButtonPreferences(
                hasChapters = hasChapters,
                currentSpeed = currentSpeed
            )
        } else {
            appContext?.let { audiobookMediaButtonPreferences(it) }
                ?: audiobookMediaButtonPreferences()
        }
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(audiobookAvailableSessionCommands())
            .setAvailablePlayerCommands(playerCommands)
            .setMediaButtonPreferences(buttonPreferences)
            .setSessionExtras(androidAutoSessionExtras())
            .build()
    }

    override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
        super.onPostConnect(session, controller)
        serviceProvider()?.refreshAndroidAutoCustomLayout()
        serviceProvider()?.librarySessionPlayer?.notifyMetadataAndPositionChanged()
    }

    override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
        super.onDisconnected(session, controller)
        serviceProvider()?.refreshAndroidAutoCustomLayout()
        serviceProvider()?.librarySessionPlayer?.notifyMetadataAndPositionChanged()
    }

    override fun onMediaButtonEvent(
        session: MediaSession,
        controllerInfo: MediaSession.ControllerInfo,
        intent: Intent
    ): Boolean {
        val jumpChapters = appContext?.let {
            AppPreferencesStore(it).read().vehicleSkipButtonsJumpChapters
        }
        if (handleAndroidAutoMediaButtonEvent(session, controllerInfo, intent, jumpChapters)) {
            return true
        }
        return super.onMediaButtonEvent(session, controllerInfo, intent)
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
    ): ListenableFuture<SessionResult> =
        handleAudiobookCustomCommand(
            session = session,
            service = serviceProvider(),
            customCommand = customCommand
        ) ?: super.onCustomCommand(session, controller, customCommand, args)

    override fun onGetLibraryRoot(
        session: MediaLibraryService.MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<MediaItem>> =
        onGetAndroidAutoLibraryRoot(serviceProvider(), browser, params)

    override fun onSubscribe(
        session: MediaLibraryService.MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> =
        com.google.common.util.concurrent.Futures.immediateFuture(LibraryResult.ofVoid(params))

    override fun onGetChildren(
        session: MediaLibraryService.MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        onGetAndroidAutoChildren(serviceProvider(), browser, parentId, page, pageSize, params)

    override fun onGetItem(
        session: MediaLibraryService.MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String
    ): ListenableFuture<LibraryResult<MediaItem>> =
        onGetAndroidAutoItem(serviceProvider(), browser, mediaId)

    override fun onSearch(
        session: MediaLibraryService.MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> =
        onSearchAndroidAuto(session, serviceProvider(), browser, query, params)

    override fun onGetSearchResult(
        session: MediaLibraryService.MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: MediaLibraryService.LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        onGetAndroidAutoSearchResult(serviceProvider(), browser, query, page, pageSize, params)

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>
    ): ListenableFuture<List<MediaItem>> =
        onAddAndroidAutoMediaItems(serviceProvider(), controller, mediaItems)

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        browser: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<MediaItemsWithStartPosition> =
        onSetAndroidAutoMediaItems(serviceProvider(), browser, mediaItems, startIndex, startPositionMs)

    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo
    ): ListenableFuture<MediaItemsWithStartPosition> =
        onAndroidAutoPlaybackResumption(serviceProvider(), controller)
}

@OptIn(ExperimentalReadiumApi::class)
internal typealias BookOrbitAudioNavigator = AudioNavigator<ExoPlayerSettings, ExoPlayerPreferences>

internal data class AudiobookMediaItemSpec(
    val fileId: String,
    val streamUrl: String,
    val mimeType: String,
    val title: String,
    val artist: String?,
    val localPath: String? = null,
    val bookId: String = "",
    val libraryId: String = "",
    val albumTitle: String? = null
)

internal data class PreparedAudiobookPlaylist(
    val files: List<BookFileOption>,
    val specs: List<AudiobookMediaItemSpec>
)

internal fun prepareAudiobookPlaylist(files: List<BookFileOption>): PreparedAudiobookPlaylist {
    val tracks = AudiobookTimeline.downloadableAudioFiles(files).mapNotNull { file ->
        val fileId = file.fileId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val localPath = file.localPath?.takeIf {
            it.isContentLocator() || File(it).isFile
        }
        val streamUrl = file.book.streamUrl?.takeIf { it.isNotBlank() }
            ?: localPath
            ?: return@mapNotNull null
        val mimeType = file.format?.let(::media3AudioMimeType) ?: return@mapNotNull null
        file to AudiobookMediaItemSpec(
            fileId = file.playbackItemId ?: fileId,
            streamUrl = streamUrl,
            mimeType = mimeType,
            title = file.filename ?: file.book.title,
            artist = file.book.author,
            localPath = localPath,
            bookId = file.book.id,
            libraryId = file.book.libraryId,
            albumTitle = file.book.seriesName ?: file.book.title
        )
    }
    return PreparedAudiobookPlaylist(
        files = tracks.map { it.first },
        specs = tracks.map { it.second }
    )
}

internal fun buildAudiobookMediaItemSpecs(files: List<BookFileOption>): List<AudiobookMediaItemSpec> =
    prepareAudiobookPlaylist(files).specs

internal fun buildAudiobookMediaItems(
    files: List<BookFileOption>,
    packageName: String = "com.vangeaux.lagrange"
): List<MediaItem> =
    buildAudiobookMediaItemSpecs(files).map { spec ->
        val metadataBuilder = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(spec.title.sanitizeAudiobookTitle())
            .setArtist(spec.artist)
            .setAlbumTitle(spec.albumTitle)
        if (spec.bookId.isNotBlank()) {
            metadataBuilder.setArtworkUri(
                androidAutoCoverUri(packageName, spec.bookId, spec.libraryId)
            )
        }
        MediaItem.Builder()
            .setMediaId(spec.fileId)
            .setUri(
                spec.localPath?.let { locator ->
                    if (locator.isContentLocator()) Uri.parse(locator) else Uri.fromFile(File(locator))
                } ?: Uri.parse(spec.streamUrl)
            )
            .setMimeType(spec.mimeType)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

internal fun resolveAbsolutePositionMs(
    audioFiles: List<BookFileOption>,
    currentFileId: String?,
    currentFilePositionMs: Long
): Long {
    val playableFiles = AudiobookTimeline.playbackAudioFiles(audioFiles)
    val fileId = currentFileId ?: return currentFilePositionMs.coerceAtLeast(0L)
    return AudiobookTimeline.fileRelativeToAbsolute(playableFiles, fileId, currentFilePositionMs)
        ?: currentFilePositionMs.coerceAtLeast(0L)
}

internal fun resolveAudioProgressPosition(
    audioFiles: List<BookFileOption>,
    currentPlaybackItemId: String?,
    currentTrackPositionMs: Long
): AudioProgressPosition {
    val playableFiles = AudiobookTimeline.playbackAudioFiles(audioFiles)
    val index = playableFiles.indexOfFirst {
        (it.playbackItemId ?: it.fileId) == currentPlaybackItemId
    }
    val track = playableFiles.getOrNull(index)
    val trackIndex = track?.audioTrackIndex ?: index.takeIf { it >= 0 } ?: 0
    val localPosition = currentTrackPositionMs.coerceAtLeast(0L)
    val absolutePosition = resolveAbsolutePositionMs(playableFiles, currentPlaybackItemId, localPosition)
    return AudioProgressPosition(absolutePosition, trackIndex, localPosition)
}

internal fun resolveTotalDurationMs(
    audioFiles: List<BookFileOption>,
    fallbackDurationMs: Long,
    serverAggregateDurationMs: Long? = null
): Long {
    serverAggregateDurationMs?.takeIf { it > 0L }?.let { return it }
    val playableFiles = AudiobookTimeline.playbackAudioFiles(audioFiles)
    return AudiobookTimeline.totalDurationMs(playableFiles) ?: fallbackDurationMs.coerceAtLeast(0L)
}

internal fun resolveSeekTarget(
    audioFiles: List<BookFileOption>,
    absolutePositionMs: Long
): AudiobookTimelinePosition? {
    val playableFiles = AudiobookTimeline.playbackAudioFiles(audioFiles)
    if (playableFiles.size < 2) return null
    return AudiobookTimeline.absoluteToPosition(playableFiles, absolutePositionMs)
}

internal fun resolvePlayerSeekTarget(
    audioFiles: List<BookFileOption>,
    mediaItemIds: List<String>,
    absolutePositionMs: Long
): AudiobookTimelinePosition? {
    val target = resolveSeekTarget(audioFiles, absolutePositionMs) ?: return null
    val mediaItemIndex = mediaItemIds.indexOf(target.playbackItemId)
    return target.takeIf { mediaItemIndex >= 0 }?.copy(fileIndex = mediaItemIndex)
}

internal fun resolveInitialAudiobookPosition(
    audioFiles: List<BookFileOption>,
    book: BookSummary,
    initialPositionMs: Long
): AudiobookTimelinePosition? {
    val playableFiles = AudiobookTimeline.playbackAudioFiles(audioFiles)
    return book.audioProgressPosition?.let {
        AudiobookTimeline.fromAudioProgressPosition(playableFiles, it)
    } ?: AudiobookTimeline.absoluteToPosition(playableFiles, initialPositionMs)
}

internal fun hasSameAudiobookPlaybackManifest(
    existing: List<BookFileOption>,
    requested: List<BookFileOption>
): Boolean = existing.map { it.playbackItemId ?: it.fileId } ==
    requested.map { it.playbackItemId ?: it.fileId }

internal fun resolveInitialAudiobookMediaItemIndex(
    mediaItemIds: List<String>,
    initialFileId: String?
): Int = mediaItemIds.indexOf(initialFileId).let { index ->
    if (index >= 0) index else 0
}

internal fun shouldUseSingleFileAudioEngine(
    localFileAvailable: Boolean,
    audiobookFileCount: Int
): Boolean = localFileAvailable && audiobookFileCount < 2

internal fun shouldUsePlaylistMedia3Audio(preparedAudioFileCount: Int): Boolean =
    preparedAudioFileCount > 0

internal fun activeBookSummaryForActiveFile(
    book: BookSummary,
    audioFiles: List<BookFileOption>,
    currentFileId: String?
): BookSummary {
    val activeFile = AudiobookTimeline.playbackAudioFiles(audioFiles)
        .firstOrNull { (it.playbackItemId ?: it.fileId) == currentFileId }
        ?: return book
    return book.copy(
        fileId = activeFile.book.fileId,
        streamUrl = activeFile.book.streamUrl,
        downloadUrl = activeFile.book.downloadUrl,
        format = activeFile.book.format,
        localPath = activeFile.book.localPath,
        audioAssetId = activeFile.book.audioAssetId,
        audioManifestRevision = activeFile.book.audioManifestRevision,
        coverUrl = activeFile.book.coverUrl ?: book.coverUrl,
        audiobookCoverUrl = activeFile.book.audiobookCoverUrl ?: book.audiobookCoverUrl,
        coverAspectRatio = if (book.mediaKind == MediaKind.AUDIO || activeFile.mediaKind == MediaKind.AUDIO) {
            CoverAspectRatio.SQUARE
        } else {
            activeFile.book.coverAspectRatio
        }
    )
}

internal fun absoluteProgressPercent(absolutePositionMs: Long, totalDurationMs: Long): Float? {
    if (totalDurationMs <= 0L) return null
    return ((absolutePositionMs.coerceAtLeast(0L).toDouble() / totalDurationMs.toDouble()) * 100.0)
        .coerceIn(0.0, 100.0)
        .toFloat()
}

internal fun chapterProgressPercent(positionMs: Long, chapterDurationMs: Long): Float? =
    absoluteProgressPercent(positionMs, chapterDurationMs)

@UnstableApi
internal suspend fun openDirectMedia3Audio(
    application: Application,
    book: BookSummary,
    streamUrl: String?,
    initialPositionMs: Long,
    audioFiles: List<BookFileOption> = emptyList(),
    pauseForAudioInterruptions: Boolean = true,
    headersProvider: suspend (AbsoluteUrl) -> Map<String, String>,
    recoverAuthentication: suspend () -> Boolean
): ReadiumAudioOpenResult {
    val playlistItems = buildAudiobookMediaItems(audioFiles, application.packageName)
    if (shouldUsePlaylistMedia3Audio(playlistItems.size)) {
        val initialPlaylistPosition = resolveInitialAudiobookPosition(audioFiles, book, initialPositionMs)
        return preparePlaylistMedia3Audio(
            application = application,
            mediaItems = playlistItems,
            initialFileId = book.fileId,
            initialFileIndex = initialPlaylistPosition?.fileIndex,
            initialPositionMs = initialPlaylistPosition?.positionMs ?: initialPositionMs,
            pauseForAudioInterruptions = pauseForAudioInterruptions,
            headersProvider = headersProvider,
            recoverAuthentication = recoverAuthentication
        )
    }
    val url = streamUrl?.takeIf { it.isNotBlank() }
        ?: return ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_no_local_file)
        )
    val mimeType = book.format?.let(::media3AudioMimeType)
        ?: return ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_format_unsupported)
        )
    return prepareDirectMedia3Audio(
        application = application,
        book = book,
        streamUrl = url,
        mimeType = mimeType,
        initialPositionMs = initialPositionMs,
        pauseForAudioInterruptions = pauseForAudioInterruptions,
        headersProvider = headersProvider,
        recoverAuthentication = recoverAuthentication
    )
}

@UnstableApi
private suspend fun preparePlaylistMedia3Audio(
    application: Application,
    mediaItems: List<MediaItem>,
    initialFileId: String?,
    initialFileIndex: Int?,
    initialPositionMs: Long,
    pauseForAudioInterruptions: Boolean,
    headersProvider: suspend (AbsoluteUrl) -> Map<String, String>,
    recoverAuthentication: suspend () -> Boolean
): ReadiumAudioOpenResult = withContext(Dispatchers.Main.immediate) {
    val player = ExoPlayer.Builder(application)
        .setAudioAttributes(audiobookMedia3AudioAttributes(), pauseForAudioInterruptions)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(AUDIO_SEEK_BACK_INCREMENT_MS)
        .setSeekForwardIncrementMs(AUDIO_SEEK_FORWARD_INCREMENT_MS)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(application).setDataSourceFactory(
                DefaultDataSource.Factory(
                    application,
                    AuthenticatedMedia3HttpDataSourceFactory(
                        headersProvider = headersProvider,
                        recoverAuthentication = recoverAuthentication
                    )
                )
            )
        )
        .build()
    val initialIndex = initialFileIndex?.takeIf { it in mediaItems.indices }
        ?: resolveInitialAudiobookMediaItemIndex(mediaItems.map { it.mediaId }, initialFileId)
    player.setMediaItems(mediaItems, initialIndex, initialPositionMs.coerceAtLeast(0L))
    player.prepare()

    try {
        val playbackError = awaitMedia3Ready(player)
        if (playbackError == null) {
            ReadiumAudioOpenResult.Opened(AudioPlaybackEngine.DirectMedia3(player))
        } else {
            player.release()
            ReadiumAudioOpenResult.Error(
                application.getString(
                    R.string.notif_audiobook_media3_open_failed,
                    playbackError.errorCodeName
                )
            )
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        player.release()
        throw cancelled
    } catch (error: Throwable) {
        player.release()
        throw error
    }
}

@UnstableApi
private suspend fun prepareDirectMedia3Audio(
    application: Application,
    book: BookSummary,
    streamUrl: String,
    mimeType: String,
    initialPositionMs: Long,
    pauseForAudioInterruptions: Boolean,
    headersProvider: suspend (AbsoluteUrl) -> Map<String, String>,
    recoverAuthentication: suspend () -> Boolean
): ReadiumAudioOpenResult = withContext(Dispatchers.Main.immediate) {
    val player = ExoPlayer.Builder(application)
        .setAudioAttributes(audiobookMedia3AudioAttributes(), pauseForAudioInterruptions)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(AUDIO_SEEK_BACK_INCREMENT_MS)
        .setSeekForwardIncrementMs(AUDIO_SEEK_FORWARD_INCREMENT_MS)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(application).setDataSourceFactory(
                AuthenticatedMedia3HttpDataSourceFactory(
                    headersProvider = headersProvider,
                    recoverAuthentication = recoverAuthentication
                )
            )
        )
        .build()
    val metadataBuilder = androidx.media3.common.MediaMetadata.Builder()
        .setTitle(book.title.sanitizeAudiobookTitle())
        .setArtist(book.author)
        .setAlbumTitle(book.seriesName ?: book.title)
    if (book.id.isNotBlank()) {
        metadataBuilder.setArtworkUri(
            androidAutoCoverUri(application.packageName, book.id, book.libraryId)
        )
    }
    val mediaItem = MediaItem.Builder()
        .setMediaId(book.fileId ?: book.id)
        .setUri(streamUrl)
        .setMimeType(mimeType)
        .setMediaMetadata(metadataBuilder.build())
        .build()
    player.setMediaItem(mediaItem)
    player.seekTo(initialPositionMs.coerceAtLeast(0L))
    player.prepare()

    try {
        val playbackError = awaitMedia3Ready(player)
        if (playbackError == null) {
            ReadiumAudioOpenResult.Opened(AudioPlaybackEngine.DirectMedia3(player))
        } else {
            player.release()
            ReadiumAudioOpenResult.Error(
                application.getString(
                    R.string.notif_audiobook_media3_open_failed,
                    playbackError.errorCodeName
                )
            )
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        player.release()
        throw cancelled
    } catch (error: Throwable) {
        player.release()
        throw error
    }
}

private suspend fun awaitMedia3Ready(player: Player): PlaybackException? {
    player.playerError?.let { return it }
    if (player.playbackState == Player.STATE_READY) return null
    return suspendCancellableCoroutine { continuation ->
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && continuation.isActive) {
                    player.removeListener(this)
                    continuation.resume(null)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (continuation.isActive) {
                    player.removeListener(this)
                    continuation.resume(error)
                }
            }
        }
        player.addListener(listener)
        player.playerError?.let { error ->
            if (continuation.isActive) {
                player.removeListener(listener)
                continuation.resume(error)
            }
        }
        if (player.playbackState == Player.STATE_READY && continuation.isActive) {
            player.removeListener(listener)
            continuation.resume(null)
        }
        continuation.invokeOnCancellation {
            player.removeListener(listener)
        }
    }
}

internal data class AudioBookDetailRequest(
    val sequence: Long,
    val book: BookSummary,
    val openSessionHistory: Boolean = false
)

internal data class AudioFullPlayerRequest(
    val sequence: Long,
    val book: BookSummary
)

internal enum class AudioSleepTimerOption(
    val label: String,
    @StringRes val labelRes: Int,
    val durationMs: Long?
) {
    OFF("Off", R.string.audio_sleep_off, null),
    END_OF_CHAPTER("End of chapter", R.string.audio_sleep_end_of_chapter, null),
    FIFTEEN_MINUTES("15 minutes", R.string.audio_sleep_15m, 15 * 60_000L),
    THIRTY_MINUTES("30 minutes", R.string.audio_sleep_30m, 30 * 60_000L),
    FORTY_FIVE_MINUTES("45 minutes", R.string.audio_sleep_45m, 45 * 60_000L),
    SIXTY_MINUTES("60 minutes", R.string.audio_sleep_60m, 60 * 60_000L)
}

internal data class AudioSleepTimerState(
    val option: AudioSleepTimerOption = AudioSleepTimerOption.OFF,
    val remainingMs: Long? = null
)

internal enum class AudioPlaybackPreparationState {
    IDLE,
    PREPARING
}

internal data class AudioPreparingSession(
    val book: BookSummary,
    val launchMode: ReaderLaunchMode
)

internal fun readiumAudioMediaType(filenameOrFormat: String): MediaType? {
    val normalized = filenameOrFormat.trim().lowercase()
    val extension = normalized.substringAfterLast('.').substringAfterLast('/')
    return when (extension) {
        "m4a", "m4b", "mp4" -> MediaType.MP4
        "mp3", "mpeg" -> MediaType.MP3
        "aac" -> MediaType.AAC
        "aif", "aiff" -> MediaType.AIFF
        "flac" -> MediaType.FLAC
        "ogg", "oga" -> MediaType.OGG
        "opus" -> MediaType.OPUS
        "wav" -> MediaType.WAV
        "webm" -> MediaType.WEBM_AUDIO
        "x-m4b" -> MediaType.MP4
        else -> null
    }
}

internal fun media3AudioMimeType(filenameOrFormat: String): String? {
    val normalized = filenameOrFormat.trim().lowercase()
    val extension = normalized.substringAfterLast('.').substringAfterLast('/')
    return when (extension) {
        "m4a", "m4b", "mp4", "x-m4b" -> MimeTypes.AUDIO_MP4
        "mp3", "mpeg" -> MimeTypes.AUDIO_MPEG
        "aac" -> MimeTypes.AUDIO_AAC
        "aif", "aiff" -> "audio/aiff"
        "flac" -> MimeTypes.AUDIO_FLAC
        "ogg", "oga" -> MimeTypes.AUDIO_OGG
        "opus" -> MimeTypes.AUDIO_OPUS
        "wav" -> MimeTypes.AUDIO_WAV
        "webm" -> MimeTypes.AUDIO_WEBM
        else -> null
    }
}

@OptIn(ExperimentalReadiumApi::class)
internal sealed interface AudioPlaybackEngine {
    val player: Player
    fun close()

    data class Readium(
        val publication: Publication,
        val navigator: BookOrbitAudioNavigator,
        override val player: Player
    ) : AudioPlaybackEngine {
        override fun close() {
            navigator.close()
            publication.close()
        }
    }

    data class DirectMedia3(
        override val player: ExoPlayer
    ) : AudioPlaybackEngine {
        override fun close() {
            player.release()
        }
    }
}

@OptIn(ExperimentalReadiumApi::class)
internal sealed interface ReadiumAudioOpenResult {
    data class Opened(
        val engine: AudioPlaybackEngine
    ) : ReadiumAudioOpenResult

    data class Error(val message: String) : ReadiumAudioOpenResult
}

@OptIn(ExperimentalReadiumApi::class, DelicateReadiumApi::class)
internal suspend fun openReadiumAudio(
    application: Application,
    book: BookSummary,
    file: File? = null,
    initialPositionMs: Long,
    pauseForAudioInterruptions: Boolean = true,
    httpClient: HttpClient = DefaultHttpClient()
): ReadiumAudioOpenResult = withContext(Dispatchers.IO) {
    val localFile = file?.takeIf { it.isFile && it.length() > 0L }
    if (localFile == null) {
        return@withContext ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_file_unavailable)
        )
    }
    val mediaType = book.format?.let(::readiumAudioMediaType)
        ?: localFile.name.let(::readiumAudioMediaType)
        ?: return@withContext ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_format_unsupported)
        )
    val assetRetriever = AssetRetriever(application.contentResolver, httpClient)
    val asset = assetRetriever.retrieve(localFile, mediaType).getOrNull()
        ?: return@withContext ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_read_failed)
        )
    val parser = DefaultPublicationParser(
        context = application,
        httpClient = httpClient,
        assetRetriever = assetRetriever,
        pdfFactory = null
    )
    val publication = PublicationOpener(parser).open(
        asset = asset,
        allowUserInteraction = false
    ).getOrNull()
        ?: return@withContext ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_open_failed)
        )
    if (!publication.conformsTo(Publication.Profile.AUDIOBOOK)) {
        publication.close()
        return@withContext ReadiumAudioOpenResult.Error(
            application.getString(R.string.notif_audiobook_unrecognized)
        )
    }

    // Readium's ExoPlayer adapter creates a main-looper Player. Media3 requires every
    // subsequent configuration call to run on that same thread.
    try {
        withContext(Dispatchers.Main.immediate) main@{
            val engineProvider = ExoPlayerEngineProvider(
                application = application,
                metadataProvider = DefaultMediaMetadataProvider(
                    title = book.title.sanitizeAudiobookTitle(),
                    author = book.author
                ),
                configuration = audiobookReadiumEngineConfiguration()
            )
            val factory = AudioNavigatorFactory(publication, engineProvider)
                ?: run {
                    publication.close()
                    return@main ReadiumAudioOpenResult.Error(
                        application.getString(R.string.notif_audiobook_prepare_failed)
                    )
                }
            val initialLocator = publication.readingOrder.firstOrNull()
                ?.let(publication::locatorFromLink)
                ?.copyWithLocations(fragments = listOf("t=${initialPositionMs.coerceAtLeast(0L).milliseconds.inWholeSeconds}"))
            val navigator = factory.createNavigator(
                initialLocator = initialLocator,
                initialPreferences = ExoPlayerPreferences()
            ).getOrNull()
                ?: run {
                    publication.close()
                    return@main ReadiumAudioOpenResult.Error(
                        application.getString(R.string.notif_audiobook_initialize_failed)
                    )
                }
            val player = navigator.asMedia3Player()
            (player as? ExoPlayer)?.apply {
                applyAudiobookAudioFocusPolicy(this, pauseForAudioInterruptions)
                setHandleAudioBecomingNoisy(true)
            }
            ReadiumAudioOpenResult.Opened(
                AudioPlaybackEngine.Readium(
                    publication = publication,
                    navigator = navigator,
                    player = player
                )
            )
        }
    } catch (error: Throwable) {
        withContext(NonCancellable) {
            runCatching {
                publication.close()
            }
        }
        throw error
    }
}

private const val AUDIO_READER_LEASE = "audiobook-playback"
private const val AUDIO_PREPARATION_READER_LEASE = "audiobook-preparation"
private const val READ_ALONG_READER_LEASE = "epub-read-along"

internal data class AudioReaderLeaseSpec(
    val ownerId: String,
    val fileId: String?,
    val localPath: String?
)

internal fun audioReaderLeaseSpecs(
    ownerPrefix: String,
    book: BookSummary,
    audioFiles: List<BookFileOption>,
    singleFileOverride: File? = null
): List<AudioReaderLeaseSpec> {
    val books = audioFiles.map { it.book }.ifEmpty { listOf(book) }
    return books.mapIndexed { index, activeBook ->
        AudioReaderLeaseSpec(
            ownerId = "$ownerPrefix:$index",
            fileId = activeBook.fileId ?: book.fileId,
            localPath = if (books.size == 1) {
                singleFileOverride?.absolutePath ?: activeBook.localPath ?: book.localPath
            } else {
                activeBook.localPath
            }
        )
    }
}

internal inline fun closeReaderResourceBeforeLeaseWake(
    closeResource: () -> Unit,
    releaseLease: () -> Unit
) {
    try {
        closeResource()
    } finally {
        releaseLease()
    }
}

@OptIn(ExperimentalReadiumApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ReadiumAudioPlaybackService : MediaLibraryService() {
    private val diagnostics by lazy { AudiobookPlaybackDiagnostics.Sink(this) }
    private var diagnosticsSessionGeneration = 0L
    private var diagnosticsHeartbeatJob: Job? = null
    internal data class Session(
        val book: BookSummary,
        val launchMode: ReaderLaunchMode,
        val engine: AudioPlaybackEngine,
        val mediaSession: MediaSession,
        val audioFiles: List<BookFileOption> = emptyList(),
        val aggregateDurationMs: Long? = null,
        @Volatile var cachedCoverBytes: ByteArray? = null
    ) {
        val player: Player
            get() = engine.player

        fun currentFileId(): String? =
            player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: book.fileId

        fun activeBookSummary(): BookSummary =
            activeBookSummaryForActiveFile(book, audioFiles, currentFileId())
                .copy(coverAspectRatio = CoverAspectRatio.SQUARE)

        fun currentPlaybackSpeed(): Float =
            player.playbackParameters.speed.takeIf { it.isFinite() && it > 0f } ?: 1.0f

        fun currentFilePositionMs(): Long = player.currentPosition.coerceAtLeast(0L)

        fun totalDurationMs(): Long = resolveTotalDurationMs(
            audioFiles,
            player.duration,
            aggregateDurationMs
        )

        fun absolutePositionMs(): Long =
            resolveAbsolutePositionMs(audioFiles, currentFileId(), currentFilePositionMs())

        fun audioProgressPosition(): AudioProgressPosition =
            resolveAudioProgressPosition(audioFiles, currentFileId(), currentFilePositionMs())

        fun effectivePositionMs(scaleBySpeed: Boolean): Long =
            scaleAudioTimeMs(absolutePositionMs(), currentPlaybackSpeed(), scaleBySpeed)

        fun effectiveTotalDurationMs(scaleBySpeed: Boolean): Long =
            scaleAudioTimeMs(totalDurationMs(), currentPlaybackSpeed(), scaleBySpeed)

        fun effectiveRemainingMs(scaleBySpeed: Boolean): Long {
            val rem = (totalDurationMs() - absolutePositionMs()).coerceAtLeast(0L)
            return scaleAudioTimeMs(rem, currentPlaybackSpeed(), scaleBySpeed)
        }

        fun seekToAbsolutePosition(ms: Long) {
            if (audioFiles.size < 2) {
                player.seekTo(ms.coerceAtLeast(0L))
                return
            }
            val mediaItemIds = (0 until player.mediaItemCount).map { index ->
                player.getMediaItemAt(index).mediaId
            }
            resolvePlayerSeekTarget(audioFiles, mediaItemIds, ms)?.let { target ->
                player.seekTo(target.fileIndex, target.positionMs)
            }
        }
    }

    internal val libraryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mediaSessionCallback by lazy {
        AudiobookMediaSessionCallback(applicationContext) { this }
    }
    private var idlePlayer: ExoPlayer? = null
    internal var librarySessionPlayer: LagrangeLibrarySessionPlayer? = null
    internal var mediaLibrarySession: MediaLibrarySession? = null

    private fun ensureLibrarySession(): MediaLibrarySession {
        mediaLibrarySession?.let { return it }
        val fallbackPlayer = idlePlayer ?: ExoPlayer.Builder(applicationContext)
            .setAudioAttributes(audiobookMedia3AudioAttributes(), true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(AUDIO_SEEK_BACK_INCREMENT_MS)
            .setSeekForwardIncrementMs(AUDIO_SEEK_FORWARD_INCREMENT_MS)
            .build()
            .also { idlePlayer = it }
        val forwarding = LagrangeLibrarySessionPlayer(
            fallbackPlayer,
            ::activeFallbackMediaMetadata,
            sessionProvider = ::activeSession,
            scaleBySpeedProvider = {
                AppPreferencesStore(applicationContext).read().scaleProgressByPlaybackSpeed
            },
            isAutoConnectedProvider = ::hasConnectedAndroidAutoController,
            contextProvider = ::getApplicationContext,
            timelineByChapterProvider = {
                AppPreferencesStore(applicationContext).read().androidAutoTimelineByChapter
            },
            vehicleSkipChaptersProvider = {
                AppPreferencesStore(applicationContext).read().vehicleSkipButtonsJumpChapters
            }
        ).also {
            librarySessionPlayer = it
        }
        return MediaLibrarySession.Builder(this, forwarding, mediaSessionCallback)
            .setId(LIBRARY_SESSION_ID)
            .setSessionActivity(createSessionActivityIntent())
            .setSessionExtras(androidAutoSessionExtras())
            .setMediaButtonPreferences(audiobookMediaButtonPreferences(applicationContext))
            .build()
            .also { created ->
                mediaLibrarySession = created
                addSession(created)
                diagnostics.write(
                    diagnosticsSessionGeneration,
                    "library_session_registered",
                    mapOf(
                        "isSessionAdded" to isSessionAdded(created),
                        "sessionCount" to getSessions().size
                    )
                )
            }
    }

    internal fun activeFallbackMediaMetadata(): androidx.media3.common.MediaMetadata? =
        buildActiveSessionFallbackMediaMetadata(binder.session.value, packageName)

    private fun createSessionActivityIntent(): PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this@ReadiumAudioPlaybackService, MainActivity::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getActivity(applicationContext, 0, intent, flags)
    }

    internal fun activeSession(): Session? = binder.session.value

    internal inner class Binder : android.os.Binder() {
        private val mutableSession = MutableStateFlow<Session?>(null)
        val session: StateFlow<Session?> = mutableSession.asStateFlow()
        private var mediaOverlaySession: MediaSession? = null

        fun openSession(
            book: BookSummary,
            launchMode: ReaderLaunchMode,
            engine: AudioPlaybackEngine,
            audioFiles: List<BookFileOption> = emptyList(),
            aggregateDurationMs: Long? = null
        ): Session {
            closeSession()
            val readerLeases = audioReaderLeaseSpecs(
                AUDIO_READER_LEASE,
                book,
                audioFiles
            )
            try {
                val librarySession = ensureLibrarySession()
                val wrappedPlayer = LagrangeLibrarySessionPlayer(
                    engine.player,
                    ::activeFallbackMediaMetadata,
                    sessionProvider = ::activeSession,
                    scaleBySpeedProvider = {
                        AppPreferencesStore(applicationContext).read().scaleProgressByPlaybackSpeed
                    },
                    isAutoConnectedProvider = ::hasConnectedAndroidAutoController,
                    contextProvider = ::getApplicationContext,
                    timelineByChapterProvider = {
                    AppPreferencesStore(applicationContext).read().androidAutoTimelineByChapter
                    },
                    vehicleSkipChaptersProvider = {
                        AppPreferencesStore(applicationContext).read().vehicleSkipButtonsJumpChapters
                    }
                )
                wrappedPlayer.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        logDiagnosticsSnapshot("is_playing_changed", wrappedPlayer)
                        this@ReadiumAudioPlaybackService.triggerNotificationUpdate()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        logDiagnosticsSnapshot("playback_state_changed", wrappedPlayer)
                        this@ReadiumAudioPlaybackService.triggerNotificationUpdate()
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        logDiagnosticsSnapshot("play_when_ready_changed", wrappedPlayer, reason)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        logDiagnosticsSnapshot("player_error", wrappedPlayer, errorCode = error.errorCode)
                    }

                    override fun onPlaybackParametersChanged(
                        playbackParameters: androidx.media3.common.PlaybackParameters
                    ) {
                        librarySessionPlayer?.notifyTimelineAndMetadataChanged()
                        refreshAndroidAutoCustomLayout(engine.player.playbackParameters.speed)
                    }
                })
                val session = Session(
                    book,
                    launchMode,
                    engine,
                    librarySession,
                    audioFiles,
                    aggregateDurationMs
                )
                mutableSession.value = session
                diagnosticsSessionGeneration += 1L
                logDiagnosticsSnapshot("session_open", wrappedPlayer)
                startDiagnosticsHeartbeat()
                librarySessionPlayer = wrappedPlayer
                librarySession.setPlayer(wrappedPlayer)
                wrappedPlayer.notifyTimelineAndMetadataChanged()
                val currentSpeed = engine.player.playbackParameters.speed.takeIf { it > 0f }
                    ?: AppPreferencesStore(applicationContext).readAudioPlaybackSpeed()
                val hasChapters = book.audioChapters.isNotEmpty() || audioFiles.size > 1
                refreshAndroidAutoCustomLayout(currentSpeed, hasChaptersOverride = hasChapters)
                grantBookCoverPermissions(this@ReadiumAudioPlaybackService, book)
                mediaLibrarySession?.notifyChildrenChanged(ANDROID_AUTO_TAB_CONTINUE_ID, Int.MAX_VALUE, null)
                mediaLibrarySession?.notifyChildrenChanged(ANDROID_AUTO_ACTIVE_CHAPTERS_ID, Int.MAX_VALUE, null)
                return session.also {
                    refreshAndroidAutoCustomLayout(currentSpeed, hasChaptersOverride = hasChapters)
                    libraryScope.launch {
                        delay(500)
                        if (mutableSession.value === session) {
                            triggerNotificationUpdate()
                        }
                    }
                    preloadSessionCoverBytes(this@ReadiumAudioPlaybackService, session) {
                        mutableSession.value === session
                    }
                    readerLeases.forEach { lease ->
                        LocalBookReaderLeaseStore(applicationContext).acquire(
                            ownerId = lease.ownerId,
                            serverUrl = "",
                            fileId = lease.fileId,
                            localPath = lease.localPath
                        )
                    }
                }
            } catch (error: Throwable) {
                mutableSession.value = null
                readerLeases.forEach { lease ->
                    LocalBookReaderLeaseStore(applicationContext).release(lease.ownerId)
                }
                throw error
            }
        }

        fun closeSession() {
            mutableSession.value?.let { current ->
                diagnostics.write(diagnosticsSessionGeneration, "session_close")
                idlePlayer?.let { fallback ->
                    fallback.clearMediaItems()
                    val wrappedFallback = LagrangeLibrarySessionPlayer(
                        fallback,
                        ::activeFallbackMediaMetadata,
                        sessionProvider = ::activeSession,
                        scaleBySpeedProvider = {
                            AppPreferencesStore(applicationContext).read().scaleProgressByPlaybackSpeed
                        }
                    )
                    librarySessionPlayer = wrappedFallback
                    mediaLibrarySession?.setPlayer(wrappedFallback)
                    refreshAndroidAutoCustomLayout()
                }
                mutableSession.value = null
                closeReaderResourceBeforeLeaseWake(
                    closeResource = {
                        current.engine.close()
                    },
                    releaseLease = {
                        audioReaderLeaseSpecs(
                            AUDIO_READER_LEASE,
                            current.book,
                            current.audioFiles
                        ).forEach { lease ->
                            LocalBookReaderLeaseStore(applicationContext).release(lease.ownerId)
                        }
                    }
                )
            }
        }

        fun openMediaOverlaySession(book: BookSummary, player: Player) {
            closeMediaOverlaySession(stopServiceIfIdle = false)
            val createdSession = MediaSession.Builder(applicationContext, player)
                .setId("epub-readalong:${book.libraryId}:${book.id}:${book.fileId.orEmpty()}")
                .setSessionActivity(createSessionActivityIntent())
                .setCallback(ReadAlongMediaSessionCallback())
                .build()
            addSession(createdSession)
            mediaOverlaySession = createdSession
            LocalBookReaderLeaseStore(applicationContext).acquire(
                ownerId = READ_ALONG_READER_LEASE,
                serverUrl = "",
                fileId = book.fileId,
                localPath = book.localPath
            )
        }

        fun closeMediaOverlaySession(stopServiceIfIdle: Boolean = true) {
            ReadAlongMediaNotificationProvider.cancelSentenceNotification(applicationContext)
            val closingSession = mediaOverlaySession
            mediaOverlaySession = null
            closeReaderResourceBeforeLeaseWake(
                closeResource = {
                    val closingPlayer = closingSession?.player
                    try {
                        closingSession?.release()
                    } finally {
                        closingPlayer?.release()
                    }
                },
                releaseLease = {
                    LocalBookReaderLeaseStore(applicationContext).release(
                        READ_ALONG_READER_LEASE
                    )
                }
            )
            if (stopServiceIfIdle && mutableSession.value == null) {
                ServiceCompat.stopForeground(
                    this@ReadiumAudioPlaybackService,
                    ServiceCompat.STOP_FOREGROUND_REMOVE
                )
                this@ReadiumAudioPlaybackService.stopSelf()
            }
        }

        fun activeMediaSession(): MediaSession? = mediaOverlaySession ?: mutableSession.value?.mediaSession

        internal fun librarySessionIsRegistered(): Boolean =
            mediaLibrarySession?.let(::isSessionAdded) == true

        internal fun serviceSessionCount(): Int = getSessions().size

        internal fun servicePlaybackOngoing(): Boolean = isPlaybackOngoing

        fun mediaOverlayPlayer(): Player? = mediaOverlaySession?.player

        fun promotePreviewSession(): Session? {
            val current = mutableSession.value ?: return null
            if (current.launchMode != ReaderLaunchMode.PREVIEW) return current
            return current.copy(launchMode = ReaderLaunchMode.NORMAL).also { promoted ->
                mutableSession.value = promoted
            }
        }

        fun stop() {
            closeSession()
            closeMediaOverlaySession(stopServiceIfIdle = false)
            ServiceCompat.stopForeground(
                this@ReadiumAudioPlaybackService,
                ServiceCompat.STOP_FOREGROUND_REMOVE
            )
            this@ReadiumAudioPlaybackService.stopSelf()
        }
    }

    private val binder by lazy { Binder() }

    override fun onCreate() {
        super.onCreate()
        diagnostics.write(diagnosticsSessionGeneration, "service_create")
        // Android Auto custom-layout buttons are built while the library session is created below.
        // Attach the localized context before that, otherwise "Previous chapter", "Next chapter"
        // and "Playback speed (...)" are created with the English fallbacks.
        AndroidAutoStrings.attach(this)
        setMediaNotificationProvider(ReadAlongMediaNotificationProvider(this))
        ensureLibrarySession()
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == SERVICE_INTERFACE) {
            diagnostics.write(diagnosticsSessionGeneration, "binder_connected")
            super.onBind(intent)
            binder
        } else {
            super.onBind(intent)
        }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaLibrarySession? = ensureLibrarySession()

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean
    ) {
        diagnostics.write(diagnosticsSessionGeneration, "notification_entry", mapOf(
            "startInForegroundRequired" to startInForegroundRequired,
            "isPlaybackOngoing" to isPlaybackOngoing
        ))
        super.onUpdateNotification(session, startInForegroundRequired)
        if (
            session.id == LIBRARY_SESSION_ID &&
            !session.player.currentTimeline.isEmpty
        ) {
            publishAudiobookNotification(session)
        }
    }

    private fun publishAudiobookNotification(session: MediaSession) {
        diagnostics.write(diagnosticsSessionGeneration, "notification_publish", mapOf(
            "isPlaybackOngoing" to isPlaybackOngoing
        ))
        val metadata = session.player.mediaMetadata
        val notification = NotificationCompat.Builder(
            this,
            DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(metadata.displayTitle ?: getString(R.string.app_name))
            .setContentText(metadata.artist ?: metadata.albumTitle)
            .setContentIntent(createSessionActivityIntent())
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setOngoing(session.player.isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMedia3Session(session)
            )
            .build()
        getSystemService(NotificationManager::class.java)?.let { manager ->
            publishAudiobookNotification(notification) { notificationId, updated ->
                manager.notify(notificationId, updated)
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        diagnostics.write(diagnosticsSessionGeneration, "service_task_removed")
        super.onTaskRemoved(rootIntent)
        binder.stop()
    }

    override fun onDestroy() {
        diagnostics.write(diagnosticsSessionGeneration, "service_destroy")
        diagnosticsHeartbeatJob?.cancel()
        binder.closeSession()
        binder.closeMediaOverlaySession()
        mediaLibrarySession?.let { session ->
            removeSession(session)
            session.release()
        }
        mediaLibrarySession = null
        librarySessionPlayer = null
        idlePlayer?.release()
        idlePlayer = null
        libraryScope.cancel()
        super.onDestroy()
    }

    private fun startDiagnosticsHeartbeat() {
        diagnosticsHeartbeatJob?.cancel()
        if (!AudiobookPlaybackDiagnostics.isEnabled(BuildConfig.BUILD_TYPE)) return
        diagnosticsHeartbeatJob = libraryScope.launch {
            while (isActive) {
                binder.session.value?.let { session ->
                    logDiagnosticsSnapshot("heartbeat", session.player)
                }
                delay(15_000L)
            }
        }
    }

    private fun logDiagnosticsSnapshot(event: String, player: Player, reason: Int? = null, errorCode: Int? = null) {
        if (!AudiobookPlaybackDiagnostics.isEnabled(BuildConfig.BUILD_TYPE)) return
        val state = player.playbackState
        diagnostics.write(diagnosticsSessionGeneration, event, mapOf(
            "engineKind" to "media3",
            "positionMs" to player.currentPosition.coerceAtLeast(0L),
            "bufferedPositionMs" to player.bufferedPosition.coerceAtLeast(0L),
            "playbackState" to state,
            "playWhenReady" to player.playWhenReady,
            "playWhenReadyReason" to reason,
            "isPlaying" to player.isPlaying,
            "suppressionReason" to player.playbackSuppressionReason,
            "speed" to player.playbackParameters.speed,
            "playerErrorClass" to player.playerError?.javaClass?.simpleName,
            "playerErrorCode" to (errorCode ?: player.playerError?.errorCode),
            "outputDeviceType" to player.deviceInfo.playbackType,
            "isPlaybackOngoing" to isPlaybackOngoing,
            "isSessionAdded" to mediaLibrarySession?.let(::isSessionAdded),
            "sessionCount" to getSessions().size,
            "foreground" to isPlaybackOngoing
        ))
    }

    companion object {
        internal const val SERVICE_INTERFACE = "com.vangeaux.lagrange.READIUM_AUDIO_PLAYBACK"
        internal const val LIBRARY_SESSION_ID = "lagrange-audiobook-library"

        internal fun start(application: Application) {
            application.startService(serviceIntent(application))
        }

        internal fun stop(application: Application) {
            application.stopService(serviceIntent(application))
        }

        internal suspend fun bind(application: Application): Binder {
            val result = CompletableDeferred<Binder>()
            val diagnostics = AudiobookPlaybackDiagnostics.Sink(application)
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder) {
                    diagnostics.write(0L, "binder_connected_callback")
                    result.complete(service as Binder)
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    diagnostics.write(0L, "binder_disconnected_callback")
                }

                override fun onNullBinding(name: ComponentName?) {
                    if (!result.isCompleted) {
                        result.completeExceptionally(
                            IllegalStateException(
                                application.getString(R.string.notif_audiobook_bind_failed)
                            )
                        )
                    }
                }
            }
            val bound = application.bindService(
                serviceIntent(application),
                connection,
                Context.BIND_AUTO_CREATE
            )
            if (!bound && !result.isCompleted) {
                result.completeExceptionally(
                    IllegalStateException(
                        application.getString(R.string.notif_audiobook_bind_start_failed)
                    )
                )
            }
            return result.await()
        }

        private fun serviceIntent(application: Application): Intent =
            Intent(SERVICE_INTERFACE).setClass(application, ReadiumAudioPlaybackService::class.java)
    }
}

@OptIn(ExperimentalReadiumApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
class ReadiumAudioPlaybackController internal constructor(
    private val application: Application
) {
    private val diagnostics by lazy { AudiobookPlaybackDiagnostics.Sink(application) }
    private val preferencesStore = AppPreferencesStore(application)
    private val binderDeferred = CompletableDeferred<ReadiumAudioPlaybackService.Binder>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sessionStateJob: Job? = null
    @Volatile
    private var activeAudiobookSession = false
    private val mutablePreparationState = MutableStateFlow(AudioPlaybackPreparationState.IDLE)
    internal val preparationState: StateFlow<AudioPlaybackPreparationState> =
        mutablePreparationState.asStateFlow()
    private val mutablePreparingSession = MutableStateFlow<AudioPreparingSession?>(null)
    internal val preparingSession: StateFlow<AudioPreparingSession?> =
        mutablePreparingSession.asStateFlow()
    private var openGeneration = 0L
    private var progressJob: Job? = null
    private var progressListener: ((BookSummary, Long, Float?, ReaderLaunchMode) -> Unit)? = null
    private val fallbackSessionHistoryStore by lazy { AudiobookSessionHistoryStore(application) }
    private var sessionHistoryStore: AudiobookSessionHistoryStore? = null
    private var serverUrlProvider: (suspend () -> String?)? = null
    private var readingSessionReporter: ReadingSessionReporter? = null
    private var readingSessionFileId: String? = null
    private var playbackStateListener: Player.Listener? = null
    private var lastRecordedIsPlaying: Boolean? = null
    private var coverLoader: (suspend (BookSummary) -> ByteArray?)? = null
    private var streamingHeadersProvider: suspend (AbsoluteUrl) -> Map<String, String> = { url ->
        resolveActiveProviderAuthenticatedMediaModule(application).requestHeaders(url.toString())
    }
    private var streamingAuthenticationRecovery: suspend () -> Boolean = {
        resolveActiveProviderAuthenticatedMediaModule(application).recoverAuthentication()
    }
    private val mutableBookDetailRequest = MutableStateFlow<AudioBookDetailRequest?>(null)
    internal val bookDetailRequest: StateFlow<AudioBookDetailRequest?> =
        mutableBookDetailRequest.asStateFlow()
    private var bookDetailRequestSequence = 0L
    private val mutableFullPlayerRequest = MutableStateFlow<AudioFullPlayerRequest?>(null)
    internal val fullPlayerRequest: StateFlow<AudioFullPlayerRequest?> =
        mutableFullPlayerRequest.asStateFlow()
    private var fullPlayerRequestSequence = 0L
    private val mutableSleepTimer = MutableStateFlow(AudioSleepTimerState())
    internal val sleepTimer: StateFlow<AudioSleepTimerState> = mutableSleepTimer.asStateFlow()
    private var sleepTimerJob: Job? = null
    private val mutablePlayerLocked = MutableStateFlow(false)
    internal val playerLocked: StateFlow<Boolean> = mutablePlayerLocked.asStateFlow()

    fun setProgressListener(
        listener: (BookSummary, Long, Float?, ReaderLaunchMode) -> Unit
    ) {
        progressListener = listener
    }

    internal fun setSessionHistoryStore(
        store: AudiobookSessionHistoryStore,
        serverUrlProvider: suspend () -> String?
    ) {
        sessionHistoryStore = store
        this.serverUrlProvider = serverUrlProvider
    }

    fun setCoverLoader(loader: suspend (BookSummary) -> ByteArray?) {
        coverLoader = loader
    }

    internal fun setStreamingAuthentication(
        headersProvider: suspend (AbsoluteUrl) -> Map<String, String>,
        recoverAuthentication: suspend () -> Boolean
    ) {
        streamingHeadersProvider = headersProvider
        streamingAuthenticationRecovery = recoverAuthentication
    }

    internal suspend fun openEpubMediaOverlaySession(
        book: BookSummary,
        player: Player
    ): ReadiumAudioPlaybackService.Binder? {
        val serviceBinder = try {
            ReadiumAudioPlaybackService.start(application)
            withTimeoutOrNull(AUDIO_SERVICE_BIND_TIMEOUT_MILLIS) { binder() } ?: return null
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            return null
        }
        return withContext(Dispatchers.Main.immediate) {
            runCatching {
                serviceBinder.openMediaOverlaySession(book, player)
                serviceBinder
            }.getOrNull()
        }
    }

    internal suspend fun loadCover(book: BookSummary): ByteArray? =
        coverLoader?.invoke(book)
            ?: AndroidAutoCatalogBridge.getInstance(application).loadCoverBytes(book.id, book.libraryId)

    internal fun requestBookDetail(book: BookSummary, openSessionHistory: Boolean = false) {
        bookDetailRequestSequence += 1L
        mutableBookDetailRequest.value = AudioBookDetailRequest(
            sequence = bookDetailRequestSequence,
            book = book,
            openSessionHistory = openSessionHistory
        )
    }

    internal fun consumeBookDetailRequest(sequence: Long) {
        if (mutableBookDetailRequest.value?.sequence == sequence) {
            mutableBookDetailRequest.value = null
        }
    }

    internal fun requestFullPlayer(book: BookSummary) {
        fullPlayerRequestSequence += 1L
        mutableFullPlayerRequest.value = AudioFullPlayerRequest(fullPlayerRequestSequence, book)
    }

    internal fun consumeFullPlayerRequest(sequence: Long) {
        if (mutableFullPlayerRequest.value?.sequence == sequence) {
            mutableFullPlayerRequest.value = null
        }
    }

    internal fun setSleepTimer(option: AudioSleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == AudioSleepTimerOption.OFF) {
            mutableSleepTimer.value = AudioSleepTimerState()
            return
        }
        sleepTimerJob = scope.launch {
            val session = binder().session.value
            val durationMs = option.durationMs ?: session?.let { current ->
                val positionMs = current.absolutePositionMs()
                val chapterEndMs = audiobookChapterEndMs(current.book.audioChapters, positionMs)
                    ?: current.totalDurationMs()
                val rawRemainingMs = chapterEndMs
                    .minus(positionMs)
                    .coerceAtLeast(0L)
                val scaleBySpeed = preferencesStore.read().scaleProgressByPlaybackSpeed
                scaleAudioTimeMs(rawRemainingMs, current.currentPlaybackSpeed(), scaleBySpeed)
            }
            if (durationMs == null || durationMs <= 0L) {
                mutableSleepTimer.value = AudioSleepTimerState()
                return@launch
            }
            val timerDurationMs = requireNotNull(durationMs)
            var remainingMs = timerDurationMs
            mutableSleepTimer.value = AudioSleepTimerState(option, remainingMs)
            while (isActive && remainingMs > 0L) {
                delay(1_000L)
                remainingMs = (remainingMs - 1_000L).coerceAtLeast(0L)
                mutableSleepTimer.value = AudioSleepTimerState(option, remainingMs)
            }
            if (isActive) {
                diagnostics.write(openGeneration, "sleep_timer_expiry")
                binder().session.value?.player?.pause()
                mutableSleepTimer.value = AudioSleepTimerState()
            }
        }
    }

    internal fun setPlayerLocked(locked: Boolean) {
        mutablePlayerLocked.value = locked
    }

    internal suspend fun session(): StateFlow<ReadiumAudioPlaybackService.Session?> = binder().session

    internal fun hasActiveAudiobookSession(): Boolean = activeAudiobookSession

    internal fun updateAudioInterruptionPolicy(pauseForAudioInterruptions: Boolean) {
        scope.launch {
            val serviceBinder = binder()
            serviceBinder.session.value?.player?.let { player ->
                applyAudiobookAudioFocusPolicy(player, pauseForAudioInterruptions)
            }
            serviceBinder.mediaOverlayPlayer()?.let { player ->
                applyAudiobookAudioFocusPolicy(player, pauseForAudioInterruptions)
            }
        }
    }

    internal fun pause() {
        scope.launch {
            diagnostics.write(openGeneration, "explicit_controller_pause")
            binder().session.value?.player?.pause()
        }
    }

    internal fun enableReadingProgress() {
        scope.launch {
            val serviceBinder = binder()
            val session = serviceBinder.promotePreviewSession() ?: return@launch
            startProgressUpdates(session, recordInitialPlay = false)
            publishProgress(session)
        }
    }

    internal suspend fun open(
        book: BookSummary,
        file: File? = null,
        streamUrl: String? = null,
        initialPositionMs: Long,
        launchMode: ReaderLaunchMode,
        playWhenReady: Boolean = true,
        audioFiles: List<BookFileOption> = emptyList(),
        aggregateDurationMs: Long? = null
    ): ReadiumAudioOpenResult {
        val generation = withContext(Dispatchers.Main.immediate) {
            openGeneration += 1L
            mutablePreparationState.value = AudioPlaybackPreparationState.PREPARING
            mutablePreparingSession.value = AudioPreparingSession(book, launchMode)
            openGeneration
        }
        val serviceBinder = try {
            ReadiumAudioPlaybackService.start(application)
            withTimeoutOrNull(AUDIO_SERVICE_BIND_TIMEOUT_MILLIS) { binder() }
                ?: run {
                    resetPreparationIfCurrent(generation)
                    return ReadiumAudioOpenResult.Error(
                        application.getString(R.string.notif_audiobook_connect_timeout)
                    )
                }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            resetPreparationIfCurrent(generation)
            throw cancelled
        } catch (error: Throwable) {
            resetPreparationIfCurrent(generation)
            throw error
        }
        val useSingleFileEngine = shouldUseSingleFileAudioEngine(file?.isFile == true, audioFiles.size)
        val preparedAudioFiles = if (useSingleFileEngine) {
            emptyList()
        } else {
            prepareAudiobookPlaylist(audioFiles).files
        }
        val pauseForAudioInterruptions = preferencesStore.read().pauseAudiobookForAudioInterruptions
        val matchingSession = serviceBinder.session.value?.takeIf { current ->
            current.book.libraryId == book.libraryId &&
                current.book.id == book.id &&
                current.book.fileId == book.fileId &&
                current.launchMode == launchMode &&
                hasSameAudiobookPlaybackManifest(current.audioFiles, preparedAudioFiles) &&
                current.aggregateDurationMs == aggregateDurationMs
        }
        if (matchingSession != null) {
            return try {
                withContext(Dispatchers.Main.immediate) {
                    applyAudiobookAudioFocusPolicy(
                        matchingSession.player,
                        pauseForAudioInterruptions
                    )
                    applyPersistedAudioPlaybackSpeed(matchingSession.player)
                    if (playWhenReady) matchingSession.player.play()
                    startProgressUpdates(matchingSession, recordInitialPlay = playWhenReady)
                    mutablePreparationState.value = AudioPlaybackPreparationState.IDLE
                    mutablePreparingSession.value = null
                }
                ReadiumAudioOpenResult.Opened(matchingSession.engine)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                resetPreparationIfCurrent(generation)
                throw cancelled
            } catch (error: Throwable) {
                Log.e(TAG, "Could not resume audiobook playback.", error)
                resetPreparationIfCurrent(generation)
                ReadiumAudioOpenResult.Error(
                    application.getString(R.string.notif_audiobook_resume_failed)
                )
            }
        }
        val preparationLeases = audioReaderLeaseSpecs(
            "$AUDIO_PREPARATION_READER_LEASE:$generation",
            book,
            preparedAudioFiles,
            file
        )
        preparationLeases.forEach { lease ->
            LocalBookReaderLeaseStore(application).acquire(
                ownerId = lease.ownerId,
                serverUrl = "",
                fileId = lease.fileId,
                localPath = lease.localPath
            )
        }
        fun releasePreparationLeases() {
            preparationLeases.forEach { lease ->
                LocalBookReaderLeaseStore(application).release(lease.ownerId)
            }
        }
        val opened = try {
            withTimeoutOrNull(AUDIO_ENGINE_PREPARATION_TIMEOUT_MILLIS) {
                if (useSingleFileEngine) {
                    openReadiumAudio(
                        application = application,
                        book = book,
                        file = file,
                        initialPositionMs = initialPositionMs,
                        pauseForAudioInterruptions = pauseForAudioInterruptions,
                        httpClient = DefaultHttpClient()
                    )
                } else {
                    openDirectMedia3Audio(
                        application = application,
                        book = book,
                        streamUrl = streamUrl,
                        initialPositionMs = initialPositionMs,
                        audioFiles = preparedAudioFiles,
                        pauseForAudioInterruptions = pauseForAudioInterruptions,
                        headersProvider = streamingHeadersProvider,
                        recoverAuthentication = streamingAuthenticationRecovery
                    )
                }
            } ?: run {
                releasePreparationLeases()
                resetPreparationIfCurrent(generation)
                return ReadiumAudioOpenResult.Error(
                    application.getString(R.string.notif_audiobook_prepare_timeout)
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            releasePreparationLeases()
            resetPreparationIfCurrent(generation)
            throw cancelled
        } catch (error: Throwable) {
            releasePreparationLeases()
            resetPreparationIfCurrent(generation)
            throw error
        }
        return when (opened) {
            is ReadiumAudioOpenResult.Error -> {
                withContext(Dispatchers.Main.immediate) {
                    if (generation == openGeneration) {
                        mutablePreparationState.value = AudioPlaybackPreparationState.IDLE
                        mutablePreparingSession.value = null
                    }
                }
                releasePreparationLeases()
                opened
            }
            is ReadiumAudioOpenResult.Opened -> {
                try {
                    withContext(Dispatchers.Main.immediate) {
                        if (generation != openGeneration) {
                            opened.engine.close()
                            mutablePreparationState.value = AudioPlaybackPreparationState.IDLE
                            mutablePreparingSession.value = null
                            ReadiumAudioOpenResult.Error(AUDIO_OPEN_CANCELLED_MESSAGE)
                        } else {
                            applyPersistedAudioPlaybackSpeed(opened.engine.player)
                            endReadingSession(serviceBinder.session.value)
                            val sessionBook = if (book.localPath == null && file?.isFile == true) {
                                book.copy(localPath = file.absolutePath)
                            } else {
                                book
                            }
                            val session = serviceBinder.openSession(
                                sessionBook,
                                launchMode,
                                opened.engine,
                                preparedAudioFiles,
                                aggregateDurationMs
                            )
                            if (playWhenReady) opened.engine.player.play()
                            startProgressUpdates(session, recordInitialPlay = playWhenReady)
                            mutablePreparationState.value = AudioPlaybackPreparationState.IDLE
                            mutablePreparingSession.value = null
                            ReadiumAudioOpenResult.Opened(opened.engine)
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    closeOpenedEngineAfterFailure(serviceBinder, opened.engine)
                    resetPreparationIfCurrent(generation)
                    throw cancelled
                } catch (error: Throwable) {
                    Log.e(TAG, "Could not finalize audiobook playback.", error)
                    closeOpenedEngineAfterFailure(serviceBinder, opened.engine)
                    resetPreparationIfCurrent(generation)
                    ReadiumAudioOpenResult.Error(
                        application.getString(R.string.notif_audiobook_start_failed)
                    )
                } finally {
                    releasePreparationLeases()
                }
            }
        }
    }

    internal suspend fun restorePersistedSession(
        state: ReaderState,
        playWhenReady: Boolean
    ): Boolean {
        if (state.book.mediaKind != MediaKind.AUDIO) return false
        return try {
            when (
                open(
                    book = state.book,
                    file = state.localFile?.takeIf { it.isFile },
                    streamUrl = state.streamUrl,
                    initialPositionMs = if (state.launchMode == ReaderLaunchMode.PREVIEW) {
                        0L
                    } else {
                        state.lastKnownPosition
                    },
                    launchMode = state.launchMode,
                    playWhenReady = playWhenReady,
                    audioFiles = state.audioFiles
                )
            ) {
                is ReadiumAudioOpenResult.Opened -> true
                is ReadiumAudioOpenResult.Error -> false
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "Could not restore the persisted audiobook session.", error)
            false
        }
    }

    internal fun openFromSessionHistory(book: BookSummary, positionMs: Long) {
        scope.launch {
            val active = binder().session.value
            if (
                active != null &&
                active.book.id == book.id &&
                active.book.fileId == book.fileId &&
                active.launchMode == ReaderLaunchMode.NORMAL
            ) {
                withContext(Dispatchers.Main.immediate) {
                    active.player.seekTo(positionMs.coerceAtLeast(0L))
                    active.player.play()
                }
                return@launch
            }
            open(
                book = book,
                file = book.localPath?.let(::File)?.takeIf { it.isFile },
                streamUrl = book.localPath?.takeIf(String::isContentLocator) ?: book.streamUrl,
                initialPositionMs = positionMs,
                launchMode = ReaderLaunchMode.NORMAL,
                playWhenReady = true
            )
        }
    }

    internal fun setPlaybackSpeed(player: Player, speed: Float) {
        val normalized = normalizeAudioPlaybackSpeed(speed)
        player.setPlaybackSpeed(normalized)
        preferencesStore.saveAudioPlaybackSpeed(normalized)
    }

    private fun applyPersistedAudioPlaybackSpeed(player: Player) {
        player.setPlaybackSpeed(preferencesStore.readAudioPlaybackSpeed())
    }

    private suspend fun resetPreparationIfCurrent(generation: Long) {
        withContext(NonCancellable + Dispatchers.Main.immediate) {
            if (generation == openGeneration) {
                mutablePreparationState.value = AudioPlaybackPreparationState.IDLE
                mutablePreparingSession.value = null
            }
        }
    }

    private suspend fun closeOpenedEngineAfterFailure(
        serviceBinder: ReadiumAudioPlaybackService.Binder,
        engine: AudioPlaybackEngine
    ) {
        withContext(NonCancellable + Dispatchers.Main.immediate) {
            if (serviceBinder.session.value?.engine === engine) {
                serviceBinder.closeSession()
            } else {
                engine.close()
            }
        }
    }

    suspend fun close() {
        val serviceBinder = binder()
        withContext(Dispatchers.Main.immediate) {
            openGeneration += 1L
            mutablePreparationState.value = AudioPlaybackPreparationState.IDLE
            mutablePreparingSession.value = null
            endReadingSession(serviceBinder.session.value)
            serviceBinder.session.value?.let(::publishProgress)
            progressJob?.cancel()
            progressJob = null
            playbackStateListener?.let { listener ->
                serviceBinder.session.value?.player?.removeListener(listener)
            }
            playbackStateListener = null
            lastRecordedIsPlaying = null
            serviceBinder.stop()
            mutablePlayerLocked.value = false
        }
    }

    internal fun discardPendingOutboundSession() {
        readingSessionReporter?.disable()
    }

    private fun recordSessionEvent(
        session: ReadiumAudioPlaybackService.Session,
        isPlaying: Boolean
    ) {
        if (session.launchMode == ReaderLaunchMode.PREVIEW) return
        val store = sessionHistoryStore ?: fallbackSessionHistoryStore
        val resolvedServerUrlProvider: suspend () -> String? = serverUrlProvider ?: {
            ServerProfileStore(application).active()?.serverUrl
        }
        val activeBook = session.activeBookSummary()
        val positionMs = session.currentFilePositionMs()
        scope.launch(Dispatchers.IO) {
            val serverUrl = resolvedServerUrlProvider()?.takeIf { it.isNotBlank() } ?: return@launch
            runCatching {
                store.record(
                    serverUrl = serverUrl,
                    book = activeBook,
                    type = if (isPlaying) {
                        AudiobookSessionEventType.PLAY
                    } else {
                        AudiobookSessionEventType.PAUSE
                    },
                    positionMs = positionMs
                )
            }
        }
    }

    private fun startProgressUpdates(
        session: ReadiumAudioPlaybackService.Session,
        recordInitialPlay: Boolean
    ) {
        progressJob?.cancel()
        playbackStateListener?.let { listener -> session.player.removeListener(listener) }
        lastRecordedIsPlaying = session.player.isPlaying
        playbackStateListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (lastRecordedIsPlaying == isPlaying) return
                lastRecordedIsPlaying = isPlaying
                recordSessionEvent(session, isPlaying)
                if (isPlaying) {
                    readingSessionReporter(session)?.resume(progressPercent(session))
                } else {
                    readingSessionReporter(session)?.pause(progressPercent(session))
                }
            }

            override fun onMediaItemTransition(
                mediaItem: androidx.media3.common.MediaItem?,
                reason: Int
            ) {
                if (session.player.isPlaying) {
                    recordSessionEvent(session, isPlaying = true)
                }
                val reporter = readingSessionReporter(session)
                if (session.player.isPlaying) {
                    reporter?.resume(progressPercent(session))
                }
                publishProgress(session)
            }
        }.also(session.player::addListener)
        if (recordInitialPlay && session.player.isPlaying) {
            recordSessionEvent(session, isPlaying = true)
            readingSessionReporter(session)?.resume(progressPercent(session))
        }
        progressJob = scope.launch {
            while (isActive) {
                if (session.player.isPlaying) {
                    readingSessionReporter(session)?.activity(progressPercent(session))
                }
                publishProgress(session)
                delay(1_500L)
            }
        }
    }

    private fun readingSessionReporter(
        session: ReadiumAudioPlaybackService.Session
    ): ReadingSessionReporter? {
        val activeFileId = session.currentFileId()
        if (session.launchMode == ReaderLaunchMode.PREVIEW || activeFileId.isNullOrBlank()) {
            return null
        }
        if (readingSessionReporter == null || readingSessionFileId != activeFileId) {
            readingSessionReporter?.end(progressPercent(session))
            readingSessionFileId = activeFileId
            readingSessionReporter = ReadingSessionReporter(
                context = application,
                fileId = activeFileId,
                enabled = true
            )
        }
        return readingSessionReporter
    }

    private fun endReadingSession(session: ReadiumAudioPlaybackService.Session?) {
        readingSessionReporter?.end(session?.let(::progressPercent))
        readingSessionReporter = null
        readingSessionFileId = null
    }

    private fun progressPercent(session: ReadiumAudioPlaybackService.Session): Float? {
        val baseDurationMs = session.totalDurationMs()
        if (baseDurationMs <= 0L) return null

        val speed = session.player.playbackParameters.speed.takeIf { it > 0f } ?: 1.0f
        val scaleBySpeed = preferencesStore.read().scaleProgressByPlaybackSpeed

        val effectiveDurationMs = if (scaleBySpeed) (baseDurationMs.toDouble() / speed).toLong() else baseDurationMs
        val effectivePositionMs = if (scaleBySpeed) (session.absolutePositionMs().toDouble() / speed).toLong() else session.absolutePositionMs()

        return absoluteProgressPercent(effectivePositionMs, effectiveDurationMs)
    }

    private fun publishProgress(session: ReadiumAudioPlaybackService.Session) {
        val audioProgressPosition = session.audioProgressPosition()
        val activeBook = session.activeBookSummary().copy(
            progressPositionMs = audioProgressPosition.absolutePositionMs,
            audioProgressPosition = audioProgressPosition
        )
        val positionMs = session.currentFilePositionMs()
        val percent = progressPercent(session)
        val listener = progressListener
        if (listener != null) {
            listener.invoke(activeBook, positionMs, percent, session.launchMode)
        } else {
            AndroidAutoCatalogBridge.getInstance(application).recordHeadlessProgress(
                book = activeBook,
                positionMs = positionMs,
                progressPercent = percent,
                launchMode = session.launchMode
            )
        }
    }

    private suspend fun binder(): ReadiumAudioPlaybackService.Binder {
        if (!binderDeferred.isCompleted) {
            try {
                binderDeferred.complete(ReadiumAudioPlaybackService.bind(application))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                binderDeferred.completeExceptionally(error)
            }
        }
        val serviceBinder = binderDeferred.await()
        activeAudiobookSession = serviceBinder.session.value != null
        if (sessionStateJob == null) {
            sessionStateJob = scope.launch {
                serviceBinder.session.collect { session ->
                    activeAudiobookSession = session != null
                }
            }
        }
        return serviceBinder
    }

    private companion object {
        const val TAG = "ReadiumAudioPlayback"
    }
}