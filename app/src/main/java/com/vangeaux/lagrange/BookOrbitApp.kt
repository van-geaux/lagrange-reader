package com.vangeaux.lagrange

import androidx.annotation.StringRes

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Battery0Bar
import androidx.compose.material.icons.outlined.Battery1Bar
import androidx.compose.material.icons.outlined.Battery2Bar
import androidx.compose.material.icons.outlined.Battery3Bar
import androidx.compose.material.icons.outlined.Battery4Bar
import androidx.compose.material.icons.outlined.Battery5Bar
import androidx.compose.material.icons.outlined.Battery6Bar
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.mikepenz.markdown.m3.Markdown
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.net.URI
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile
import kotlin.math.roundToInt

@Composable
fun BookOrbitApp(
    screen: AppScreen,
    coordinator: AppCoordinator,
    audioPlaybackController: ReadiumAudioPlaybackController? = null,
    appPreferences: AppPreferences = AppPreferences(),
    onAppPreferencesChange: (AppPreferences) -> Unit = {},
    releaseDownloadState: ReleaseDownloadState = ReleaseDownloadState(),
    onDownloadReleaseUpdate: (ReleaseUpdate) -> Unit = {},
    onOpenReleasePage: (ReleaseUpdate) -> Unit = {},
    onClearReleaseDownloadState: () -> Unit = {}
) {
    val releaseUpdate by coordinator.releaseUpdate.collectAsState()
    val fullAudioPlayerBook by coordinator.fullAudioPlayerBook.collectAsState()
    val fullPlayerRequest = audioPlaybackController?.fullPlayerRequest?.collectAsState()?.value
    val context = LocalContext.current
    var pendingDownloadAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun requestDownload(action: () -> Unit) {
        val notificationPermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (shouldShowDownloadNotificationPermissionNotice(
                sdkInt = Build.VERSION.SDK_INT,
                notificationPermissionGranted = notificationPermissionGranted,
                noticeEnabled = appPreferences.showDownloadNotificationPermissionNotice
            )
        ) {
            pendingDownloadAction = action
        } else {
            action()
        }
    }
    LaunchedEffect(fullPlayerRequest?.sequence) {
        fullPlayerRequest?.let { request ->
            coordinator.openAudioPlayer(request.book)
            requireNotNull(audioPlaybackController).consumeFullPlayerRequest(request.sequence)
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        BookOrbitDestination(
            screen = screen,
            coordinator = coordinator,
            audioPlaybackController = audioPlaybackController,
            appPreferences = appPreferences,
            onAppPreferencesChange = onAppPreferencesChange,
            releaseCheckStatus = coordinator.releaseCheckStatus.collectAsState().value,
            onCheckForUpdates = { coordinator.checkForAppUpdate(forceShow = true) },
            showCompactAudioPlayer = screen is AppScreen.Browser && fullAudioPlayerBook == null,
            onDownload = { book -> requestDownload { coordinator.downloadBook(book) } },
            onDownloadSingleFile = { book -> requestDownload { coordinator.downloadSingleFile(book) } },
            onDownloadForEpubImageLibrary = { book, onDownloaded ->
                requestDownload {
                    coordinator.downloadBookForEpubImageLibrary(book, onDownloaded)
                }
            }
        )
        if (pendingDownloadAction != null) {
            AlertDialog(
                modifier = Modifier.testTag("download-notification-permission-dialog"),
                onDismissRequest = { pendingDownloadAction = null },
                title = {
                    Text(stringResource(R.string.download_notification_permission_title))
                },
                text = {
                    Text(stringResource(R.string.download_notification_permission_message))
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val action = pendingDownloadAction
                            pendingDownloadAction = null
                            onAppPreferencesChange(
                                appPreferences.copy(showDownloadNotificationPermissionNotice = false)
                            )
                            (context as? Activity)?.let { activity ->
                                ActivityCompat.requestPermissions(
                                    activity,
                                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                    DOWNLOAD_NOTIFICATION_PERMISSION_REQUEST
                                )
                            }
                            action?.invoke()
                        },
                        modifier = Modifier.testTag("download-notification-permission-allow")
                    ) {
                        Text(stringResource(R.string.download_notification_permission_allow))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            val action = pendingDownloadAction
                            pendingDownloadAction = null
                            onAppPreferencesChange(
                                appPreferences.copy(showDownloadNotificationPermissionNotice = false)
                            )
                            action?.invoke()
                        },
                        modifier = Modifier.testTag("download-notification-permission-ignore")
                    ) {
                        Text(stringResource(R.string.download_notification_permission_ignore))
                    }
                }
            )
        }
        if (
            screen !is AppScreen.Browser &&
                screen !is AppScreen.Login &&
                screen !is AppScreen.ServerSetup &&
                fullAudioPlayerBook == null
        ) audioPlaybackController?.let { controller ->
            ReadiumCompactAudioPlayer(
                controller = controller,
                confirmAudiobookSeek = appPreferences.confirmAudiobookSeek,
                onConfirmAudiobookSeekChange = { enabled ->
                    onAppPreferencesChange(appPreferences.copy(confirmAudiobookSeek = enabled))
                },
                onClosed = coordinator::onAudioPlaybackClosed,
                onCoverClick = coordinator::openAudioPlayer,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        }
        if (fullAudioPlayerBook != null) audioPlaybackController?.let { controller ->
            ReadiumFullAudioPlayer(
                controller = controller,
                appPreferences = appPreferences,
                onAppPreferencesChange = onAppPreferencesChange,
                onCollapse = coordinator::closeAudioPlayer,
                onBookDetails = { selectedBook ->
                    controller.requestBookDetail(selectedBook)
                    coordinator.closeAudioPlayer()
                },
                onClosePlayer = coordinator::closeAudioPlayer,
                loadSessionHistory = coordinator::loadAudiobookSessionHistory,
                clearSessionHistory = coordinator::clearAudiobookSessionHistory,
                loadServerReadingSessions = coordinator::loadBookReadingSessions,
                loadServerReadingAttempts = coordinator::loadBookReadingAttempts,
                confirmAudiobookSeek = appPreferences.confirmAudiobookSeek,
                onConfirmAudiobookSeekChange = { enabled ->
                    onAppPreferencesChange(appPreferences.copy(confirmAudiobookSeek = enabled))
                }
            )
        }
        releaseUpdate?.let { update ->
            ReleaseUpdateDialog(
                update = update,
                downloadState = releaseDownloadState,
                onDownload = { onDownloadReleaseUpdate(update) },
                onOpenReleasePage = { onOpenReleasePage(update) },
                onIgnore = {
                    onClearReleaseDownloadState()
                    coordinator.ignoreReleaseUpdate()
                }
            )
        }
    }
}

data class ReleaseDownloadState(
    val downloading: Boolean = false,
    val progressPercent: Int? = null,
    val errorMessage: String? = null,
    val signerStatus: ReleaseSignerStatus? = null,
    val apkVerificationFailed: Boolean = false
)

@Composable
internal fun ReleaseUpdateDialog(
    update: ReleaseUpdate,
    downloadState: ReleaseDownloadState,
    onDownload: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onIgnore: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onIgnore,
        title = { Text(stringResource(R.string.shell_update_available, update.title)) },
        text = {
            Column(
                modifier = Modifier
                    .testTag("release-update-dialog")
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.shell_update_ready, update.versionName))
                when (downloadState.signerStatus) {
                    ReleaseSignerStatus.MISMATCH -> Text(
                        stringResource(R.string.release_download_signer_mismatch),
                        color = MaterialTheme.colorScheme.error
                    )
                    ReleaseSignerStatus.UNKNOWN -> Text(
                        stringResource(R.string.release_download_signer_unknown),
                        color = MaterialTheme.colorScheme.error
                    )
                    else -> Unit
                }
                if (downloadState.apkVerificationFailed) {
                    Text(
                        stringResource(R.string.release_download_apk_verification_failed),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (update.notes.isNotBlank()) {
                    Markdown(update.notes)
                    TextButton(
                        onClick = onOpenReleasePage,
                        modifier = Modifier.testTag("release-update-read-more")
                    ) {
                        Text(stringResource(R.string.release_read_more))
                    }
                }
                if (downloadState.downloading) {
                    Text(
                        downloadState.progressPercent?.let {
                            stringResource(R.string.release_download_progress, it)
                        } ?: stringResource(R.string.release_download_in_progress)
                    )
                    if (downloadState.progressPercent == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { downloadState.progressPercent.coerceIn(0, 100) / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                downloadState.errorMessage?.let { error ->
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                if (update.apkDownloadUrl == null) {
                    Text(stringResource(R.string.release_download_unavailable))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (downloadState.signerStatus != null || downloadState.apkVerificationFailed) {
                        onOpenReleasePage()
                    } else {
                        onDownload()
                    }
                },
                enabled = !downloadState.downloading &&
                    (update.apkDownloadUrl != null || downloadState.signerStatus != null ||
                        downloadState.apkVerificationFailed),
                modifier = Modifier.testTag("release-update-download")
            ) {
                Text(
                    when {
                        downloadState.signerStatus != null || downloadState.apkVerificationFailed ->
                            stringResource(R.string.release_download_open_release)
                        downloadState.downloading ->
                            stringResource(R.string.release_download_in_progress)
                        else -> stringResource(R.string.release_download_button)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onIgnore,
                modifier = Modifier.testTag("release-update-ignore")
            ) { Text(stringResource(R.string.shell_update_ignore)) }
        }
    )
}

@Composable
private fun BookOrbitDestination(
    screen: AppScreen,
    coordinator: AppCoordinator,
    audioPlaybackController: ReadiumAudioPlaybackController?,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit,
    releaseCheckStatus: ReleaseCheckStatus,
    onCheckForUpdates: () -> Unit,
    showCompactAudioPlayer: Boolean,
    onDownload: (BookSummary) -> Unit,
    onDownloadSingleFile: (BookSummary) -> Unit,
    onDownloadForEpubImageLibrary: (BookSummary, (BookSummary) -> Unit) -> Unit
) {
    // Keep the originating browser route while a reader replaces its composition.
    // Discard the holder at setup/sign-in so the next session starts fresh.
    val browserStateHolder = when (screen) {
        is AppScreen.Browser, is AppScreen.ReaderLoading, is AppScreen.Reader -> rememberSaveableStateHolder()
        else -> null
    }
    when (screen) {
        AppScreen.Loading -> LoadingScreen()
        is AppScreen.Startup -> StartupScreen(screen.message)
        is AppScreen.ServerSetup -> ServerSetupScreen(
            initialServerUrl = screen.serverUrl,
            initialServerName = screen.serverName,
            initialProviderId = screen.providerId,
            configuredServerProfiles = coordinator.configuredServerProfiles(),
            message = screen.message,
            onSwitchServer = coordinator::switchToServerProfile,
            onContinue = coordinator::saveServer,
            onAddLibrarySource = coordinator::addLibrarySource,
            onCancel = screen.returnProfileId?.let { profileId ->
                { coordinator.cancelServerSetup(profileId) }
            },
            onRemoveServer = coordinator::removeServerProfile,
            returnProfileId = screen.returnProfileId,
            editingProfileId = screen.editingProfileId,
            onEditServer = coordinator::editServerProfile
        )
        is AppScreen.Login -> if (screen.oidcSignIn != null) {
            OidcSignInDialog(
                serverUrl = screen.serverUrl,
                state = screen.oidcSignIn,
                onClose = coordinator::closeOidcSignIn,
                onRetry = coordinator::retryOidcSignIn,
                onProviderSelected = coordinator::selectOidcProvider,
                onCallback = coordinator::handleOidcCallback
            )
        } else if (screen.serverSignIn != null) {
            ServerSignInDialog(
                serverUrl = screen.serverUrl,
                state = screen.serverSignIn,
                onClose = coordinator::closeServerSignIn,
                onRetry = coordinator::retryServerSignIn,
                onServerPageFinished = coordinator::verifyServerSignIn
            )
        } else {
            LoginScreen(
                serverUrl = screen.serverUrl,
                providerId = screen.providerId,
                serverHostedSignInAvailable = coordinator.serverHostedSignInAvailable(),
                oidcSignInAvailable = screen.oidcSignInAvailable,
                configuredServerProfiles = coordinator.configuredServerProfiles(),
                message = screen.message,
                isSubmitting = screen.isSubmitting,
                savedUsername = screen.savedUsername,
                savedPassword = screen.savedPassword,
                rememberCredentials = screen.rememberCredentials,
                onRememberCredentialsChange = coordinator::setRememberLoginCredentials,
                onSwitchServer = coordinator::switchToServerProfile,
                onNewServer = coordinator::clearServer,
                onSubmit = coordinator::submitLogin,
                onOpenOidcSignIn = coordinator::openOidcSignIn,
                onOpenServerSignIn = coordinator::openServerSignIn,
                offlineLibraryAvailable = screen.offlineLibraryAvailable,
                serverLossFriendlyMode = appPreferences.serverLossFriendlyMode,
                onServerLossFriendlyModeChange = { enabled ->
                    onAppPreferencesChange(appPreferences.copy(serverLossFriendlyMode = enabled))
                },
                onOpenOfflineLibrary = coordinator::openOfflineLibrary
            )
        }
        is AppScreen.Browser -> checkNotNull(browserStateHolder).SaveableStateProvider(
            "${screen.browserState.serverUrl}|${screen.browserState.profileId.orEmpty()}"
        ) {
            val browserState = screen.browserState
            var librarySearchAvailable by remember(browserState.serverUrl, browserState.profileId) {
                mutableStateOf(false)
            }
            LaunchedEffect(
                browserState.serverUrl,
                browserState.profileId,
                browserState.catalogRefreshedAtMillis
            ) {
                librarySearchAvailable = coordinator.librarySearchAvailable()
            }

            val configuration = LocalConfiguration.current
            val resolvedLibraryCardSize = remember(
                appPreferences.libraryCardSize,
                configuration.screenWidthDp
            ) {
                resolveLibraryCardSize(
                    preference = appPreferences.libraryCardSize,
                    windowWidthDp = configuration.screenWidthDp
                )
            }
            CompositionLocalProvider(
                LocalLibraryCardSize provides resolvedLibraryCardSize,
                LocalShowBookCardDetails provides appPreferences.showDetailedBookCards,
                LocalLibrarySearchAvailable provides librarySearchAvailable
            ) {
            NativeLibraryBrowserScreen(
            state = screen.browserState,
            onRefresh = coordinator::refreshBrowser,
            onLoadMoreLibraryBooks = coordinator::loadMoreLibraryBooks,
            completeLibraryCatalogOnBrowseOpenAvailable = coordinator.loadsCompleteLibraryOnBrowseOpen(),
            onLoadCompleteLibraryOnBrowseOpen = coordinator::loadCompleteLibraryOnBrowseOpen,
            onNavigateCatalogFeed = coordinator::openCatalogFeedPath,
            onNavigateCatalogBack = coordinator::navigateBackCatalogFeed,
            onSignIn = coordinator::beginSignIn,
            onSignOut = coordinator::signOut,
            onNewServer = coordinator::clearServer,
            serverProfilesLoader = coordinator::configuredServerProfiles,
            onSwitchServer = coordinator::switchToServerProfile,
            onRemoveServer = coordinator::removeServerProfile,
            onEditServer = coordinator::editServerProfile,
            onLibrarySelected = coordinator::selectLibrary,
            onRemoveLibrary = coordinator::removeLibraryDefinition,
            searchBooks = coordinator::searchBooks,
            localBooksLoader = coordinator::loadLocalBooksForUi,
            libraryBooksPageLoader = coordinator::loadLibraryBooksPage,
            recentBooksPageLoader = coordinator::loadRecentBooksPage,
            coverLoader = coordinator::loadBookCover,
            cachedHomeCoverLoader = coordinator::loadCachedBookCover,
            homeArtworkBooksLoader = coordinator::loadHomeLibraryArtworkBooks,
            homeArtworkCoverLoader = coordinator::loadHomeLibraryArtworkCover,
            bookDetailLoader = coordinator::loadBookDetail,
            cachedBookDetailLoader = coordinator::loadCachedBookDetail,
            epubImageLibrarySourceLoader = coordinator::prepareEpubImageLibrarySource,
            sessionHistoryLoader = coordinator::loadAudiobookSessionHistory,
            localReadingSessionHistoryLoader = coordinator::loadLocalReadingSessionHistory,
            onSessionHistoryEntryClick = coordinator::openAudiobookSessionHistory,
            onClearSessionHistory = coordinator::clearAudiobookSessionHistory,
            serverReadingSessionsLoader = coordinator::loadBookReadingSessions,
            serverReadingAttemptsLoader = coordinator::loadBookReadingAttempts,
            onBookUserRatingChange = coordinator::setBookUserRating,
            onBookCawpileChange = coordinator::setBookCawpile,
            onClearBookCawpile = coordinator::clearBookCawpile,
            userRatingAvailable = coordinator.userRatingAvailable(),
            seriesDetailLoader = { seriesId -> coordinator.loadSeriesDetail(seriesId) },
            seriesCatalogLoader = coordinator::loadSeriesCatalog,
            seriesDetailLibraryLoader = { seriesId, libraryId ->
                coordinator.loadSeriesDetail(seriesId, libraryId)
            },
            libraryBookCatalogAvailable = coordinator.libraryBookCatalogAvailable(),
            libraryRecommendationsAvailable = coordinator.libraryRecommendationsAvailable(),
            libraryCatalogNavigationAvailable = coordinator.libraryCatalogNavigationAvailable(),
            homeUsesLocalBooksAsHome = coordinator.homeUsesLocalBooksAsHome(),
            seriesCatalogAvailable = coordinator.seriesCatalogAvailable(),
            seriesDetailAvailable = coordinator.seriesDetailAvailable(),
            smartScopesLoader = coordinator::loadSmartScopes,
            smartScopesAvailable = coordinator.smartScopesAvailable(),
            collectionsLoader = coordinator::loadCollections,
            collectionsAvailable = coordinator.collectionsAvailable(),
            collectionBooksPageLoader = coordinator::loadCollectionBooksPage,
            smartScopeBooksPageLoader = coordinator::loadSmartScopeBooksPage,
            authorsCatalogLoader = coordinator::loadAuthorsCatalog,
            authorsAvailable = coordinator.authorsAvailable(),
            authorBooksLoader = coordinator::loadAuthorBooks,
            annotationsLoader = coordinator::loadAnnotations,
            annotationsAvailable = coordinator.annotationsAvailable(),
            cacheSeriesCatalogLoader = coordinator::loadSeriesCatalogForUiCache,
            cacheAuthorsCatalogLoader = coordinator::loadAuthorsCatalogForUiCache,
            cacheAnnotationsLoader = coordinator::loadAnnotationsForUiCache,
            onAnnotationSelected = coordinator::openAnnotation,
            onUpdateAnnotation = coordinator::updateAnnotation,
            onTrashAnnotation = coordinator::trashAnnotation,
            onRestoreAnnotation = coordinator::restoreAnnotation,
            onPurgeAnnotation = coordinator::purgeAnnotation,
            achievementsLoader = coordinator::loadAchievements,
            achievementsAvailable = coordinator.achievementsAvailable(),
            statisticsLoader = coordinator::loadUserStatistics,
            readingDayDetailLoader = coordinator::loadReadingDayDetail,
            statisticsAvailable = coordinator.statisticsAvailable(),
            catalogImageLoader = coordinator::loadCatalogImage,
            onBookOpen = { book ->
                coordinator.openBook(book, appPreferences.openFullAudioPlayerOnStart)
            },
            onContinueBook = { book ->
                coordinator.continueBook(book, appPreferences.openFullAudioPlayerOnStart)
            },
            onPreview = coordinator::previewBook,
            onDownload = onDownload,
            onDownloadSingleFile = onDownloadSingleFile,
            onDownloadForEpubImageLibrary = onDownloadForEpubImageLibrary,
            onCancelDownload = coordinator::cancelDownload,
            onClearFailedDownload = coordinator::clearFailedDownload,
            onClearAllFailedDownloads = coordinator::clearAllFailedDownloads,
            onDeleteLocalCopy = coordinator::deleteLocalCopy,
            onDeleteSingleLocalCopy = coordinator::deleteSingleLocalCopy,
            onDeleteLocalCopies = coordinator::deleteLocalCopies,
            onDismissMessage = coordinator::dismissBrowserMessage,
            onRemoveFromCurrentlyReading = coordinator::removeFromCurrentlyReading,
            onMarkAsRead = coordinator::markBookAsRead,
            onMarkAsUnread = coordinator::markBookAsUnread,
            onMarkAsStatus = coordinator::setBookReadingStatus.takeIf { coordinator.extendedReadingStatusesAvailable() },
            readingStatusOptions = coordinator.readingStatusOptions(),
            appPreferences = appPreferences,
            onAppPreferencesChange = onAppPreferencesChange,
            releaseCheckStatus = releaseCheckStatus,
            onCheckForUpdates = onCheckForUpdates,
            storageUsageLoader = coordinator::loadStorageUsage,
            onClearCache = coordinator::clearAppCache,
            offlineCacheAvailable = coordinator.offlineCacheAvailable(),
            offlineCacheStatusLoader = coordinator::loadOfflineCacheStatus,
            onStartOfflineCacheUpdate = coordinator::startOfflineCacheUpdate,
            onCancelOfflineCacheUpdate = coordinator::cancelOfflineCacheUpdate,
            onClearOfflineCache = coordinator::clearOfflineCache,
            onForgetSavedLoginCredentials = coordinator::forgetSavedLoginCredentials,
            onAddLibrarySource = coordinator::addLibrarySource,
            librarySourceRoots = coordinator.configuredLibrarySourceRoots(),
            libraryDefinitions = coordinator.configuredLibraryDefinitions(),
            onCreateLibraryDefinition = coordinator::addLibraryDefinition,
            bookDetailRequest = audioPlaybackController?.bookDetailRequest?.collectAsState()?.value,
            onBookDetailRequestConsumed = { sequence ->
                audioPlaybackController?.consumeBookDetailRequest(sequence)
            },
            bottomOverlay = audioPlaybackController?.takeIf { showCompactAudioPlayer }?.let { controller ->
                {
                    ReadiumCompactAudioPlayer(
                        controller = controller,
                        confirmAudiobookSeek = appPreferences.confirmAudiobookSeek,
                        onConfirmAudiobookSeekChange = { enabled ->
                            onAppPreferencesChange(appPreferences.copy(confirmAudiobookSeek = enabled))
                        },
                        onClosed = coordinator::onAudioPlaybackClosed,
                        onCoverClick = coordinator::openAudioPlayer,
                        onBookDetails = { book -> controller.requestBookDetail(book) },
                        browserDock = true
                    )
                }
            }
            )
            }
        }
        is AppScreen.ReaderLoading -> ReaderLoadingScreen(
            book = screen.book,
            launchMode = screen.launchMode,
            onBack = coordinator::closeReader
        )
        is AppScreen.Reader -> ReaderScreen(
            state = screen.readerState,
            onBack = coordinator::closeReader,
            onAdjacentEpubVolume = { direction ->
                coordinator.openAdjacentEpubVolume(screen.readerState, direction)
            },
            onProgress = coordinator::onProgress,
            onPreviewProgress = coordinator::onPreviewProgress,
            onContinuousComicProgress = coordinator::onContinuousComicProgress,
            loadContinuousComicSources = coordinator::loadContinuousComicReaderSources,
            comicPageLoader = coordinator::loadCatalogImage,
            onPrepareAdjacentVolume = { direction ->
                coordinator.prepareAdjacentPaginatedComicVolume(screen.readerState, direction)
            },
            onAdjacentVolumeConfirmed = coordinator::openPreparedAdjacentComicReaderState,
            audioPlaybackController = audioPlaybackController,
            onAudioReady = coordinator::minimizeAudioReader,
            onAudioFailure = coordinator::onAudioPlaybackFailed
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderLoadingScreen(
    book: BookSummary,
    launchMode: ReaderLaunchMode,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            BookOrbitTopBar(
                title = if (launchMode == ReaderLaunchMode.PREVIEW) {
                    stringResource(R.string.reader_preview_title, book.title)
                } else {
                    book.title
                },
                backAction = onBack,
                breadcrumb = stringResource(R.string.browse_book_details)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = stringResource(R.string.cd_lagrange_logo),
                modifier = Modifier.size(96.dp)
            )
            Text("Lagrange", style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.shell_tagline),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.shell_loading_library),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StartupScreen(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = stringResource(R.string.cd_lagrange_logo),
                modifier = Modifier.size(80.dp)
            )
            Text("Lagrange", style = MaterialTheme.typography.headlineSmall)
            Text(
                message,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBrowserScreen(
    state: BrowserState,
    onRefresh: () -> Unit,
    onSessionAction: () -> Unit,
    onLibrarySelected: (String) -> Unit,
    onBookOpen: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    Scaffold(
        topBar = {
            BookOrbitTopBar(
                title = stringResource(R.string.shell_libraries_title),
                actions = {
                    TextButton(
                        onClick = onRefresh,
                        enabled = !state.isRefreshing
                    ) {
                        Text(stringResource(R.string.shell_refresh))
                    }
                    TextButton(onClick = onSessionAction) {
                        Text(
                            stringResource(
                                if (state.isOfflineSnapshot) R.string.common_sign_in else R.string.shell_sign_out
                            )
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OrbitEyebrow(stringResource(R.string.shell_connected_server))
                Text(state.serverUrl, style = MaterialTheme.typography.bodySmall)
            }
            if (isDebugBuild) {
                item {
                    Text(
                        text = stringResource(R.string.shell_pending_sync_queue, state.debugPendingProgressCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            state.message?.let { message ->
                item {
                    OrbitMessage(
                        text = message,
                        tone = if (state.isOfflineSnapshot) {
                            OrbitMessageTone.OFFLINE
                        } else {
                            OrbitMessageTone.ERROR
                        }
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        state.isLoadingLibraries -> LoadingRow(stringResource(R.string.shell_loading_libraries))
                        state.libraries.isEmpty() -> Text(
                            text = stringResource(R.string.shell_no_libraries),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                        else -> state.libraries.forEach { library ->
                            FilterChip(
                                selected = library.id == state.selectedLibraryId,
                                onClick = { onLibrarySelected(library.id) },
                                enabled = !state.isLoadingBooks,
                                label = { Text(library.name) }
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    text = stringResource(
                        if (state.selectedLibraryId == null) R.string.shell_select_library else R.string.shell_books
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (state.isLoadingBooks) {
                item {
                    LoadingRow(stringResource(R.string.shell_loading_books))
                }
            } else if (state.selectedLibraryId != null && state.books.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.shell_no_books_in_library),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            items(state.books) { book ->
                val fileId = book.fileId
                val isDownloading = fileId != null && state.downloadingFileIds.contains(fileId)
                val downloadFailed = fileId != null && state.failedDownloadFileIds.contains(fileId)
                val unavailableOffline = state.isOfflineSnapshot && !book.isDownloaded
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = book.title,
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        book.author?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Text(
                            text = localizedBookStatus(context, book, state.isOfflineSnapshot),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onBookOpen(book) },
                                enabled = !isDownloading && !unavailableOffline
                            ) {
                                Text(
                                    stringResource(
                                        when {
                                            book.isDownloaded -> R.string.shell_open_local
                                            unavailableOffline -> R.string.shell_unavailable_offline
                                            else -> R.string.shell_read_or_listen
                                        }
                                    )
                                )
                            }
                            if (book.isDownloaded) {
                                OutlinedButton(
                                    onClick = { onDeleteLocalCopy(book) },
                                    enabled = !isDownloading
                                ) {
                                    Text(stringResource(R.string.shell_delete_local))
                                }
                            } else if (fileId != null && !state.isOfflineSnapshot) {
                                if (isDownloading) {
                                    Button(
                                        onClick = {},
                                        enabled = false
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.shell_downloading),
                                            modifier = Modifier.padding(start = 8.dp)
                                        )
                                    }
                                    OutlinedButton(onClick = { onCancelDownload(book) }) {
                                        Text(stringResource(R.string.common_cancel))
                                    }
                                } else {
                                    OutlinedButton(onClick = { onDownload(book) }) {
                                        Text(
                                            stringResource(
                                                if (downloadFailed) R.string.common_retry else R.string.shell_download
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderScreen(
    state: ReaderState,
    onBack: () -> Unit,
    onAdjacentEpubVolume: (EpubSeriesVolumeDirection) -> Unit,
    onProgress: (BookSummary, Long, Int, Float?) -> Unit,
    onPreviewProgress: (BookSummary, Long, Int, Float?) -> Unit,
    onContinuousComicProgress: (BookSummary, Long, Int, Float?) -> Unit,
    loadContinuousComicSources: suspend (ReaderState) -> List<ContinuousComicReaderSource>,
    comicPageLoader: suspend (String) -> ByteArray?,
    onPrepareAdjacentVolume: suspend (ComicVolumeNavigationDirection) -> ReaderState?,
    onAdjacentVolumeConfirmed: (ReaderState) -> Unit,
    audioPlaybackController: ReadiumAudioPlaybackController?,
    onAudioReady: () -> Unit,
    onAudioFailure: (BookSummary, String) -> Unit
) {
    if (readerKeepsScreenAwake(state.book.mediaKind)) {
        KeepReaderScreenAwake()
    }
    val isPreview = state.launchMode == ReaderLaunchMode.PREVIEW
    val readerProgress: (BookSummary, Long, Int, Float?) -> Unit =
        if (isPreview) onPreviewProgress else onProgress
    if (shouldUseReadiumEpubReader(state.book.mediaKind)) {
        val context = LocalContext.current
        val epubSource = resolveEpubReaderSource(
            localFile = state.localFile,
            remotePublicationUrl = state.remotePublicationUrl
        )
        if (epubSource == null) {
            ReaderMessage(stringResource(R.string.shell_reader_epub_unpreparable))
        } else {
            val readerFile = (epubSource as? EpubReaderSource.Local)?.file
            val activeProfile = remember(epubSource, state.book.id, state.book.fileId) {
                ServerProfileStore(context).active()
            }
            val authenticatedAccountScope = activeProfile?.id?.let { AuthenticatedAccountScopeStore(context).read(it) }
            val accountScope = authenticatedAccountScope
                ?: activeProfile?.localPersistenceScopeId?.takeIf(String::isNotBlank)
            val readerAccountScope = remember(activeProfile?.id, accountScope) {
                accountScope ?: "unresolved-${UUID.randomUUID()}"
            }
            val persistenceScope = activeProfile?.let { profile ->
                accountScope?.let { account ->
                    EpubReaderScope(
                        serverUrl = normalizeServerUrl(profile.serverUrl) ?: profile.serverUrl,
                        profileId = profile.id,
                        providerId = profile.providerId,
                        accountScope = account
                    )
                }
            }
            val publicationFingerprint by produceState<String?>(
                initialValue = null,
                epubSource,
                readerFile?.absolutePath.orEmpty(),
                readerFile?.length() ?: 0L,
                readerFile?.lastModified() ?: 0L
            ) {
                value = withContext(Dispatchers.IO) {
                    when (epubSource) {
                        is EpubReaderSource.Local -> runCatching {
                            epubPublicationFingerprint(epubSource.file)
                        }.getOrDefault("")
                        is EpubReaderSource.Remote -> remoteEpubPublicationFingerprint(epubSource.url)
                    }
                }
            }
            val unavailableFingerprint = remember(epubSource) {
                "unavailable-${UUID.randomUUID()}"
            }
            val resolvedFingerprint = publicationFingerprint
            val hasPreviousSeriesVolume = !isPreview && adjacentEpubSeriesVolume(
                state.book,
                state.epubSeriesBooks,
                EpubSeriesVolumeDirection.PREVIOUS
            ) != null
            val hasNextSeriesVolume = !isPreview && adjacentEpubSeriesVolume(
                state.book,
                state.epubSeriesBooks,
                EpubSeriesVolumeDirection.NEXT
            ) != null
            if (resolvedFingerprint == null) {
                ReaderMessage(stringResource(R.string.epub_reader_preparing))
            } else ReadiumEpubReaderLauncher(
                source = epubSource,
                fileId = state.book.fileId,
                bookId = state.book.id,
                title = state.book.title,
                author = state.book.author,
                coverUrl = state.book.coverUrl,
                readerKey = epubReaderPersistenceKey(
                    profileId = activeProfile?.id.orEmpty(),
                    providerId = activeProfile?.providerId.orEmpty(),
                    accountScope = readerAccountScope,
                    serverUrl = activeProfile?.let { profile ->
                        normalizeServerUrl(profile.serverUrl) ?: profile.serverUrl
                    }.orEmpty(),
                    bookId = state.book.id,
                    fileId = state.book.fileId,
                    publicationFingerprint = resolvedFingerprint.takeIf(String::isNotBlank)
                        ?: unavailableFingerprint
                ),
                publicationFingerprint = resolvedFingerprint.takeIf(String::isNotBlank),
                persistenceScope = persistenceScope.takeIf { resolvedFingerprint.isNotBlank() },
                libraryId = state.book.libraryId,
                launchMode = state.launchMode,
                initialChapter = if (isPreview) 0 else state.pageIndex,
                initialPage = if (isPreview) 0 else state.readerPageIndex,
                initialPageCount = if (isPreview) 1 else state.book.readerPageCount ?: 1,
                initialPercent = if (isPreview) null else state.progressPercent,
                serverProgressPercent = if (isPreview) null else state.book.serverProgressPercent,
                lastReportedProgressPercent = if (isPreview) null else state.lastReportedProgressPercent,
                initialLocatorJson = if (isPreview) null else state.initialLocatorJson,
                initialCfi = state.initialCfi,
                initialAnnotationText = state.annotationText,
                initialAnnotationChapterIndex = state.annotationChapterIndex,
                initialAnnotationId = state.annotationId,
                initialAnnotationColor = state.annotationColor,
                initialAnnotationStyle = state.annotationStyle,
                hasPreviousSeriesVolume = hasPreviousSeriesVolume,
                hasNextSeriesVolume = hasNextSeriesVolume,
                openAtPublicationEnd = state.openAtPublicationEnd && !isPreview,
                onAdjacentVolume = onAdjacentEpubVolume,
                onProgress = { chapterIndex, pageIndex, pageCount, percent, locatorJson ->
                    readerProgress(
                        state.book.copy(
                            readerPageIndex = pageIndex,
                            readerPageCount = pageCount,
                            readerLocatorJson = locatorJson
                        ),
                        0L,
                        chapterIndex,
                        percent
                    )
                },
                onFinished = onBack
            )
        }
        return
    }
    if (shouldUseReadiumComicReader(state.book, state.localFile, state.comicPagesUrl)) {
        val context = LocalContext.current
        val preferenceOwner = remember(context) { resolveReaderPreferenceOwner(context) }
        val readerPreferences = remember(context, preferenceOwner, state.book.libraryId) {
            val appPreferences = AppPreferencesStore(context).read()
            preferenceOwner?.let { appPreferences.readerPreferencesFor(it, state.book.libraryId) }
                ?: LibraryReaderPreferences()
        }
        val comicProgress: (BookSummary, Long, Int, Float?) -> Unit = when {
            isPreview -> onPreviewProgress
            readerPreferences.comicLayoutMode == ReaderLayoutMode.CONTINUOUS -> onContinuousComicProgress
            else -> onProgress
        }
        val currentContinuousSource = continuousComicReaderSources(listOf(state))
        val deferredContinuousSources: (suspend () -> List<ContinuousComicReaderSource>)? =
            if (!isPreview && readerPreferences.comicLayoutMode == ReaderLayoutMode.CONTINUOUS) {
                { loadContinuousComicSources(state) }
            } else {
                null
            }
        ReadiumComicReaderLauncher(
            book = state.book,
            file = state.localFile,
            pagesUrl = state.comicPagesUrl,
            providedPageCount = state.comicPageCount,
            pageLoader = comicPageLoader,
            title = state.book.title,
            readerKey = listOf(state.book.id, state.book.fileId.orEmpty()).joinToString("|"),
            launchMode = state.launchMode,
            initialPage = if (isPreview) 0 else state.pageIndex,
            followInitialPage = !isPreview && state.followInitialPage,
            continuousSources = currentContinuousSource,
            loadContinuousSources = deferredContinuousSources,
            onProgress = { book, pageIndex, _, percent ->
                comicProgress(book, 0L, pageIndex, percent)
            },
            onFinished = onBack,
            onPrepareAdjacentVolume = onPrepareAdjacentVolume,
            onAdjacentVolumeConfirmed = onAdjacentVolumeConfirmed
        )
        return
    }
    if (state.book.mediaKind == MediaKind.COMIC) {
        ReaderMessage(stringResource(R.string.shell_reader_comic_needs_cbz))
        return
    }
    if (shouldUseReadiumPdfReader(state.book.mediaKind, state.localFile)) {
        ReadiumPdfReaderLauncher(
            file = requireNotNull(state.localFile),
            fileId = state.book.fileId,
            title = state.book.title,
            author = state.book.author,
            bookId = state.book.id,
            readerKey = listOf(state.book.id, state.book.fileId.orEmpty()).joinToString("|"),
            libraryId = state.book.libraryId,
            launchMode = state.launchMode,
            initialPage = if (isPreview) 0 else state.pageIndex,
            followInitialPage = !isPreview && state.followInitialPage,
            onProgress = { pageIndex, _, percent ->
                readerProgress(state.book, 0L, pageIndex, percent)
            },
            onFinished = onBack
        )
        return
    }
    Scaffold(
        topBar = {
            BookOrbitTopBar(
                title = if (isPreview) {
                    stringResource(R.string.reader_preview_title, state.book.title)
                } else {
                    state.book.title
                },
                backAction = onBack,
                breadcrumb = stringResource(R.string.browse_book_details)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when (state.book.mediaKind) {
                MediaKind.AUDIO -> AudioReader(
                    state = state,
                    controller = audioPlaybackController,
                    onReady = onAudioReady,
                    onFailure = onAudioFailure
                )
                MediaKind.PDF -> UnsupportedReaderView(
                    title = state.book.title,
                    message = stringResource(R.string.shell_reader_pdf_unpreparable)
                )
                MediaKind.EPUB -> Unit
                MediaKind.COMIC -> Unit
                MediaKind.UNKNOWN -> UnsupportedReaderView(
                    title = state.book.title,
                    message = stringResource(R.string.shell_reader_format_unsupported)
                )
            }
        }
    }
}

internal fun readerKeepsScreenAwake(mediaKind: MediaKind): Boolean = when (mediaKind) {
    MediaKind.EPUB, MediaKind.PDF, MediaKind.COMIC -> true
    MediaKind.AUDIO, MediaKind.UNKNOWN -> false
}

@Composable
internal fun KeepReaderScreenAwake() {
    val view = LocalView.current
    DisposableEffect(view) {
        val wasKeepingScreenOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = wasKeepingScreenOn
        }
    }
}

internal data class EpubReaderSystemBarsPolicy(
    val showStatusBar: Boolean,
    val showNavigationBar: Boolean
)

internal val EPUB_READER_SYSTEM_BARS_POLICY = EpubReaderSystemBarsPolicy(
    showStatusBar = true,
    showNavigationBar = false
)

internal fun EpubReaderTheme.usesDarkStatusBarIcons(): Boolean =
    isLightCustomReaderBackground(backgroundColor)

internal fun EpubReaderTheme.usesDarkReaderChrome(): Boolean =
    !isLightCustomReaderBackground(backgroundColor)

internal fun LibraryReaderPreferences.toggledReaderLightDarkMode(): LibraryReaderPreferences {
    val nextTheme = if (theme.usesDarkReaderChrome()) {
        EpubReaderTheme.Light
    } else {
        EpubReaderTheme.Dark
    }
    return copy(
        theme = nextTheme,
        backgroundTheme = nextTheme,
        useCustomBackground = false,
        useCustomTextColor = false
    )
}

internal data class EpubReaderProgressStatus(
    val completionPercent: Float,
    val chapterNumber: Int,
    val chapterCount: Int,
    val chapterPageNumber: Int,
    val chapterPageCount: Int,
    val overallPositionNumber: Int?,
    val overallPositionCount: Int?,
    val layoutMode: ReaderLayoutMode = ReaderLayoutMode.PAGINATED,
    val chapterTitle: String? = null
)

internal fun epubReaderProgressStatus(
    chapterIndex: Int,
    chapterCount: Int,
    pageIndex: Int,
    pageCount: Int,
    completionPercent: Float = 0f,
    overallPositionNumber: Int? = null,
    overallPositionCount: Int? = null,
    layoutMode: ReaderLayoutMode = ReaderLayoutMode.PAGINATED,
    chapterTitle: String? = null
): EpubReaderProgressStatus {
    val safeChapterCount = chapterCount.coerceAtLeast(1)
    val safeChapterIndex = chapterIndex.coerceIn(0, safeChapterCount - 1)
    val safePageCount = pageCount.coerceAtLeast(1)
    val safePageIndex = pageIndex.coerceIn(0, safePageCount - 1)
    val safeOverallCount = overallPositionCount?.takeIf { it > 0 }
    val safeOverallNumber = overallPositionNumber
        ?.takeIf { safeOverallCount != null }
        ?.coerceIn(1, requireNotNull(safeOverallCount))
    return EpubReaderProgressStatus(
        completionPercent = completionPercent.takeIf { it.isFinite() }?.coerceIn(0f, 100f) ?: 0f,
        chapterNumber = safeChapterIndex + 1,
        chapterCount = safeChapterCount,
        chapterPageNumber = safePageIndex + 1,
        chapterPageCount = safePageCount,
        overallPositionNumber = safeOverallNumber,
        overallPositionCount = safeOverallCount,
        layoutMode = layoutMode,
        chapterTitle = chapterTitle?.trim()?.takeIf { it.isNotBlank() }
    )
}

internal fun epubReaderPersistenceKey(
    profile: ServerProfile?,
    accountScope: String?,
    bookId: String,
    fileId: String?,
    file: File,
    publicationFingerprint: String = epubPublicationFingerprint(file)
): String = epubReaderPersistenceKey(
    profileId = profile?.id.orEmpty(),
    providerId = profile?.providerId.orEmpty(),
    accountScope = accountScope.orEmpty(),
    serverUrl = profile?.serverUrl.orEmpty(),
    bookId = bookId,
    fileId = fileId,
    publicationFingerprint = publicationFingerprint
)

internal fun epubReaderPersistenceKey(
    profileId: String,
    providerId: String,
    accountScope: String,
    serverUrl: String,
    bookId: String,
    fileId: String?,
    publicationFingerprint: String
): String = epubReaderPersistenceScopePrefix(
    profileId = profileId,
    providerId = providerId,
    accountScope = accountScope,
    serverUrl = serverUrl
) + unambiguousPersistenceKey(
    bookId,
    fileId.orEmpty(),
    publicationFingerprint
)

internal fun EpubReaderProgressStatus.displayText(): String = buildList {
    add("${completionPercent.roundToInt()}%")
    overallPagePair()?.let { (number, count) -> add("Page $number/$count") }
    if (overallPagePair() == null && layoutMode == ReaderLayoutMode.PAGINATED) {
        add("Page $chapterPageNumber/$chapterPageCount")
    }
    add("Chapter $chapterNumber/$chapterCount")
}.joinToString(" · ")

internal fun EpubReaderProgressStatus.accessibilityText(): String = buildList {
    add("Book completion ${completionPercent.roundToInt()} percent")
    overallPagePair()?.let { (number, count) -> add("page $number of $count") }
    if (overallPagePair() == null && layoutMode == ReaderLayoutMode.PAGINATED) {
        add("page $chapterPageNumber of $chapterPageCount")
    }
    add("chapter $chapterNumber of $chapterCount")
}.joinToString("; ")

private fun EpubReaderProgressStatus.overallPagePair(): Pair<Int, Int>? {
    val count = overallPositionCount ?: return null
    val number = overallPositionNumber ?: return null
    if (count <= 0 || number !in 1..count) return null
    return number to count
}

@Composable
private fun AudioReader(
    state: ReaderState,
    controller: ReadiumAudioPlaybackController?,
    onReady: () -> Unit,
    onFailure: (BookSummary, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var errorMessage by remember(state.book.id, state.book.fileId, state.launchMode) {
        mutableStateOf<String?>(null)
    }
    val audiobookUnavailableMessage = stringResource(R.string.shell_audiobook_unavailable)
    val audiobookTimeoutMessage = stringResource(R.string.shell_audiobook_timeout)
    val audiobookFailedMessage = stringResource(R.string.shell_audiobook_failed)
    val audiobookPreparingMessage = stringResource(R.string.shell_audiobook_preparing)
    LaunchedEffect(
        state.book.id,
        state.book.fileId,
        state.launchMode,
        state.localFile,
        state.streamUrl
    ) {
        val audioController = controller
        val file = state.localFile?.takeIf { it.isFile }
        val streamUrl = state.streamUrl?.takeIf { it.isNotBlank() }
        if (audioController == null || (file == null && streamUrl == null)) {
            val message = audiobookUnavailableMessage
            errorMessage = message
            onFailure(state.book, message)
            return@LaunchedEffect
        }
        val result = try {
            withTimeoutOrNull(AUDIO_PREPARATION_TIMEOUT_MILLIS) {
                audioController.open(
                    book = state.book,
                    file = file,
                    streamUrl = streamUrl,
                    initialPositionMs = state.lastKnownPosition,
                    launchMode = state.launchMode,
                    audioFiles = state.audioFiles,
                    aggregateDurationMs = state.audioTotalDurationMs
                )
            } ?: ReadiumAudioOpenResult.Error(
                audiobookTimeoutMessage
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e("ReadiumAudio", "Audiobook preparation failed for ${state.book.id}", error)
            ReadiumAudioOpenResult.Error(audiobookFailedMessage)
        }
        when (result) {
            is ReadiumAudioOpenResult.Error -> errorMessage = result.message
            is ReadiumAudioOpenResult.Opened -> {
                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    (context as? Activity)?.let { activity ->
                        ActivityCompat.requestPermissions(
                            activity,
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            AUDIO_NOTIFICATION_PERMISSION_REQUEST
                        )
                    }
                }
                onReady()
            }
        }
        if (result is ReadiumAudioOpenResult.Error) {
            withTimeoutOrNull(AUDIO_CLOSE_TIMEOUT_MILLIS) {
                runCatching { audioController.close() }
            }
            onFailure(state.book, result.message)
        }
    }
    if (errorMessage != null) {
        ReaderMessage(requireNotNull(errorMessage))
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingRow(audiobookPreparingMessage)
        }
    }
}

private val EPUB_READER_FOOTER_TEXT_STYLE = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 13.sp,
    lineHeight = 16.sp
)

@Composable
internal fun EpubReaderProgressFooter(
    status: EpubReaderProgressStatus,
    theme: EpubReaderTheme,
    modifier: Modifier = Modifier,
    customBackgroundColor: Int? = null,
    showBorder: Boolean = false,
    showTimeAndBattery: Boolean = false,
    showChapterTitle: Boolean = false,
    showPageProgress: Boolean = true,
    progressReady: Boolean = true
) {
    val footerBackground = customBackgroundColor ?: theme.backgroundColor
    val footerContent = if (customBackgroundColor != null) {
        Color(customReaderBackgroundTextColor(customBackgroundColor)).copy(alpha = 0.78f)
    } else {
        Color(android.graphics.Color.parseColor(theme.foregroundCss)).copy(alpha = 0.78f)
    }
    val paginated = status.layoutMode == ReaderLayoutMode.PAGINATED
    val pageNumber = status.overallPositionNumber
        ?: status.chapterPageNumber.takeIf { paginated }
    val pageCount = status.overallPositionCount
        ?: status.chapterPageCount.takeIf { paginated }
    val hasPage = pageNumber != null && pageCount != null
    val centerText = if (hasPage) {
        stringResource(
            R.string.chrome_progress_compact_summary,
            status.completionPercent.roundToInt(),
            requireNotNull(pageNumber),
            requireNotNull(pageCount),
            status.chapterNumber,
            status.chapterCount
        )
    } else {
        stringResource(
            R.string.chrome_progress_compact_summary_chapter_only,
            status.completionPercent.roundToInt(),
            status.chapterNumber,
            status.chapterCount
        )
    }
    val accessibilityText = if (hasPage) {
        stringResource(
            R.string.chrome_progress_a11y_compact_summary,
            status.completionPercent.roundToInt(),
            requireNotNull(pageNumber),
            requireNotNull(pageCount),
            status.chapterNumber,
            status.chapterCount
        )
    } else {
        stringResource(
            R.string.chrome_progress_a11y_compact_summary_chapter_only,
            status.completionPercent.roundToInt(),
            status.chapterNumber,
            status.chapterCount
        )
    }
    BoxWithConstraints(modifier = modifier) {
        val availableWidthDp = (maxWidth.value - 16.dp.value).roundToInt().coerceAtLeast(0)
        val visibleRows = epubReaderStatusRows(
            availableWidthDp = availableWidthDp,
            showTimeAndBattery = showTimeAndBattery,
            showChapterTitle = showChapterTitle,
            showPageProgress = showPageProgress,
            progressReady = progressReady,
            chapterTitleAvailable = status.chapterTitle != null
        )
        val footerHeightDp = epubReaderProgressFooterHeightDp(visibleRows)
        Surface(
            modifier = Modifier.fillMaxWidth().height(footerHeightDp.dp),
            color = Color(footerBackground),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (showBorder) {
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.TopCenter),
                        color = footerContent.copy(alpha = 0.28f),
                        thickness = 0.5.dp
                    )
                }
                if (visibleRows.isSingleRow) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = EPUB_READER_STATUS_VERTICAL_PADDING_DP.dp),
                        horizontalArrangement = Arrangement.spacedBy(
                            EPUB_READER_STATUS_HORIZONTAL_SPACING_DP.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (visibleRows.showPageProgress) {
                            EpubReaderPageProgressItem(
                                text = centerText,
                                accessibilityText = accessibilityText,
                                contentColor = footerContent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (visibleRows.showTimeAndBattery) {
                            ReaderDeviceStatus(
                                contentColor = footerContent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(EPUB_READER_STATUS_ROW_HEIGHT_DP.dp)
                                    .testTag("epub-reader-status-time-battery")
                            )
                        }
                        if (visibleRows.showChapterTitle) {
                            EpubReaderChapterTitleItem(
                                title = status.chapterTitle.orEmpty(),
                                contentColor = footerContent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = EPUB_READER_STATUS_VERTICAL_PADDING_DP.dp),
                        verticalArrangement = Arrangement.spacedBy(EPUB_READER_STATUS_ROW_SPACING_DP.dp)
                    ) {
                        if (visibleRows.showPageProgress) {
                            EpubReaderPageProgressItem(
                                text = centerText,
                                accessibilityText = accessibilityText,
                                contentColor = footerContent,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (visibleRows.showTimeAndBattery) {
                            ReaderDeviceStatus(
                                contentColor = footerContent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(EPUB_READER_STATUS_ROW_HEIGHT_DP.dp)
                                    .testTag("epub-reader-status-time-battery")
                            )
                        }
                        if (visibleRows.showChapterTitle) {
                            EpubReaderChapterTitleItem(
                                title = status.chapterTitle.orEmpty(),
                                contentColor = footerContent,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpubReaderPageProgressItem(
    text: String,
    accessibilityText: String,
    contentColor: Color,
    modifier: Modifier
) {
    Text(
        text = text,
        color = contentColor,
        style = EPUB_READER_FOOTER_TEXT_STYLE,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .height(EPUB_READER_STATUS_ROW_HEIGHT_DP.dp)
            .semantics { this.contentDescription = accessibilityText }
            .testTag("epub-reader-status-page-progress")
    )
}

@Composable
private fun EpubReaderChapterTitleItem(
    title: String,
    contentColor: Color,
    modifier: Modifier
) {
    Box(
        modifier = modifier.height(EPUB_READER_STATUS_ROW_HEIGHT_DP.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = title,
            color = contentColor,
            style = EPUB_READER_FOOTER_TEXT_STYLE,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("epub-reader-status-chapter-title")
        )
    }
}

private data class ReaderDeviceStatusSnapshot(
    val batteryLevel: Int?,
    val clockText: String
)

@Composable
private fun rememberReaderDeviceStatus(): ReaderDeviceStatusSnapshot {
    val context = LocalContext.current
    var status by remember {
        mutableStateOf(
            ReaderDeviceStatusSnapshot(readReaderBatteryLevel(context), currentReaderClockText())
        )
    }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(30_000L)
            status = ReaderDeviceStatusSnapshot(
                readReaderBatteryLevel(context),
                currentReaderClockText()
            )
        }
    }
    return status
}

@Composable
private fun ReaderBatteryStatus(
    batteryLevel: Int?,
    contentColor: Color,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = readerBatteryIcon(batteryLevel),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = batteryLevel?.let { "$it%" } ?: "--",
            color = contentColor,
            style = textStyle,
            maxLines = 1
        )
    }
}

@Composable
private fun ReaderClockStatus(
    clockText: String,
    contentColor: Color,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    Text(
        text = clockText,
        modifier = modifier,
        color = contentColor,
        style = textStyle,
        maxLines = 1
    )
}

/**
 * Places its content only when all of it fits the width on offer. A clock or battery level that is
 * cut short still reads as a value, only a wrong one, so it is left out instead.
 */
@Composable
private fun ShownOnlyWhenItFits(
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.map { measurable ->
            measurable.measure(Constraints(maxHeight = constraints.maxHeight))
        }
        val contentWidth = placeables.maxOfOrNull { it.width } ?: 0
        val contentHeight = placeables.maxOfOrNull { it.height } ?: 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else contentWidth
        val height = constraints.constrainHeight(contentHeight)
        layout(width, height) {
            if (contentWidth <= width) {
                placeables.forEach { placeable ->
                    placeable.placeRelative(
                        x = if (alignEnd) width - placeable.width else 0,
                        y = (height - placeable.height) / 2
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderDeviceStatus(
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    val status = rememberReaderDeviceStatus()
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        ReaderBatteryStatus(
            batteryLevel = status.batteryLevel,
            contentColor = contentColor,
            textStyle = EPUB_READER_FOOTER_TEXT_STYLE
        )
        ReaderClockStatus(
            clockText = status.clockText,
            contentColor = contentColor,
            textStyle = EPUB_READER_FOOTER_TEXT_STYLE
        )
    }
}

private fun readReaderBatteryLevel(context: Context): Int? =
    context.getSystemService(BatteryManager::class.java)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?.takeIf { it in 0..100 }

private fun readerBatteryIcon(level: Int?): ImageVector = when {
    level == null -> Icons.Outlined.Battery0Bar
    level >= 95 -> Icons.Outlined.BatteryFull
    level >= 80 -> Icons.Outlined.Battery6Bar
    level >= 65 -> Icons.Outlined.Battery5Bar
    level >= 50 -> Icons.Outlined.Battery4Bar
    level >= 35 -> Icons.Outlined.Battery3Bar
    level >= 20 -> Icons.Outlined.Battery2Bar
    level >= 5 -> Icons.Outlined.Battery1Bar
    else -> Icons.Outlined.Battery0Bar
}

private fun currentReaderClockText(): String = DateTimeFormatter
    .ofPattern("HH:mm", Locale.getDefault())
    .format(LocalTime.now())

@Composable
internal fun EpubReaderDismissScrim(
    modifier: Modifier = Modifier,
    backgroundAlpha: Float = 0.32f,
    contentDescription: String = stringResource(R.string.chrome_dismiss_options),
    onDismiss: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backgroundAlpha.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss
            )
            .semantics { this.contentDescription = contentDescription }
    )
}

internal data class ReaderChromePositionState(
    val currentIndex: Int,
    val itemCount: Int,
    val canGoPrevious: Boolean,
    val canGoNext: Boolean
)

internal fun readerChromePositionState(currentIndex: Int, itemCount: Int): ReaderChromePositionState {
    val safeCount = itemCount.coerceAtLeast(1)
    val safeIndex = currentIndex.coerceIn(0, safeCount - 1)
    return ReaderChromePositionState(
        currentIndex = safeIndex,
        itemCount = safeCount,
        canGoPrevious = safeIndex > 0,
        canGoNext = safeIndex < safeCount - 1
    )
}

internal fun normalizedReaderProgression(value: Float?): Float =
    value?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

internal data class ReaderChromeProgressionState(
    val value: Float,
    val enabled: Boolean
)

internal fun readerChromeProgressionState(
    currentProgression: Float?,
    hasSelectionCallback: Boolean
): ReaderChromeProgressionState = ReaderChromeProgressionState(
    value = normalizedReaderProgression(currentProgression),
    enabled = currentProgression != null && hasSelectionCallback
)

internal const val READER_TAP_ZONE_TUTORIAL_DURATION_MILLIS = 3_000L
internal const val READER_TAP_ZONE_TUTORIAL_LABEL_FONT_SIZE_SP = 28
internal const val READER_POSITION_CONTROL_HEIGHT_FRACTION = 0.75f
internal const val READER_OPTIONS_DEFAULT_HEIGHT_FRACTION = 2f / 3f
internal const val READER_OPTIONS_MAX_HEIGHT_FRACTION = 0.92f
internal const val READER_OPTIONS_RESIZE_HANDLE_MIN_HEIGHT_DP = 48

internal fun readerOptionsHeightFractionAfterDrag(
    currentFraction: Float,
    dragAmountPx: Float,
    containerHeightPx: Float,
    minimumHeightFraction: Float
): Float {
    if (!containerHeightPx.isFinite() || containerHeightPx <= 0f) return currentFraction
    val minimumFraction = minimumHeightFraction.coerceIn(0f, READER_OPTIONS_MAX_HEIGHT_FRACTION)
    return (currentFraction - dragAmountPx / containerHeightPx)
        .coerceIn(minimumFraction, READER_OPTIONS_MAX_HEIGHT_FRACTION)
}

internal data class ReaderTapZoneTutorialRegion(
    val label: String,
    @StringRes val labelRes: Int,
    val rect: ReaderTapZoneRect,
    val red: Int,
    val green: Int,
    val blue: Int,
    val alpha: Float,
    val useDarkLabel: Boolean = false
)

private fun readerTapZoneTutorialRegion(
    region: ReaderTapZoneRegion,
    highContrast: Boolean
): ReaderTapZoneTutorialRegion {
    val (red, green, blue) = if (highContrast) {
        when (region.action) {
            ReaderTapZoneAction.PREVIOUS -> Triple(197, 26, 26)
            ReaderTapZoneAction.MENU -> Triple(0, 63, 143)
            ReaderTapZoneAction.NEXT -> Triple(255, 193, 7)
        }
    } else {
        when (region.action) {
            ReaderTapZoneAction.PREVIOUS -> Triple(255, 114, 118)
            ReaderTapZoneAction.MENU -> Triple(0, 0, 0)
            ReaderTapZoneAction.NEXT -> Triple(144, 238, 144)
        }
    }
    return ReaderTapZoneTutorialRegion(
        label = region.action.displayName,
        labelRes = region.action.displayNameRes,
        rect = region.rect,
        red = red,
        green = green,
        blue = blue,
        alpha = if (highContrast) 1f else 0.5f,
        useDarkLabel = highContrast && region.action == ReaderTapZoneAction.NEXT
    )
}

@Suppress("UNUSED_PARAMETER")
internal fun readerTapZoneTutorialRegions(
    readingDirection: LibraryReadingDirection,
    continuous: Boolean = false,
    layout: ReaderTapZoneLayout = ReaderTapZoneLayout.CURRENT_EDGES,
    invertMode: ReaderTapZoneInvertMode = ReaderTapZoneInvertMode.NONE,
    highContrast: Boolean = false
): List<ReaderTapZoneTutorialRegion> = readerTapZoneRegions(
    layout = layout,
    readingDirection = readingDirection,
    invertMode = invertMode
).map { region -> readerTapZoneTutorialRegion(region, highContrast) }

internal val READER_TAP_ZONE_TUTORIAL_REGIONS = readerTapZoneTutorialRegions(
    readingDirection = LibraryReadingDirection.LEFT_TO_RIGHT
)

internal val CONTINUOUS_SCROLL_TUTORIAL_REGIONS = READER_TAP_ZONE_TUTORIAL_REGIONS

@Composable
internal fun ReaderTapZoneTutorial(
    onDismiss: () -> Unit,
    readingDirection: LibraryReadingDirection = LibraryReadingDirection.LEFT_TO_RIGHT,
    continuous: Boolean = false,
    tapZoneLayout: ReaderTapZoneLayout = ReaderTapZoneLayout.CURRENT_EDGES,
    tapZoneInvertMode: ReaderTapZoneInvertMode = ReaderTapZoneInvertMode.NONE,
    highContrast: Boolean = false,
    modifier: Modifier = Modifier
) {
    val regions = remember(
        readingDirection,
        continuous,
        tapZoneLayout,
        tapZoneInvertMode,
        highContrast
    ) {
        readerTapZoneTutorialRegions(
            readingDirection = readingDirection,
            continuous = continuous,
            layout = tapZoneLayout,
            invertMode = tapZoneInvertMode,
            highContrast = highContrast
        )
    }
    val interactionSources = remember(
        readingDirection,
        continuous,
        tapZoneLayout,
        tapZoneInvertMode
    ) {
        List(regions.size) { MutableInteractionSource() }
    }
    val tutorialDescription = stringResource(R.string.tutorial_content_description)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val containerModifier = modifier
            .fillMaxSize()
            .testTag("reader-tap-zone-tutorial")
            .semantics { contentDescription = tutorialDescription }
        BoxWithConstraints(modifier = containerModifier) {
            regions.forEachIndexed { index, region ->
                val rect = region.rect
                ReaderTapZoneTutorialRegion(
                    region = region,
                    interactionSource = interactionSources[index],
                    modifier = Modifier
                        .offset(
                            x = maxWidth * rect.x,
                            y = maxHeight * rect.y
                        )
                        .width(maxWidth * rect.width)
                        .height(maxHeight * rect.height),
                    onDismiss = onDismiss
                )
            }
            if (continuous) {
                Text(
                    text = stringResource(R.string.tutorial_swipe_hint),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                        .background(
                            if (highContrast) Color.Black else Color.Black.copy(alpha = 0.7f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(onClick = onDismiss)
                        .testTag("reader-tap-zone-continuous-swipe-hint")
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ReaderTapZoneTutorialRegion(
    region: ReaderTapZoneTutorialRegion,
    interactionSource: MutableInteractionSource,
    modifier: Modifier,
    onDismiss: () -> Unit
) {
    val tapRegionDescription = stringResource(
        R.string.tutorial_tap_region_description,
        stringResource(region.labelRes)
    )
    Box(
        modifier = modifier
            .background(Color(region.red, region.green, region.blue).copy(alpha = region.alpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss
            )
            .testTag("reader-tap-zone-${region.label.lowercase().replace(' ', '-')}")
            .semantics { contentDescription = tapRegionDescription },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(region.labelRes),
            color = if (region.useDarkLabel) Color.Black else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = READER_TAP_ZONE_TUTORIAL_LABEL_FONT_SIZE_SP.sp
        )
    }
}

@Composable
internal fun ViewOnlyModeBanner(
    onConfirmReadMode: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    onPrepareConfirmation: () -> Unit = {},
    bannerText: String = stringResource(R.string.preview_banner_label),
    contentDescription: String = stringResource(R.string.preview_banner_content_description),
    progressPercent: Float? = null,
    pageIndex: Int? = null,
    pageCount: Int? = null,
    compactFooter: Boolean = false,
    showBorder: Boolean = false,
    bannerColor: Color? = null,
    bannerContentColor: Color? = null,
    dialogText: String = stringResource(R.string.preview_dialog_text),
    confirmText: String = stringResource(R.string.preview_switch_to_reading)
) {
    var showConfirmation by remember { mutableStateOf(false) }
    val percentText = progressPercent
        ?.takeIf { it.isFinite() }
        ?.coerceIn(0f, 100f)
        ?.roundToInt()
        ?.let { stringResource(R.string.preview_banner_percent, it) }
    val pageText = if (pageIndex != null && pageCount != null && pageCount > 0) {
        stringResource(R.string.preview_banner_page_progress, pageIndex.coerceIn(0, pageCount - 1) + 1, pageCount)
    } else null
    val primaryText = listOfNotNull(bannerText, percentText).joinToString(" · ")
    val resolvedBannerBackgroundColor = if (compactFooter) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        bannerColor ?: MaterialTheme.colorScheme.primaryContainer
    }
    val resolvedBannerContentColor = if (compactFooter) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        bannerContentColor ?: MaterialTheme.colorScheme.onPrimaryContainer
    }
    val textStyle = if (compactFooter) {
        MaterialTheme.typography.labelSmall
    } else {
        MaterialTheme.typography.labelLarge
    }
    val textMeasurer = rememberTextMeasurer()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("view-only-mode-banner")
            .clickable {
                onPrepareConfirmation()
                showConfirmation = true
            },
        color = resolvedBannerBackgroundColor,
        contentColor = resolvedBannerContentColor,
        shape = shape,
        tonalElevation = if (compactFooter) 0.dp else 2.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .then(if (compactFooter) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .semantics {
                    this.contentDescription = listOfNotNull(contentDescription, percentText, pageText)
                        .joinToString(". ")
                },
            contentAlignment = Alignment.Center
        ) {
            val primaryWidth = textMeasurer.measure(primaryText, style = textStyle).size.width
            val pageWidth = pageText?.let { textMeasurer.measure(it, style = textStyle).size.width }
            val density = LocalDensity.current
            val horizontalPadding = with(density) { if (compactFooter) 16.dp.toPx() else 24.dp.toPx() }
            val availableWidth = with(density) { maxWidth.toPx().roundToInt() } - horizontalPadding.roundToInt()
            val spacingAndPadding = with(density) { 8.dp.roundToPx() }
            val showPage = pageWidth != null && primaryWidth + pageWidth + spacingAndPadding <= availableWidth
            if (showBorder) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = resolvedBannerContentColor.copy(alpha = 0.28f),
                    thickness = 0.5.dp
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compactFooter) 8.dp else 12.dp,
                        vertical = if (compactFooter) 2.dp else 10.dp
                    ),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = bannerText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = textStyle,
                    modifier = when {
                        compactFooter && percentText != null -> Modifier
                        percentText != null -> Modifier.weight(1f)
                        else -> Modifier.fillMaxWidth()
                    }
                )
                if (percentText != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(text = percentText, maxLines = 1, style = textStyle)
                }
                if (showPage) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = pageText.orEmpty(),
                        maxLines = 1,
                        style = textStyle,
                        modifier = Modifier.testTag("view-only-page-progress")
                    )
                }
            }
        }
    }
    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { showConfirmation = false },
            title = { Text(stringResource(R.string.preview_leave_title)) },
            text = { Text(dialogText) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmation = false
                        onConfirmReadMode()
                    },
                    modifier = Modifier.testTag("view-only-confirm-read-mode")
                ) { Text(confirmText) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmation = false },
                    modifier = Modifier.testTag("view-only-cancel-read-mode")
                ) { Text(stringResource(R.string.common_cancel)) }
            },
            modifier = Modifier.testTag("view-only-confirmation-dialog")
        )
    }
}

private const val READER_BOTTOM_ACTION_TARGET_DP = 48

private data class ReaderBottomAction(
    val id: String,
    val label: String,
    val contentDescription: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
internal fun ReaderLightweightChrome(
    title: String,
    theme: EpubReaderTheme,
    positionKind: String,
    positionTitles: List<String>,
    currentPosition: Int,
    currentProgression: Float? = null,
    onBackToReading: () -> Unit,
    onCloseBook: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTypography: () -> Unit = onOpenSettings,
    onOpenAppearance: () -> Unit = onOpenSettings,
    onToggleDarkLight: () -> Unit = {},
    onPositionSelected: (Int) -> Unit,
    onProgressionSelected: ((Float) -> Unit)? = null,
    listPositionKind: String = positionKind,
    listPositionTitles: List<String> = positionTitles,
    currentListPosition: Int = currentPosition,
    onListPositionSelected: (Int) -> Unit = onPositionSelected,
    listPositionEnabled: Boolean = true,
    secondaryPositionKind: String? = null,
    secondaryCurrentPosition: Int = 0,
    secondaryPositionCount: Int = 0,
    onSecondaryPositionSelected: ((Int) -> Unit)? = null,
    onListenToNarration: (() -> Unit)? = null,
    onOpenBookmarks: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val entries = positionTitles.ifEmpty { listOf(positionKind) }
    val position = readerChromePositionState(currentPosition, entries.size)
    val listEntries = listPositionTitles.ifEmpty { listOf(listPositionKind) }
    val listPosition = readerChromePositionState(currentListPosition, listEntries.size)
    val secondaryPosition = secondaryPositionKind?.let {
        readerChromePositionState(secondaryCurrentPosition, secondaryPositionCount)
    }
    var sliderPosition by remember(position.currentIndex) { mutableStateOf(position.currentIndex.toFloat()) }
    val progressionState = readerChromeProgressionState(
        currentProgression = currentProgression,
        hasSelectionCallback = onProgressionSelected != null
    )
    var sliderProgression by remember(currentProgression) {
        mutableStateOf(progressionState.value)
    }
    val hasContinuousProgression = progressionState.enabled
    var showPositionList by remember { mutableStateOf(false) }
    var showMoreActionsMenu by remember { mutableStateOf(false) }
    val chapterKind = stringResource(R.string.chrome_chapter_kind)
    val closeBookDescription = stringResource(R.string.chrome_close_book)
    val previousPositionDescription = stringResource(R.string.chrome_previous_position, positionKind.lowercase())
    val nextPositionDescription = stringResource(R.string.chrome_next_position, positionKind.lowercase())
    val progressionJumpBarDescription = stringResource(R.string.chrome_progression_jump_bar, positionKind.lowercase())
    val jumpBarDescription = stringResource(R.string.chrome_jump_bar, positionKind.lowercase())
    val positionStateDescription = stringResource(
        R.string.chrome_position_state,
        position.currentIndex + 1,
        position.itemCount
    )
    val secondaryPreviousDescription = if (secondaryPositionKind != null) {
        stringResource(R.string.chrome_previous_position, secondaryPositionKind.lowercase())
    } else null
    val secondaryNextDescription = if (secondaryPositionKind != null) {
        stringResource(R.string.chrome_next_position, secondaryPositionKind.lowercase())
    } else null
    val listenNarrationDescription = stringResource(R.string.chrome_listen_narration)
    val readerSettingsDescription = stringResource(R.string.chrome_reader_settings)
    val typographyDescription = stringResource(R.string.chrome_typography)
    val appearanceDescription = stringResource(R.string.chrome_appearance)
    val listenLabel = stringResource(R.string.chrome_listen)
    val readerModeIsDark = theme.usesDarkReaderChrome()
    val lightModeLabel = stringResource(R.string.chrome_light_mode)
    val darkModeLabel = stringResource(R.string.chrome_dark_mode)
    val readerModeLabel = if (readerModeIsDark) darkModeLabel else lightModeLabel
    val modeToggleDescription = stringResource(
        if (readerModeIsDark) R.string.chrome_switch_to_light_mode else R.string.chrome_switch_to_dark_mode
    )
    val modeToggleIcon = if (readerModeIsDark) Icons.Default.LightMode else Icons.Default.DarkMode
    val moreReaderActionsDescription = stringResource(R.string.chrome_more_reader_actions)
    val listActionLabel = stringResource(
        if (listPositionKind == "Chapter" || listPositionKind == chapterKind) {
            R.string.chrome_chapters
        } else {
            R.string.chrome_pages
        }
    )
    val bottomActions = buildList {
        add(
            ReaderBottomAction(
                id = "position-list",
                label = listActionLabel,
                contentDescription = listActionLabel,
                icon = Icons.AutoMirrored.Filled.List,
                enabled = listPositionEnabled,
                onClick = { showPositionList = true }
            )
        )
        if (onListenToNarration != null) {
            add(
                ReaderBottomAction(
                    id = "listen",
                    label = listenLabel,
                    contentDescription = listenNarrationDescription,
                    icon = Icons.Default.RecordVoiceOver,
                    onClick = { onListenToNarration() }
                )
            )
        }
        add(
            ReaderBottomAction(
                id = "typography",
                label = typographyDescription,
                contentDescription = typographyDescription,
                icon = Icons.Default.FormatSize,
                onClick = onOpenTypography
            )
        )
        add(
            ReaderBottomAction(
                id = "appearance",
                label = appearanceDescription,
                contentDescription = appearanceDescription,
                icon = Icons.Default.Palette,
                onClick = onOpenAppearance
            )
        )
    }
    val bookmarksDescription = stringResource(R.string.epub_bookmarks_title)
    val palette = theme.readerOptionsPalette()
    val parentTypography = MaterialTheme.typography
    val parentShapes = MaterialTheme.shapes
    val colors = remember(theme) {
        if (theme.isOled()) {
            oledReaderColorScheme()
        } else if (theme.usesDarkReaderChrome()) {
            darkColorScheme(
                primary = Color(palette.accent),
                onPrimary = Color(palette.onAccent),
                primaryContainer = Color(palette.surfaceVariant),
                onPrimaryContainer = Color(palette.content),
                background = Color(palette.container),
                onBackground = Color(palette.content),
                surface = Color(palette.container),
                onSurface = Color(palette.content),
                surfaceVariant = Color(palette.surfaceVariant),
                onSurfaceVariant = Color(palette.mutedContent),
                outline = Color(palette.outline)
            )
        } else {
            lightColorScheme(
                primary = Color(palette.accent),
                onPrimary = Color(palette.onAccent),
                primaryContainer = Color(palette.surfaceVariant),
                onPrimaryContainer = Color(palette.content),
                background = Color(palette.container),
                onBackground = Color(palette.content),
                surface = Color(palette.container),
                onSurface = Color(palette.content),
                surfaceVariant = Color(palette.surfaceVariant),
                onSurfaceVariant = Color(palette.mutedContent),
                outline = Color(palette.outline)
            )
        }
    }

    // OLED chrome is opaque so page text never bleeds through a black bar.
    val chromeSurfaceAlpha = if (theme.isOled()) 1f else 0.96f
    MaterialTheme(colorScheme = colors, typography = parentTypography, shapes = parentShapes) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val positionControlHeight = (maxHeight * READER_POSITION_CONTROL_HEIGHT_FRACTION)
                .coerceAtLeast(240.dp)
                .coerceAtMost(maxHeight)
            EpubReaderDismissScrim(
                backgroundAlpha = 0f,
                contentDescription = stringResource(R.string.chrome_dismiss_scrim),
                onDismiss = onBackToReading
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("reader-lightweight-top-bar"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = chromeSurfaceAlpha),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 5.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onCloseBook,
                        modifier = Modifier.semantics { contentDescription = closeBookDescription },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Text(stringResource(R.string.chrome_exit), modifier = Modifier.padding(start = 4.dp))
                    }
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (onOpenBookmarks != null) {
                        IconButton(
                            onClick = onOpenBookmarks,
                            modifier = Modifier.semantics {
                                contentDescription = bookmarksDescription
                            }
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null)
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .testTag("reader-lightweight-settings")
                            .semantics { contentDescription = readerSettingsDescription }
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(72.dp)
                    .height(positionControlHeight)
                    .testTag("reader-lightweight-position-control"),
                shape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = chromeSurfaceAlpha),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 5.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!hasContinuousProgression) {
                        IconButton(
                            enabled = position.canGoPrevious,
                            onClick = { onPositionSelected(position.currentIndex - 1) }
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowUp,
                                contentDescription = previousPositionDescription
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.width(64.dp).weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        BoxWithConstraints(contentAlignment = Alignment.Center) {
                            if (hasContinuousProgression) {
                                Slider(
                                    value = sliderProgression,
                                    onValueChange = { sliderProgression = normalizedReaderProgression(it) },
                                    onValueChangeFinished = {
                                        onProgressionSelected?.invoke(normalizedReaderProgression(sliderProgression))
                                    },
                                    valueRange = 0f..1f,
                                    modifier = Modifier
                                        .requiredWidth(maxHeight)
                                        .rotate(90f)
                                        .semantics {
                                            contentDescription = progressionJumpBarDescription
                                            stateDescription = "${(sliderProgression * 100).roundToInt()}%"
                                        }
                                )
                            } else {
                                Slider(
                                    value = sliderPosition,
                                    onValueChange = { sliderPosition = it },
                                    onValueChangeFinished = {
                                        onPositionSelected(sliderPosition.roundToInt().coerceIn(0, position.itemCount - 1))
                                    },
                                    valueRange = 0f..(position.itemCount - 1).coerceAtLeast(1).toFloat(),
                                    steps = (position.itemCount - 2).coerceAtLeast(0),
                                    enabled = position.itemCount > 1,
                                    modifier = Modifier
                                        .requiredWidth(maxHeight)
                                        .rotate(90f)
                                        .semantics {
                                            contentDescription = jumpBarDescription
                                            stateDescription = positionStateDescription
                                        }
                                )
                            }
                        }
                    }
                    Text(
                        if (hasContinuousProgression) {
                            "${(sliderProgression * 100).roundToInt()}%"
                        } else {
                            "${position.currentIndex + 1}/${position.itemCount}"
                        },
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (!hasContinuousProgression) {
                        IconButton(
                            enabled = position.canGoNext,
                            onClick = { onPositionSelected(position.currentIndex + 1) }
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = nextPositionDescription
                            )
                        }
                    }
                    if (
                        secondaryPositionKind != null &&
                        secondaryPosition != null &&
                        onSecondaryPositionSelected != null
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        IconButton(
                            enabled = secondaryPosition.canGoPrevious,
                            onClick = {
                                onSecondaryPositionSelected(secondaryPosition.currentIndex - 1)
                            }
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowUp,
                                contentDescription = secondaryPreviousDescription
                            )
                        }
                        val chapterPositionDescription = stringResource(
                            R.string.chrome_chapter_position,
                            secondaryPosition.currentIndex + 1,
                            secondaryPosition.itemCount
                        )
                        Column(
                            modifier = Modifier.semantics(mergeDescendants = true) {
                                contentDescription = chapterPositionDescription
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Text(
                                text = secondaryPositionKind,
                                modifier = Modifier.testTag("reader-lightweight-secondary-position-label"),
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = stringResource(
                                    R.string.chrome_chapter_progress,
                                    secondaryPosition.currentIndex + 1,
                                    secondaryPosition.itemCount
                                ),
                                modifier = Modifier.testTag("reader-lightweight-secondary-position-progress"),
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        IconButton(
                            enabled = secondaryPosition.canGoNext,
                            onClick = {
                                onSecondaryPositionSelected(secondaryPosition.currentIndex + 1)
                            }
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = secondaryNextDescription
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = EPUB_READER_PROGRESS_FOOTER_HEIGHT)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("reader-lightweight-bottom-bar")
            ) {
                val contentWidth = (maxWidth - 8.dp).coerceAtLeast(0.dp)
                val availableSlots = (contentWidth / READER_BOTTOM_ACTION_TARGET_DP.dp).toInt()
                val allActionsFit = availableSlots >= bottomActions.size + 1
                val inlineActionCount = if (allActionsFit) {
                    bottomActions.size
                } else {
                    (availableSlots - 2).coerceIn(0, bottomActions.size)
                }
                val inlineActions = bottomActions.take(inlineActionCount)
                val overflowActions = bottomActions.drop(inlineActionCount)

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = chromeSurfaceAlpha),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 5.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        inlineActions.forEach { action ->
                            IconButton(
                                onClick = action.onClick,
                                enabled = action.enabled,
                                modifier = Modifier
                                    .size(READER_BOTTOM_ACTION_TARGET_DP.dp)
                                    .testTag("reader-lightweight-${action.id}")
                                    .semantics { contentDescription = action.contentDescription }
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onToggleDarkLight,
                            modifier = Modifier
                                .size(READER_BOTTOM_ACTION_TARGET_DP.dp)
                                .testTag("reader-lightweight-mode-toggle")
                                .semantics {
                                    contentDescription = modeToggleDescription
                                    stateDescription = readerModeLabel
                                }
                        ) {
                            Icon(
                                imageVector = modeToggleIcon,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (overflowActions.isNotEmpty()) {
                            Box {
                                IconButton(
                                    onClick = { showMoreActionsMenu = true },
                                    modifier = Modifier
                                        .size(READER_BOTTOM_ACTION_TARGET_DP.dp)
                                        .testTag("reader-lightweight-overflow")
                                        .semantics { contentDescription = moreReaderActionsDescription }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreActionsMenu,
                                    onDismissRequest = { showMoreActionsMenu = false }
                                ) {
                                    overflowActions.forEach { action ->
                                        DropdownMenuItem(
                                            text = { Text(action.label) },
                                            onClick = {
                                                showMoreActionsMenu = false
                                                action.onClick()
                                            },
                                            enabled = action.enabled,
                                            modifier = Modifier.testTag("reader-lightweight-overflow-${action.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showPositionList) {
            ReaderPositionListDialog(
                positionKind = listPositionKind,
                entries = listEntries,
                currentPosition = listPosition.currentIndex,
                onDismiss = { showPositionList = false },
                onPositionSelected = { index ->
                    showPositionList = false
                    onListPositionSelected(index)
                }
            )
        }
    }
}

@Composable
private fun ReaderPositionListDialog(
    positionKind: String,
    entries: List<String>,
    currentPosition: Int,
    onDismiss: () -> Unit,
    onPositionSelected: (Int) -> Unit
) {
    val chapterKind = stringResource(R.string.chrome_chapter_kind)
    val currentStateDescription = stringResource(R.string.chrome_current)
    val selectedPosition = currentPosition.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedPosition)
    LaunchedEffect(selectedPosition) {
        listState.animateScrollToItem(selectedPosition)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // On a pure black (OLED) scheme shadows and container fills are invisible, so edges and
        // the current entry are drawn with hairline outlines instead.
        val outlineOnly = MaterialTheme.colorScheme.primaryContainer == MaterialTheme.colorScheme.surface
        Surface(
            modifier = Modifier.fillMaxWidth(0.9f).heightIn(max = 560.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 12.dp,
            border = if (outlineOnly) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                    text = stringResource(
                        if (positionKind == "Chapter" || positionKind == chapterKind) {
                            R.string.chrome_chapters
                        } else {
                            R.string.chrome_pages
                        }
                    ),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleLarge
                )
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(entries.indices.toList(), key = { it }) { index ->
                        val selected = index == currentPosition
                        val itemDescription = stringResource(
                            R.string.chrome_select_position,
                            positionKind.lowercase(),
                            index + 1,
                            entries[index]
                        )
                        Surface(
                            onClick = { onPositionSelected(index) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .semantics {
                                    contentDescription = itemDescription
                                    if (selected) stateDescription = currentStateDescription
                                },
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = if (selected && outlineOnly) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else null
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    stringResource(R.string.chrome_position_with_number, positionKind, index + 1),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    entries[index],
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class EpubReaderOptionsPalette(
    val container: Int,
    val content: Int,
    val mutedContent: Int,
    val accent: Int,
    val onAccent: Int,
    val surfaceVariant: Int,
    val outline: Int
)

internal fun EpubReaderTheme.readerOptionsPalette(): EpubReaderOptionsPalette = when (this) {
    EpubReaderTheme.Light -> EpubReaderOptionsPalette(
        container = 0xFFF7F4EE.toInt(),
        content = 0xFF1F1C17.toInt(),
        mutedContent = 0xFF5E574D.toInt(),
        accent = 0xFF2457A6.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFE7E0D4.toInt(),
        outline = 0xFF6F685E.toInt()
    )
    EpubReaderTheme.Sepia -> EpubReaderOptionsPalette(
        container = 0xFFF1E6D2.toInt(),
        content = 0xFF3B2E1E.toInt(),
        mutedContent = 0xFF6A5944.toInt(),
        accent = 0xFF7A4B00.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFE4D4B9.toInt(),
        outline = 0xFF796A57.toInt()
    )
    EpubReaderTheme.DarkerSepia -> EpubReaderOptionsPalette(
        container = 0xFFE6CEA9.toInt(),
        content = 0xFF2E2014.toInt(),
        mutedContent = 0xFF6B553D.toInt(),
        accent = 0xFF704214.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFD6BC94.toInt(),
        outline = 0xFF62513B.toInt()
    )
    EpubReaderTheme.Fern -> EpubReaderOptionsPalette(
        container = 0xFFDFF0E0.toInt(),
        content = 0xFF0F2A14.toInt(),
        mutedContent = 0xFF3E5A42.toInt(),
        accent = 0xFF286A36.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFC9E2CC.toInt(),
        outline = 0xFF48694D.toInt()
    )
    EpubReaderTheme.Arctic -> EpubReaderOptionsPalette(
        container = 0xFFE8F0F8.toInt(),
        content = 0xFF0D1B2A.toInt(),
        mutedContent = 0xFF40556B.toInt(),
        accent = 0xFF2457A6.toInt(),
        onAccent = 0xFFFFFFFF.toInt(),
        surfaceVariant = 0xFFD5E1EE.toInt(),
        outline = 0xFF52677D.toInt()
    )
    EpubReaderTheme.Dark -> EpubReaderOptionsPalette(
        container = 0xFF181512.toInt(),
        content = 0xFFECE4D8.toInt(),
        mutedContent = 0xFFBDB4A7.toInt(),
        accent = 0xFF8DB5FF.toInt(),
        onAccent = 0xFF10284D.toInt(),
        surfaceVariant = 0xFF2B2723.toInt(),
        outline = 0xFF8B8175.toInt()
    )
    EpubReaderTheme.Midnight -> EpubReaderOptionsPalette(
        container = 0xFF121C33.toInt(),
        content = 0xFFE2E8F0.toInt(),
        mutedContent = 0xFFADB9CA.toInt(),
        accent = 0xFF9CC4FF.toInt(),
        onAccent = 0xFF10284D.toInt(),
        surfaceVariant = 0xFF202D48.toInt(),
        outline = 0xFF8492A8.toInt()
    )
    EpubReaderTheme.AmberNight -> EpubReaderOptionsPalette(
        container = 0xFF14100A.toInt(),
        content = 0xFFFAD08A.toInt(),
        mutedContent = 0xFFD2B57B.toInt(),
        accent = 0xFFFAD08A.toInt(),
        onAccent = 0xFF14100A.toInt(),
        surfaceVariant = 0xFF2B2418.toInt(),
        outline = 0xFFA8946C.toInt()
    )
    EpubReaderTheme.DarkMoss -> EpubReaderOptionsPalette(
        container = 0xFF0A1A0A.toInt(),
        content = 0xFF90C090.toInt(),
        mutedContent = 0xFF9ABD9A.toInt(),
        accent = 0xFFA8D98A.toInt(),
        onAccent = 0xFF102410.toInt(),
        surfaceVariant = 0xFF172B17.toInt(),
        outline = 0xFF75A075.toInt()
    )
    EpubReaderTheme.OledBlack -> EpubReaderOptionsPalette(
        container = OLED_BLACK_ARGB,
        content = OLED_WHITE_ARGB,
        mutedContent = OLED_MUTED_ARGB,
        accent = OLED_WHITE_ARGB,
        onAccent = OLED_BLACK_ARGB,
        surfaceVariant = OLED_HAIRLINE_ARGB,
        outline = OLED_OUTLINE_ARGB
    )
}

internal fun EpubReaderTheme.readerDialogColorScheme() = when {
    isOled() -> oledReaderColorScheme()
    usesDarkReaderChrome() -> {
        val palette = readerOptionsPalette()
        darkColorScheme(
            primary = Color(palette.accent),
            onPrimary = Color(palette.onAccent),
            primaryContainer = Color(palette.surfaceVariant),
            onPrimaryContainer = Color(palette.content),
            background = Color(palette.container),
            onBackground = Color(palette.content),
            surface = Color(palette.container),
            onSurface = Color(palette.content),
            surfaceVariant = Color(palette.surfaceVariant),
            onSurfaceVariant = Color(palette.mutedContent),
            outline = Color(palette.outline)
        )
    }
    else -> {
        val palette = readerOptionsPalette()
        lightColorScheme(
            primary = Color(palette.accent),
            onPrimary = Color(palette.onAccent),
            primaryContainer = Color(palette.surfaceVariant),
            onPrimaryContainer = Color(palette.content),
            background = Color(palette.container),
            onBackground = Color(palette.content),
            surface = Color(palette.container),
            onSurface = Color(palette.content),
            surfaceVariant = Color(palette.surfaceVariant),
            onSurfaceVariant = Color(palette.mutedContent),
            outline = Color(palette.outline)
        )
    }
}

internal fun EpubReaderTheme.readerOverlayColorScheme() = readerDialogColorScheme().let { scheme ->
    val raisedSurface = if (isOled()) scheme.surface else scheme.surfaceVariant
    scheme.copy(
        surfaceDim = scheme.surface,
        surfaceBright = scheme.surface,
        surfaceContainerLowest = scheme.surface,
        surfaceContainerLow = scheme.surface,
        surfaceContainer = raisedSurface,
        surfaceContainerHigh = raisedSurface,
        surfaceContainerHighest = raisedSurface
    )
}

@Composable
internal fun EpubReaderOptionsBottomSheet(
    title: String,
    status: String,
    preferences: LibraryReaderPreferences,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    showTapZoneTutorialAfterChanges: Boolean = true,
    onShowTapZoneTutorialAfterChangesChange: (Boolean) -> Unit = {},
    onCustomFontRequest: () -> Unit = {},
    onCustomFontRemove: () -> Unit = {},
    onApplyToAllLibraries: (() -> Unit)? = null,
    bookLanguage: EpubBookLanguageChoice? = null,
    onBookLanguageChange: (String?) -> Unit = {},
    initialSection: String? = null,
    modifier: Modifier = Modifier
) {
    val parentTypography = MaterialTheme.typography
    val parentShapes = MaterialTheme.shapes
    val colors = remember(preferences.theme) {
        val palette = preferences.theme.readerOptionsPalette()
        if (preferences.theme.isOled()) {
            oledReaderColorScheme()
        } else if (preferences.theme.usesDarkReaderChrome()) {
            darkColorScheme(
                primary = Color(palette.accent),
                onPrimary = Color(palette.onAccent),
                primaryContainer = Color(palette.surfaceVariant),
                onPrimaryContainer = Color(palette.content),
                background = Color(palette.container),
                onBackground = Color(palette.content),
                surface = Color(palette.container),
                onSurface = Color(palette.content),
                surfaceVariant = Color(palette.surfaceVariant),
                onSurfaceVariant = Color(palette.mutedContent),
                outline = Color(palette.outline)
            )
        } else {
            lightColorScheme(
                primary = Color(palette.accent),
                onPrimary = Color(palette.onAccent),
                primaryContainer = Color(palette.surfaceVariant),
                onPrimaryContainer = Color(palette.content),
                background = Color(palette.container),
                onBackground = Color(palette.content),
                surface = Color(palette.container),
                onSurface = Color(palette.content),
                surfaceVariant = Color(palette.surfaceVariant),
                onSurfaceVariant = Color(palette.mutedContent),
                outline = Color(palette.outline)
            )
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        var sheetHeightFraction by remember { mutableStateOf(READER_OPTIONS_DEFAULT_HEIGHT_FRACTION) }
        val density = LocalDensity.current
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val minimumSheetHeightFraction = if (containerHeightPx > 0f) {
            with(density) { READER_OPTIONS_RESIZE_HANDLE_MIN_HEIGHT_DP.dp.toPx() } /
                containerHeightPx
        } else {
            0f
        }
        val sheetHeight = maxHeight * sheetHeightFraction
        MaterialTheme(
            colorScheme = colors,
            typography = parentTypography,
            shapes = parentShapes
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sheetHeight)
                    .testTag("reader-options-sheet"),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = READER_OPTIONS_RESIZE_HANDLE_MIN_HEIGHT_DP.dp)
                            .padding(horizontal = 20.dp)
                            .pointerInput(containerHeightPx) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    sheetHeightFraction = readerOptionsHeightFractionAfterDrag(
                                        currentFraction = sheetHeightFraction,
                                        dragAmountPx = dragAmount,
                                        containerHeightPx = containerHeightPx,
                                        minimumHeightFraction = minimumSheetHeightFraction
                                    )
                                }
                            }
                            .testTag("reader-options-resize-handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 42.dp, height = 4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(2.dp)
                                )
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                bottom = 18.dp + EPUB_READER_PROGRESS_FOOTER_HEIGHT
                            ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(
                                    when (initialSection) {
                                        "typography" -> R.string.settings_reader_group_typography
                                        "appearance" -> R.string.settings_reader_group_appearance
                                        else -> R.string.sheet_reader_options
                                    }
                                ),
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                status,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (bookLanguage != null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            EpubBookLanguageSettings(bookLanguage, onBookLanguageChange)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        Text(
                            stringResource(R.string.sheet_reading_configuration),
                            style = MaterialTheme.typography.titleMedium
                        )
                        ReaderConfigurationControls(
                            value = preferences,
                            onPreferencesChange = onPreferencesChange,
                            showTapZoneTutorialAfterChanges = showTapZoneTutorialAfterChanges,
                            onShowTapZoneTutorialAfterChangesChange = onShowTapZoneTutorialAfterChangesChange,
                            format = ReaderConfigurationFormat.EPUB,
                            showTypographyAndAppearanceSections =
                                initialSection == "typography" || initialSection == "appearance",
                            initialSection = initialSection,
                            onCustomFontRequest = onCustomFontRequest,
                            onCustomFontRemove = onCustomFontRemove,
                            onApplyToAllLibraries = onApplyToAllLibraries
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpubBookLanguageSettings(
    choice: EpubBookLanguageChoice,
    onChange: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val isOverride = choice.resolved.source == EpubContentLanguageSource.OVERRIDE
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.sheet_this_book),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(R.string.sheet_book_language_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader-options-book-language-dropdown")
            ) {
                Text(
                    stringResource(R.string.sheet_book_language_with_value, choice.summary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    if (expanded) {
        val options = remember(choice) {
            choice.suggested + choice.all.filterNot { option -> choice.suggested.any { it.tag == option.tag } }
        }
        fun selected(tag: String) = isOverride && choice.resolved.tag == tag
        fun pick(tag: String?) {
            expanded = false
            onChange(tag)
        }
        // A dialog with a lazy list: the full language list is a couple of hundred entries.
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(stringResource(R.string.sheet_book_language_title)) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    item(key = "auto") {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isOverride) {
                                        stringResource(R.string.sheet_book_language_auto)
                                    } else {
                                        "✓ ${choice.summary}"
                                    }
                                )
                            },
                            onClick = { pick(null) },
                            modifier = Modifier.testTag("reader-options-book-language-auto")
                        )
                        HorizontalDivider()
                    }
                    itemsIndexed(options, key = { _, option -> option.tag }) { index, option ->
                        if (index == choice.suggested.size) HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(if (selected(option.tag)) "✓ ${option.displayName}" else option.displayName) },
                            onClick = { pick(option.tag) },
                            modifier = Modifier.testTag("reader-options-book-language-${option.tag}")
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { expanded = false }) { Text(stringResource(R.string.common_cancel)) } }
        )
    }
}

private class EpubReaderBridge(
    private val onCenterTap: () -> Unit,
    private val onPageChanged: (Int, Int) -> Unit,
    private val onChapterBoundary: (Int) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun centerTap() {
        mainHandler.post(onCenterTap)
    }

    @JavascriptInterface
    fun pageChanged(page: Int, count: Int) {
        mainHandler.post { onPageChanged(page, count) }
    }

    @JavascriptInterface
    fun chapterBoundary(direction: Int) {
        mainHandler.post { onChapterBoundary(direction) }
    }
}

@Suppress("UNUSED_PARAMETER")
private class EpubPageMeasurementBridge(
    private val onMeasured: (Int, Int) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun centerTap() = Unit

    @JavascriptInterface
    fun pageChanged(page: Int, count: Int) = Unit

    @JavascriptInterface
    fun chapterBoundary(direction: Int) = Unit

    @JavascriptInterface
    fun chapterPageCount(chapterIndex: Int, count: Int) {
        mainHandler.post { onMeasured(chapterIndex, count.coerceAtLeast(1)) }
    }
}

@Composable
internal fun ComicReaderProgressFooter(
    currentPage: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
    showBorder: Boolean = false,
    spreadFirstPage: Int? = null,
    showTimeAndBattery: Boolean = false,
    /** The PDF reader shares this footer; its pages are not announced as comic pages. */
    announceAsComic: Boolean = true
) {
    Surface(
        modifier = modifier.height(EPUB_READER_PROGRESS_FOOTER_HEIGHT),
        color = Color.Black,
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val pages = comicReaderFooterPages(currentPage, pageCount, spreadFirstPage)
            val footerText = if (pages.first != null) {
                stringResource(R.string.chrome_footer_pages_of, pages.first, pages.last, pages.count)
            } else {
                stringResource(R.string.chrome_footer_page_of, pages.last, pages.count)
            }
            val footerDescription = if (!announceAsComic) {
                footerText
            } else if (pages.first != null) {
                stringResource(R.string.chrome_footer_comic_pages_of, pages.first, pages.last, pages.count)
            } else {
                stringResource(R.string.chrome_footer_comic_page_of, pages.last, pages.count)
            }
            val footerContent = Color.White.copy(alpha = 0.78f)
            val footerTextStyle = MaterialTheme.typography.labelSmall
            if (showTimeAndBattery) {
                // One row keeps the page area untouched: the page text is measured first and
                // stays centred, and the two equal side slots share what is left.
                val deviceStatus = rememberReaderDeviceStatus()
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShownOnlyWhenItFits(
                        alignEnd = false,
                        modifier = Modifier.weight(1f)
                    ) {
                        ReaderBatteryStatus(
                            batteryLevel = deviceStatus.batteryLevel,
                            contentColor = footerContent,
                            textStyle = footerTextStyle,
                            modifier = Modifier.testTag("reader-footer-status-battery")
                        )
                    }
                    Text(
                        text = footerText,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .semantics { contentDescription = footerDescription }
                            .testTag("reader-footer-status-page"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = footerContent,
                        style = footerTextStyle
                    )
                    ShownOnlyWhenItFits(
                        alignEnd = true,
                        modifier = Modifier.weight(1f)
                    ) {
                        ReaderClockStatus(
                            clockText = deviceStatus.clockText,
                            contentColor = footerContent,
                            textStyle = footerTextStyle,
                            modifier = Modifier.testTag("reader-footer-status-clock")
                        )
                    }
                }
            } else {
                Text(
                    text = footerText,
                    modifier = Modifier.padding(horizontal = 8.dp).semantics {
                        contentDescription = footerDescription
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = footerContent,
                    style = footerTextStyle
                )
            }
            if (showBorder) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = Color.White.copy(alpha = 0.78f),
                    thickness = 0.5.dp
                )
            }
        }
    }
}

@Composable
internal fun ComicReaderOptionsBottomSheet(
    title: String,
    currentPage: Int,
    pageCount: Int,
    preferences: LibraryReaderPreferences,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    showTapZoneTutorialAfterChanges: Boolean = true,
    onShowTapZoneTutorialAfterChangesChange: (Boolean) -> Unit = {},
    onApplyToAllLibraries: (() -> Unit)? = null,
    format: ReaderConfigurationFormat = ReaderConfigurationFormat.COMIC,
    initialSection: String? = null,
    modifier: Modifier = Modifier
) {
    val parentTypography = MaterialTheme.typography
    val parentShapes = MaterialTheme.shapes
    val colors = remember(preferences.theme) {
        val palette = preferences.theme.readerOptionsPalette()
        if (preferences.theme.isOled()) {
            oledReaderColorScheme()
        } else if (preferences.theme.usesDarkReaderChrome()) {
            darkColorScheme(
                primary = Color(palette.accent),
                onPrimary = Color(palette.onAccent),
                primaryContainer = Color(palette.surfaceVariant),
                onPrimaryContainer = Color(palette.content),
                background = Color(palette.container),
                onBackground = Color(palette.content),
                surface = Color(palette.container),
                onSurface = Color(palette.content),
                surfaceVariant = Color(palette.surfaceVariant),
                onSurfaceVariant = Color(palette.mutedContent),
                outline = Color(palette.outline)
            )
        } else {
            lightColorScheme(
                primary = Color(palette.accent),
                onPrimary = Color(palette.onAccent),
                primaryContainer = Color(palette.surfaceVariant),
                onPrimaryContainer = Color(palette.content),
                background = Color(palette.container),
                onBackground = Color(palette.content),
                surface = Color(palette.container),
                onSurface = Color(palette.content),
                surfaceVariant = Color(palette.surfaceVariant),
                onSurfaceVariant = Color(palette.mutedContent),
                outline = Color(palette.outline)
            )
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = parentTypography,
        shapes = parentShapes
    ) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 20.dp,
                        top = 10.dp,
                        end = 20.dp,
                        bottom = 18.dp + EPUB_READER_PROGRESS_FOOTER_HEIGHT
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(width = 42.dp, height = 4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(2.dp)
                            )
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(
                            when (initialSection) {
                                "typography" -> R.string.settings_reader_group_typography
                                "appearance" -> R.string.settings_reader_group_appearance
                                else -> R.string.sheet_reader_options
                            }
                        ),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.sheet_comic_page_of, currentPage + 1, pageCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Text(
                    stringResource(R.string.sheet_reading_configuration),
                    style = MaterialTheme.typography.titleMedium
                )
                ReaderConfigurationControls(
                    value = preferences,
                    onPreferencesChange = onPreferencesChange,
                    showTapZoneTutorialAfterChanges = showTapZoneTutorialAfterChanges,
                    onShowTapZoneTutorialAfterChangesChange = onShowTapZoneTutorialAfterChangesChange,
                    format = format,
                    showTypographyAndAppearanceSections =
                        initialSection == "typography" || initialSection == "appearance",
                    initialSection = initialSection,
                    onApplyToAllLibraries = onApplyToAllLibraries
                )
            }
        }
    }
}

private sealed interface ComicPageSource {
    val pageCount: Int

    data object Loading : ComicPageSource {
        override val pageCount: Int = 0
    }

    data class Local(val pages: List<File>) : ComicPageSource {
        override val pageCount: Int = pages.size
    }

    data class Remote(val pagesUrl: String, override val pageCount: Int) : ComicPageSource

    data class Error(val message: String) : ComicPageSource {
        override val pageCount: Int = 0
    }
}

private sealed interface ComicPageImage {
    data object Loading : ComicPageImage
    data class Ready(val bitmap: Bitmap) : ComicPageImage
    data object Error : ComicPageImage
}

internal fun parseComicPageCount(payload: ByteArray): Int? {
    return runCatching {
        when (val root = JSONTokener(payload.toString(Charsets.UTF_8)).nextValue()) {
            is JSONObject -> root.optInt("pageCount").takeIf { it > 0 }
            is JSONArray -> root.length().takeIf { it > 0 }
            else -> null
        }
    }.getOrNull()
}

@Composable
private fun UnsupportedReaderView(
    title: String,
    message: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = message,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun ReaderMessage(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(24.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

private fun bookStatus(book: BookSummary, isOfflineSnapshot: Boolean): String {
    val parts = mutableListOf(book.mediaKind.name.lowercase(Locale.US))
    book.progressLabel?.takeIf { it.isNotBlank() }?.let(parts::add)
    if (book.isDownloaded) {
        parts += "downloaded"
    } else if (isOfflineSnapshot) {
        parts += "not available offline"
    }
    return parts.joinToString(" | ")
}

/** Localized variant of [bookStatus] for UI; [bookStatus] stays the plain-text test/helper form. */
private fun localizedBookStatus(
    context: Context,
    book: BookSummary,
    isOfflineSnapshot: Boolean
): String {
    val parts = mutableListOf(book.mediaKind.name.lowercase(Locale.US))
    book.progressLabel?.takeIf { it.isNotBlank() }?.let(parts::add)
    if (book.isDownloaded) {
        parts += context.getString(R.string.shell_status_downloaded)
    } else if (isOfflineSnapshot) {
        parts += context.getString(R.string.shell_status_not_available_offline)
    }
    return parts.joinToString(" | ")
}

internal fun normalizeOpdsFeedUrl(value: String): String? {
    val raw = value.trim()
    if (raw.isBlank()) return null
    val uri = runCatching { URI(raw) }.getOrNull() ?: return null
    if (!uri.scheme.equals("http", ignoreCase = true) && !uri.scheme.equals("https", ignoreCase = true)) return null
    if (uri.host.isNullOrBlank() || uri.userInfo != null || uri.fragment != null) return null
    return raw
}

internal fun normalizeServerUrl(value: String): String? {
    val raw = value.trim()
    if (raw.isBlank()) {
        return null
    }
    val explicitScheme = raw.substringBefore("://", missingDelimiterValue = "")
        .takeIf { raw.contains("://") }
    if (explicitScheme != null && !explicitScheme.equals("http", ignoreCase = true) && !explicitScheme.equals("https", ignoreCase = true)) {
        return null
    }
    if (explicitScheme == null && Regex("^[A-Za-z][A-Za-z0-9+.-]*:(?![0-9])").containsMatchIn(raw)) {
        return null
    }
    val prefixed = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
        raw
    } else {
        val bareHost = runCatching { URI("http://$raw").host }.getOrNull() ?: return null
        val defaultScheme = if (isAllowedCleartextHost(bareHost)) "http" else "https"
        "$defaultScheme://$raw"
    }
    val uri = runCatching { URI(prefixed) }.getOrNull() ?: return null
    val scheme = uri.scheme ?: return null
    if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) {
        return null
    }
    val host = uri.host ?: return null
    val port = if (uri.port > 0) ":${uri.port}" else ""
    val path = uri.path?.takeIf { it.isNotBlank() && it != "/" }?.trimEnd('/') ?: ""
    return "${scheme.lowercase(Locale.US)}://$host$port$path"
}

internal fun invalidServerUrlMessage(): String {
    return "Enter a valid HTTP or HTTPS server URL."
}

internal fun isAllowedCleartextHost(host: String): Boolean {
    return host.equals("localhost", ignoreCase = true) ||
        host == "127.0.0.1" ||
        host == "10.0.2.2" ||
        host == "10.0.3.2"
}

internal fun percentToChapterIndex(percent: Float?, chapterCount: Int): Int {
    if (chapterCount <= 1) {
        return 0
    }
    val raw = percent ?: return 0
    val normalized = raw / 100f
    return (normalized.coerceIn(0f, 1f) * (chapterCount - 1)).roundToInt()
}

internal fun styleEpubHtml(
    html: String,
    theme: EpubReaderTheme,
    fontScale: Float,
    startAtEnd: Boolean,
    topPaddingPercent: Float = EPUB_DEFAULT_TOP_PADDING_PERCENT,
    bottomPaddingPercent: Float = EPUB_DEFAULT_PADDING_PERCENT,
    leftPaddingPercent: Float = EPUB_DEFAULT_PADDING_PERCENT,
    rightPaddingPercent: Float = EPUB_DEFAULT_PADDING_PERCENT,
    initialPage: Int = 0,
    measurementChapterIndex: Int? = null,
    chapterBaseUrl: String? = null
): String {
    val fontPercent = (fontScale * 100f).roundToInt()
    val topInset = epubPaddingViewportPercent(topPaddingPercent)
    val bottomInset = epubPaddingViewportPercent(bottomPaddingPercent)
    val leftInset = epubPaddingViewportPercent(leftPaddingPercent)
    val rightInset = epubPaddingViewportPercent(rightPaddingPercent)
    val pageInsetHeight = topInset + bottomInset
    val pageInsetWidth = leftInset + rightInset
    val chapterBaseTag = chapterBaseUrl?.let { url ->
        "<base href=\"${escapeEpubHtmlAttribute(url)}\">"
    }.orEmpty()
    val readerAssets = """
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
        <style>
        :root {
            color-scheme: light;
            --bookorbit-reader-page-height: calc(100vh - ${formatEpubCssPercent(pageInsetHeight)}vh);
        }
        html, body {
            margin: 0;
            padding: 0;
            width: 100%;
            height: 100%;
            overflow: hidden;
            background: ${theme.backgroundCss};
            color: ${theme.foregroundCss};
            font-size: ${fontPercent}%;
            line-height: 1.7;
        }
        #bookorbit-page-strip {
            position: absolute;
            top: ${formatEpubCssPercent(topInset)}vh;
            left: ${formatEpubCssPercent(leftInset)}vw;
            box-sizing: border-box;
            width: calc(100vw - ${formatEpubCssPercent(pageInsetWidth)}vw);
            height: calc(100vh - ${formatEpubCssPercent(pageInsetHeight)}vh);
            min-height: calc(100vh - ${formatEpubCssPercent(pageInsetHeight)}vh);
            overflow: visible;
            word-wrap: break-word;
            will-change: transform;
        }
        img {
            max-width: 100%;
            max-height: var(--bookorbit-reader-page-height);
            height: auto;
            object-fit: contain;
            break-inside: avoid;
        }
        img.bookorbit-svg-raster {
            display: block !important;
            width: auto !important;
            height: auto !important;
            max-width: 100% !important;
            max-height: var(--bookorbit-reader-page-height) !important;
            margin: 0 auto !important;
            object-fit: contain !important;
        }
        svg {
            max-width: 100%;
            max-height: var(--bookorbit-reader-page-height);
            break-inside: avoid;
        }
        a { color: ${theme.linkCss}; }
        pre, code {
            white-space: pre-wrap;
        }
        </style>
        <script>
        (() => {
          let page = 0;
          let strip = null;
          let initialized = false;
          let repaginationToken = 0;
          let insets = {
            top: ${formatEpubCssPercent(topInset)},
            bottom: ${formatEpubCssPercent(bottomInset)},
            left: ${formatEpubCssPercent(leftInset)},
            right: ${formatEpubCssPercent(rightInset)}
          };
          let pinToEnd = ${startAtEnd.toString()};
          const initialPage = ${initialPage.coerceAtLeast(0)};
          const measurementChapterIndex = ${measurementChapterIndex?.coerceAtLeast(0) ?: "null"};
          let measurementToken = 0;
          const bridge = window.$EPUB_READER_BRIDGE;
          const normalizeBitmapOnlySvgPages = () => {
            const vectorContentSelector = [
              'path', 'rect', 'polygon', 'polyline', 'line', 'circle', 'ellipse',
              'text', 'use', 'foreignObject'
            ].join(',');
            Array.from(document.querySelectorAll('svg')).forEach((svg) => {
              const rasterImages = svg.querySelectorAll('image');
              if (rasterImages.length !== 1 || svg.querySelector(vectorContentSelector)) return;
              const rasterImage = rasterImages[0];
              const source = rasterImage.getAttribute('href') ||
                rasterImage.getAttribute('xlink:href') ||
                rasterImage.getAttributeNS('http://www.w3.org/1999/xlink', 'href');
              if (!source) return;
              const replacement = document.createElement('img');
              replacement.src = source;
              replacement.alt = svg.getAttribute('aria-label') ||
                rasterImage.getAttribute('aria-label') ||
                rasterImage.getAttribute('alt') || '';
              replacement.className = [svg.getAttribute('class'), 'bookorbit-svg-raster']
                .filter(Boolean)
                .join(' ');
              if (svg.id) replacement.id = svg.id;
              replacement.loading = 'eager';
              replacement.decoding = 'sync';
              replacement.setAttribute('data-bookorbit-normalized-svg', 'true');
              svg.replaceWith(replacement);
            });
          };
          const normalizeInset = (value) => Math.min(25, Math.max(0, Number(value) || 0));
          const pageHeight = () => Math.max(
            1,
            window.innerHeight * (1 - (insets.top + insets.bottom) / 100)
          );
          const applyPageGeometry = () => {
            const rootStyle = document.documentElement.style;
            rootStyle.setProperty(
              '--bookorbit-reader-page-height',
              `calc(100vh - ${'$'}{(insets.top + insets.bottom).toFixed(2)}vh)`
            );
            if (!strip) return;
            strip.style.top = `${'$'}{insets.top.toFixed(2)}vh`;
            strip.style.left = `${'$'}{insets.left.toFixed(2)}vw`;
            strip.style.width = `calc(100vw - ${'$'}{(insets.left + insets.right).toFixed(2)}vw)`;
            strip.style.height = `calc(100vh - ${'$'}{(insets.top + insets.bottom).toFixed(2)}vh)`;
            strip.style.minHeight = strip.style.height;
          };
          const pageCount = () => strip
            ? Math.max(1, Math.ceil(strip.scrollHeight / pageHeight()))
            : 1;
          const scheduleMeasuredPageCount = () => {
            if (measurementChapterIndex === null) return;
            const token = ++measurementToken;
            const fontReady = document.fonts && document.fonts.ready
              ? Promise.resolve(document.fonts.ready).catch(() => undefined)
              : Promise.resolve();
            const imageReady = Array.from(strip ? strip.querySelectorAll('img') : []).map((image) => {
              image.loading = 'eager';
              if (image.complete) return Promise.resolve();
              return new Promise((resolve) => {
                image.addEventListener('load', resolve, { once: true });
                image.addEventListener('error', resolve, { once: true });
              });
            });
            const assetsReady = Promise.all([fontReady, ...imageReady]);
            const readinessTimeout = new Promise((resolve) => window.setTimeout(resolve, 750));
            Promise.race([assetsReady, readinessTimeout]).then(() => {
              requestAnimationFrame(() => requestAnimationFrame(() => {
                if (token !== measurementToken || !strip) return;
                bridge.chapterPageCount(measurementChapterIndex, pageCount());
              }));
            });
          };
          const publish = () => {
            bridge.pageChanged(page, pageCount());
            scheduleMeasuredPageCount();
          };
          const renderPage = () => {
            if (!strip) return;
            strip.style.transform = `translate3d(0, ${'$'}{-page * pageHeight()}px, 0)`;
          };
          const moveTo = (next) => {
            pinToEnd = false;
            const count = pageCount();
            if (next < 0) return bridge.chapterBoundary(-1);
            if (next >= count) return bridge.chapterBoundary(1);
            page = next;
            renderPage();
            publish();
          };
          const repaginateFromOffset = (contentOffset) => {
            const token = ++repaginationToken;
            requestAnimationFrame(() => requestAnimationFrame(() => {
              if (token !== repaginationToken) return;
              const count = pageCount();
              page = pinToEnd
                ? count - 1
                : Math.min(Math.max(0, Math.floor(contentOffset / pageHeight())), count - 1);
              renderPage();
              publish();
            }));
          };
          const repaginate = () => {
            if (!initialized) return;
            const contentOffset = page * pageHeight();
            repaginateFromOffset(contentOffset);
          };
          const setInsets = (top, bottom, left, right) => {
            const next = {
              top: normalizeInset(top),
              bottom: normalizeInset(bottom),
              left: normalizeInset(left),
              right: normalizeInset(right)
            };
            if (
              next.top === insets.top &&
              next.bottom === insets.bottom &&
              next.left === insets.left &&
              next.right === insets.right
            ) return;
            const contentOffset = page * pageHeight();
            insets = next;
            applyPageGeometry();
            if (strip && initialized) repaginateFromOffset(contentOffset);
          };
          const jumpToPage = (next) => {
            const target = Number(next);
            if (!Number.isFinite(target)) return;
            pinToEnd = false;
            page = Math.min(Math.max(0, Math.round(target)), pageCount() - 1);
            renderPage();
            publish();
          };
          window.BookOrbitReaderLayout = Object.freeze({
            setInsets,
            refresh: repaginate,
            goToPage: jumpToPage
          });
          window.addEventListener('load', () => {
            normalizeBitmapOnlySvgPages();
            strip = document.createElement('main');
            strip.id = 'bookorbit-page-strip';
            Array.from(document.body.childNodes).forEach((node) => strip.appendChild(node));
            document.body.appendChild(strip);
            applyPageGeometry();
            requestAnimationFrame(() => requestAnimationFrame(() => {
              page = pinToEnd ? pageCount() - 1 : Math.min(initialPage, pageCount() - 1);
              initialized = true;
              renderPage();
              publish();
            }));
            if (document.fonts && document.fonts.ready) {
              document.fonts.ready.then(repaginate);
            }
            Array.from(strip.querySelectorAll('img')).forEach((image) => {
              if (!image.complete) image.addEventListener('load', repaginate, { once: true });
            });
          });
          window.addEventListener('resize', repaginate);
          let touchStartX = 0;
          let touchStartY = 0;
          let suppressClick = false;
          document.addEventListener('touchstart', (event) => {
            const touch = event.changedTouches && event.changedTouches[0];
            if (!touch) return;
            touchStartX = touch.clientX;
            touchStartY = touch.clientY;
          }, { passive: true });
          document.addEventListener('touchend', (event) => {
            const touch = event.changedTouches && event.changedTouches[0];
            if (!touch) return;
            const deltaX = touch.clientX - touchStartX;
            const deltaY = touch.clientY - touchStartY;
            if (Math.abs(deltaX) < 48 || Math.abs(deltaX) < Math.abs(deltaY) * 1.2) return;
            event.preventDefault();
            suppressClick = true;
            moveTo(deltaX < 0 ? page + 1 : page - 1);
            window.setTimeout(() => { suppressClick = false; }, 350);
          }, { passive: false });
          document.addEventListener('click', (event) => {
            if (suppressClick) return;
            if (event.target.closest && event.target.closest('a')) return;
            event.preventDefault();
            const zone = event.clientX / window.innerWidth;
            if (zone < 0.25) return moveTo(page - 1);
            if (zone > 0.75) return moveTo(page + 1);
            bridge.centerTap();
          }, true);
        })();
        </script>
    """.trimIndent()
    val headTag = Regex("<head(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    val headMatch = headTag.find(html)
    val htmlWithBase = if (chapterBaseTag.isNotEmpty() && headMatch != null) {
        val insertionIndex = headMatch.range.last + 1
        html.substring(0, insertionIndex) + chapterBaseTag + html.substring(insertionIndex)
    } else {
        html
    }
    return if (htmlWithBase.contains("</head>", ignoreCase = true)) {
        htmlWithBase.replaceFirst("</head>", "$readerAssets</head>", ignoreCase = true)
    } else {
        """
        <html>
          <head>$chapterBaseTag$readerAssets</head>
          <body>$htmlWithBase</body>
        </html>
        """.trimIndent()
    }
}

internal fun epubPaddingUpdateJavascript(padding: EpubPaddingPercentages): String {
    val topInset = epubPaddingViewportPercent(padding.top)
    val bottomInset = epubPaddingViewportPercent(padding.bottom)
    val leftInset = epubPaddingViewportPercent(padding.left)
    val rightInset = epubPaddingViewportPercent(padding.right)
    return "if (window.BookOrbitReaderLayout) { " +
        "window.BookOrbitReaderLayout.setInsets(" +
        "${formatEpubCssPercent(topInset)}, ${formatEpubCssPercent(bottomInset)}, " +
        "${formatEpubCssPercent(leftInset)}, ${formatEpubCssPercent(rightInset)}); " +
        "window.BookOrbitReaderLayout.refresh(); }"
}

internal fun epubPageJumpJavascript(pageIndex: Int): String {
    return "if (window.BookOrbitReaderLayout) { " +
        "window.BookOrbitReaderLayout.goToPage(${pageIndex.coerceAtLeast(0)}); }"
}

internal fun formatEpubFontScale(fontScale: Float): String {
    return String.format(Locale.US, "%.0f%%", fontScale * 100f)
}

internal fun formatEpubLineSpacing(lineSpacing: Float): String {
    return String.format(Locale.US, "%.1f×", lineSpacing)
}

internal fun formatEpubWordSpacing(wordSpacing: Float): String {
    return String.format(Locale.US, "%.1frem", wordSpacing)
}

internal fun formatEpubParagraphSpacing(paragraphSpacing: Float): String {
    return String.format(Locale.US, "%.1frem", paragraphSpacing)
}

private fun formatEpubCssPercent(value: Float): String {
    return String.format(Locale.US, "%.2f", value)
}

private fun escapeEpubHtmlAttribute(value: String): String {
    return value
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

internal fun epubPaddingViewportPercent(value: Float): Float {
    return value.coerceIn(0f, 100f) / 4f
}

data class EpubPaddingPercentages(
    val top: Float = EPUB_DEFAULT_TOP_PADDING_PERCENT,
    val bottom: Float = EPUB_DEFAULT_PADDING_PERCENT,
    val left: Float = EPUB_DEFAULT_PADDING_PERCENT,
    val right: Float = EPUB_DEFAULT_PADDING_PERCENT
)

internal fun EpubPaddingPercentages.forWebViewContent(): EpubPaddingPercentages {
    return copy(top = 0f, bottom = 0f)
}

private data class EpubWebViewRenderState(
    val documentKey: String?,
    val padding: EpubPaddingPercentages?,
    val assetSession: EpubWebViewAssetSession
)

private data class EpubMeasurementRenderState(
    val documentKey: String?,
    val assetSession: EpubWebViewAssetSession
)

internal const val EPUB_DEFAULT_PADDING_PERCENT = 15f
internal const val EPUB_DEFAULT_TOP_PADDING_PERCENT = 30f
@Composable
internal fun ReaderBookHeader(
    title: String,
    author: String?,
    textColor: Color,
    showBorder: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(EPUB_READER_PROGRESS_FOOTER_HEIGHT)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)
        ) {
            val maxAuthorWidth = maxWidth / 2
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = textColor,
                    style = MaterialTheme.typography.labelSmall
                )
                author?.trim()?.takeIf(String::isNotEmpty)?.let {
                    Text(
                        text = it,
                        modifier = Modifier.widthIn(max = maxAuthorWidth),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = textColor,
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
        if (showBorder) {
            HorizontalDivider(
                modifier = Modifier.align(Alignment.BottomCenter),
                color = textColor.copy(alpha = 0.78f),
                thickness = 0.5.dp
            )
        }
    }
}

internal const val EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP = 30
private val EPUB_READER_PROGRESS_FOOTER_HEIGHT = EPUB_READER_PROGRESS_FOOTER_HEIGHT_DP.dp

private const val AUDIO_NOTIFICATION_PERMISSION_REQUEST = 4102
private const val DOWNLOAD_NOTIFICATION_PERMISSION_REQUEST = 4103
private const val AUDIO_PREPARATION_TIMEOUT_MILLIS = 30_000L
private const val AUDIO_CLOSE_TIMEOUT_MILLIS = 5_000L
private val COMIC_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")
private const val COMIC_SWIPE_THRESHOLD_FRACTION = 0.15f
private const val EPUB_READER_BRIDGE = "BookOrbitReader"
internal val EPUB_THEME_OPTIONS = listOf(
    EpubReaderTheme.Light,
    EpubReaderTheme.Sepia,
    EpubReaderTheme.DarkerSepia,
    EpubReaderTheme.Fern,
    EpubReaderTheme.Arctic,
    EpubReaderTheme.Dark,
    EpubReaderTheme.Midnight,
    EpubReaderTheme.AmberNight,
    EpubReaderTheme.DarkMoss,
    EpubReaderTheme.OledBlack
)

enum class EpubReaderTheme(
    @StringRes val labelRes: Int,
    val backgroundColor: Int,
    val backgroundCss: String,
    val foregroundCss: String,
    val linkCss: String
) {
    Light(
        labelRes = R.string.label_theme_light,
        backgroundColor = 0xFFF7F4EE.toInt(),
        backgroundCss = "#F7F4EE",
        foregroundCss = "#1F1C17",
        linkCss = "#2457A6"
    ),
    Sepia(
        labelRes = R.string.label_theme_sepia,
        backgroundColor = 0xFFF1E6D2.toInt(),
        backgroundCss = "#F1E6D2",
        foregroundCss = "#3B2E1E",
        linkCss = "#7A4B00"
    ),
    DarkerSepia(
        labelRes = R.string.label_theme_darker_sepia,
        backgroundColor = 0xFFE6CEA9.toInt(),
        backgroundCss = "#E6CEA9",
        foregroundCss = "#2E2014",
        linkCss = "#704214"
    ),
    Fern(
        labelRes = R.string.label_theme_fern,
        backgroundColor = 0xFFDFF0E0.toInt(),
        backgroundCss = "#DFF0E0",
        foregroundCss = "#0F2A14",
        linkCss = "#286A36"
    ),
    Arctic(
        labelRes = R.string.label_theme_arctic,
        backgroundColor = 0xFFE8F0F8.toInt(),
        backgroundCss = "#E8F0F8",
        foregroundCss = "#0D1B2A",
        linkCss = "#2457A6"
    ),
    Dark(
        labelRes = R.string.label_theme_dark,
        backgroundColor = 0xFF181512.toInt(),
        backgroundCss = "#181512",
        foregroundCss = "#ECE4D8",
        linkCss = "#8DB5FF"
    ),
    Midnight(
        labelRes = R.string.label_theme_midnight,
        backgroundColor = 0xFF121C33.toInt(),
        backgroundCss = "#121C33",
        foregroundCss = "#E2E8F0",
        linkCss = "#9CC4FF"
    ),
    AmberNight(
        labelRes = R.string.label_theme_amber_night,
        backgroundColor = 0xFF14100A.toInt(),
        backgroundCss = "#14100A",
        foregroundCss = "#FAD08A",
        linkCss = "#FAD08A"
    ),
    DarkMoss(
        labelRes = R.string.label_theme_dark_moss,
        backgroundColor = 0xFF0A1A0A.toInt(),
        backgroundCss = "#0A1A0A",
        foregroundCss = "#90C090",
        linkCss = "#A8D98A"
    ),
    OledBlack(
        labelRes = R.string.label_theme_oled_black,
        backgroundColor = 0xFF000000.toInt(),
        backgroundCss = "#000000",
        foregroundCss = "#FFFFFF",
        linkCss = "#FFFFFF"
    )
}
